package com.auraedge.app.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.TextureView
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import com.auraedge.app.audio.VoiceAmplitudeMeter
import com.auraedge.app.model.EdgeConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Touch-passthrough GPU edge glow view.
 *
 * Crucially avoids GLSurfaceView / SurfaceView with setZOrderOnTop(true) which triggers
 * touch interception and Android 12+ untrusted-touch blocking on OEM ROMs.
 * - On Android 13+ (API 33+): uses native hardware-accelerated AGSL RuntimeShader on a plain View.
 * - On Android 8–12 (API 26–32): uses TextureView + OpenGL ES 2.0 EGL thread (non-opaque, no child SurfaceView).
 */
@SuppressLint("ViewConstructor")
class AuraGlowSurface(
    context: Context,
    initialConfig: EdgeConfig,
    private val preview: Boolean,
    private val allowMicrophone: Boolean
) : FrameLayout(context) {

    interface Listener {
        fun onFinished()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val state = AuraAnimationState(initialConfig, preview)
    private val meter = VoiceAmplitudeMeter(context.applicationContext, !preview && allowMicrophone && initialConfig.useMicrophone)
    private val density = context.resources.displayMetrics.density.coerceAtLeast(1f)

    private var listener: Listener? = null
    private var started = false
    private var dismissing = false
    private var finished = false
    private var startEpochNanos = 0L

    private val autoDismissRunnable = Runnable { dismiss() }
    private val finishCheckRunnable = object : Runnable {
        override fun run() {
            if (finished) return
            if (state.isDismissedAndDone()) {
                completeFinish()
            } else {
                handler.postDelayed(this, 32L)
            }
        }
    }

    private val rendererChild: View

    init {
        if (!preview) {
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        rendererChild = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AgslGlowView(context, state, meter, ::elapsedSeconds)
        } else {
            GlTextureGlowView(context, state, meter, ::elapsedSeconds)
        }

        if (!preview) {
            rendererChild.isClickable = false
            rendererChild.isFocusable = false
            rendererChild.isFocusableInTouchMode = false
            rendererChild.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        addView(
            rendererChild,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun setListener(l: Listener?) {
        listener = l
    }

    fun setForceBottom(forceBottom: Boolean) {
        state.forceBottom = forceBottom
    }

    fun setVoiceTrigger(voiceTrigger: Boolean) {
        state.voiceTrigger = voiceTrigger
    }

    fun setWindowAlphaCompensation(alpha: Float) {
        val safe = alpha.coerceIn(0.45f, 1.0f)
        state.windowAlphaCompensation = (1f / safe).coerceIn(1f, 1.4f)
    }

    fun updateConfig(config: EdgeConfig) {
        state.updateConfig(config)
    }

    fun replayWave() {
        dismissing = false
        handler.removeCallbacks(autoDismissRunnable)
        handler.removeCallbacks(finishCheckRunnable)
        state.replay()
    }

    fun start(autoDismissMs: Long = 0L) {
        if (finished) return
        val now = System.nanoTime()
        if (!started) {
            started = true
            startEpochNanos = now
            state.start(now)
            meter.start()
            when (val child = rendererChild) {
                is AgslGlowView -> child.startLoop()
                is GlTextureGlowView -> child.startLoop()
            }
        } else {
            dismissing = false
            state.replay(now)
        }
        handler.removeCallbacks(autoDismissRunnable)
        if (autoDismissMs > 0L) {
            handler.postDelayed(autoDismissRunnable, autoDismissMs)
        }
    }

    fun dismiss() {
        if (dismissing || finished) return
        dismissing = true
        handler.removeCallbacks(autoDismissRunnable)
        state.dismiss()
        handler.postDelayed(finishCheckRunnable, 40L)
    }

    fun stopImmediately() {
        handler.removeCallbacks(autoDismissRunnable)
        handler.removeCallbacks(finishCheckRunnable)
        meter.stop()
        when (val child = rendererChild) {
            is AgslGlowView -> child.stopLoop()
            is GlTextureGlowView -> child.stopLoop()
        }
        finished = true
    }

    private fun completeFinish() {
        if (finished) return
        stopImmediately()
        listener?.onFinished()
    }

    private fun elapsedSeconds(): Double =
        if (startEpochNanos == 0L) 0.0 else (System.nanoTime() - startEpochNanos) / 1e9

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            state.setViewport(w.toFloat(), h.toFloat(), density)
            readPhysicalCorners()
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        readPhysicalCorners(insets)
        return super.onApplyWindowInsets(insets)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopImmediately()
    }

    // Never intercept or consume any touch event when running as a system overlay
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        return if (preview) super.dispatchTouchEvent(ev) else false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        return if (preview) super.onTouchEvent(event) else false
    }

    private fun readPhysicalCorners(insets: WindowInsets? = rootWindowInsets) {
        if (preview) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && insets != null) {
            val tl = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat()
            val tr = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius?.toFloat()
            val br = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius?.toFloat()
            val bl = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius?.toFloat()
            if (tl != null || tr != null || br != null || bl != null) {
                state.setRadiiDp(
                    (tl ?: 0f) / density,
                    (tr ?: 0f) / density,
                    (br ?: 0f) / density,
                    (bl ?: 0f) / density
                )
                return
            }
        }
        // Fallback: query system rounded_corner_radius dimen
        val resId = resources.getIdentifier("rounded_corner_radius", "dimen", "android")
        val fallbackDp = if (resId != 0) {
            (resources.getDimensionPixelSize(resId) / density).coerceIn(0f, 64f)
        } else {
            38f
        }
        state.setRadiiDp(fallbackDp, fallbackDp, fallbackDp, fallbackDp)
    }

    companion object {
        fun activeEngineLabel(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "AGSL RuntimeShader (Native Hardware Canvas · 0 SurfaceView)"
            } else {
                "OpenGL ES 2.0 TextureView (Non-Blocking Layer)"
            }
    }
}

/**
 * Android 13+ (API 33+) native AGSL RuntimeShader View.
 * Draws directly in the window's hardware Canvas at native display refresh rate (60/90/120/144Hz).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@SuppressLint("ViewConstructor")
private class AgslGlowView(
    context: Context,
    private val state: AuraAnimationState,
    private val meter: VoiceAmplitudeMeter,
    private val elapsedProvider: () -> Double
) : View(context) {

    private val shader = RuntimeShader(AuraShaders.AGSL_SOURCE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.shader = this@AgslGlowView.shader
    }

    private var running = false
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun startLoop() {
        if (running) return
        running = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stopLoop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 1f || h <= 1f) return

        val f = state.step(System.nanoTime(), meter.sample(elapsedProvider()))

        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uPxPerDp", f.pxPerDp)
        shader.setFloatUniform("uRadii", f.radiiPx[0], f.radiiPx[1], f.radiiPx[2], f.radiiPx[3])
        shader.setFloatUniform("uAlpha", f.alpha)
        shader.setFloatUniform("uVoice", f.voice)
        shader.setFloatUniform("uWidth", f.widthScale)
        shader.setFloatUniform("uOriginU", f.originU)
        shader.setFloatUniform("uFlow", f.flow)
        shader.setFloatUniform("uBloom", f.bloom)
        shader.setFloatUniform("uMeet", f.meet)
        shader.setFloatUniform("uFilmOrigin", f.filmOriginX, f.filmOriginY)
        shader.setFloatUniform("uFilmRadius", f.filmRadiusDp)
        shader.setFloatUniform("uFilmMaxRadiusDp", f.filmMaxRadiusDp)
        shader.setFloatUniform("uFilmAlpha", f.filmAlpha)
        shader.setFloatUniform("uFilmEdge", f.filmEdge)
        shader.setFloatUniform("uFilmAxis", f.filmAxis)
        shader.setFloatUniform("uFilmOriginPos", f.filmOriginPos)
        shader.setFloatUniform("uFilmColorSpan", f.filmColorSpan)
        shader.setFloatUniform("uSweepDir", f.sweepDirX, f.sweepDirY)
        shader.setFloatUniform("uOriginStrip", f.originStrip)
        shader.setFloatUniform("uOtherReach", f.otherReach)
        shader.setFloatUniform("uOtherPresence", f.otherPresence)
        shader.setFloatUniform("uOtherFront", f.otherFront)
        shader.setFloatUniform("uOrbitReach", f.orbitReach)
        shader.setFloatUniform("uOrbitPresence", f.orbitPresence)
        shader.setFloatUniform("uOrbitComet", f.orbitComet)
        shader.setFloatUniform("uWholeRing", f.wholeRing)
        shader.setFloatUniform("uRadiance", f.radiance)
        shader.setFloatUniform("uOriginLineHalfDp", f.originLineHalfDp)
        shader.setFloatUniform("uRimVivid", f.rimVivid)
        shader.setFloatUniform("uFilmVivid", f.filmVivid)
        shader.setFloatUniform("uPrism", f.prismDispersion)
        shader.setFloatUniform("uExit", f.exitProgress)
        shader.setFloatUniform("uGlowScale", f.glowScale)
        shader.setFloatUniform("uAlphaBoost", f.alphaBoost)

        val p = f.paletteRgb
        shader.setFloatUniform("uP0", p[0], p[1], p[2])
        shader.setFloatUniform("uP1", p[3], p[4], p[5])
        shader.setFloatUniform("uP2", p[6], p[7], p[8])
        shader.setFloatUniform("uP3", p[9], p[10], p[11])
        shader.setFloatUniform("uP4", p[12], p[13], p[14])
        shader.setFloatUniform("uP5", p[15], p[16], p[17])
        shader.setFloatUniform("uP6", p[18], p[19], p[20])
        shader.setFloatUniform("uP7", p[21], p[22], p[23])

        val b = f.blobs
        shader.setFloatUniform("uB0", b[0], b[1], b[2])
        shader.setFloatUniform("uB1", b[3], b[4], b[5])
        shader.setFloatUniform("uB2", b[6], b[7], b[8])
        shader.setFloatUniform("uB3", b[9], b[10], b[11])
        shader.setFloatUniform("uB4", b[12], b[13], b[14])
        shader.setFloatUniform("uB5", b[15], b[16], b[17])
        shader.setFloatUniform("uB6", b[18], b[19], b[20])
        shader.setFloatUniform("uB7", b[21], b[22], b[23])

        canvas.drawRect(0f, 0f, w, h, paint)
    }

    override fun onDetachedFromWindow() {
        stopLoop()
        super.onDetachedFromWindow()
    }
}

/**
 * Android 8–12 (API 26–32) OpenGL ES 2.0 renderer hosted inside a transparent TextureView.
 * Unlike GLSurfaceView, TextureView composites inside the window's own view layer and never
 * creates a touch-blocking z-ordered child SurfaceView.
 */
@SuppressLint("ViewConstructor")
private class GlTextureGlowView(
    context: Context,
    private val state: AuraAnimationState,
    private val meter: VoiceAmplitudeMeter,
    private val elapsedProvider: () -> Double
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: RenderThread? = null
    private var desiredRunning = false

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun startLoop() {
        desiredRunning = true
        val st = surfaceTexture
        if (st != null && renderThread == null) {
            startThread(st, width, height)
        }
    }

    fun stopLoop() {
        desiredRunning = false
        renderThread?.requestStop()
        renderThread = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (desiredRunning) {
            startThread(surface, width, height)
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.updateSize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        renderThread?.requestStop()
        renderThread = null
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun startThread(surface: SurfaceTexture, w: Int, h: Int) {
        renderThread?.requestStop()
        renderThread = RenderThread(surface, w, h, state, meter, elapsedProvider).apply { start() }
    }

    private class RenderThread(
        private val surface: SurfaceTexture,
        @Volatile private var w: Int,
        @Volatile private var h: Int,
        private val state: AuraAnimationState,
        private val meter: VoiceAmplitudeMeter,
        private val elapsedProvider: () -> Double
    ) : Thread("auraedge-gl") {

        @Volatile
        private var running = true

        fun updateSize(width: Int, height: Int) {
            w = width
            h = height
        }

        fun requestStop() {
            running = false
            interrupt()
        }

        override fun run() {
            val eglDisplay: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay === EGL14.EGL_NO_DISPLAY) return
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfig, 0) || numConfig[0] <= 0) {
                EGL14.eglTerminate(eglDisplay)
                return
            }
            val eglConfig = configs[0] ?: return

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            val eglContext: EGLContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val eglSurface: EGLSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, intArrayOf(EGL14.EGL_NONE), 0)
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                cleanup(eglDisplay, eglSurface, eglContext)
                return
            }

            val program = buildProgram(AuraShaders.GLSL_VERTEX, AuraShaders.GLSL_FRAGMENT)
            if (program == 0) {
                cleanup(eglDisplay, eglSurface, eglContext)
                return
            }

            val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
                .apply { position(0) }

            GLES20.glUseProgram(program)
            val aPos = GLES20.glGetAttribLocation(program, "aPosition")
            val uSize = GLES20.glGetUniformLocation(program, "uSize")
            val uPxPerDp = GLES20.glGetUniformLocation(program, "uPxPerDp")
            val uRadii = GLES20.glGetUniformLocation(program, "uRadii")
            val uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
            val uVoice = GLES20.glGetUniformLocation(program, "uVoice")
            val uWidth = GLES20.glGetUniformLocation(program, "uWidth")
            val uOriginU = GLES20.glGetUniformLocation(program, "uOriginU")
            val uFlow = GLES20.glGetUniformLocation(program, "uFlow")
            val uBloom = GLES20.glGetUniformLocation(program, "uBloom")
            val uMeet = GLES20.glGetUniformLocation(program, "uMeet")
            val uFilmOrigin = GLES20.glGetUniformLocation(program, "uFilmOrigin")
            val uFilmRadius = GLES20.glGetUniformLocation(program, "uFilmRadius")
            val uFilmMaxRadiusDp = GLES20.glGetUniformLocation(program, "uFilmMaxRadiusDp")
            val uFilmAlpha = GLES20.glGetUniformLocation(program, "uFilmAlpha")
            val uFilmEdge = GLES20.glGetUniformLocation(program, "uFilmEdge")
            val uFilmAxis = GLES20.glGetUniformLocation(program, "uFilmAxis")
            val uFilmOriginPos = GLES20.glGetUniformLocation(program, "uFilmOriginPos")
            val uFilmColorSpan = GLES20.glGetUniformLocation(program, "uFilmColorSpan")
            val uSweepDir = GLES20.glGetUniformLocation(program, "uSweepDir")
            val uOriginStrip = GLES20.glGetUniformLocation(program, "uOriginStrip")
            val uOtherReach = GLES20.glGetUniformLocation(program, "uOtherReach")
            val uOtherPresence = GLES20.glGetUniformLocation(program, "uOtherPresence")
            val uOtherFront = GLES20.glGetUniformLocation(program, "uOtherFront")
            val uOrbitReach = GLES20.glGetUniformLocation(program, "uOrbitReach")
            val uOrbitPresence = GLES20.glGetUniformLocation(program, "uOrbitPresence")
            val uOrbitComet = GLES20.glGetUniformLocation(program, "uOrbitComet")
            val uWholeRing = GLES20.glGetUniformLocation(program, "uWholeRing")
            val uRadiance = GLES20.glGetUniformLocation(program, "uRadiance")
            val uOriginLineHalfDp = GLES20.glGetUniformLocation(program, "uOriginLineHalfDp")
            val uRimVivid = GLES20.glGetUniformLocation(program, "uRimVivid")
            val uFilmVivid = GLES20.glGetUniformLocation(program, "uFilmVivid")
            val uPrism = GLES20.glGetUniformLocation(program, "uPrism")
            val uExit = GLES20.glGetUniformLocation(program, "uExit")
            val uGlowScale = GLES20.glGetUniformLocation(program, "uGlowScale")
            val uAlphaBoost = GLES20.glGetUniformLocation(program, "uAlphaBoost")
            val uPalette = GLES20.glGetUniformLocation(program, "uPalette")
            val uBlobs = GLES20.glGetUniformLocation(program, "uBlobs")

            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDisable(GLES20.GL_BLEND)

            while (running) {
                val frameStart = System.nanoTime()
                val cw = w.coerceAtLeast(1)
                val ch = h.coerceAtLeast(1)
                GLES20.glViewport(0, 0, cw, ch)
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                val f = state.step(frameStart, meter.sample(elapsedProvider()))

                GLES20.glUseProgram(program)
                GLES20.glUniform2f(uSize, cw.toFloat(), ch.toFloat())
                GLES20.glUniform1f(uPxPerDp, f.pxPerDp)
                GLES20.glUniform4f(uRadii, f.radiiPx[0], f.radiiPx[1], f.radiiPx[2], f.radiiPx[3])
                GLES20.glUniform1f(uAlpha, f.alpha)
                GLES20.glUniform1f(uVoice, f.voice)
                GLES20.glUniform1f(uWidth, f.widthScale)
                GLES20.glUniform1f(uOriginU, f.originU)
                GLES20.glUniform1f(uFlow, f.flow)
                GLES20.glUniform1f(uBloom, f.bloom)
                GLES20.glUniform1f(uMeet, f.meet)
                GLES20.glUniform2f(uFilmOrigin, f.filmOriginX, f.filmOriginY)
                GLES20.glUniform1f(uFilmRadius, f.filmRadiusDp)
                GLES20.glUniform1f(uFilmMaxRadiusDp, f.filmMaxRadiusDp)
                GLES20.glUniform1f(uFilmAlpha, f.filmAlpha)
                GLES20.glUniform1f(uFilmEdge, f.filmEdge)
                GLES20.glUniform1f(uFilmAxis, f.filmAxis)
                GLES20.glUniform1f(uFilmOriginPos, f.filmOriginPos)
                GLES20.glUniform1f(uFilmColorSpan, f.filmColorSpan)
                GLES20.glUniform2f(uSweepDir, f.sweepDirX, f.sweepDirY)
                GLES20.glUniform1f(uOriginStrip, f.originStrip)
                GLES20.glUniform1f(uOtherReach, f.otherReach)
                GLES20.glUniform1f(uOtherPresence, f.otherPresence)
                GLES20.glUniform1f(uOtherFront, f.otherFront)
                GLES20.glUniform1f(uOrbitReach, f.orbitReach)
                GLES20.glUniform1f(uOrbitPresence, f.orbitPresence)
                GLES20.glUniform1f(uOrbitComet, f.orbitComet)
                GLES20.glUniform1f(uWholeRing, f.wholeRing)
                GLES20.glUniform1f(uRadiance, f.radiance)
                GLES20.glUniform1f(uOriginLineHalfDp, f.originLineHalfDp)
                GLES20.glUniform1f(uRimVivid, f.rimVivid)
                GLES20.glUniform1f(uFilmVivid, f.filmVivid)
                GLES20.glUniform1f(uPrism, f.prismDispersion)
                GLES20.glUniform1f(uExit, f.exitProgress)
                GLES20.glUniform1f(uGlowScale, f.glowScale)
                GLES20.glUniform1f(uAlphaBoost, f.alphaBoost)
                GLES20.glUniform3fv(uPalette, 8, f.paletteRgb, 0)
                GLES20.glUniform3fv(uBlobs, 8, f.blobs, 0)

                GLES20.glEnableVertexAttribArray(aPos)
                GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(aPos)

                EGL14.eglSwapBuffers(eglDisplay, eglSurface)

                // Target ~60fps pacing on pre-API-33 devices
                val spentMs = (System.nanoTime() - frameStart) / 1_000_000L
                val sleepMs = (16L - spentMs).coerceAtLeast(2L)
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                    break
                }
            }

            GLES20.glDeleteProgram(program)
            cleanup(eglDisplay, eglSurface, eglContext)
        }

        private fun compileShader(type: Int, src: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, src)
            GLES20.glCompileShader(id)
            val status = IntArray(1)
            GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                GLES20.glDeleteShader(id)
                return 0
            }
            return id
        }

        private fun buildProgram(vs: String, fs: String): Int {
            val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
            val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
            if (v == 0 || f == 0) return 0
            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, v)
            GLES20.glAttachShader(prog, f)
            GLES20.glLinkProgram(prog)
            GLES20.glDeleteShader(v)
            GLES20.glDeleteShader(f)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
            if (linked[0] == 0) {
                GLES20.glDeleteProgram(prog)
                return 0
            }
            return prog
        }

        private fun cleanup(d: EGLDisplay, s: EGLSurface, c: EGLContext) {
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(d, s)
            EGL14.eglDestroyContext(d, c)
            EGL14.eglTerminate(d)
        }
    }
}
