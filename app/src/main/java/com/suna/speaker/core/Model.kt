package com.suna.speaker.core

enum class Direction { RECEIVED, SENT }

/** What we could read out of one notification. Money is whole paisa, never a decimal. */
data class Parsed(
    val direction: Direction,
    val amountPaisa: Long,
    val party: String?,
    val txnId: String?
)

sealed class ParseResult {
    data class Payment(val value: Parsed) : ParseResult()
    /** An OTP, offer, request or failed payment. Never stored, never spoken. */
    data class Ignored(val reason: String) : ParseResult()
    /** Has an amount, but we can't tell what happened. Shown to the user in "Messages not understood". */
    object Unclear : ParseResult()
}
