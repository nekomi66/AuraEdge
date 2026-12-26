package com.auraedge.app.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Provides smooth normalized voice amplitude [0..1] for edge glow modulation.
 * Supports either real-time microphone capture (when granted and enabled) or an
 * organic multi-harmonic synthetic wave that never competes with the system voice assistant.
 */
class VoiceAmplitudeMeter(
    private val context: Context,
    private val preferMicrophone: Boolean
) {
    @Volatile
    private var running = false

    @Volatile
    private var micActive = false

    @Volatile
    private var micLevel = 0f

    private var record: AudioRecord? = null
    private var thread: Thread? = null

    fun isMicrophoneActive(): Boolean = micActive

    fun start() {
        if (running) return
        running = true
        if (preferMicrophone && hasRecordPermission()) {
            startMicrophone()
        }
    }

    fun stop() {
        running = false
        micActive = false
        micLevel = 0f
        try {
            record?.stop()
        } catch (_: Throwable) {
        }
        try {
            record?.release()
        } catch (_: Throwable) {
        }
        record = null
        thread?.interrupt()
        thread = null
    }

    fun sample(elapsedSec: Double): Float {
        return if (micActive) micLevel else syntheticWave(elapsedSec)
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun startMicrophone() {
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return

            val bufSize = (minBuf * 2).coerceAtLeast(2048)
            val ar = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
            if (ar.state != AudioRecord.STATE_INITIALIZED) {
                ar.release()
                return
            }
            ar.startRecording()
            record = ar
            micActive = true
            thread = Thread(::readLoop, "auraedge-mic").apply {
                isDaemon = true
                start()
            }
        } catch (_: Throwable) {
            micActive = false
            try {
                record?.release()
            } catch (_: Throwable) {
            }
            record = null
        }
    }

    private fun readLoop() {
        val buf = ShortArray(512)
        var smoothed = 0f
        var noiseFloor = 0.015f
        while (running && micActive) {
            val ar = record ?: break
            val read = try {
                ar.read(buf, 0, buf.size)
            } catch (_: Throwable) {
                break
            }
            if (read <= 0) {
                if (read < 0) break
                continue
            }
            var sumSq = 0.0
            for (i in 0 until read) {
                val n = buf[i] / 32768.0
                sumSq += n * n
            }
            val rms = sqrt(sumSq / read).toFloat()
            noiseFloor = if (rms < noiseFloor) {
                noiseFloor * 0.92f + rms * 0.08f
            } else {
                noiseFloor * 0.995f + rms * 0.005f
            }
            val net = ((rms - noiseFloor * 1.15f) * 6.5f).coerceIn(0f, 1f)
            val alpha = if (net > smoothed) 0.36f else 0.14f
            smoothed += (net - smoothed) * alpha
            micLevel = smoothed
        }
        micActive = false
    }

    private fun syntheticWave(t: Double): Float {
        // Organic cadence resembling natural speech syllables and gentle breathing
        val phrase = 0.5 + 0.5 * sin(t * 1.35 + 0.4 * sin(t * 0.53))
        val syllable = abs(sin(t * 4.2 + 0.7 * sin(t * 1.7)))
        val shimmer = 0.5 + 0.5 * sin(t * 7.8 + 1.2)
        val raw = (0.14 + 0.46 * phrase * syllable + 0.14 * shimmer * phrase).toFloat()
        return raw.coerceIn(0f, 1f)
    }

    companion object {
        private const val SAMPLE_RATE = 16000
    }
}
