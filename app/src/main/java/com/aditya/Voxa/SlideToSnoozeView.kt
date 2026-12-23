package com.aditya.Voxa

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

class SlideToSnoozeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onSnoozeTriggered: (() -> Unit)? = null

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity

    private var snoozeSeconds: Int = 30
    private var remainingSnoozes: Int = 3
    private var isSlideMode: Boolean = true
    private var snoozeEnabled: Boolean = true

    private var dragX: Float = 0f
    private var dragY: Float = 0f
    private var downTouchX: Float = 0f
    private var downTouchY: Float = 0f
    private var isDragging: Boolean = false
    private var isTapPressed: Boolean = false
    private var hasTriggered: Boolean = false
    private var crossedThresholdHaptic: Boolean = false

    private var pressScale: Float = 1f
    private var pulsePhase: Float = 0f

    private var snapAnimator: ValueAnimator? = null
    private var scaleAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    private val triggerThreshold = 0.76f

    private val outerRingFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outerRingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * dp }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f * dp }
    private val puckFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val puckBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.8f * dp }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * t).roundToInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * t).roundToInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).roundToInt()
        return Color.rgb(r, g, b)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun setSnoozeState(seconds: Int, remaining: Int, slideMode: Boolean) {
        snoozeSeconds = seconds
        remainingSnoozes = remaining.coerceAtLeast(0)
        isSlideMode = slideMode
        snoozeEnabled = remainingSnoozes > 0
        hasTriggered = false
        isDragging = false
        isTapPressed = false
        dragX = 0f
        dragY = 0f
        pressScale = 1f
        alpha = if (snoozeEnabled) 1.0f else 0.45f
        updatePulseState()
        invalidate()
    }

    fun resetSlider() {
        snapAnimator?.cancel()
        scaleAnimator?.cancel()
        hasTriggered = false
        isDragging = false
        isTapPressed = false
        dragX = 0f
        dragY = 0f
        pressScale = 1f
        invalidate()
    }

    private fun outerRadius(): Float = (min(width, height).toFloat() / 2f) - (10f * dp)

    private fun puckRadius(): Float {
        val outer = outerRadius()
        return if (isSlideMode) {
            (outer * 0.48f).coerceIn(34f * dp, 46f * dp)
        } else {
            (outer * 0.66f).coerceIn(46f * dp, 60f * dp)
        }
    }

    private fun maxTravel(): Float = (outerRadius() - puckRadius()).coerceAtLeast(1f)

    private fun updatePulseState() {
        val shouldRun = isAttachedToWindow && visibility == VISIBLE && snoozeEnabled
        if (shouldRun) {
            if (pulseAnimator == null) {
                pulseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1700L
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener { anim ->
                        pulsePhase = anim.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            } else if (pulseAnimator?.isRunning != true) {
                pulseAnimator?.start()
            }
        } else {
            pulseAnimator?.cancel()
            pulseAnimator = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updatePulseState()
    }

    override fun onDetachedFromWindow() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        snapAnimator?.cancel()
        snapAnimator = null
        scaleAnimator?.cancel()
        scaleAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updatePulseState()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val accent = ThemePrefs.getAccentColor(context)
        val accentOn = ThemePrefs.getOnAccentColor(context)
        val accentText = ThemePrefs.getAccentTextColor(context)
        val card = ContextCompat.getColor(context, R.color.voxa_card)
        val border = ContextCompat.getColor(context, R.color.voxa_border)
        val primary = ContextCompat.getColor(context, R.color.voxa_text_primary)
        val secondary = ContextCompat.getColor(context, R.color.voxa_text_secondary)

        val cx = width / 2f
        val cy = height / 2f
        val outerR = outerRadius()
        val puckR = puckRadius()
        val travel = maxTravel()
        val dragDist = hypot(dragX, dragY)
        val progress = if (isSlideMode) (dragDist / travel).coerceIn(0f, 1f) else if (isTapPressed) 1f else 0f

        if (isSlideMode) {
            if (progress > 0.01f) {
                outerRingFillPaint.color = withAlpha(accent, (24 + progress * 68f).roundToInt())
                canvas.drawCircle(cx, cy, outerR, outerRingFillPaint)
            }
            if (snoozeEnabled && !isDragging) {
                val rippleR = puckR + (outerR - puckR) * pulsePhase
                ripplePaint.color = withAlpha(accent, ((1f - pulsePhase) * 115f).roundToInt())
                canvas.drawCircle(cx, cy, rippleR, ripplePaint)
            }
            outerRingStrokePaint.color = blendColor(border, accent, progress)
            outerRingStrokePaint.strokeWidth = (1.4f + progress * 1.6f) * dp
            canvas.drawCircle(cx, cy, outerR, outerRingStrokePaint)
        } else if (snoozeEnabled) {
            val rippleR = puckR + (outerR - puckR) * pulsePhase
            ripplePaint.color = withAlpha(accent, ((1f - pulsePhase) * 120f).roundToInt())
            canvas.drawCircle(cx, cy, rippleR, ripplePaint)
        }

        val puckCx = cx + if (isSlideMode) dragX else 0f
        val puckCy = cy + if (isSlideMode) dragY else 0f
        val drawnPuckR = puckR * pressScale

        puckFillPaint.color = blendColor(card, accent, progress)
        canvas.drawCircle(puckCx, puckCy, drawnPuckR, puckFillPaint)

        puckBorderPaint.color = blendColor(border, accent, 0.35f + progress * 0.65f)
        canvas.drawCircle(puckCx, puckCy, drawnPuckR, puckBorderPaint)

        val onActive = progress > 0.45f
        if (snoozeEnabled) {
            titlePaint.textSize = (if (isSlideMode) 18f else 23f) * sp
            titlePaint.color = if (onActive) accentOn else primary
            val titleY = puckCy - drawnPuckR * 0.14f - (titlePaint.descent() + titlePaint.ascent()) / 2f
            canvas.drawText("zZ", puckCx, titleY, titlePaint)

            subPaint.textSize = (if (isSlideMode) 12f else 14f) * sp
            subPaint.color = if (onActive) accentOn else accentText
            val subY = puckCy + drawnPuckR * 0.24f - (subPaint.descent() + subPaint.ascent()) / 2f
            canvas.drawText("${snoozeSeconds}s", puckCx, subY, subPaint)

            val dotRadius = (if (isSlideMode) 2.7f else 3.2f) * dp
            val dotSpacing = dotRadius * 3.1f
            val dotsY = puckCy + drawnPuckR * 0.56f
            val totalDots = AlarmHelper.MAX_SNOOZES
            val startX = puckCx - ((totalDots - 1) * dotSpacing) / 2f
            for (i in 0 until totalDots) {
                val isActive = i < remainingSnoozes
                dotPaint.color = when {
                    isActive && onActive -> accentOn
                    isActive -> accent
                    else -> border
                }
                canvas.drawCircle(startX + i * dotSpacing, dotsY, dotRadius, dotPaint)
            }
        } else {
            titlePaint.textSize = 14f * sp
            titlePaint.color = secondary
            val tY = puckCy - 4f * dp - (titlePaint.descent() + titlePaint.ascent()) / 2f
            canvas.drawText("0 left", puckCx, tY, titlePaint)

            subPaint.textSize = 11f * sp
            subPaint.color = secondary
            val sY = puckCy + 12f * dp - (subPaint.descent() + subPaint.ascent()) / 2f
            canvas.drawText("Speak", puckCx, sY, subPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!snoozeEnabled || hasTriggered) return false

        val cx = width / 2f
        val cy = height / 2f
        val puckR = puckRadius()
        val travel = maxTravel()

        if (!isSlideMode) {
            val dist = hypot(event.x - cx, event.y - cy)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (dist <= puckR * 1.18f) {
                        isTapPressed = true
                        animateScaleTo(0.91f, 90L)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        return true
                    }
                    return false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isTapPressed && dist > puckR * 1.38f) {
                        isTapPressed = false
                        animateScaleTo(1f, 130L)
                    }
                    return isTapPressed
                }
                MotionEvent.ACTION_UP -> {
                    if (!isTapPressed) return false
                    isTapPressed = false
                    animateScaleTo(1f, 120L)
                    if (dist <= puckR * 1.38f) {
                        hasTriggered = true
                        performClick()
                        onSnoozeTriggered?.invoke()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (isTapPressed) {
                        isTapPressed = false
                        animateScaleTo(1f, 120L)
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val distFromCenter = hypot(event.x - cx, event.y - cy)
                if (distFromCenter <= puckR * 1.38f) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    snapAnimator?.cancel()
                    isDragging = true
                    crossedThresholdHaptic = false
                    downTouchX = event.x
                    downTouchY = event.y
                    animateScaleTo(1.06f, 100L)
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) return false
                val rawDx = event.x - downTouchX
                val rawDy = event.y - downTouchY
                val rawDist = hypot(rawDx, rawDy)

                if (rawDist > travel) {
                    val ratio = travel / rawDist
                    dragX = rawDx * ratio
                    dragY = rawDy * ratio
                } else {
                    dragX = rawDx
                    dragY = rawDy
                }

                val progress = (hypot(dragX, dragY) / travel).coerceIn(0f, 1f)
                if (progress >= triggerThreshold && !crossedThresholdHaptic) {
                    crossedThresholdHaptic = true
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                } else if (progress < triggerThreshold - 0.10f) {
                    crossedThresholdHaptic = false
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) return false
                isDragging = false
                animateScaleTo(1f, 140L)

                val dist = hypot(dragX, dragY)
                val progress = (dist / travel).coerceIn(0f, 1f)

                if (event.actionMasked == MotionEvent.ACTION_UP && progress >= triggerThreshold) {
                    hasTriggered = true
                    val safeDist = dist.coerceAtLeast(1f)
                    val targetX = (dragX / safeDist) * travel
                    val targetY = (dragY / safeDist) * travel
                    animateDragTo(targetX, targetY, 100L) {
                        onSnoozeTriggered?.invoke()
                    }
                } else {
                    animateDragTo(0f, 0f, 240L, null)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun animateScaleTo(target: Float, durationMs: Long) {
        scaleAnimator?.cancel()
        scaleAnimator = ValueAnimator.ofFloat(pressScale, target).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { anim ->
                pressScale = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun animateDragTo(targetX: Float, targetY: Float, durationMs: Long, onEnd: (() -> Unit)?) {
        snapAnimator?.cancel()
        val startX = dragX
        val startY = dragY
        snapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator(2.3f)
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                dragX = startX + (targetX - startX) * f
                dragY = startY + (targetY - startY) * f
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    onEnd?.invoke()
                }
            })
            start()
        }
    }
}