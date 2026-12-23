package com.suna.speaker.core

import java.util.Calendar

/** When old payments leave history, if the user turned that on. Works in whole days, so nothing goes halfway through a day. */
object Cleanup {
    private const val KEEP = 30   // days a payment stays
    private const val SOON = 3    // the reminder comes this many days before
    private const val COVER = 10  // one reminder speaks for this many days, so it comes about once a week

    /** Midnight at the start of the day [plus] days after [ms]. */
    fun day(ms: Long, plus: Int): Long = Calendar.getInstance().run {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, plus)
        timeInMillis
    }

    /** Payments before this time are more than 30 days old. */
    fun cutoff(now: Long) = day(now, -KEEP)
    /** The day a payment goes. Never before [start], the end of the waiting time after the switch is turned on. */
    fun due(at: Long, start: Long) = maxOf(day(at, KEEP + 1), start)
    fun firstStart(now: Long) = day(now, SOON)
    fun isSoon(due: Long, now: Long) = due <= day(now, SOON)
    /** A reminder is about payments before this time. */
    fun reminderEnd(now: Long) = day(now, COVER - KEEP)
}
