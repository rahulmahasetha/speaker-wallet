package com.suna.speaker.data

import com.suna.speaker.core.Cleanup
import org.json.JSONObject

/** Moves payments older than 30 days to deleted history. Does nothing until the user turns it on. */
class Cleaner(private val prefs: Prefs, private val store: Store) {
    private var doneFor = 0L

    // Times are kept in minutes, because settings are whole numbers.
    private fun time(k: String) = prefs.int(k) * 60_000L
    private fun setTime(k: String, ms: Long) = prefs.set(k, (ms / 60_000).toInt())

    /** The first payments go 3 days after the switch is turned on, so nobody loses months of history at once by mistake. */
    fun turnedOn() { setTime("cleanStart", Cleanup.firstStart(System.currentTimeMillis())); prefs.set("cleanSeen", 0); doneFor = 0 }

    /** Cheap to call often: it works once a day. Returns true when something was moved. */
    @Synchronized fun run(): Boolean {
        val now = System.currentTimeMillis(); val today = Cleanup.day(now, 0)
        if (!prefs.bool("autoDelete") || doneFor == today) return false
        doneFor = today
        return now >= time("cleanStart") && store.deleteOld(time("cleanKeep"), Cleanup.cutoff(now)) > 0
    }

    /** The payments to remind about, or null: how many, their dates, and the days they will go. */
    fun reminder(): JSONObject? {
        if (!prefs.bool("autoDelete") || !prefs.bool("exportFirst")) return null
        val now = System.currentTimeMillis()
        val s = store.walletTotals("", maxOf(time("cleanKeep"), time("cleanSeen")), Cleanup.reminderEnd(now))
        if (s.getInt("n") == 0) return null
        val start = time("cleanStart"); val first = Cleanup.due(s.getLong("first"), start)
        return if (!Cleanup.isSoon(first, now)) null else s.put("due", first).put("dueEnd", Cleanup.due(s.getLong("last"), start))
    }

    /** The user answered the reminder. [keep] means these payments are never removed automatically. */
    fun answer(keep: Boolean) = setTime(if (keep) "cleanKeep" else "cleanSeen", Cleanup.reminderEnd(System.currentTimeMillis()))

    /** A restored old payment must stay, not go again the next day. */
    fun restore(ids: List<Long>) {
        val newest = store.newestDeleted(ids, Cleanup.cutoff(System.currentTimeMillis()))
        if (newest > 0) setTime("cleanKeep", maxOf(time("cleanKeep"), Cleanup.day(newest, 1)))
        store.restore(ids)
    }
}
