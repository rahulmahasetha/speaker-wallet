package com.suna.speaker.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.provider.Telephony
import android.util.Base64
import android.view.WindowManager
import android.webkit.JavascriptInterface
import com.suna.speaker.Engine
import com.suna.speaker.core.Direction
import com.suna.speaker.core.ParseResult
import com.suna.speaker.core.PaymentParser
import com.suna.speaker.core.Wallets
import com.suna.speaker.listener.PaymentListener
import com.suna.speaker.voice.Announcer
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

/** Everything the interface may ask the phone to do. Called from JavaScript as `Native.x()`. */
class Bridge(private val a: MainActivity, private val e: Engine) {

    @JavascriptInterface fun status(): String = JSONObject()
        .put("prefs", e.prefs.json())
        .put("allowed", PaymentListener.isAllowed(a))
        .put("connected", e.connected)
        .put("battery", (a.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(a.packageName))
        .put("speaking", e.announcer.speaking)
        .put("rev", e.store.revision)
        .put("quietNow", e.prefs.isQuietNow())
        .put("apps", JSONArray(e.prefs.apps().map { (p, l) -> JSONObject().put("pkg", p).put("label", l).put("brand", Wallets.brand(p, l) ?: "") }))
        .toString()

    @JavascriptInterface fun set(json: String) { JSONObject(json).let { e.prefs.set(it.getString("k"), it.get("v")) } }

    @JavascriptInterface fun list(from: Double, dir: String, q: String, limit: Int, skip: Int): String = e.store.list(from.toLong(), dir, q, limit, skip).toString()
    @JavascriptInterface fun totals(from: Double): String = e.store.totals(from.toLong()).toString()
    @JavascriptInterface fun remove(ids: String) = e.store.delete(list(ids))
    @JavascriptInterface fun restore(ids: String) = e.store.restore(list(ids))
    @JavascriptInterface fun erase(ids: String) = e.store.erase(list(ids))
    @JavascriptInterface fun deleted(): String = e.store.deleted().toString()
    @JavascriptInterface fun deletedCount(): Int = e.store.deletedCount()
    /** "3,8,12" to numbers. An empty text means every payment, so anything unreadable must stop here. */
    private fun list(ids: String): List<Long> = if (ids.isEmpty()) emptyList() else ids.split(",").map { it.toLong() }

    @JavascriptInterface fun screen(): String = e.screen
    @JavascriptInterface fun saveScreen(json: String) { e.screen = json }

    @JavascriptInterface fun unread(): String = e.store.unread().toString()
    @JavascriptInterface fun clearUnread() = e.store.clearUnread()

    @JavascriptInterface fun repeat(id: Int) = e.repeat(id.toLong())
    @JavascriptInterface fun test(rupees: Int, received: Boolean) =
        e.announcer.say(Announcer.Item(if (received) Direction.RECEIVED else Direction.SENT, rupees * 100L, "esewa", force = true))

    @JavascriptInterface fun check(text: String): String = JSONObject().also { j ->
        when (val r = PaymentParser.parse(null, text)) {
            is ParseResult.Payment -> j.put("kind", "payment").put("received", r.value.direction == Direction.RECEIVED)
                .put("paisa", r.value.amountPaisa).put("party", r.value.party ?: "").put("txn", r.value.txnId ?: "")
            is ParseResult.Ignored -> j.put("kind", "ignored").put("reason", r.reason)
            is ParseResult.Unclear -> j.put("kind", "unclear")
        }
    }.toString()

    /** Lists the phone's apps in the background. Only likely wallets get their icon now; see loadIcons. */
    @JavascriptInterface fun loadApps() {
        thread {
            val pm = a.packageManager
            val chosen = e.prefs.apps()
            val sms = Telephony.Sms.getDefaultSmsPackage(a)
            val rows = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName.let { p -> p != a.packageName && p != sms && !Wallets.isChat(p) } }
                .map { it to it.loadLabel(pm).toString() }
                .sortedBy { it.second.lowercase() }
                .map { (r, label) ->
                    val p = r.activityInfo.packageName
                    JSONObject().put("pkg", p).put("label", label).put("on", chosen.containsKey(p)).put("known", Wallets.isKnown(p))
                        .put("suggested", Wallets.isSuggested(p, label))
                        .put("icon", if (chosen.containsKey(p) || Wallets.isSuggested(p, label)) icon(p) else "")
                }
            a.emit("apps", JSONArray(rows).toString())
        }
    }

    /** The other icons, drawn only when the user asks to see every app. */
    @JavascriptInterface fun loadIcons(pkgs: String) {
        thread { a.emit("icons", JSONObject().also { j -> pkgs.split(",").forEach { j.put(it, icon(it)) } }.toString()) }
    }

    private fun icon(pkg: String): String = try { icon(a.packageManager.getApplicationIcon(pkg)) } catch (_: Exception) { "" }

    private fun icon(d: android.graphics.drawable.Drawable): String {
        val b = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 88, 88); d.draw(Canvas(b))
        val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, o); b.recycle()
        return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }

    @JavascriptInterface fun setApp(pkg: String, label: String, on: Boolean) { if (!Wallets.isChat(pkg)) e.prefs.setApp(pkg, label, on) }

    @JavascriptInterface fun openAccess() = open(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
    @JavascriptInterface fun openBattery() = open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    @JavascriptInterface fun openAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName)))

    private fun open(i: Intent) {
        a.runOnUiThread { try { a.startActivity(i) } catch (_: ActivityNotFoundException) { a.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    @JavascriptInterface fun copy(text: String) = a.runOnUiThread {
        (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Suna", text))
    }

    @JavascriptInterface fun keepAwake(on: Boolean) = a.runOnUiThread {
        if (on) a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
