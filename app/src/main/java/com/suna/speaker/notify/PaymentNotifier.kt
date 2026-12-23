package com.suna.speaker.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import com.suna.speaker.Engine
import com.suna.speaker.R
import com.suna.speaker.core.Direction
import com.suna.speaker.ui.MainActivity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class RepeatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id > 0) Engine.get(context).repeat(id)
    }

    companion object {
        const val EXTRA_ID = "tx_id"
    }
}

object PaymentNotifier {
    private const val CHANNEL_ID = "suna_payments"
    private const val GREEN = 0xFF0A7A4B.toInt()
    private const val INDIGO = 0xFF3646A8.toInt()

    fun show(
        c: Context,
        id: Long,
        label: String,
        direction: Direction,
        paisa: Long,
        party: String?,
        txnId: String?,
        postedAt: Long,
        nepali: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm, nepali)

        val received = direction == Direction.RECEIVED
        val amt = formatMoney(paisa, nepali)
        val title = if (received) {
            if (nepali) "+ $amt सफलतापूर्वक जम्मा भयो" else "+ $amt credited successfully"
        } else {
            if (nepali) "− $amt सफलतापूर्वक पठाइयो" else "− $amt debited successfully"
        }

        val body = summary(label, received, party, nepali)
        val full = details(label, received, party, txnId, postedAt, nepali)

        val openIntent = PendingIntent.getActivity(
            c,
            id.toInt(),
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val repeatIntent = PendingIntent.getBroadcast(
            c,
            (id + 100_000).toInt(),
            Intent(c, RepeatReceiver::class.java).putExtra(RepeatReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hearLabel = if (nepali) "फेरि सुन्नुहोस्" else "Hear again"

        val b = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(c, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(c)
        }

        val notif = b.setSmallIcon(R.drawable.ic_mono)
            .setLargeIcon(directionIcon(c, received))
            .setColor(if (received) GREEN else INDIGO)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(full))
            .setWhen(postedAt)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, hearLabel, repeatIntent).build())
            .build()

        nm.notify(id.toInt(), notif)
    }

    private fun partyLabel(received: Boolean, nepali: Boolean) =
        if (received) { if (nepali) "पठाउने:" else "From" } else { if (nepali) "पाउने:" else "To" }

    /** The one line under the title. */
    internal fun summary(label: String, received: Boolean, party: String?, nepali: Boolean) =
        if (party.isNullOrBlank()) label else "${partyLabel(received, nepali)} $party, $label"

    /** Shown when the notification is swiped down. A detail the wallet did not give is left out. */
    internal fun details(label: String, received: Boolean, party: String?, txnId: String?, at: Long, nepali: Boolean) =
        listOfNotNull(
            party?.takeIf { it.isNotBlank() }?.let { "${partyLabel(received, nepali).removeSuffix(":")}: $it" },
            (if (nepali) "वालेट: " else "Wallet: ") + label,
            txnId?.takeIf { it.isNotBlank() }?.let { (if (nepali) "कारोबार नं.: " else "Transaction ID: ") + it },
            (if (nepali) "समय: " else "Time: ") + formatTime(at, nepali)
        ).joinToString("\n")

    internal fun formatTime(at: Long, nepali: Boolean): String {
        if (!nepali) return SimpleDateFormat("d MMM yyyy, h:mm", Locale.ENGLISH).format(Date(at)) +
            if (Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.HOUR_OF_DAY) < 12) " am" else " pm"
        val d = Calendar.getInstance().apply { timeInMillis = at }
        val h = d.get(Calendar.HOUR_OF_DAY)
        val part = if (h < 4) "राति" else if (h < 12) "बिहान" else if (h < 16) "दिउँसो" else if (h < 20) "साँझ" else "राति"
        val hour = if (h % 12 == 0) 12 else h % 12
        val minute = d.get(Calendar.MINUTE).toString().padStart(2, '0')
        return nepaliDigits("${d.get(Calendar.DAY_OF_MONTH)} ${MONTHS[d.get(Calendar.MONTH)]} ${d.get(Calendar.YEAR)}, $part $hour:$minute")
    }

    private val MONTHS = arrayOf("जनवरी", "फेब्रुअरी", "मार्च", "अप्रिल", "मे", "जुन", "जुलाई", "अगस्ट", "सेप्टेम्बर", "अक्टोबर", "नोभेम्बर", "डिसेम्बर")

    internal fun nepaliDigits(s: String) = buildString(s.length) {
        for (ch in s) append(if (ch in '0'..'9') '०' + (ch - '0') else ch)
    }

    private fun ensureChannel(nm: NotificationManager, nepali: Boolean) {
        if (Build.VERSION.SDK_INT < 26) return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val name = if (nepali) "भुक्तानी सूचना" else "Payment alerts"
        val ch = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun directionIcon(c: Context, received: Boolean): Bitmap {
        val size = (48 * c.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.46f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        if (received) {
            bg.style = Paint.Style.FILL
            bg.color = GREEN
            canvas.drawCircle(cx, cy, r, bg)
        } else {
            bg.style = Paint.Style.FILL
            bg.color = Color.WHITE
            canvas.drawCircle(cx, cy, r, bg)
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.08f
                color = INDIGO
            }
            canvas.drawCircle(cx, cy, r - stroke.strokeWidth / 2f, stroke)
        }

        val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.09f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = if (received) Color.WHITE else INDIGO
        }

        val path = Path()
        if (received) {
            val top = size * 0.28f
            val bot = size * 0.72f
            val wing = size * 0.17f
            path.moveTo(cx, top)
            path.lineTo(cx, bot)
            path.moveTo(cx - wing, bot - wing)
            path.lineTo(cx, bot)
            path.lineTo(cx + wing, bot - wing)
        } else {
            val top = size * 0.28f
            val bot = size * 0.72f
            val wing = size * 0.17f
            path.moveTo(cx, bot)
            path.lineTo(cx, top)
            path.moveTo(cx - wing, top + wing)
            path.lineTo(cx, top)
            path.lineTo(cx + wing, top + wing)
        }
        canvas.drawPath(path, arrow)
        return bmp
    }

    private fun formatMoney(paisa: Long, nepali: Boolean): String {
        val rupees = paisa / 100
        val rem = (paisa % 100).toInt()
        val nf = NumberFormat.getInstance(Locale("en", "IN"))
        val num = nf.format(rupees) + if (rem > 0) "." + rem.toString().padStart(2, '0') else ""
        val out = if (nepali) "रु $num" else "Rs $num"
        if (!nepali) return out
        val dev = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
        return buildString(out.length) {
            for (ch in out) append(if (ch in '0'..'9') dev[ch - '0'] else ch)
        }
    }
}
