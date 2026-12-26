package com.auraedge.app.render

import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.IntroStyle
import com.auraedge.app.model.OriginEdge
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Computes frame-by-frame shader uniforms for both AGSL (API 33+) and OpenGL ES 2.0 (API 26–32).
 * Implements 3 cinematic entrance animations (Rim Connect, Full Bloom, Dual Orbit),
 * organic harmonic color blobs, voice-reactive breathing, and silky exit dissolve.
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
    private var flowPhase: Double = 0.0
    private var smoothedVoice: Float = 0f

    private var viewWidthPx: Float = 1080f
    private var viewHeightPx: Float = 2400f
    private var pxPerDp: Float = 3f
    private val radiiDp = floatArrayOf(38f, 38f, 38f, 38f)

    // Reusable frame uniform snapshot (avoids per-frame GC allocations)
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
        var orbitReach: Float = 0f
        var orbitPresence: Float = 0f
        var orbitComet: Float = 0f
        var wholeRing: Float = 0f
        var radiance: Float = 0f
        var originLineHalfDp: Float = 35f
        var rimVivid: Float = 1.15f
        var filmVivid: Float = 1.10f
        var prismDispersion: Float = 0.65f
        var exitProgress: Float = 0f
        var glowScale: Float = 1f
        var alphaBoost: Float = 1f
        val paletteRgb = FloatArray(24)
        val blobs = FloatArray(24) // 8 * (u, unused, size)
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
        smoothedVoice = 0f
    }

    fun replay(nowNanos: Long = System.nanoTime()) {
        startNanos = nowNanos
        dismissNanos = 0L
    }

    fun dismiss(nowNanos: Long = System.nanoTime()) {
        if (dismissNanos == 0L) {
            dismissNanos = nowNanos
        }
    }

    fun isDismissedAndDone(nowNanos: Long = System.nanoTime()): Boolean {
        if (dismissNanos == 0L) return false
        val exitSec = (nowNanos - dismissNanos) / 1e9
        return exitSec >= EXIT_DURATION_SEC
    }

    fun step(nowNanos: Long, rawVoiceLevel: Float): UniformFrame {
        if (startNanos == 0L) {
            start(nowNanos)
        }
        val dt = ((nowNanos - lastFrameNanos) / 1e9).coerceIn(0.0, 0.05)
        lastFrameNanos = nowNanos

        val cfg = config
        val elapsedSec = max(0.0, (nowNanos - startNanos) / 1e9)

        // Smooth voice tracking with punchy attack & fluid decay
        val targetVoice = (rawVoiceLevel * cfg.voiceGain).coerceIn(0f, 1.45f)
        val vLerp = if (targetVoice > smoothedVoice) 0.24f else 0.085f
        smoothedVoice += (targetVoice - smoothedVoice) * vLerp

        // Advance continuous spectral flow (voice accelerates flow gracefully)
        val speed = cfg.flowSpeed * (0.42 + 0.34 * smoothedVoice)
        flowPhase += dt * speed

        // Compute display geometry & radii
        val widthDp = viewWidthPx / pxPerDp
        val heightDp = viewHeightPx / pxPerDp
        val minSidePx = minOf(viewWidthPx, viewHeightPx)
        val maxCornerPx = minSidePx * 0.45f

        for (i in 0 until 4) {
            val rDp = if (cfg.cornerAuto && !preview) {
                radiiDp[i]
            } else if (preview) {
                // Proportional preview corners
                (minSidePx / pxPerDp) * 0.145f
            } else {
                cfg.cornerRadiusDp
            }
            frame.radiiPx[i] = (rDp * pxPerDp).coerceIn(0f, maxCornerPx)
        }

        val resolved = cfg.resolveOrigin(forceBottom, voiceTrigger)
        val originU = EdgeGeometry.originCoordinate(
            resolved.edge,
            resolved.position,
            viewWidthPx,
            viewHeightPx,
            frame.radiiPx
        )
        val filmGeo = EdgeGeometry.computeFilmGeometry(
            resolved.edge,
            resolved.position,
            widthDp,
            heightDp
        )

        // Preview scales glow thickness proportionally to preview card size
        val glowScale = if (preview) {
            (widthDp / 390f).coerceIn(0.45f, 1.0f)
        } else {
            1.0f
        }

        // Convert ignition line length from cm to dp (~63 dp per cm)
        val originLineHalfDp = (cfg.originLineCm * 31.5f * glowScale).coerceIn(6f, 110f)

        // Entrance timeline
        val waveDur = cfg.waveDurationSec.coerceIn(0.45f, 2.8f).toDouble()
        val waveStr = cfg.waveStrength.coerceIn(0f, 1.8f)
        val tNorm = (elapsedSec / waveDur).toFloat()

        // Exit animation
        var exitProgress = 0f
        var masterAlpha = smoothstep(0f, 0.08f, elapsedSec.toFloat())
        if (dismissNanos > 0L) {
            val exitSec = max(0.0, (nowNanos - dismissNanos) / 1e9).toFloat()
            exitProgress = smoothstep(0f, EXIT_DURATION_SEC.toFloat(), exitSec)
            masterAlpha *= (1f - exitProgress)
        }

        // Reset mode-specific signals
        var radiance = 0f
        var filmRadius = 0f
        var filmAlpha = 0f
        var filmEdge = 0f
        var originStrip = 0f
        var otherReach = 0f
        var otherPresence = 0f
        var otherFront = 0f
        var orbitReach = 0f
        var orbitPresence = 0f
        var orbitComet = 0f
        var wholeRing = 0f
        var meet = 0f
        var bloom = 0f

        when (cfg.introStyle) {
            IntroStyle.EXTEND -> {
                // Phase 1: Ignition filament shimmer at power button / home bar
                radiance = smoothstep(0f, 0.14f, tNorm) * (1f - smoothstep(0.45f, 0.92f, tNorm))

                // Phase 2: Translucent radial glass membrane sweeps across the screen
                val filmP = smootherstep(0.06f, 0.68f, tNorm)
                filmRadius = filmP * filmGeo.maxRadiusDp * 1.12f
                val filmFadeIn = smoothstep(0.06f, 0.22f, tNorm)
                val filmFadeOut = 1f - smootherstep(0.62f, 1.08f, tNorm)
                filmAlpha = filmFadeIn * filmFadeOut * waveStr
                filmEdge = filmFadeIn * (1f - smoothstep(0.54f, 0.86f, tNorm)) * waveStr

                // Origin-side border lights up smoothly during veil expansion
                originStrip = smoothstep(0.08f, 0.42f, tNorm)

                // Phase 3: Once veil touches opposite side (~0.46), opposite rim extends around both edges
                val wrapP = smootherstep(0.44f, 1.05f, tNorm)
                otherReach = wrapP * 0.52f
                otherPresence = smoothstep(0.42f, 0.54f, tNorm)
                otherFront = smoothstep(0.44f, 0.56f, tNorm) * (1f - smoothstep(0.92f, 1.14f, tNorm))

                // Merge bloom as light closes the full loop
                meet = gaussian(tNorm, 0.52f, 0.14f) * 0.7f + gaussian(tNorm, 1.02f, 0.12f) * 0.9f
                bloom = gaussian(tNorm, 0.98f, 0.20f)
                wholeRing = smootherstep(0.96f, 1.20f, tNorm)
            }

            IntroStyle.FADE -> {
                radiance = smoothstep(0f, 0.15f, tNorm) * (1f - smoothstep(0.48f, 0.95f, tNorm))
                val filmP = smootherstep(0.05f, 0.72f, tNorm)
                filmRadius = filmP * filmGeo.maxRadiusDp * 1.16f
                val filmIn = smoothstep(0.05f, 0.20f, tNorm)
                val filmOut = 1f - smootherstep(0.58f, 1.12f, tNorm)
                filmAlpha = filmIn * filmOut * waveStr * 1.08f
                filmEdge = filmIn * (1f - smoothstep(0.52f, 0.88f, tNorm)) * waveStr * 1.15f

                originStrip = smoothstep(0.08f, 0.45f, tNorm) * 0.75f
                wholeRing = smootherstep(0.44f, 0.96f, tNorm)
                bloom = gaussian(tNorm, 0.76f, 0.22f) * 1.15f
            }

            IntroStyle.ORBIT -> {
                // Dual luminous comets race clockwise & counter-clockwise from origin to far edge
                radiance = smoothstep(0f, 0.12f, tNorm) * (1f - smoothstep(0.32f, 0.72f, tNorm))

                // Subtle fast veil pulse
                val filmP = smootherstep(0.04f, 0.58f, tNorm)
                filmRadius = filmP * filmGeo.maxRadiusDp * 1.05f
                filmAlpha = smoothstep(0.04f, 0.16f, tNorm) * (1f - smootherstep(0.42f, 0.84f, tNorm)) * waveStr * 0.65f
                filmEdge = smoothstep(0.04f, 0.14f, tNorm) * (1f - smoothstep(0.36f, 0.70f, tNorm)) * waveStr * 0.85f

                val raceP = smootherstep(0.06f, 0.86f, tNorm)
                orbitReach = raceP * 0.50f
                orbitPresence = smoothstep(0.04f, 0.14f, tNorm)
                orbitComet = smoothstep(0.06f, 0.16f, tNorm) * (1f - smoothstep(0.80f, 1.02f, tNorm))

                // Collision starburst at far side (cdOpp == 0)
                meet = gaussian(tNorm, 0.86f, 0.12f) * 1.25f
                bloom = gaussian(tNorm, 0.88f, 0.20f) * 1.20f
                wholeRing = smootherstep(0.82f, 1.08f, tNorm)
            }
        }

        // Compute 8 organic counter-drifting harmonic color blobs
        val tFlow = flowPhase
        for (i in 0 until 8) {
            val drift = BLOB_BASE[i] + tFlow * BLOB_DRIFT[i] +
                BLOB_SWAY[i] * sin(tFlow * BLOB_TEMPO[i] + i * 1.17)
            val uWrapped = ((drift % 1.0) + 1.0) % 1.0
            val sizeWave = 0.55 + 0.45 * sin(tFlow * (BLOB_TEMPO[i] * 0.73) + i * 2.09)
            frame.blobs[i * 3] = uWrapped.toFloat()
            frame.blobs[i * 3 + 1] = 0f
            frame.blobs[i * 3 + 2] = sizeWave.toFloat()
        }

        // Copy palette RGB floats
        val pal = cfg.palette.toFloatRgbArray()
        System.arraycopy(pal, 0, frame.paletteRgb, 0, 24)

        frame.widthPx = viewWidthPx
        frame.heightPx = viewHeightPx
        frame.pxPerDp = pxPerDp
        frame.alpha = masterAlpha
        frame.voice = smoothedVoice
        frame.widthScale = cfg.widthScale
        frame.originU = originU
        frame.flow = flowPhase.toFloat()
        frame.bloom = bloom
        frame.meet = meet
        frame.filmOriginX = filmGeo.originX
        frame.filmOriginY = filmGeo.originY
        frame.filmRadiusDp = filmRadius
        frame.filmMaxRadiusDp = filmGeo.maxRadiusDp
        frame.filmAlpha = filmAlpha
        frame.filmEdge = filmEdge
        frame.filmAxis = filmGeo.axis
        frame.filmOriginPos = filmGeo.originPos
        frame.filmColorSpan = filmGeo.colorSpan
        frame.sweepDirX = filmGeo.sweepDirX
        frame.sweepDirY = filmGeo.sweepDirY
        frame.originStrip = originStrip
        frame.otherReach = otherReach
        frame.otherPresence = otherPresence
        frame.otherFront = otherFront
        frame.orbitReach = orbitReach
        frame.orbitPresence = orbitPresence
        frame.orbitComet = orbitComet
        frame.wholeRing = wholeRing
        frame.radiance = radiance
        frame.originLineHalfDp = originLineHalfDp
        frame.rimVivid = cfg.rimVivid
        frame.filmVivid = cfg.filmVivid
        frame.prismDispersion = cfg.prismDispersion
        frame.exitProgress = exitProgress
        frame.glowScale = glowScale
        frame.alphaBoost = windowAlphaCompensation

        return frame
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun smootherstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    private fun gaussian(x: Float, center: Float, width: Float): Float {
        val d = (x - center) / max(0.001f, width)
        return exp(-(d * d).toDouble()).toFloat()
    }

    companion object {
        const val EXIT_DURATION_SEC = 0.42

        private val BLOB_BASE = doubleArrayOf(0.00, 0.125, 0.25, 0.375, 0.50, 0.625, 0.75, 0.875)
        private val BLOB_DRIFT = doubleArrayOf(0.19, -0.13, 0.24, -0.17, 0.21, -0.15, 0.27, -0.19)
        private val BLOB_SWAY = doubleArrayOf(0.06, 0.08, 0.05, 0.09, 0.07, 0.06, 0.08, 0.05)
        private val BLOB_TEMPO = doubleArrayOf(0.95, 1.28, 0.82, 1.44, 1.07, 1.35, 0.91, 1.18)
    }
}
