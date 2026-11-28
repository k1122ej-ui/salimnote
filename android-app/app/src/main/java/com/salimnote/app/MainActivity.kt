package com.salimnote.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import org.json.JSONObject

/**
 * 살림노트 안드로이드 앱의 유일한 화면.
 * 저장소의 index.html 을 assets 에 넣어 두고 WebView 에서 그대로 띄운다.
 * JS 는 window.SalimNative 로 아래 NativeBridge 를 호출한다.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private var pageReady = false
    private var exitArmed = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        web = WebView(this)
        setContentView(web)

        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        web.overScrollMode = View.OVER_SCROLL_NEVER
        web.addJavascriptInterface(NativeBridge(), "SalimNative")

        web.webChromeClient = WebChromeClient()

        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                deliverPending()
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                val scheme = u.scheme ?: return false
                if (scheme == "file" || scheme == "about" || scheme == "javascript") return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, u))
                    true
                } catch (e: Exception) {
                    true
                }
            }
        }

        web.setDownloadListener { url, _, _, _, _ ->
            if (url != null && !url.startsWith("data:")) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    Toast.makeText(this, "다운로드를 열 수 없어요", Toast.LENGTH_SHORT).show()
                }
            }
        }

        PendingBus.listener = { runOnUiThread { deliverPending() } }

        web.loadUrl("file:///android_asset/index.html")
    }

    override fun onResume() {
        super.onResume()
        web.postDelayed({ deliverPending() }, 250)
    }

    override fun onPause() {
        super.onPause()
        web.evaluateJavascript("try{document.activeElement&&document.activeElement.blur()}catch(e){}", null)
    }

    override fun onDestroy() {
        PendingBus.listener = null
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    /** 새로 쌓인 알림을 화면(JS) 쪽으로 넘긴다. */
    private fun deliverPending() {
        if (!pageReady) return
        val pending = PendingStore.count(this)
        val refresh = "try{if(window.SalimBridge&&window.SalimBridge.onResume)window.SalimBridge.onResume();}catch(e){}"
        if (pending > 0) {
            web.evaluateJavascript("try{if(window.SalimBridge&&window.SalimBridge.onResume)window.SalimBridge.onResume();}catch(e){}", null)
        } else {
            web.evaluateJavascript(refresh, null)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event?.action == KeyEvent.ACTION_DOWN) {
            web.evaluateJavascript(
                "(function(){try{return (window.SalimBridge&&window.SalimBridge.back)?window.SalimBridge.back():'exit'}catch(e){return 'exit'}})()"
            ) { result ->
                val r = result ?: "exit"
                if (r.contains("modal") || r.contains("view")) return@evaluateJavascript
                if (exitArmed) {
                    finish()
                } else {
                    exitArmed = true
                    Toast.makeText(this, "뒤로 버튼을 한 번 더 누르면 종료돼요", Toast.LENGTH_SHORT).show()
                    web.postDelayed({ exitArmed = false }, 2200)
                }
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    /* ---------------- JS 브리지 ---------------- */

    inner class NativeBridge {

        /** 알림 접근이 켜져 있는지 */
        @JavascriptInterface
        fun isEnabled(): Boolean = NotificationCaptureService.isEnabled(this@MainActivity)

        /** 알림 접근 허용 설정 화면 열기 */
        @JavascriptInterface
        fun openSettings() {
            runOnUiThread {
                val intents = listOf(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                    Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                )
                for (i in intents) {
                    try {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(i)
                        return@runOnUiThread
                    } catch (e: Exception) {
                        // 다음 방법 시도
                    }
                }
                Toast.makeText(
                    this@MainActivity,
                    "설정 > 알림 > 알림 접근 허용(또는 특별한 접근)에서 살림노트를 켜 주세요.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        /** 쌓인 알림을 JSON 문자열로 넘기고 큐를 비운다 */
        @JavascriptInterface
        fun takePending(): String = PendingStore.takeAll(this@MainActivity)

        @JavascriptInterface
        fun pendingCount(): Int = PendingStore.count(this@MainActivity)

        /** 샘플 카드 알림을 하나 만들어 큐에 넣는다 (테스트 버튼) */
        @JavascriptInterface
        fun simulate(): Boolean {
            val item = JSONObject().apply {
                put("key", "test-" + System.currentTimeMillis())
                put("pkg", "test.sample")
                put("appLabel", "샘플 알림")
                put("brand", "신한카드")
                put("title", "신한카드")
                put("body", "신한카드 승인 12,500원 스타벅스 강남점 " + NotifParser.nowStamp().take(10).replace("-", "/"))
                put("amount", 12500)
                put("merchant", "스타벅스 강남점")
                put("type", "expense")
                put("cancel", false)
                put("postedAt", NotifParser.nowStamp())
            }
            return PendingStore.pushRaw(this@MainActivity, item)
        }

        /** CSV/JSON 내보내기 → 폰의 '다운로드' 폴더에 저장 */
        @JavascriptInterface
        fun saveFile(name: String, content: String, mime: String): Boolean {
            val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "salimnote.txt" }
            val ok = FileSaver.saveDownload(
                this@MainActivity,
                safeName,
                content.toByteArray(Charsets.UTF_8),
                mime.ifBlank { "text/plain;charset=utf-8" }
            )
            if (ok) {
                runOnUiThread { Toast.makeText(this@MainActivity, "다운로드 폴더에 저장했어요: $safeName", Toast.LENGTH_LONG).show() }
            }
            return ok
        }

        @JavascriptInterface
        fun toast(msg: String) {
            if (msg.isBlank()) return
            runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun versionName(): String = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }
}
