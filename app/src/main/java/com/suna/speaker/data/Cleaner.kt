package com.suna.speaker.data

import com.suna.speaker.core.Cleanup
import org.json.JSONObject

/**
 * Payments older than 60 days, in history and in deleted history. Only these can be deleted permanently.
 * Nothing here runs by itself: they stay until the user chooses to delete them and confirms.
 */
class Cleaner(private val prefs: Prefs, private val store: Store) {

    /**
     * How many old payments there are ("n", of which "live" are still in history) and their dates, or null.
     * "ask" says whether to put the question on the Today screen.
     */
    fun old(): JSONObject? {
        val now = System.currentTimeMillis(); val before = Cleanup.cutoff(now)
        val s = store.walletTotals("", 0, before); val live = s.getInt("n"); val (gone, first, last) = store.deletedBefore(before)
        if (live + gone == 0) return null
        if (gone > 0) s.put("first", if (live > 0) minOf(first, s.getLong("first")) else first).put("last", maxOf(last, s.getLong("last")))
        return s.put("n", live + gone).put("live", live).put("ask", now >= prefs.int("askAfter") * 60_000L)
    }

    /** Called for both answers, so the question does not come back the next day. Kept in minutes: settings are whole numbers. */
    fun answered() = prefs.set("askAfter", (Cleanup.askAgain(System.currentTimeMillis()) / 60_000).toInt())

    /** For good. [before] is the end of the dates the user was shown. */
    fun erase(before: Long) { store.eraseOld(minOf(before, Cleanup.cutoff(System.currentTimeMillis()))); answered() }
}
