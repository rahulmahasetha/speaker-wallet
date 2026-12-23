package com.suna.speaker.core

/** Text for exported files. */
object Report {
    /** 12500050 paisa as 1,25,000.50 */
    fun grouped(paisa: Long): String {
        val r = (paisa / 100).toString()
        val head = r.dropLast(3)
        val s = if (head.isEmpty()) r else head.reversed().chunked(2).joinToString(",").reversed() + "," + r.takeLast(3)
        return s + "." + cents(paisa)
    }

    /** 12500050 paisa as 125000.50, so a spreadsheet can add it. */
    fun plain(paisa: Long) = "${paisa / 100}.${cents(paisa)}"

    private fun cents(paisa: Long) = (paisa % 100).toString().padStart(2, '0')

    /** One CSV cell. Names come from other people, so text a spreadsheet would run as a formula is made harmless.
     * A long number, such as a transaction ID, is marked as text, or Excel would round its last digits. */
    fun cell(v: String): String {
        val s = if (v.isNotEmpty() && v[0] in "=+-@\t\r" || v.length > 15 && v.all { it in '0'..'9' }) "'$v" else v
        return if (s.any { it in ",\"\n\r" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    /** Suna-eSewa-2026-12-01-to-2026-12-23 */
    fun fileName(wallet: String, from: String, to: String): String {
        val w = wallet.filter { it.isLetterOrDigit() || it == '-' }
        return "Suna-" + (if (w.isEmpty()) "" else "$w-") + (if (from == to) from else "$from-to-$to")
    }
}
