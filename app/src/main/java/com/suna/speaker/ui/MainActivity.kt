package com.suna.speaker.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.ClipData
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.suna.speaker.Engine
import com.suna.speaker.data.Exporter
import com.suna.speaker.data.ShareFiles
import com.suna.speaker.listener.PaymentListener
import org.json.JSONObject
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Hosts the interface, which ships inside the app (assets/ui). The app has no internet permission. */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var engine: Engine
    private var loaded = false
    private var visible = false
    private var insets = "0,0"
    private var toSave = "" // what to export once the user has chosen a place
    private val exporting = AtomicBoolean()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        engine = Engine.get(this)
        engine.screen = b?.getString("screen") ?: ""
        toSave = b?.getString("toSave") ?: ""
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
        engine.clean()
    }

    override fun onStop() {
        visible = false
        engine.onEvent = null
        web.onPause(); web.pauseTimers()
        super.onStop()
    }

    override fun onSaveInstanceState(b: Bundle) { b.putString("screen", engine.screen); b.putString("toSave", toSave); super.onSaveInstanceState(b) }
    override fun onDestroy() { loaded = false; web.destroy(); super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.onBack ? onBack() : false") { if (it != "true") moveTaskToBack(true) }
    }

    private fun exporter(json: String) = Exporter(engine.store, json, engine.prefs.str("ui") == "ne")

    /** One export at a time, away from the screen's thread. A second tap while it works is ignored. */
    private fun export(work: () -> Unit) {
        if (!exporting.compareAndSet(false, true)) return
        thread {
            try { work() } catch (e: Exception) { Log.e("Suna", "export", e); emit("exported", "\"failed\"") } finally { exporting.set(false) }
        }
    }
    private fun Exporter.to(out: OutputStream?) = (out ?: throw java.io.IOException("no file")).use(::write)

    /** Android's own "save to" page. It needs no storage permission. */
    fun saveExport(json: String) = export {
        val x = exporter(json)
        toSave = json
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(x.mime).putExtra(Intent.EXTRA_TITLE, x.fileName), SAVE)
    }

    fun shareExport(json: String) = export {
        val x = exporter(json); val f = ShareFiles.create(this, x.fileName)
        x.to(f.outputStream())
        val send = Intent(Intent.ACTION_SEND).setType(x.mime).putExtra(Intent.EXTRA_STREAM, ShareFiles.uri(this, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(x.fileName, ShareFiles.uri(this, f))
        startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        emit("exported", "\"shared\"")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(code, result, data)
        val place = data?.data; val json = toSave
        if (code != SAVE) return
        toSave = ""
        if (result != RESULT_OK || place == null || json.isEmpty()) return // the user went back
        export {
            try { exporter(json).to(contentResolver.openOutputStream(place)) } catch (e: Exception) {
                try { DocumentsContract.deleteDocument(contentResolver, place) } catch (_: Exception) {} // no half-written file
                throw e
            }
            emit("exported", "\"saved\"")
        }
    }

    fun emit(name: String, json: String) = runOnUiThread {
        if (loaded && visible) web.evaluateJavascript("onNative(${JSONObject.quote(name)},$json)", null)
    }

    private fun sendInsets() { if (loaded) web.evaluateJavascript("setInsets($insets)", null) }

    private companion object { const val HOME = "file:///android_asset/ui/"; const val SAVE = 7 }
}
