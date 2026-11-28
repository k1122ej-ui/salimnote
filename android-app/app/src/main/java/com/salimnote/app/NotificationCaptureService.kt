package com.salimnote.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * 카드·은행·페이 앱 알림을 읽어 금액/가맹점/승인·취소를 뽑아 큐에 쌓는다.
 * 알림 내용은 기기 밖으로 보내지 않고, 앱 저장소(SharedPreferences)에만 둔다.
 */
class NotificationCaptureService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        val pkg = s.packageName ?: return
        if (pkg == packageName) return
        if (s.isOngoing) return

        val n = s.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val ex = n.extras ?: return
        val title = textOf(ex, Notification.EXTRA_TITLE).ifBlank { textOf(ex, Notification.EXTRA_CONVERSATION_TITLE) }
        val body = listOf(
            textOf(ex, Notification.EXTRA_TEXT),
            textOf(ex, Notification.EXTRA_BIG_TEXT),
            textOf(ex, Notification.EXTRA_SUB_TEXT)
        ).filter { it.isNotBlank() }.distinct().joinToString(" ")

        if (title.isBlank() && body.isBlank()) return

        val item = try {
            NotifParser.parse(applicationContext, pkg, title, body, s.postTime)
        } catch (e: Exception) {
            null
        } ?: return

        if (PendingStore.push(applicationContext, item)) {
            PendingBus.notifyPending()
        }
    }

    private fun textOf(ex: android.os.Bundle, key: String): String {
        val v = try {
            ex.getCharSequence(key)
        } catch (e: Exception) {
            null
        }
        return (v ?: "").toString().trim()
    }

    companion object {
        /** 설정 > 알림 접근 허용 에서 이 앱이 켜져 있는지 */
        fun isEnabled(ctx: Context): Boolean {
            val flat = try {
                Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
            } catch (e: Exception) {
                null
            } ?: return false
            val cn = ComponentName(ctx, NotificationCaptureService::class.java)
            val full = cn.flattenToString()
            val short = cn.flattenToShortString()
            return flat.split(":").any { entry ->
                val e = entry.trim()
                e.equals(full, ignoreCase = true) || e.equals(short, ignoreCase = true)
            }
        }
    }
}
