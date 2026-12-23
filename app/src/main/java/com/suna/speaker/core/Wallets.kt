package com.suna.speaker.core

/** Which wallet an app is, so it can be suggested during setup and named aloud. */
object Wallets {
    /** Known package names. Anything else is matched by its label and must be switched on by the user. */
    private val packages = mapOf(
        "com.f1soft.esewa" to "esewa",
        "com.khalti" to "khalti",
        "com.swifttechnology.imepay" to "imepay"
    )
    private val labels = listOf(
        Regex("esewa") to "esewa", Regex("khalti") to "khalti", Regex("ime ?pay") to "imepay", Regex("fone ?pay") to "fonepay",
        Regex("""bank|connect ?ips|nepal ?pay""") to "bank"
    )
    private val otherPayApps = Regex("""wallet|\bpay\b|[a-z]pay\b|smart banking|mobile banking|namaste pay|prabhu|moru|hamro pay""")

    /**
     * Anyone can send a chat or SMS that says "You received Rs 5,000". These apps are never allowed
     * as a payment source, so a fake message can't make the speaker talk.
     */
    private val chat = Regex(
        """whatsapp|com\.facebook|instagram|viber|telegram|imo\.android|messag|\.mms|\.sms|gmail|android\.gm|outlook|\bmail|tencent|snapchat|discord|skype|signal|twitter|tiktok|musically""")

    fun isKnown(pkg: String) = packages.containsKey(pkg)
    fun brand(pkg: String, label: String): String? =
        packages[pkg] ?: labels.firstOrNull { it.first.containsMatchIn(label.lowercase()) }?.second
    fun isSuggested(pkg: String, label: String) =
        !isChat(pkg) && (brand(pkg, label) != null || otherPayApps.containsMatchIn(label.lowercase()))
    fun isChat(pkg: String) = chat.containsMatchIn(pkg.lowercase())
}
