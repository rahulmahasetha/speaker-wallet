package com.suna.speaker.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.suna.speaker.Engine
import com.suna.speaker.listener.PaymentListener
import org.json.JSONObject

/** Hosts the interface, which ships inside the app (assets/ui). The app has no internet permission. */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var engine: Engine
    private var loaded = false
    private var visible = false
    private var insets = "0,0"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        engine = Engine.get(this)
        engine.screen = b?.getString("screen") ?: ""
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.WHITE
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or 0x10 /* light navigation bar */
        }
        web = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.textZoom = 100 // layout already uses large type
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(this@MainActivity, engine), "Native")
            setWebViewClient(object : WebViewClient() {
                // Only our own bundled files may load.
                override fun shouldInterceptRequest(v: WebView?, r: WebResourceRequest): WebResourceResponse? =
                    if (r.url.toString().let { it.startsWith(HOME) || it.startsWith("data:image/") }) null else WebResourceResponse("text/plain", "utf-8", ByteArray(0).inputStream())
                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(v: WebView?, url: String?) = true
                override fun onPageFinished(v: WebView?, url: String?) { loaded = true; sendInsets() }
                // If Android kills the web view to free memory, rebuild the screen. Without this the whole
                // app would stop, and the speaker with it.
                override fun onRenderProcessGone(v: WebView?, d: RenderProcessGoneDetail?): Boolean {
                    loaded = false
                    if (visible) recreate() else finish()
                    return true
                }
            })
        }
        setContentView(web)
        @Suppress("DEPRECATION")
        web.setOnApplyWindowInsetsListener { _, i ->
            val d = resources.displayMetrics.density
            insets = "${(i.systemWindowInsetTop / d).toInt()},${(i.systemWindowInsetBottom / d).toInt()}"
            sendInsets(); i
        }
        web.loadUrl(HOME + "index.html")
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!engine.connected) PaymentListener.rebind(this)
        emit("status", "null") // redraws only if something changed while away
    }

    // While hidden, the screen's timers, animations and updates all stop. The speaker keeps working.
    override fun onStart() {
        super.onStart()
        visible = true
        web.resumeTimers(); web.onResume()
        engine.onEvent = ::emit
    }

    override fun onStop() {
        visible = false
        engine.onEvent = null
        web.onPause(); web.pauseTimers()
        super.onStop()
    }

    override fun onSaveInstanceState(b: Bundle) { b.putString("screen", engine.screen); super.onSaveInstanceState(b) }
    override fun onDestroy() { loaded = false; web.destroy(); super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.onBack ? onBack() : false") { if (it != "true") moveTaskToBack(true) }
    }

    fun emit(name: String, json: String) = runOnUiThread {
        if (loaded && visible) web.evaluateJavascript("onNative(${JSONObject.quote(name)},$json)", null)
    }

    private fun sendInsets() { if (loaded) web.evaluateJavascript("setInsets($insets)", null) }

    private companion object { const val HOME = "file:///android_asset/ui/" }
}
