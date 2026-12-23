package com.aditya.Voxa

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

class CurvedWheelPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        const val CURVE_LEFT_WHEEL = -1
        const val CURVE_RIGHT_WHEEL = 1
    }

    var minValue: Int = 0
        set(value) {
            field = value
            invalidate()
        }

    var maxValue: Int = 59
        set(value) {
            field = value
            invalidate()
        }

    var curveDirection: Int = CURVE_LEFT_WHEEL
        set(value) {
            field = value
            invalidate()
        }

    var onValueChanged: ((Int) -> Unit)? = null

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFlingVelocity = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private val maxFlingVelocity = ViewConfiguration.get(context).scaledMaximumFlingVelocity

    private var scrollOffset: Float = 0f
    private var lastNotifiedIndex: Int = 0
    private var velocityTracker: VelocityTracker? = null
    private var snapAnimator: ValueAnimator? = null

    private var downY: Float = 0f
    private var lastY: Float = 0f
    private var isDragging: Boolean = false

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private val arcLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * dp
    }

    private val accentDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val arcPath = Path()

    private val itemCount: Int
        get() = (maxValue - minValue + 1).coerceAtLeast(1)

    private fun itemSpacingPx(): Float {
        if (height <= 0) return 58f * dp
        return (height / 5.6f).coerceIn(48f * dp, 68f * dp)
    }

    fun configure(min: Int, max: Int, initialValue: Int, direction: Int) {
        snapAnimator?.cancel()
        minValue = min
        maxValue = max
        curveDirection = direction
        val clamped = initialValue.coerceIn(min, max)
        scrollOffset = (clamped - min).toFloat()
        lastNotifiedIndex = clamped - min
        invalidate()
    }

    fun getSelectedValue(): Int {
        return minValue + wrapIndex(scrollOffset.roundToInt())
    }

    private fun wrapIndex(index: Int): Int {
        val count = itemCount
        return ((index % count) + count) % count
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val primaryColor = ContextCompat.getColor(context, R.color.voxa_text_primary)
        val secondaryColor = ContextCompat.getColor(context, R.color.voxa_text_secondary)
        arcLinePaint.color = ContextCompat.getColor(context, R.color.voxa_border)
        accentDotPaint.color = ThemePrefs.getAccentColor(context)

        val centerY = height / 2f
        val spacing = itemSpacingPx()
        val innerPadding = (width * 0.25f).coerceIn(36f * dp, 56f * dp)
        val innerAnchorX = if (curveDirection == CURVE_LEFT_WHEEL) {
            width - innerPadding
        } else {
            innerPadding
        }
        val maxCurveShift = (width * 0.44f).coerceIn(42f * dp, 92f * dp)

        arcPath.reset()
        val steps = 28
        val halfSpan = spacing * 3.1f
        val rimOffset = 34f * dp
        for (i in 0..steps) {
            val t = -1f + 2f * (i.toFloat() / steps)
            val y = centerY + t * halfSpan
            val curveFactor = abs(t).pow(1.65f)
            val x = innerAnchorX + curveDirection * (curveFactor * maxCurveShift + rimOffset)
            if (i == 0) arcPath.moveTo(x, y) else arcPath.lineTo(x, y)
        }
        canvas.drawPath(arcPath, arcLinePaint)

        val dotX = innerAnchorX + curveDirection * (rimOffset + 4f * dp)
        canvas.drawCircle(dotX, centerY, 3.6f * dp, accentDotPaint)

        val baseIndex = scrollOffset.roundToInt()
        for (offset in -4..4) {
            val idx = baseIndex + offset
            val delta = idx - scrollOffset
            val absDelta = abs(delta)
            if (absDelta > 3.45f) continue

            val norm = (absDelta / 3.2f).coerceIn(0f, 1f)
            val curveFactor = norm.pow(1.65f)

            val y = centerY + delta * spacing
            val x = innerAnchorX + curveDirection * (curveFactor * maxCurveShift)

            val sizeSp = when {
                absDelta < 1f -> 46f - (absDelta * 13f)
                absDelta < 2f -> 33f - ((absDelta - 1f) * 8f)
                else -> (25f - ((absDelta - 2f) * 5f)).coerceAtLeast(15f)
            }
            val alpha = when {
                absDelta < 0.35f -> 255
                absDelta < 1.2f -> (255 - ((absDelta - 0.35f) / 0.85f * 130f)).roundToInt()
                absDelta < 2.2f -> (125 - ((absDelta - 1.2f) * 65f)).roundToInt()
                else -> (60 - ((absDelta - 2.2f) * 45f)).roundToInt().coerceAtLeast(14)
            }.coerceIn(14, 255)

            textPaint.textSize = sizeSp * sp
            textPaint.typeface = if (absDelta < 0.45f) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textPaint.color = if (absDelta < 0.45f) primaryColor else secondaryColor
            textPaint.alpha = alpha

            val value = minValue + wrapIndex(idx)
            val label = String.format(Locale.US, "%02d", value)
            val baseline = y - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, x, baseline, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                snapAnimator?.cancel()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                downY = event.y
                lastY = event.y
                isDragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = event.y - lastY
                if (!isDragging && abs(event.y - downY) > touchSlop) {
                    isDragging = true
                }
                if (isDragging) {
                    scrollOffset -= dy / itemSpacingPx()
                    checkAndNotifyTick()
                    invalidate()
                }
                lastY = event.y
                return true
            }

            MotionEvent.ACTION_UP -> {
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                val velY = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null

                if (!isDragging) {
                    val centerY = height / 2f
                    val tapThreshold = itemSpacingPx() * 0.45f
                    val step = when {
                        event.y < centerY - tapThreshold -> -1
                        event.y > centerY + tapThreshold -> 1
                        else -> 0
                    }
                    performClick()
                    animateToOffset((scrollOffset.roundToInt() + step).toFloat(), 180L)
                } else if (abs(velY) >= minFlingVelocity) {
                    val spacing = itemSpacingPx()
                    val projectedDelta = (-velY * 0.22f / spacing).coerceIn(-18f, 18f)
                    val target = (scrollOffset + projectedDelta).roundToInt().toFloat()
                    val duration = (220L + (abs(target - scrollOffset) * 24L).toLong()).coerceAtMost(540L)
                    animateToOffset(target, duration)
                } else {
                    animateToOffset(scrollOffset.roundToInt().toFloat(), 170L)
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                animateToOffset(scrollOffset.roundToInt().toFloat(), 160L)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun animateToOffset(target: Float, durationMs: Long) {
        snapAnimator?.cancel()
        val start = scrollOffset
        if (abs(target - start) < 0.001f) {
            scrollOffset = target
            checkAndNotifyTick()
            invalidate()
            return
        }

        snapAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(2.4f)
            addUpdateListener { anim ->
                scrollOffset = anim.animatedValue as Float
                checkAndNotifyTick()
                invalidate()
            }
            start()
        }
    }

    private fun checkAndNotifyTick() {
        val currentIdx = scrollOffset.roundToInt()
        if (currentIdx != lastNotifiedIndex) {
            lastNotifiedIndex = currentIdx
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onValueChanged?.invoke(minValue + wrapIndex(currentIdx))
        }
    }

    override fun onDetachedFromWindow() {
        snapAnimator?.cancel()
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }
}