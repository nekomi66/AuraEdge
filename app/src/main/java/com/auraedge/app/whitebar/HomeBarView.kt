package com.auraedge.app.whitebar

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
import com.auraedge.app.model.WhiteBarConfig
import kotlin.math.abs

/**
 * Apple-inspired floating home indicator pill with silky spring press feedback,
 * swipe-up Home, swipe-up-and-hold Recents, horizontal recent app switch, and
 * long-press bottom-origin edge glow + voice assistant launch.
 */
class HomeBarView(context: Context) : View(context) {

    interface Listener {
        fun onSwipeHome()
        fun onSwipeRecents()
        fun onSwipeSwitchApp(next: Boolean)
        fun onLongPressTrigger()
    }

    private val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val handler = Handler(Looper.getMainLooper())

    private var config: WhiteBarConfig = WhiteBarConfig()
    private var listener: Listener? = null

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val barRect = RectF()

    private var barWidthPx = 140f * density
    private var barHeightPx = 5f * density
    private var bottomMarginPx = 11f * density

    private var pressAmount = 0f
    private var liftOffsetPx = 0f
    private var pressAnim: ValueAnimator? = null
    private var liftAnim: ValueAnimator? = null

    private var isDown = false
    private var downX = 0f
    private var downY = 0f
    private var gestureMode = GESTURE_NONE
    private var longFired = false
    private var hoverFired = false

    private val longPressRunnable = Runnable {
        if (isDown && gestureMode == GESTURE_NONE && !longFired) {
            longFired = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            animatePress(1.25f, 180L)
            listener?.onLongPressTrigger()
        }
    }

    private val hoverRecentsRunnable = Runnable {
        if (isDown && gestureMode == GESTURE_UP && !hoverFired && !longFired) {
            hoverFired = true
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            listener?.onSwipeRecents()
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setListener(l: Listener?) {
        listener = l
    }

    fun updateConfig(cfg: WhiteBarConfig, screenWidthPx: Int) {
        config = cfg
        barWidthPx = (screenWidthPx * cfg.widthPct).coerceIn(64f * density, screenWidthPx * 0.72f)
        barHeightPx = cfg.heightDp * density
        bottomMarginPx = cfg.bottomMarginDp * density
        applyPaints()
        requestLayout()
        invalidate()
    }

    fun desiredWindowWidth(): Int = (barWidthPx + TOUCH_PAD_X_DP * 2f * density).toInt()
    fun desiredWindowHeight(): Int = (barHeightPx + TOUCH_PAD_Y_DP * 2f * density).toInt()
    fun desiredBottomMarginPx(): Int = (bottomMarginPx - TOUCH_PAD_Y_DP * density).toInt().coerceAtLeast(0)

    private fun applyPaints() {
        val base = config.color
        val alpha = (config.opacity * 255f).toInt().coerceIn(30, 255)
        fillPaint.color = Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
        val shadowPx = config.shadowDp * density
        if (shadowPx > 0.2f) {
            fillPaint.setShadowLayer(shadowPx, 0f, shadowPx * 0.28f, Color.argb((alpha * 0.42f).toInt(), 0, 0, 0))
        } else {
            fillPaint.clearShadowLayer()
        }

        val strokePx = config.strokeDp * density
        strokePaint.strokeWidth = strokePx
        strokePaint.color = Color.argb((alpha * 0.35f).toInt(), 0, 0, 0)

        glowPaint.color = Color.argb((alpha * 0.55f).toInt(), Color.red(base), Color.green(base), Color.blue(base))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f + liftOffsetPx

        val w = barWidthPx * (1f + 0.09f * pressAmount)
        val h = barHeightPx * (1f + 0.16f * pressAmount)
        val radius = h * 0.5f

        if (pressAmount > 0.02f) {
            val haloPad = (4f + 5f * pressAmount) * density
            glowPaint.alpha = ((pressAmount.coerceIn(0f, 1f)) * 90f).toInt()
            barRect.set(cx - w * 0.5f - haloPad, cy - h * 0.5f - haloPad * 0.45f, cx + w * 0.5f + haloPad, cy + h * 0.5f + haloPad * 0.45f)
            canvas.drawRoundRect(barRect, radius + haloPad * 0.45f, radius + haloPad * 0.45f, glowPaint)
        }

        barRect.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        canvas.drawRoundRect(barRect, radius, radius, fillPaint)
        if (config.strokeDp > 0.05f) {
            canvas.drawRoundRect(barRect, radius, radius, strokePaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDown = true
                downX = event.rawX
                downY = event.rawY
                gestureMode = GESTURE_NONE
                longFired = false
                hoverFired = false
                animatePress(1.0f, 140L)
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(hoverRecentsRunnable)
                handler.postDelayed(longPressRunnable, config.longPressMs.toLong())
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDown) return false
                val dx = event.rawX - downX
                val dy = event.rawY - downY

                if (gestureMode == GESTURE_NONE && !longFired) {
                    if (-dy > touchSlop * 1.15f && abs(dy) > abs(dx) * 1.1f) {
                        gestureMode = GESTURE_UP
                        handler.removeCallbacks(longPressRunnable)
                        handler.postDelayed(hoverRecentsRunnable, HOVER_RECENTS_MS)
                    } else if (abs(dx) > touchSlop * 1.4f && abs(dx) > abs(dy) * 1.25f) {
                        gestureMode = GESTURE_HORIZONTAL
                        handler.removeCallbacks(longPressRunnable)
                    }
                }

                if (gestureMode == GESTURE_UP) {
                    liftOffsetPx = (dy * 0.22f).coerceIn(-12f * density, 2f * density)
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(hoverRecentsRunnable)

                if (!longFired) {
                    when (gestureMode) {
                        GESTURE_UP -> {
                            if (!hoverFired && -dy > 28f * density) {
                                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                listener?.onSwipeHome()
                            }
                        }
                        GESTURE_HORIZONTAL -> {
                            if (abs(dx) > 36f * density) {
                                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                listener?.onSwipeSwitchApp(next = dx < 0f)
                            }
                        }
                    }
                }
                resetTouchVisuals()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(hoverRecentsRunnable)
                resetTouchVisuals()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun resetTouchVisuals() {
        isDown = false
        gestureMode = GESTURE_NONE
        animatePress(0f, 220L)
        animateLift(0f)
    }

    private fun animatePress(target: Float, durationMs: Long) {
        pressAnim?.cancel()
        pressAnim = ValueAnimator.ofFloat(pressAmount, target).apply {
            duration = durationMs
            interpolator = OvershootInterpolator(1.3f)
            addUpdateListener {
                pressAmount = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun animateLift(target: Float) {
        liftAnim?.cancel()
        liftAnim = ValueAnimator.ofFloat(liftOffsetPx, target).apply {
            duration = 240L
            interpolator = OvershootInterpolator(1.6f)
            addUpdateListener {
                liftOffsetPx = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    companion object {
        private const val GESTURE_NONE = 0
        private const val GESTURE_UP = 1
        private const val GESTURE_HORIZONTAL = 2

        private const val HOVER_RECENTS_MS = 320L
        private const val TOUCH_PAD_X_DP = 10f
        private const val TOUCH_PAD_Y_DP = 6f
    }
}
