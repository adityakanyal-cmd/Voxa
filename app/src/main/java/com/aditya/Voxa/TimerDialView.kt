package com.aditya.Voxa

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class TimerDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density

    private var remainingMs: Long = 0L
    private var totalMs: Long = 1L
    private var endWallMs: Long = 0L
    private var isRunning: Boolean = false
    private var isRinging: Boolean = false

    private val arcRect = RectF()
    private val endTimeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    private val outerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF0A1412.toInt()
    }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f * dp
        color = 0xFF172C27.toInt()
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.2f * dp
        strokeCap = Paint.Cap.ROUND
        color = 0xFF2E9E7E.toInt()
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val tipDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFB7E7CE.toInt()
    }

    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        color = 0xFFEDF7F2.toInt()
    }

    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.14f
    }

    private val endLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.08f
        color = 0xFF8FA9A0.toInt()
    }

    fun updateState(
        remaining: Long,
        total: Long,
        endAtWallMs: Long,
        running: Boolean,
        ringing: Boolean
    ) {
        remainingMs = remaining.coerceAtLeast(0L)
        totalMs = total.coerceAtLeast(1L)
        endWallMs = endAtWallMs
        isRunning = running
        isRinging = ringing
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val cx = width / 2f
        val cy = height / 2f
        val radius = (min(width, height) / 2f) - (10f * dp)
        if (radius <= 0f) return

        val isWarning = (isRunning || isRinging) && remainingMs <= 10_000L

        // 1. Matte pine dial face
        canvas.drawCircle(cx, cy, radius, outerFillPaint)

        // 2. 60 precision tick marks
        val tickOuter = radius - 6f * dp
        for (i in 0 until 60) {
            val isMajor = i % 5 == 0
            val tickLen = if (isMajor) 8f * dp else 4f * dp
            val angleRad = Math.toRadians((i * 6.0) - 90.0)
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()

            tickPaint.strokeWidth = if (isMajor) 1.8f * dp else 1.1f * dp
            tickPaint.color = if (isMajor) 0xFF284A40.toInt() else 0xFF172C27.toInt()

            canvas.drawLine(
                cx + (tickOuter - tickLen) * cosA,
                cy + (tickOuter - tickLen) * sinA,
                cx + tickOuter * cosA,
                cy + tickOuter * sinA,
                tickPaint
            )
        }

        // 3. Base track ring
        val ringR = radius - 18f * dp
        arcRect.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawCircle(cx, cy, ringR, trackPaint)

        // 4. Shrinking progress arc
        val fraction = (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        val sweepAngle = fraction * 360f

        progressPaint.color = when {
            isRinging -> 0xFFE5C185.toInt()
            isWarning -> 0xFFE5C185.toInt()
            else -> 0xFF2E9E7E.toInt()
        }
        tipDotPaint.color = if (isWarning || isRinging) 0xFFFFE4B5.toInt() else 0xFFB7E7CE.toInt()

        if (isRinging) {
            canvas.drawCircle(cx, cy, ringR, progressPaint)
        } else if (sweepAngle > 0.2f) {
            canvas.drawArc(arcRect, -90f, sweepAngle, false, progressPaint)
            val tipRad = ((-90f + sweepAngle) * PI / 180.0)
            val tipX = cx + ringR * cos(tipRad).toFloat()
            val tipY = cy + ringR * sin(tipRad).toFloat()
            canvas.drawCircle(tipX, tipY, 4.4f * dp, tipDotPaint)
        }

        // 5. Status label above time
        statusPaint.textSize = (radius * 0.095f).coerceIn(10f * dp, 13f * dp)
        statusPaint.color = when {
            isRinging -> 0xFFE5C185.toInt()
            isWarning -> 0xFFE5C185.toInt()
            isRunning -> 0xFF2E9E7E.toInt()
            else -> 0xFFB7E7CE.toInt()
        }
        val statusText = when {
            isRinging -> "TIME'S UP"
            isRunning -> "COUNTING DOWN"
            else -> "PAUSED"
        }
        canvas.drawText(statusText, cx, cy - radius * 0.34f, statusPaint)

        // 6. Main countdown text (round up partial seconds while ticking so 00:00 hits cleanly)
        val displaySecs = if (remainingMs == 0L) 0L else (remainingMs + 999L) / 1000L
        val hours = displaySecs / 3600L
        val mins = (displaySecs % 3600L) / 60L
        val secs = displaySecs % 60L

        val timeStr = if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }

        timePaint.textSize = if (hours > 0L) radius * 0.25f else radius * 0.36f
        timePaint.color = if (isRinging) 0xFFE5C185.toInt() else 0xFFEDF7F2.toInt()
        val baseline = cy + radius * 0.03f - (timePaint.descent() + timePaint.ascent()) / 2f
        canvas.drawText(timeStr, cx, baseline, timePaint)

        // 7. Bottom target end time
        endLabelPaint.textSize = (radius * 0.10f).coerceIn(10f * dp, 13f * dp)
        val bottomText = when {
            isRinging -> "TAP STOP TO SILENCE"
            isRunning && endWallMs > 0L -> "ENDS  ${endTimeFormat.format(Date(endWallMs))}"
            else -> "TAP RESUME OR +1:00"
        }
        canvas.drawText(bottomText, cx, cy + radius * 0.40f, endLabelPaint)
    }
}