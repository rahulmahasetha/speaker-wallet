package com.suna.speaker.core

/** Chooses which recorded clips to play, in order. Clip ids match tools/make_voice.py. */
object Phrase {
    data class Options(val lang: String, val sayWallet: Boolean, val hideAmount: Boolean, val short: Boolean = false)

    fun build(direction: Direction, paisa: Long, brand: String?, o: Options): List<String> {
        val received = direction == Direction.RECEIVED
        val verb = if (received) "recv" else "sent"
        if (o.hideAmount) return listOf("priv_$verb")
        val money = money(paisa, o.lang)
        if (o.short) return money
        val wallet = if (o.sayWallet && brand != null) listOf((if (received) "in_" else "out_") + brand) else emptyList()
        return if (o.lang == "en") listOf(verb) + money + wallet else money + wallet + verb
    }

    private fun money(paisa: Long, lang: String): List<String> {
        val r = paisa / 100
        val p = (paisa % 100).toInt()
        val out = mutableListOf<String>()
        if (r > 0 || p == 0) { out += number(r, lang); out += "rs" }
        if (p > 0) { out += "n$p"; out += "paisa" }
        return out
    }

    fun number(n: Long, lang: String): List<String> {
        if (n == 0L) return listOf("n0")
        val crore = (n / 1_00_00_000).toInt()
        val lakh = (n / 1_00_000 % 100).toInt()
        val thousand = (n / 1000 % 100).toInt()
        val hundred = (n / 100 % 10).toInt()
        val rest = (n % 100).toInt()
        val out = mutableListOf<String>()
        fun unit(v: Int, ne: String, en: String) {
            if (v > 0) if (lang == "en") { out += "n$v"; out += en } else out += "$ne$v"
        }
        unit(crore, "c", "crore"); unit(lakh, "l", "lakh"); unit(thousand, "h", "thousand"); unit(hundred, "s", "hundred")
        if (rest > 0) out += "n$rest"
        return out
    }
}
