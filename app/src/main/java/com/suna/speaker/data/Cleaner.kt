package com.suna.speaker.data

import com.suna.speaker.core.Cleanup
import org.json.JSONObject

/** Payments older than 60 days. Nothing here runs by itself: they stay until the user taps Delete and confirms. */
class Cleaner(private val prefs: Prefs, private val store: Store) {

    /** How many old payments there are and their dates, or null. "ask" says whether to put the question on the Today screen. */
    fun old(): JSONObject? {
        val now = System.currentTimeMillis()
        val s = store.walletTotals("", 0, Cleanup.cutoff(now))
        return if (s.getInt("n") == 0) null else s.put("ask", now >= prefs.int("askAfter") * 60_000L)
    }

    /** Called for both answers, so the question does not come back the next day. Kept in minutes: settings are whole numbers. */
    fun answered() = prefs.set("askAfter", (Cleanup.askAgain(System.currentTimeMillis()) / 60_000).toInt())

    /** To deleted history, where they can be restored. [before] is the end of the dates the user was shown. */
    fun delete(before: Long) { store.deleteOld(minOf(before, Cleanup.cutoff(System.currentTimeMillis()))); answered() }
}
