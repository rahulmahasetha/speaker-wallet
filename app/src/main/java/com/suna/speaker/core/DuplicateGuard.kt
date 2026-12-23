package com.suna.speaker.core

/**
 * Stops one payment being spoken twice, without swallowing two real payments of the same amount.
 * Wallets re-post the same notification (same key and event time) when they update it.
 */
class DuplicateGuard(private val capacity: Int = 400) {
    private val seen = LinkedHashMap<String, Long>()
    private var lastBody = ""
    private var lastAt = 0L

    /** Fingerprints used to recognise this payment later; the first is what we save in the database. */
    fun fingerprint(pkg: String, key: String, eventTime: Long, p: Parsed): String =
        if (p.txnId != null) "$pkg|id|${p.txnId}|${p.direction}" else "$pkg|$key|$eventTime|${p.amountPaisa}|${p.direction}"

    @Synchronized fun remember(fingerprint: String) {
        seen[fingerprint] = 1L
        if (seen.size > capacity) seen.remove(seen.keys.first())
    }

    /** @return true the first time a payment is seen. */
    @Synchronized fun isNew(pkg: String, key: String, eventTime: Long, p: Parsed, now: Long): Boolean {
        val f = fingerprint(pkg, key, eventTime, p)
        if (seen.containsKey(f)) return false
        // Identical text within 2 seconds and no transaction ID: the wallet posted the same alert twice.
        val body = "$pkg|${p.amountPaisa}|${p.direction}|${p.party}"
        val echo = p.txnId == null && body == lastBody && now - lastAt in 0..2000
        lastBody = body; lastAt = now
        remember(f)
        return !echo
    }
}
