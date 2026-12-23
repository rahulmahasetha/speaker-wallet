package com.suna.speaker.core

import java.util.Calendar

/** Which payments count as old. Works in whole days. */
object Cleanup {
    private const val OLD = 60

    /** Midnight at the start of the day [plus] days after [ms]. */
    fun day(ms: Long, plus: Int): Long = Calendar.getInstance().run {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, plus)
        timeInMillis
    }

    /** Payments before this time are more than 60 days old. */
    fun cutoff(now: Long) = day(now, -OLD)
    /** After an answer, the question waits this long. */
    fun askAgain(now: Long) = day(now, OLD)
}
