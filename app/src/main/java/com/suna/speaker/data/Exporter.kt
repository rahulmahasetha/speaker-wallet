package com.suna.speaker.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import com.suna.speaker.core.Report
import com.suna.speaker.notify.PaymentNotifier
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Writes history as a PDF or CSV file. Payments go straight from the database to the file, one at a time. */
class Exporter(private val store: Store, request: String, private val ne: Boolean) {
    private val q = JSONObject(request)
    private val wallet = q.getString("app")
    private val pdf = q.getString("type") == "pdf"
    private val now = System.currentTimeMillis()
    private val from = q.getLong("from")
    private val to = q.getLong("to").let { if (it > 0) it else now + 1 }
    private val sum = store.walletTotals(wallet, from, to)
    private val count = sum.getInt("n")
    private val first = if (from > 0) from else sum.getLong("first")
    private val last = minOf(to - 1, now)

    val mime = if (pdf) "application/pdf" else "text/csv"
    val fileName = SimpleDateFormat("yyyy-MM-dd", Locale.US).let { Report.fileName(wallet, it.format(Date(first)), it.format(Date(last))) } + if (pdf) ".pdf" else ".csv"

    fun write(out: OutputStream) = if (pdf) writePdf(out) else writeCsv(out)

    private fun w(nepali: String, english: String) = if (ne) nepali else english
    private fun d(s: String) = if (ne) PaymentNotifier.nepaliDigits(s) else s

    private fun writeCsv(out: OutputStream) {
        val date = SimpleDateFormat("yyyy-MM-dd,HH:mm", Locale.US)
        out.bufferedWriter().apply {
            write("\uFEFF") // tells Excel the file has Nepali letters
            write(w("मिति,समय,प्रकार,रकम (रु),नाम,एप,कारोबार नं.", "Date,Time,Type,Amount (Rs),Name,App,Transaction ID") + "\r\n")
            store.each(from, to, wallet, count) { at, received, paisa, party, label, txn ->
                write(date.format(Date(at))); write(",")
                write(if (received) w("प्राप्त", "Received") else w("पठाइयो", "Sent")); write(",")
                write(Report.plain(paisa)); write(",")
                write(Report.cell(party)); write(","); write(Report.cell(label)); write(","); write(Report.cell(txn)); write("\r\n")
            }
            flush()
        }
    }

    /* A4 is 595 x 842 points. */
    private fun writePdf(out: OutputStream) {
        val doc = PdfDocument()
        val pages = if (count <= FIRST) 1 else 1 + (count - FIRST + MORE - 1) / MORE
        var page: PdfDocument.Page? = null; var c = Canvas(); var no = 0; var y = 0f; var left = 0
        fun close() { page?.let { footer(c, no, pages); doc.finishPage(it) }; page = null }
        fun open() {
            close(); no++
            page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, no).create()).also { c = it.canvas }
            y = if (no == 1) header(c) else 40f
            left = if (no == 1) FIRST else MORE
            columns(c, y); y += 24f
        }
        try {
            open()
            store.each(from, to, wallet, count) { at, received, paisa, party, label, txn ->
                if (left == 0) open()
                val base = y + 14f; val money = d(Report.grouped(paisa))
                text(c, PaymentNotifier.formatTime(at, ne), 0, base, INK, 9f)
                text(c, party, 1, base, INK, 9f); text(c, label, 2, base, INK, 9f); text(c, txn, 3, base, INK, 9f)
                text(c, money, if (received) 4 else 5, base, if (received) GREEN else BLUE, 9f)
                p.color = LINE; c.drawRect(L, y + 20.5f, R, y + 21f, p)
                y += 21f; left--
            }
            close()
            doc.writeTo(out)
        } finally { close(); doc.close() }
    }

    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    private fun put(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, strong: Boolean = false, right: Boolean = false) {
        p.color = color; p.textSize = size; p.typeface = if (strong) bold else Typeface.DEFAULT
        p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        c.drawText(s, x, y, p)
        p.textAlign = Paint.Align.LEFT
    }

    /** One table cell. Text that is too long gets smaller, and only then ends with "…", so transaction IDs stay whole. */
    private fun text(c: Canvas, s: String, col: Int, y: Float, color: Int, size: Float, strong: Boolean = false) {
        if (s.isEmpty()) return
        val a = X[col] + 5; val b = X[col + 1] - 5
        p.textSize = size; p.typeface = if (strong) bold else Typeface.DEFAULT
        val small = (size * (b - a) / p.measureText(s)).coerceIn(if (col == 3) 4.5f else 7f, size)
        p.textSize = small
        val fit = if (p.measureText(s) <= b - a + 0.5f) s else TextUtils.ellipsize(s, p, b - a, TextUtils.TruncateAt.END).toString()
        put(c, fit, if (col > 3) b else a, y, small, color, strong, right = col > 3)
    }

    private fun header(c: Canvas): Float {
        val day = { ms: Long -> PaymentNotifier.formatTime(ms, ne).substringBefore(",") }
        val dates = if (day(first) == day(last)) day(first) else w("${day(first)} देखि ${day(last)} सम्म", "${day(first)} to ${day(last)}")
        put(c, w("भुक्तानी इतिहास", "Payment history"), L, 58f, 24f, INK, true)
        put(c, dates + ", " + wallet.ifEmpty { w("सबै एप", "all apps") }, L, 76f, 11f, INK)
        put(c, "Suna", R, 58f, 17f, INK, true, right = true)
        put(c, PaymentNotifier.formatTime(now, ne), R, 76f, 10f, GREY, right = true)
        p.color = YELLOW; c.drawRect(L, 88f, R, 93f, p)
        val third = (R - L) / 3; val rs = w("रु ", "Rs ")
        listOf(Triple(w("जम्मा प्राप्त", "Total received"), rs + d(Report.grouped(sum.getLong("in"))), GREEN),
            Triple(w("जम्मा पठाएको", "Total sent"), rs + d(Report.grouped(sum.getLong("out"))), BLUE),
            Triple(w("भुक्तानी", "Payments"), d("$count"), INK)).forEachIndexed { i, (name, value, color) ->
            put(c, name, L + third * i, 114f, 10f, GREY); put(c, value, L + third * i, 134f, 17f, color, true)
        }
        return 150f
    }

    private fun columns(c: Canvas, y: Float) {
        p.color = INK; c.drawRect(L, y, R, y + 24f, p)
        listOf(w("मिति र समय", "Date and time"), w("नाम", "Name"), w("एप", "App"), w("कारोबार नं.", "Transaction ID"), w("प्राप्त (रु)", "Received (Rs)"), w("पठाएको (रु)", "Sent (Rs)"))
            .forEachIndexed { i, s -> text(c, s, i, y + 15.5f, Color.WHITE, 9f, true) }
    }

    private fun footer(c: Canvas, no: Int, pages: Int) {
        p.color = LINE; c.drawRect(L, 797f, R, 797.7f, p)
        put(c, w("Suna ले यो फोनमा आएका वालेटका सूचनाबाट बनाएको।", "Made by Suna from wallet notifications on this phone."), L, 811f, 9f, GREY)
        put(c, w("यो व्यक्तिगत रेकर्ड हो, कुनै बैंक वा वालेटको आधिकारिक विवरण होइन।", "A personal record, not an official statement from any bank or wallet."), L, 823f, 9f, GREY)
        put(c, d(w("पृष्ठ $no / $pages", "Page $no of $pages")), R, 811f, 9f, GREY, right = true)
    }

    private companion object {
        const val L = 34f; const val R = 561f
        val X = floatArrayOf(L, 152f, 256f, 320f, 400f, 484f, R) // column edges
        const val FIRST = 29; const val MORE = 34                 // rows that fit on the first page, and on the others
        val INK = 0xFF16181D.toInt(); val GREY = 0xFF50555F.toInt(); val LINE = 0xFFDFE1E6.toInt()
        val GREEN = 0xFF0A7A4B.toInt(); val BLUE = 0xFF3646A8.toInt(); val YELLOW = 0xFFFFB81C.toInt()
    }
}
