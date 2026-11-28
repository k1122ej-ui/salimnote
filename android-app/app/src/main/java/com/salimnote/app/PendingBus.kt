package com.salimnote.app

/**
 * 알림 수집 서비스와 화면(MainActivity)을 잇는 다리.
 * 앱이 화면에 떠 있는 동안 새 알림이 들어오면 바로 화면에 알려 준다.
 */
object PendingBus {
    @Volatile
    var listener: (() -> Unit)? = null

    fun notifyPending() {
        val l = listener ?: return
        try {
            l()
        } catch (e: Exception) {
            // 화면이 이미 닫혔을 수 있다. 무시.
        }
    }
}
