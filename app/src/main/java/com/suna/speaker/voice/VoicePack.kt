package com.suna.speaker.voice

import android.content.Context
import org.json.JSONObject
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Recorded number clips. The file is mapped, not loaded: Android pages in only the words being spoken
 * and can drop them again when memory is short, so the voice costs almost no RAM while waiting.
 */
class VoicePack private constructor(val rate: Int, private val clips: Map<String, IntArray>, private val data: ByteBuffer, private val start: Int) {
    private val bells = arrayOf(bell(rate, false), bell(rate, true))
    fun bell(received: Boolean) = bells[if (received) 1 else 0]


    /** Joins clips into one stretch of audio with a short natural gap between them. */
    fun render(ids: List<String>, bell: ShortArray): ShortArray {
        val gap = rate * 35 / 1000
        val found = ids.mapNotNull { clips[it] }
        val out = ShortArray(bell.size + found.sumOf { it[1] + gap } + rate / 10)
        System.arraycopy(bell, 0, out, 0, bell.size)
        var p = bell.size
        for ((off, len) in found.map { it[0] to it[1] }) {
            for (i in 0 until len) out[p + i] = TABLE[data.get(start + off + i).toInt() and 255]
            p += len + gap
        }
        return out
    }

    companion object {
        /** 8-bit mu-law to 16-bit, the exact inverse of tools/make_voice.py. */
        private val TABLE = ShortArray(256) {
            val y = it / 127.5 - 1
            (Math.signum(y) * (Math.pow(256.0, Math.abs(y)) - 1) / 255 * 32767).toInt().toShort()
        }

        fun load(c: Context, lang: String): VoicePack {
            val b = open(c, "voice/$lang.pack")
            val head = ByteArray(b.getInt(0)) { i -> b.get(4 + i) }
            val j = JSONObject(String(head, Charsets.UTF_8))
            val cj = j.getJSONObject("clips")
            val clips = HashMap<String, IntArray>()
            for (k in cj.keys()) cj.getJSONArray(k).let { clips[k] = intArrayOf(it.getInt(0), it.getInt(1)) }
            return VoicePack(j.getInt("rate"), clips, b, 4 + head.size)
        }

        private fun open(c: Context, name: String): ByteBuffer = try {
            c.assets.openFd(name).use { f ->
                FileInputStream(f.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, f.startOffset, f.length)
            }
        } catch (_: IOException) { // the file was compressed by the build, so it can't be mapped
            c.assets.open(name).use { ByteBuffer.wrap(it.readBytes()) }
        }

        /** Two rising notes for money in, two falling notes for money out. */
        private fun bell(rate: Int, received: Boolean): ShortArray {
            val notes = if (received) doubleArrayOf(880.0, 1318.5) else doubleArrayOf(987.8, 659.3)
            val each = rate * 95 / 1000
            return ShortArray(each * 2 + rate * 40 / 1000) { i ->
                var v = 0.0
                notes.forEachIndexed { n, f ->
                    val t = (i - n * each).toDouble() / rate
                    if (t >= 0) v += Math.sin(2 * Math.PI * f * t) * Math.exp(-t * 24) * Math.min(1.0, t * 400)
                }
                val tail = Math.min(1.0, (each * 2 + rate * 40 / 1000 - i) / (rate * 0.02))
                (v * 0.42 * tail * 32767).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }
}
