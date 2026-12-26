package com.auraedge.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import com.auraedge.app.R
import com.auraedge.app.model.ChimePreset
import com.auraedge.app.model.EdgeConfig
import java.io.File

/**
 * Reliable activation chime player using USAGE_MEDIA so chimes remain audible even when
 * system touch-sounds or ringtone are muted, with instant SoundPool playback and guaranteed
 * MediaPlayer fallback.
 */
object ChimePlayer {

    private const val CUSTOM_AUDIO_FILENAME = "custom_chime.audio"
    private const val MAX_CUSTOM_BYTES = 30L * 1024L * 1024L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var soundPool: SoundPool? = null
    private val loadedIds = mutableMapOf<ChimePreset, Int>()
    private val readyIds = mutableSetOf<Int>()
    private var activeMediaPlayer: MediaPlayer? = null
    private var pendingRunnable: Runnable? = null

    private fun mediaAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun preload(context: Context) {
        if (soundPool != null) return
        val appCtx = context.applicationContext
        val sp = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(mediaAttributes())
            .build()
        sp.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) readyIds.add(sampleId)
        }
        soundPool = sp
        loadedIds[ChimePreset.PRISM] = sp.load(appCtx, R.raw.chime_prism, 1)
        loadedIds[ChimePreset.AURORA] = sp.load(appCtx, R.raw.chime_aurora, 1)
        loadedIds[ChimePreset.CRYSTAL] = sp.load(appCtx, R.raw.chime_crystal, 1)
        loadedIds[ChimePreset.PULSE] = sp.load(appCtx, R.raw.chime_pulse, 1)
    }

    fun play(context: Context, config: EdgeConfig, forcePlay: Boolean = false) {
        if (!forcePlay && !config.soundEnabled) return
        preload(context)
        val appCtx = context.applicationContext
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            playNow(appCtx, config.chimePreset)
        }
        pendingRunnable = task
        val delay = config.soundDelayMs.coerceIn(0, 300).toLong()
        if (delay > 0L) {
            mainHandler.postDelayed(task, delay)
        } else {
            mainHandler.post(task)
        }
    }

    fun previewPreset(context: Context, preset: ChimePreset) {
        preload(context)
        playNow(context.applicationContext, preset)
    }

    private fun playNow(context: Context, preset: ChimePreset) {
        if (preset == ChimePreset.CUSTOM) {
            val file = customAudioFile(context)
            if (file.exists() && file.length() > 0L) {
                playCustomFile(file)
                return
            }
        }
        val effective = if (preset == ChimePreset.CUSTOM) ChimePreset.PRISM else preset
        val sp = soundPool
        val sampleId = loadedIds[effective]
        if (sp != null && sampleId != null && sampleId in readyIds) {
            val streamId = sp.play(sampleId, 1.0f, 1.0f, 1, 0, 1.0f)
            if (streamId != 0) return
        }
        playRawWithMediaPlayer(context, rawResFor(effective))
    }

    private fun rawResFor(preset: ChimePreset): Int = when (preset) {
        ChimePreset.AURORA -> R.raw.chime_aurora
        ChimePreset.CRYSTAL -> R.raw.chime_crystal
        ChimePreset.PULSE -> R.raw.chime_pulse
        else -> R.raw.chime_prism
    }

    private fun playRawWithMediaPlayer(context: Context, resId: Int) {
        try {
            releaseMediaPlayer()
            val afd = context.resources.openRawResourceFd(resId) ?: return
            val mp = MediaPlayer().apply {
                setAudioAttributes(mediaAttributes())
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setVolume(1.0f, 1.0f)
                setOnCompletionListener { releaseMediaPlayer() }
                setOnErrorListener { _, _, _ ->
                    releaseMediaPlayer()
                    true
                }
                prepare()
                start()
            }
            activeMediaPlayer = mp
        } catch (_: Throwable) {
            releaseMediaPlayer()
        }
    }

    private fun playCustomFile(file: File) {
        try {
            releaseMediaPlayer()
            val mp = MediaPlayer().apply {
                setAudioAttributes(mediaAttributes())
                setDataSource(file.absolutePath)
                setVolume(1.0f, 1.0f)
                setOnCompletionListener { releaseMediaPlayer() }
                setOnErrorListener { _, _, _ ->
                    releaseMediaPlayer()
                    true
                }
                prepare()
                start()
            }
            activeMediaPlayer = mp
        } catch (_: Throwable) {
            releaseMediaPlayer()
        }
    }

    private fun releaseMediaPlayer() {
        try {
            activeMediaPlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            activeMediaPlayer?.release()
        } catch (_: Throwable) {
        }
        activeMediaPlayer = null
    }

    fun customAudioFile(context: Context): File =
        File(context.applicationContext.filesDir, CUSTOM_AUDIO_FILENAME)

    fun importCustomAudio(context: Context, uri: Uri): String? {
        val appCtx = context.applicationContext
        val displayName = queryDisplayName(appCtx, uri) ?: "custom_audio"
        val tmp = File(appCtx.filesDir, "$CUSTOM_AUDIO_FILENAME.tmp")
        return try {
            val input = appCtx.contentResolver.openInputStream(uri) ?: return null
            var total = 0L
            input.use { ins ->
                tmp.outputStream().use { outs ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_CUSTOM_BYTES) {
                            tmp.delete()
                            return null
                        }
                        outs.write(buf, 0, n)
                    }
                }
            }
            if (total <= 0L) {
                tmp.delete()
                return null
            }
            val dest = customAudioFile(appCtx)
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            displayName
        } catch (_: Throwable) {
            tmp.delete()
            null
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
