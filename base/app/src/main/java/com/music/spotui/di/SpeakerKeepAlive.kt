package com.music.spotui.di

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread

/**
 * Keeps the output awake across track switches using a silent stream on a
 * background thread. Drops immediately when a phone call starts (unless
 * MusicDuringCallsPref is on).
 */
object SpeakerKeepAlive {
    private const val RATE = 48_000
    private const val LINGER_MS = 15_000L
    private const val RETRY_MS = 10_000L

    private val ctrlThread = HandlerThread("speaker-keepalive-ctrl").apply { isDaemon = true; start() }
    private val worker = Handler(ctrlThread.looper)
    @Volatile private var track: AudioTrack? = null
    @Volatile private var feeder: Thread? = null
    private val release = Runnable { stop() }
    @Volatile private var failedAt = 0L

    fun set(playingHere: Boolean, immediate: Boolean = false) = worker.post {
        val blockedByCall = app.myspoti.host.android.PhoneCall.busy && !com.music.spotui.data.preferences.MusicDuringCallsPref.on
        if (playingHere && !blockedByCall) {
            worker.removeCallbacks(release)
            start()
        } else if (track != null) {
            worker.removeCallbacks(release)
            if (immediate || blockedByCall) stop() else worker.postDelayed(release, LINGER_MS)
        }
    }

    private fun start() {
        if (track != null) return
        if (app.myspoti.host.android.PhoneCall.busy && !com.music.spotui.data.preferences.MusicDuringCallsPref.on) return
        if (failedAt != 0L && android.os.SystemClock.elapsedRealtime() - failedAt < RETRY_MS) return
        val size = maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE * 2)
        val t = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build())
                .setBufferSizeInBytes(size)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return
        track = t
        runCatching { t.play() }
        feeder = Thread({
            val zeros = ByteArray(size / 2)
            while (track === t) {
                val n = runCatching { t.write(zeros, 0, zeros.size) }.getOrDefault(-1)
                if (n < 0) break
            }
            if (track === t) worker.post { if (track === t) { failedAt = android.os.SystemClock.elapsedRealtime(); stop() } }
        }, "speaker-keepalive").apply { isDaemon = true; start() }
    }

    private fun stop() {
        val t = track ?: return
        track = null
        feeder = null
        runCatching { t.pause(); t.flush(); t.stop() }
        runCatching { t.release() }
    }
}
