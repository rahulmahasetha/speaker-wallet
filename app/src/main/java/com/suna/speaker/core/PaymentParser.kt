package com.suna.speaker.core

/**
 * Turns notification text into a payment. Pure Kotlin, no Android classes, so it is fully unit tested.
 *
 * Safety rule: when in doubt, stay silent. Speaking a payment that did not happen costs a shopkeeper
 * money; a missed one only costs a look at the wallet app.
 */
object PaymentParser {
    private const val MAX_PAISA = 10_00_00_000L * 100 // Rs 10 crore

    private val I = setOf(RegexOption.IGNORE_CASE)

    private val secret = Regex("""\botp\b|one[- ]time|verification code|passcode|\bpin\b|password|ओटीपी|पासवर्ड|पिन""", I)
    private val notDone = Regex(
        """\bfail|declin|unsuccessful|not successful|cancel|revers|refus|reject|could ?n[o']t|unable to|not been|\bpending\b|processing|will be|request|due\b|remind|""" +
            """असफल|रद्द|अनुरोध|बाँकी|हुन सकेन|भएन|फिर्ता""", I)
    private val promo = Regex(
        """\boffer|discount|% ?off|\bwin\b|\bwon\b|lucky|chance|coupon|promo|voucher|get up ?to|\bupto\b|\bup to\b|loan|\bapply\b|invite|refer (a|your)|""" +
            """\bearn\b|limited time|hurry|छुट|अफर|जित्नु|उपहार|ऋण""", I)

    private const val NUM = """(\d[\d,]*(?:\.\d{1,2})?)(?![\d.,]*\d)"""
    private val amountPrefix = Regex("""(?:\brs\b\.?|\bnpr\b\.?|\brs(?=\d)|\bnpr(?=\d)|₨|रु\.?|रू\.?)\s*[:.\-]?\s*$NUM""", I)
    private val amountSuffix = Regex("""(?<![\d.,])$NUM\s*(?:/-)?\s*(?:rupees|npr\b|rs\b|रुपैयाँ|रुपैँया|रुपैया|रुपियाँ|रु\b)""", I)
    /** Words right before a figure that mean it is not the payment itself. */
    private val notTheAmount = Regex("""(?:balance|bal|available|avail|charge|charges|fee|commission|cashback|limit|मौज्दात|शुल्क|ब्यालेन्स|जम्मा रकम)\W*(?:is|of|now|:|रकम)?\W*$""", I)

    private val receivedStrong = Regex(
        """\breceived\b(?! by (?!you\b))|\bcredited\b|\bdeposited\b|sent (?:to )?you\b|paid you\b|(?:sent|paid|transferred)\b.*\bto you\b|(?:sent|paid|transferred)\b.*\bto your\b|transferred (?:to|into) your|(?:added|loaded) (?:to|into|in) your|""" +
            """प्राप्त|जम्मा भ|जम्मा गरि|तपाईंलाई .*पठाउनु|आएको छ""", I)
    private val sentStrong = Regex(
        """received by (?!you\b)|\bdebited\b|\bwithdrawn\b|you(?:'ve| have)? (?:successfully )?(?:sent|paid|transferred)|\b(?:sent|paid|transferred)\b|""" +
            """payment (?:of|to)\b.*\b(?:successful|completed|success)|successful(?:ly)? .*payment (?:of|to)|पठाइ|पठाउनुभयो|भुक्तानी (?:गर्नुभयो|सफल|भयो)|खर्च|घटाइ|झिकि""", I)

    private val receivedByOther = Regex("""received by (?!you\b)""", I)
    private val takenOut = Regex("""\bdebited\b|\bwithdrawn\b""", I)

    private val from = Regex("""\bfrom\s+(?!your\b)([\p{L}\p{M}\d][\p{L}\p{M}\d .'&*-]{1,40}?)(?=\s+(?:on|via|at|for|in|to|through|with|using|has|is|dated|remarks?)\b|\.\s|\.$|[,;:()\n]|$)""", I)
    private val to = Regex("""\b(?:to|received by)\s+(?!your?\b)([\p{L}\p{M}\d][\p{L}\p{M}\d .'&*-]{1,40}?)(?=\s+(?:on|via|at|for|in|from|through|with|using|has|is|was|dated|remarks?)\b|\.\s|\.$|[,;:()\n]|$)""", I)
    private val sender = Regex("""(?:^|[\n.:!]\s*)([\p{L}][\p{L}\p{M} .']{1,40}?)\s+(?:has |have )?(?:just )?(?:sent|paid|transferred)\b.*\byou""", I)
    private val txn = Regex("""(?:txn|transaction|trans|reference|ref|trace)\.?\s*(?:id|no|code|number)?\.?\s*(?:is)?\s*[:#\-]?\s*([A-Z0-9]*\d[A-Z0-9]{3,24})\b""", I)

    fun parse(title: String?, body: String?): ParseResult {
        val text = normalise(listOfNotNull(title, body).joinToString("\n"))
        if (text.isBlank()) return ParseResult.Ignored("empty")
        if (secret.containsMatchIn(text)) return ParseResult.Ignored("secret")
        val amount = findAmount(text) ?: return ParseResult.Ignored("no amount")
        if (notDone.containsMatchIn(text)) return ParseResult.Ignored("not completed")
        if (promo.containsMatchIn(text)) return ParseResult.Ignored("offer")

        val direction = when {
            receivedByOther.containsMatchIn(text) -> Direction.SENT
            receivedStrong.containsMatchIn(text) && takenOut.containsMatchIn(text) -> return ParseResult.Unclear
            receivedStrong.containsMatchIn(text) -> Direction.RECEIVED
            sentStrong.containsMatchIn(text) -> Direction.SENT
            else -> return ParseResult.Unclear
        }
        val party = if (direction == Direction.RECEIVED)
            from.find(text)?.groupValues?.get(1) ?: sender.find(text)?.groupValues?.get(1)
        else to.find(text)?.groupValues?.get(1)
        return ParseResult.Payment(Parsed(direction, amount, cleanParty(party), txn.find(text)?.groupValues?.get(1)?.uppercase()))
    }

    private fun findAmount(text: String): Long? =
        (amountPrefix.findAll(text) + amountSuffix.findAll(text))
            .filter { !notTheAmount.containsMatchIn(text.substring(maxOf(0, it.range.first - 30), it.range.first)) }
            .minByOrNull { it.range.first }
            ?.let { toPaisa(it.groupValues[1]) }

    internal fun toPaisa(s: String): Long? {
        val p = s.replace(",", "").split(".")
        if (p[0].length > 10) return null
        val rupees = p[0].toLongOrNull() ?: return null
        val paisa = p.getOrNull(1)?.padEnd(2, '0')?.toLongOrNull() ?: 0L
        return (rupees * 100 + paisa).takeIf { it in 1..MAX_PAISA }
    }

    /** Keeps names. A phone number is reduced to its last 4 digits so history never holds a full one. */
    private fun cleanParty(raw: String?): String? {
        val s = raw?.trim(' ', '.', '-', '\'')?.replace(Regex("\\s+"), " ") ?: return null
        if (s.length < 2) return null
        val digits = s.filter { it.isDigit() }
        if (digits.length >= 7) return "••" + digits.takeLast(4)
        return s.takeIf { it.any { c -> c.isLetter() } }
    }

    private fun normalise(s: String) = buildString(s.length) {
        for (c in s) append(
            when (c) {
                in '०'..'९' -> '0' + (c - '०')
                '\u00A0', '\u202F', '\t' -> ' '
                '\u200B', '\u200C', '\u200D', '\u200E', '\u200F' -> continue
                '’' -> '\''
                else -> c
            }
        )
    }
}
