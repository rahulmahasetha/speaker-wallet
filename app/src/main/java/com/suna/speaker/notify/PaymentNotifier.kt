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
            if (nepali) "+ $amt प्राप्त" else "+ $amt Received"
        } else {
            if (nepali) "− $amt पठाइयो" else "− $amt Sent"
        }

        val body = buildString {
            if (!party.isNullOrBlank()) {
                append(party)
                append(" • ")
            }
            append(label)
        }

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
            .setWhen(postedAt)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(Notification.Action.Builder(null, hearLabel, repeatIntent).build())
            .build()

        nm.notify(id.toInt(), notif)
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
