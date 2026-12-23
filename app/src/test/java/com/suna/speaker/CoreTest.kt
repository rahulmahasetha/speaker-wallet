package com.suna.speaker

import com.suna.speaker.core.*
import org.junit.Assert.*
import org.junit.Test

/** Message texts here are written by us from common wallet wording. Add real ones as you collect them. */
class CoreTest {
    private fun pay(text: String, title: String? = null) = when (val r = PaymentParser.parse(title, text)) {
        is ParseResult.Payment -> r.value
        else -> throw AssertionError("not read as a payment: $text -> $r")
    }
    private fun got(text: String, rupees: Double, who: String? = null) = pay(text).let {
        assertEquals(text, Direction.RECEIVED, it.direction); assertEquals(text, Math.round(rupees * 100), it.amountPaisa)
        if (who != null) assertEquals(text, who, it.party)
    }
    private fun sent(text: String, rupees: Double, who: String? = null) = pay(text).let {
        assertEquals(text, Direction.SENT, it.direction); assertEquals(text, Math.round(rupees * 100), it.amountPaisa)
        if (who != null) assertEquals(text, who, it.party)
    }
    private fun silent(text: String) = assertFalse("must stay silent: $text", PaymentParser.parse(null, text) is ParseResult.Payment)

    @Test fun received() {
        got("You have received Rs. 500 from Sita Sharma.", 500.0, "Sita Sharma")
        got("You have received Rs 1,25,000.50 from Ram Thapa on 2026-12-23. Txn ID: 0AB12CD", 125000.5, "Ram Thapa")
        got("NPR 250.00 received from 9841234567 via QR", 250.0, "••4567")
        got("Hari Karki has sent you Rs. 75", 75.0, "Hari Karki")
        got("Your account ##1234 has been credited by NPR 2,000.00. Available balance NPR 45,300.10", 2000.0)
        got("Rs.1500 has been transferred to your wallet from Gita", 1500.0, "Gita")
        got("Bikash paid Rs 40 to you", 40.0)
        got("Balance: Rs 9,000. Rs 300 deposited in A/C 12XX", 300.0)
        got("तपाईंले सीता शर्माबाट रु. ५०० प्राप्त गर्नुभयो", 500.0)
        got("रु १,२०० तपाईंको खातामा जम्मा भयो", 1200.0)
        got("५० रुपैयाँ प्राप्त भयो", 50.0)
    }

    @Test fun sentMoney() {
        sent("You have sent Rs. 300 to Maya Gurung.", 300.0, "Maya Gurung")
        sent("You have successfully paid NPR 1,150 to Bhatbhateni on 23 Dec", 1150.0, "Bhatbhateni")
        sent("Your account has been debited by NPR 700.00. Ref no: 99812345", 700.0)
        sent("Payment of Rs 450 to Himal Store was successful", 450.0, "Himal Store")
        sent("Your payment of Rs 90 was received by Asha Tea Shop", 90.0, "Asha Tea Shop")
        sent("Rs 200 transferred from your account to Ram", 200.0)
        sent("रु ८०० पठाइयो", 800.0)
        sent("तपाईंले रु. २५० भुक्तानी गर्नुभयो", 250.0)
    }

    @Test fun staysSilent() {
        silent("Your OTP is 482913 for payment of Rs 500. Do not share it.")
        silent("Get up to Rs. 100 cashback when you pay with QR!")
        silent("You could win Rs 1,00,000. Offer ends today, pay now")
        silent("Ram has requested Rs. 500 from you")
        silent("Payment of Rs 500 to Himal Store failed")
        silent("Your transaction of Rs 900 is pending")
        silent("Rs 2000 will be credited to your account")
        silent("Your electricity bill of Rs 850 is due tomorrow")
        silent("You received cashback of Rs. 10")
        silent("You have received a new message")
        silent("Your available balance is Rs 5,000")
        silent("रु ५०० को भुक्तानी असफल भयो")
        silent("Rs 99,99,99,99,999 received from X")
        silent("Rs 0 received from Ram")
    }

    @Test fun transactionId() {
        assertEquals("0AB12CD", pay("Received Rs 5 from Ram. Txn ID: 0ab12cd").txnId)
        assertEquals("99812345", pay("Rs 5 received. Ref no 99812345").txnId)
        assertNull(pay("Rs 5 received from Ram").txnId)
    }

    @Test fun duplicates() {
        val g = DuplicateGuard()
        val a = Parsed(Direction.RECEIVED, 5000, "Ram", null)
        assertTrue(g.isNew("w", "k1", 100, a, 1_000))
        assertFalse("same notification updated", g.isNew("w", "k1", 100, a, 60_000))
        assertTrue("second customer, same amount", g.isNew("w", "k2", 9_000, a, 90_000))
        assertFalse("posted twice at once", g.isNew("w", "k3", 9_100, a, 90_500))
        assertTrue("different payer at once", g.isNew("w", "k4", 9_200, a.copy(party = "Sita"), 90_900))
        val t = a.copy(txnId = "T1")
        assertTrue(g.isNew("w", "k5", 1, t, 200_000))
        assertFalse("same transaction id", g.isNew("w", "k6", 2, t, 900_000))
        assertTrue("two real ids at once", g.isNew("w", "k7", 3, a.copy(txnId = "T2"), 900_100))
    }

    @Test fun phrases() {
        val ne = Phrase.Options("ne", sayWallet = true, hideAmount = false)
        val en = ne.copy(lang = "en")
        fun p(r: Double, o: Phrase.Options, d: Direction = Direction.RECEIVED) = Phrase.build(d, Math.round(r * 100), "esewa", o).joinToString(" ")
        assertEquals("s5 rs in_esewa recv", p(500.0, ne))
        assertEquals("l1 h25 s7 n50 rs in_esewa recv", p(125750.0, ne))
        assertEquals("h2 rs n50 paisa out_esewa sent", p(2000.5, ne, Direction.SENT))
        assertEquals("recv n1 lakh n25 thousand n7 hundred n50 rs in_esewa", p(125750.0, en))
        assertEquals("n25 paisa in_esewa recv", p(0.25, ne))
        assertEquals("c10 rs in_esewa recv", p(100000000.0, ne))
        assertEquals("priv_recv", p(500.0, ne.copy(hideAmount = true)))
        assertEquals("s5 rs", p(500.0, ne.copy(short = true)))
    }

    @Test fun chatAppsAreNeverASource() {
        listOf("com.whatsapp", "com.google.android.apps.messaging", "com.facebook.orca", "com.viber.voip", "com.google.android.gm", "com.samsung.android.messaging")
            .forEach { assertTrue(it, Wallets.isChat(it)) }
        listOf("com.f1soft.esewa", "com.khalti", "com.swifttechnology.imepay").forEach { assertFalse(it, Wallets.isChat(it)) }
    }
}
