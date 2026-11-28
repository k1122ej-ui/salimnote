package com.salimnote.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 앱이 꺼져 있는 동안 들어온 결제 알림을 모아 두는 큐.
 * 앱(WebView)이 다시 열리면 takeAll() 로 한 번에 가져가고 큐를 비운다.
 */
object PendingStore {

    private const val PREF = "salim_notif"
    private const val KEY_QUEUE = "queue"
    private const val KEY_SEEN = "seen"
    private const val MAX_QUEUE = 300
    private const val MAX_SEEN = 400
    private const val DUP_WINDOW_MS = 10 * 60 * 1000L

    @Synchronized
    fun push(ctx: Context, item: JSONObject): Boolean {
        val key = item.optString("key")
        if (key.isBlank()) return false
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()

        val seen = try {
            JSONObject(sp.getString(KEY_SEEN, "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        val last = seen.optLong(key, 0L)
        if (last > 0L && now - last < DUP_WINDOW_MS) return false

        val pruned = JSONObject()
        val keys = seen.keys()
        val pairs = ArrayList<Pair<String, Long>>()
        while (keys.hasNext()) {
            val k = keys.next()
            pairs.add(k to seen.optLong(k, 0L))
        }
        pairs.sortedByDescending { it.second }.take(MAX_SEEN - 1).forEach { pruned.put(it.first, it.second) }
        pruned.put(key, now)

        val queue = readQueue(sp)
        queue.put(item)
        while (queue.length() > MAX_QUEUE) queue.remove(0)

        sp.edit().putString(KEY_QUEUE, queue.toString()).putString(KEY_SEEN, pruned.toString()).apply()
        return true
    }

    @Synchronized
    fun pushRaw(ctx: Context, item: JSONObject): Boolean {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val queue = readQueue(sp)
        queue.put(item)
        while (queue.length() > MAX_QUEUE) queue.remove(0)
        sp.edit().putString(KEY_QUEUE, queue.toString()).apply()
        return true
    }

    @Synchronized
    fun takeAll(ctx: Context): String {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_QUEUE, "[]") ?: "[]"
        sp.edit().putString(KEY_QUEUE, "[]").apply()
        return raw
    }

    fun count(ctx: Context): Int {
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return readQueue(sp).length()
    }

    private fun readQueue(sp: android.content.SharedPreferences): JSONArray {
        return try {
            JSONArray(sp.getString(KEY_QUEUE, "[]") ?: "[]")
        } catch (e: Exception) {
            JSONArray()
        }
    }
}
