package com.suna.speaker.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

class Prefs(c: Context) {
    private val sp = c.getSharedPreferences("suna", Context.MODE_PRIVATE)

    private val defaults: Map<String, Any> = mapOf(
        "ready" to false, "ui" to "ne", "voice" to "ne", "neVoice" to 1, "enVoice" to 1, "on" to true,
        "sayReceived" to true, "saySent" to true, "sayWallet" to true, "hideAmount" to false, "bell" to true,
        "volume" to 100, "speed" to 100, "minRupees" to 0,
        "quiet" to false, "quietFrom" to 21, "quietTo" to 6,
        "autoDelete" to false, "exportFirst" to true, "cleanStart" to 0, "cleanKeep" to 0, "cleanSeen" to 0
    )

    fun bool(k: String) = sp.getBoolean(k, defaults[k] as Boolean)
    fun int(k: String) = sp.getInt(k, defaults[k] as Int)
    fun str(k: String) = sp.getString(k, defaults[k] as String) ?: defaults[k] as String

    /** Only known keys with the right type are accepted from the interface. */
    fun set(k: String, v: Any?) {
        val e = sp.edit()
        when (defaults[k]) {
            is Boolean -> e.putBoolean(k, v as? Boolean ?: return)
            is Int -> e.putInt(k, (v as? Number)?.toInt() ?: return)
            is String -> e.putString(k, v as? String ?: return)
            else -> return
        }
        e.apply()
    }

    /** The chosen voice file in assets/voice: ne, ne2, ne3, ne4, en ... The first voice has no number. */
    fun voiceFile(lang: String): String = int(lang + "Voice").let { if (it in 2..4) lang + it else lang }

    fun json() = JSONObject().also { j ->
        defaults.forEach { (k, d) -> j.put(k, when (d) { is Boolean -> bool(k); is Int -> int(k); else -> str(k) }) }
    }

    @Volatile private var chosen: Map<String, String>? = null

    /** Chosen payment apps: package name to display label. Kept in memory: it is checked for every notification. */
    fun apps(): Map<String, String> = chosen ?: readApps().also { chosen = it }

    private fun readApps(): Map<String, String> {
        val a = JSONArray(sp.getString("apps", "[]"))
        return (0 until a.length()).associate { a.getJSONObject(it).let { o -> o.getString("p") to o.getString("l") } }
    }

    fun setApp(pkg: String, label: String, on: Boolean) {
        val m = apps().toMutableMap()
        if (on) m[pkg] = label else m.remove(pkg)
        val a = JSONArray()
        m.forEach { (p, l) -> a.put(JSONObject().put("p", p).put("l", l)) }
        sp.edit().putString("apps", a.toString()).apply()
        chosen = m
    }

    fun isQuietNow(): Boolean {
        if (!bool("quiet")) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val from = int("quietFrom"); val to = int("quietTo")
        return if (from <= to) h in from until to else h >= from || h < to
    }
}
