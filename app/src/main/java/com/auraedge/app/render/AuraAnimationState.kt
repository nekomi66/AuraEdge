package com.auraedge.app.render

import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.IntroStyle
import com.auraedge.app.model.OriginEdge
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Exact frame-by-frame animation state machine matching the silky radial membrane,
 * opposite-edge contact timing (filmHitRatio / filmEaseK), slow liquid-silk color blobs,
 * and crisp entrance/exit choreography of the reference edge-glow animation.
 */
class AuraAnimationState(
    initialConfig: EdgeConfig,
    val preview: Boolean
) {
    @Volatile
    var config: EdgeConfig = initialConfig
        private set

    @Volatile
    var forceBottom: Boolean = false

    @Volatile
    var voiceTrigger: Boolean = false

    @Volatile
    var windowAlphaCompensation: Float = 1.0f

    private var startNanos: Long = 0L
    private var lastFrameNanos: Long = 0L
    private var dismissNanos: Long = 0L
    private var flowH: Double = 0.0
    private var flow: Float = 0f
    private var voice: Float = 0f

    private var viewWidthPx: Float = 1080f
    private var viewHeightPx: Float = 2400f
    private var pxPerDp: Float = 3f
    private val radiiDp = floatArrayOf(38f, 38f, 38f, 38f)

    val frame = UniformFrame()

    class UniformFrame {
        var widthPx: Float = 1080f
        var heightPx: Float = 2400f
        var pxPerDp: Float = 3f
        val radiiPx = FloatArray(4)
        var alpha: Float = 0f
        var voice: Float = 0f
        var widthScale: Float = 1f
        var originU: Float = 0.25f
        var flow: Float = 0f
        var bloom: Float = 0f
        var meet: Float = 0f
        var filmOriginX: Float = 1f
        var filmOriginY: Float = -0.1f
        var filmRadiusDp: Float = 0f
        var filmMaxRadiusDp: Float = 900f
        var filmAlpha: Float = 0f
        var filmEdge: Float = 0f
        var filmAxis: Float = 0f
        var filmOriginPos: Float = 0.45f
        var filmColorSpan: Float = 0.34f
        var sweepDirX: Float = -1f
        var sweepDirY: Float = 0f
        var originStrip: Float = 0f
        var otherReach: Float = 0f
        var otherPresence: Float = 0f
        var otherFront: Float = 0f
        var wholeRing: Float = 0f
        var radiance: Float = 0f
        var originLineHalfDp: Float = 35f
        var rimVivid: Float = 1.0f
        var filmVivid: Float = 1.0f
        var exitProgress: Float = 0f
        var glowScale: Float = 1f
        var alphaBoost: Float = 1f
        val paletteRgb = FloatArray(24)
        val blobs = FloatArray(24)
    }

    fun updateConfig(newConfig: EdgeConfig) {
        config = newConfig
    }

    fun setViewport(widthPx: Float, heightPx: Float, density: Float) {
        viewWidthPx = max(1f, widthPx)
        viewHeightPx = max(1f, heightPx)
        pxPerDp = max(1f, density)
    }

    fun setRadiiDp(tl: Float, tr: Float, br: Float, bl: Float) {
        radiiDp[0] = tl.coerceAtLeast(0f)
        radiiDp[1] = tr.coerceAtLeast(0f)
        radiiDp[2] = br.coerceAtLeast(0f)
        radiiDp[3] = bl.coerceAtLeast(0f)
    }

    fun start(nowNanos: Long = System.nanoTime()) {
        startNanos = nowNanos
        lastFrameNanos = nowNanos
        dismissNanos = 0L
        flowH = 0.0
        flow = 0f
        voice = 0f
    }

    fun replay(nowNanos: Long = System.nanoTime()) {
        startNanos = nowNanos
        dismissNanos = 0L
        flowH = 0.0
        flow = 0f
        voice = 0f
    }

    fun dismiss(nowNanos: Long = System.nanoTime()) {
        if (dismissNanos == 0L) {
            dismissNanos = nowNanos
        }
    }

    fun isDismissedAndDone(nowNanos: Long = System.nanoTime()): Boolean {
        if (dismissNanos == 0L) return false
        val exitSec = (nowNanos - dismissNanos) / 1e9
        return exitSec > EXIT_DONE_SEC
    }

    fun step(nowNanos: Long, rawVoiceLevel: Float): UniformFrame {
        if (startNanos == 0L) {
            start(nowNanos)
        }
        val dt = ((nowNanos - lastFrameNanos) / 1e9).coerceIn(0.0, 0.05).toFloat()
        lastFrameNanos = nowNanos

        val cfg = config
        val elapsed = max(0f, ((nowNanos - startNanos) / 1e9).toFloat())

        // 1) Exact exponential voice envelope
        val targetVoice = (rawVoiceLevel * cfg.voiceGain * 1.25f).coerceIn(0f, 1f)
        val tau = if (targetVoice > voice) 0.055f else 0.16f
        voice += (targetVoice - voice) * (1f - exp((-dt / tau).toDouble()).toFloat())

        // 2) Slow, liquid-silk spectral flow
        flowH += dt.toDouble() * cfg.flowSpeed.toDouble() * (0.85 + 0.35 * voice.toDouble())
        flow += dt * cfg.flowSpeed
        computeBlobs()

        // 3) Exact physical corners & perimeter geometry
        val widthDp = viewWidthPx / pxPerDp
        val heightDp = viewHeightPx / pxPerDp
        val minSidePx = min(viewWidthPx, viewHeightPx)
        val maxCornerPx = minSidePx * 0.49f

        val clampedRadiiDp = FloatArray(4)
        for (i in 0 until 4) {
            val rDp = if (cfg.cornerAuto && !preview) {
                radiiDp[i]
            } else if (preview) {
                (minSidePx / pxPerDp) * 0.145f
            } else {
                cfg.cornerRadiusDp
            }
            val rPx = (rDp * pxPerDp).coerceIn(0f, maxCornerPx)
            frame.radiiPx[i] = rPx
            clampedRadiiDp[i] = rPx / pxPerDp
        }

        val resolved = cfg.resolveOrigin(forceBottom, voiceTrigger)
        val originU = EdgeGeometry.originCoordinate(
            resolved.edge,
            resolved.position,
            widthDp,
            heightDp,
            clampedRadiiDp
        )

        val totalPerim = max(1f, EdgeGeometry.totalPerimeter(widthDp, heightDp, clampedRadiiDp))
        val lTop = max(0f, widthDp - clampedRadiiDp[0] - clampedRadiiDp[1])
        val lRight = max(0f, heightDp - clampedRadiiDp[1] - clampedRadiiDp[2])
        val lBottom = max(0f, widthDp - clampedRadiiDp[2] - clampedRadiiDp[3])
        val lLeft = max(0f, heightDp - clampedRadiiDp[3] - clampedRadiiDp[0])

        val pos = resolved.position.coerceIn(0f, 1f)
        val filmAxis: Float
        val filmOriginPos: Float
        val filmColorSpan: Float
        val sweepDirX: Float
        val sweepDirY: Float
        val filmOriginX: Float
        val filmOriginY: Float

        when (resolved.edge) {
            OriginEdge.TOP -> {
                filmAxis = 1f
                filmOriginPos = pos
                filmColorSpan = lTop / totalPerim
                sweepDirX = 0f
                sweepDirY = 1f
                filmOriginX = pos * 2f - 1f
                filmOriginY = -1f
            }
            OriginEdge.BOTTOM -> {
                filmAxis = 1f
                filmOriginPos = 1f - pos
                filmColorSpan = -lBottom / totalPerim
                sweepDirX = 0f
                sweepDirY = -1f
                filmOriginX = (1f - pos) * 2f - 1f
                filmOriginY = 1f
            }
            OriginEdge.LEFT -> {
                filmAxis = 0f
                filmOriginPos = 1f - pos
                filmColorSpan = -lLeft / totalPerim
                sweepDirX = 1f
                sweepDirY = 0f
                filmOriginX = -1f
                filmOriginY = (1f - pos) * 2f - 1f
            }
            OriginEdge.RIGHT, OriginEdge.AUTO -> {
                filmAxis = 0f
                filmOriginPos = pos
                filmColorSpan = lRight / totalPerim
                sweepDirX = -1f
                sweepDirY = 0f
                filmOriginX = 1f
                filmOriginY = pos * 2f - 1f
            }
        }

        val oxDp = filmOriginX * widthDp * 0.5f
        val oyDp = filmOriginY * heightDp * 0.5f
        val filmMaxRadiusDp = hypot(
            (widthDp * 0.5f + abs(oxDp)).toDouble(),
            (heightDp * 0.5f + abs(oyDp)).toDouble()
        ).toFloat()

        val acrossDp = if (filmAxis < 0.5f) widthDp else heightDp
        val filmHitRatio = (acrossDp / max(1f, filmMaxRadiusDp)).coerceIn(0.15f, 0.92f)
        val filmEaseK = (ln(1.0 - filmHitRatio.toDouble()) / ln(0.5)).toFloat()

        // 4) Exact radial membrane + opposite-edge synchronization timeline
        val waveDur = max(0.35f, cfg.waveDurationSec)
        val filmEnd = max(0.28f, 0.66f * waveDur)
        val filmStart = min(0.10f, 0.16f * waveDur)
        val filmSpan = filmEnd - filmStart
        val filmHitTime = filmStart + 0.5f * filmSpan

        val filmT = ((elapsed - filmStart) / max(0.05f, filmSpan)).coerceIn(0f, 1f)
        val filmSmooth = smootherstep(0f, 1f, filmT)
        val filmRadiusDp = filmMaxRadiusDp * (1f - (1.0 - filmSmooth.toDouble()).pow(filmEaseK.toDouble()).toFloat())

        val waveStr = cfg.waveStrength.coerceIn(0f, 1f)

        val radIn = smootherstep(0f, 0.05f, elapsed)
        val radOutEnd = max(0.26f, 0.55f * filmHitTime)
        val radRaw = radIn * (1f - smootherstep(0.11f, radOutEnd, elapsed))

        val isFade = cfg.introStyle == IntroStyle.FADE
        val postRaw = ((elapsed - filmEnd) / max(0.05f, waveDur - filmEnd)).coerceIn(0f, 1f)
        val postSmooth = smootherstep(0f, 1f, postRaw)

        val wholeRing = if (isFade) {
            1f - (1.0 - postSmooth.toDouble()).pow(1.45).toFloat()
        } else {
            0f
        }

        val filmAlphaIn = smootherstep(0.45f * filmStart, filmStart + 0.10f, elapsed)
        val filmAlphaOut = if (isFade) {
            1f - wholeRing
        } else {
            1f - smootherstep(filmEnd, waveDur, elapsed)
        }
        val filmAlphaRaw = filmAlphaIn * filmAlphaOut

        val filmEdgeRaw = smootherstep(0.30f * filmStart, filmStart + 0.09f, elapsed) *
            (1f - smootherstep(filmEnd - 0.03f, filmEnd + 0.12f, elapsed))

        val originStrip: Float
        val otherReach: Float
        val otherPresence: Float
        val otherFront: Float
        val meetRaw: Float
        val bloomRaw: Float

        if (isFade) {
            originStrip = 0f
            otherReach = 0f
            otherPresence = 0f
            otherFront = 0f
            meetRaw = 0f
            bloomRaw = 4f * wholeRing * (1f - wholeRing)
        } else {
            originStrip = smootherstep(0.25f * filmStart, max(0.05f, 0.90f * filmHitTime), elapsed)
            val sinceHit = elapsed - filmHitTime
            val wrapRaw = (sinceHit / max(0.05f, waveDur - filmHitTime)).coerceIn(0f, 1f)
            val wrapSmooth = smootherstep(0f, 1f, wrapRaw)
            otherReach = 0.52f * (1f - (1.0 - wrapSmooth.toDouble()).pow(1.35).toFloat())
            otherPresence = smootherstep(0f, 0.10f, wrapRaw)
            otherFront = smootherstep(0f, 0.12f, wrapRaw) * (1f - smootherstep(0.80f, 1f, wrapRaw))
            meetRaw = if (sinceHit > -0.03f) {
                smootherstep(-0.03f, 0.07f, sinceHit) * exp((-max(0f, sinceHit) / 0.16f).toDouble()).toFloat()
            } else {
                0f
            }
            bloomRaw = smootherstep(filmHitTime, filmHitTime + 0.02f, elapsed) *
                (1f - smootherstep(filmEnd + 0.10f, waveDur + 0.08f, elapsed))
        }

        val radiance = waveStr * radRaw
        val filmAlpha = waveStr * filmAlphaRaw
        val filmEdge = waveStr * filmEdgeRaw
        val meet = waveStr * meetRaw
        val bloom = waveStr * bloomRaw

        // 5) Master alpha & crisp 230ms exit
        var alpha = smootherstep(0f, 0.085f, elapsed)
        var exitProgress = 0f
        if (dismissNanos != 0L && !preview) {
            val exitSec = ((nowNanos - dismissNanos) / 1e9).toFloat()
            exitProgress = smootherstep(0f, 1f, (exitSec / 0.23f).coerceIn(0f, 1f))
            alpha *= (1f - smootherstep(0f, 0.22f, exitSec))
            if (exitSec > EXIT_DONE_SEC) {
                alpha = 0f
            }
        }

        val glowScale = if (preview) {
            ((minSidePx / pxPerDp) / 360f).coerceIn(0.45f, 1f)
        } else {
            1f
        }
        val originLineHalfDp = cfg.originLineCm * 31.4961f * (if (preview) glowScale else 1f)

        val pal = cfg.palette.toFloatRgbArray()
        System.arraycopy(pal, 0, frame.paletteRgb, 0, 24)

        frame.widthPx = viewWidthPx
        frame.heightPx = viewHeightPx
        frame.pxPerDp = pxPerDp
        frame.alpha = alpha
        frame.voice = voice
        frame.widthScale = cfg.widthScale
        frame.originU = originU
        frame.flow = flow
        frame.bloom = bloom
        frame.meet = meet
        frame.filmOriginX = filmOriginX
        frame.filmOriginY = filmOriginY
        frame.filmRadiusDp = filmRadiusDp
        frame.filmMaxRadiusDp = filmMaxRadiusDp
        frame.filmAlpha = filmAlpha
        frame.filmEdge = filmEdge
        frame.filmAxis = filmAxis
        frame.filmOriginPos = filmOriginPos
        frame.filmColorSpan = filmColorSpan
        frame.sweepDirX = sweepDirX
        frame.sweepDirY = sweepDirY
        frame.originStrip = originStrip
        frame.otherReach = otherReach
        frame.otherPresence = otherPresence
        frame.otherFront = otherFront
        frame.wholeRing = wholeRing
        frame.radiance = radiance
        frame.originLineHalfDp = originLineHalfDp
        frame.rimVivid = cfg.rimVivid
        frame.filmVivid = cfg.filmVivid
        frame.exitProgress = exitProgress
        frame.glowScale = glowScale
        frame.alphaBoost = if (preview) 1f else windowAlphaCompensation

        return frame
    }

    private fun computeBlobs() {
        val t = (flowH % 5000.0).toFloat()
        for (i in 0 until 8) {
            val base = i * 3
            val fi = i.toFloat()
            var u = BLOB_BASE[base] + BLOB_DRIFT[i] * t +
                BLOB_SWAY[i] * sin((1.9f * fi + BLOB_TEMPO[i] * t).toDouble()).toFloat() +
                0.018f * sin((2.3f * BLOB_TEMPO[i] * t + fi).toDouble()).toFloat()
            u -= floor(u.toDouble()).toFloat()

            val b1 = BLOB_BASE[base + 1] * (0.85f + 0.18f * sin((2.1f * fi + 0.37f * t).toDouble()).toFloat())
            val b2 = BLOB_BASE[base + 2] * (0.85f + 0.20f * sin((1.3f * fi + 0.29f * t).toDouble()).toFloat())

            frame.blobs[base] = u
            frame.blobs[base + 1] = max(0.01f, b1)
            frame.blobs[base + 2] = max(0.01f, b2)
        }
    }

    private fun smootherstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    companion object {
        const val EXIT_DONE_SEC = 0.235

        private val BLOB_BASE = floatArrayOf(
            0.927f, 0.060f, 0.50f,
            0.359f, 0.070f, 0.85f,
            0.203f, 0.060f, 0.95f,
            0.057f, 0.045f, 0.80f,
            0.530f, 0.060f, 1.00f,
            0.742f, 0.045f, 0.85f,
            0.922f, 0.055f, 1.00f,
            0.282f, 0.060f, 1.00f
        )
        private val BLOB_DRIFT = floatArrayOf(
            0.016f, -0.011f, 0.012f, 0.009f, -0.018f, 0.013f, -0.007f, -0.014f
        )
        private val BLOB_SWAY = floatArrayOf(
            0.06f, 0.08f, 0.07f, 0.05f, 0.07f, 0.06f, 0.09f, 0.05f
        )
        private val BLOB_TEMPO = floatArrayOf(
            0.31f, 0.23f, 0.29f, 0.41f, 0.27f, 0.36f, 0.19f, 0.33f
        )
    }
}
