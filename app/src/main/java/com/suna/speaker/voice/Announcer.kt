package com.suna.speaker.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.SystemClock
import android.util.Log
import com.suna.speaker.core.Direction
import com.suna.speaker.core.Phrase
import com.suna.speaker.data.Prefs
import java.util.concurrent.LinkedBlockingDeque
import kotlin.concurrent.thread

/** Speaks payments one at a time, waits while a phone call is active, and shortens speech when a queue builds. */
class Announcer(private val c: Context, private val prefs: Prefs, private val onSpeaking: (Boolean) -> Unit) {
    class Item(val direction: Direction, val paisa: Long, val brand: String?, val force: Boolean = false, val sample: Boolean = false, val onStart: () -> Unit = {}) {
        val queuedAt = SystemClock.elapsedRealtime()
    }

    private val queue = LinkedBlockingDeque<Item>()
    private val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var pack: VoicePack? = null

    /** True from the first sound until the last word ends. The screen animates for exactly this long. */
    @Volatile var speaking = false
        private set(v) { if (field != v) { field = v; onSpeaking(v) } }
    private var packLang = ""
    private var packFile = ""

    init {
        thread(name = "announcer", isDaemon = true) {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            try { voice() } catch (e: Exception) { Log.e(TAG, "voice", e) } // warm up before the first payment
            while (true) {
                val item = queue.take()
                try { waitForCall(item)?.let(::speak) } catch (e: Exception) { Log.e(TAG, "speak", e) }
            }
        }
    }

    /** Trying several voices quickly plays only the newest one, not a queue of samples. */
    fun say(i: Item) {
        if (i.sample) queue.removeAll { it.sample }
        queue.put(i)
    }

    private fun voice(): VoicePack {
        val lang = prefs.str("voice")
        val file = prefs.voiceFile(lang)
        pack?.let { if (packFile == file) return it }
        return VoicePack.load(c, file).also { pack = it; packLang = lang; packFile = file } // only one voice is kept
    }

    /** Returns null when the payment is too old to be worth saying. It stays in history either way. */
    private fun waitForCall(i: Item): Item? {
        while (audio.mode != AudioManager.MODE_NORMAL) Thread.sleep(700)
        return i.takeIf { SystemClock.elapsedRealtime() - it.queuedAt < 10 * 60_000 }
    }

    private fun speak(i: Item) {
        val v = voice()
        val ids = Phrase.build(i.direction, i.paisa, i.brand, Phrase.Options(packLang, prefs.bool("sayWallet"), prefs.bool("hideAmount"), short = queue.size >= 2))
        val bell = if (prefs.bool("bell")) v.bell(i.direction == Direction.RECEIVED) else SILENCE
        val pcm = v.render(ids, bell)
        val speed = prefs.int("speed").coerceIn(70, 150) / 100f

        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val wanted = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * prefs.int("volume").coerceIn(10, 100) / 100)
        val change = !personalAudio() && wanted != before
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(v.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
        @Suppress("DEPRECATION")
        audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        try {
            if (change) audio.setStreamVolume(AudioManager.STREAM_MUSIC, wanted, 0)
            track.write(pcm, 0, pcm.size)
            if (speed != 1f) track.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f)
            track.play()
            speaking = true
            i.onStart()
            Thread.sleep((pcm.size * 1000L / v.rate / speed).toLong() + 120)
        } finally {
            speaking = false
            track.release()
            // Put the volume back unless the user changed it while we were speaking.
            if (change && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == wanted) audio.setStreamVolume(AudioManager.STREAM_MUSIC, before, 0)
            @Suppress("DEPRECATION") audio.abandonAudioFocus(null)
        }
    }

    /** Never force the volume up when something may be in someone's ears. */
    private fun personalAudio() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type in intArrayOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 22 /* USB headset */, 26 /* BLE headset */)
    }

    private companion object { const val TAG = "Suna"; val SILENCE = ShortArray(0) }
}
