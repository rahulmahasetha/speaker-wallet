package com.suna.speaker

import android.annotation.SuppressLint
import android.content.Context
import com.suna.speaker.core.*
import com.suna.speaker.data.Cleaner
import com.suna.speaker.data.Prefs
import com.suna.speaker.data.Store
import com.suna.speaker.notify.PaymentNotifier
import com.suna.speaker.voice.Announcer
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** The path of a payment: notification text, read, duplicate check, speak, save, tell the screen. */
class Engine private constructor(private val app: Context) {
    /** The screen, only while it is visible. When it is null nothing is prepared for display. */
    @Volatile var onEvent: ((name: String, json: String) -> Unit)? = null
    /** Where the user was, so the app reopens on the same screen. */
    @Volatile var screen = ""

    val prefs = Prefs(app)
    val store = Store(app)
    val cleaner = Cleaner(prefs, store)
    val announcer = Announcer(app, prefs) { on -> onEvent?.invoke("speaking", on.toString()) }
    private val guard = DuplicateGuard()
    private val work = Executors.newSingleThreadExecutor()

    @Volatile var connected = false
        set(v) { field = v; onEvent?.invoke("status", "null") }

    init { work.execute { store.recentPrints().forEach(guard::remember) } }

    fun handle(pkg: String, key: String, title: String?, body: String?, eventTime: Long, postedAt: Long) = work.execute {
        val label = prefs.apps()[pkg] ?: return@execute
        if (Wallets.isChat(pkg)) return@execute
        when (val r = PaymentParser.parse(title, body)) {
            is ParseResult.Ignored -> {}
            is ParseResult.Unclear -> {
                store.addUnread(label, listOfNotNull(title, body).joinToString("\n"), postedAt)
                onEvent?.invoke("unread", "null")
            }
            is ParseResult.Payment -> payment(pkg, label, key, r.value, eventTime, postedAt)
        }
    }

    private fun payment(pkg: String, label: String, key: String, p: Parsed, eventTime: Long, postedAt: Long) {
        if (!guard.isNew(pkg, key, eventTime, p, postedAt)) return
        val brand = Wallets.brand(pkg, label)
        val received = p.direction == Direction.RECEIVED
        val speak = !prefs.isQuietNow() && prefs.bool(if (received) "sayReceived" else "saySent") &&
            p.amountPaisa >= prefs.int("minRupees") * 100L

        // Queue speech first; the database write takes a few ms and must not delay it.
        val row = AtomicLong(-1)
        if (speak) announcer.say(Announcer.Item(p.direction, p.amountPaisa, brand) {
            val delay = System.currentTimeMillis() - postedAt
            work.execute {
                row.get().takeIf { it > 0 }?.let { store.markSpoken(it, delay); onEvent?.invoke("spoken", store.get(it).toString()) }
            }
        })
        val id = store.add(pkg, label, brand, p.direction, p.amountPaisa, p.party, p.txnId, postedAt, guard.fingerprint(pkg, key, eventTime, p))
        row.set(id)
        PaymentNotifier.show(app, id, label, p.direction, p.amountPaisa, p.party, p.txnId, postedAt, prefs.str("ui") == "ne")
        store.get(id)?.let { onEvent?.invoke("payment", it.toString()) }
        clean()
    }

    /** Moves old payments out of history, if the user asked for that. */
    fun clean() = work.execute { if (cleaner.run()) onEvent?.invoke("status", "null") }

    fun repeat(id: Long) {
        val t: JSONObject = store.get(id) ?: return
        announcer.say(Announcer.Item(if (t.getBoolean("received")) Direction.RECEIVED else Direction.SENT, t.getLong("paisa"),
            t.getString("brand").ifEmpty { null }, force = true))
    }

    companion object {
        @SuppressLint("StaticFieldLeak") @Volatile private var it: Engine? = null
        fun get(c: Context): Engine = it ?: synchronized(this) { it ?: Engine(c.applicationContext).also { e -> it = e } }
    }
}
