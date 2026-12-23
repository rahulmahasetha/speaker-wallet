package com.suna.speaker.listener

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.suna.speaker.Engine

/**
 * Android keeps this service bound while notification access is on, so payments are heard with the
 * app closed. Notifications from apps the user did not choose are dropped before their text is read.
 */
class PaymentListener : NotificationListenerService() {
    private lateinit var engine: Engine

    override fun onCreate() { super.onCreate(); engine = Engine.get(this) }

    override fun onListenerConnected() {
        engine.connected = true
        // Catch a payment that landed while the service was restarting. Duplicates are filtered later.
        val now = System.currentTimeMillis()
        try { activeNotifications?.filter { now - it.postTime in 0..60_000 }?.forEach(::read) } catch (_: SecurityException) {}
    }

    override fun onListenerDisconnected() { engine.connected = false; rebind(this) }
    override fun onDestroy() { engine.connected = false; super.onDestroy() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { sbn?.let(::read) }

    private fun read(sbn: StatusBarNotification) {
        if (!engine.prefs.apps().containsKey(sbn.packageName)) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || sbn.isOngoing) return
        val x = n.extras ?: return
        val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        // Expanded text usually repeats the short text with more detail, so prefer it.
        val body = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT)
            ?: x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull())?.toString()
        engine.handle(sbn.packageName, sbn.key, title, body, if (n.`when` > 0) n.`when` else sbn.postTime, sbn.postTime)
    }

    companion object {
        fun isAllowed(c: Context): Boolean =
            Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
                .split(":").any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }

        /** Some phones unbind the listener to save battery. Ask Android to connect it again. */
        fun rebind(c: Context) {
            if (Build.VERSION.SDK_INT < 24 || !isAllowed(c)) return
            try {
                NotificationListenerService::class.java.getMethod("requestRebind", ComponentName::class.java)
                    .invoke(null, ComponentName(c, PaymentListener::class.java))
            } catch (_: Exception) {}
        }
    }
}
