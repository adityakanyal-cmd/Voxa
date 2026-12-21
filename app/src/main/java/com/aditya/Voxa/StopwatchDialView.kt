package com.aditya.Voxa

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class StopwatchDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density

    private var elapsedMs: Long = 0L
    private var currentLapMs: Long = 0L
    private var showLap: Boolean = false
    private var isRunning: Boolean = false

    private val arcRect = RectF()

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
        strokeWidth = 3.8f * dp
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

    private val mainTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        color = 0xFFEDF7F2.toInt()
    }

    private val centisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        color = 0xFFB7E7CE.toInt()
    }

    private val lapTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        color = 0xFF8FA9A0.toInt()
    }

    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.14f
    }

    fun updateState(elapsed: Long, lapElapsed: Long, hasLaps: Boolean, running: Boolean) {
        elapsedMs = elapsed.coerceAtLeast(0L)
        currentLapMs = lapElapsed.coerceAtLeast(0L)
        showLap = hasLaps
        isRunning = running
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val cx = width / 2f
        val cy = height / 2f
        val radius = (min(width, height) / 2f) - (10f * dp)
        if (radius <= 0f) return

        // 1. Subtle matte dial face
        canvas.drawCircle(cx, cy, radius, outerFillPaint)

        // 2. 60 Precision industrial tick marks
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

        // 4. 60-second sweep arc + luminous mint tip dot
        val sweepFraction = (elapsedMs % 60_000L) / 60_000f
        val sweepAngle = sweepFraction * 360f
        if (elapsedMs > 0L) {
            canvas.drawArc(arcRect, -90f, sweepAngle, false, progressPaint)
            val tipRad = ((-90f + sweepAngle) * PI / 180.0)
            val tipX = cx + ringR * cos(tipRad).toFloat()
            val tipY = cy + ringR * sin(tipRad).toFloat()
            canvas.drawCircle(tipX, tipY, 4.2f * dp, tipDotPaint)
        }

        // 5. Status pill label above time
        statusPaint.textSize = (radius * 0.095f).coerceIn(10f * dp, 13f * dp)
        statusPaint.color = when {
            isRunning -> 0xFF2E9E7E.toInt()
            elapsedMs > 0L -> 0xFFB7E7CE.toInt()
            else -> 0xFF546B63.toInt()
        }
        val statusLabel = when {
            isRunning -> "RUNNING"
            elapsedMs > 0L -> "PAUSED"
            else -> "READY"
        }
        canvas.drawText(statusLabel, cx, cy - radius * 0.34f, statusPaint)

        // 6. Main tabular readout + centiseconds
        val totalSecs = elapsedMs / 1000L
        val hours = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        val centis = (elapsedMs % 1000L) / 10L

        val mainStr = if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
        val centiStr = String.format(Locale.US, ".%02d", centis)

        mainTimePaint.textSize = if (hours > 0L) radius * 0.27f else radius * 0.35f
        val mainBaseline = cy + (if (showLap) -radius * 0.02f else radius * 0.05f) -
                (mainTimePaint.descent() + mainTimePaint.ascent()) / 2f
        canvas.drawText(mainStr, cx, mainBaseline, mainTimePaint)

        centisPaint.textSize = radius * 0.20f
        val centiY = mainBaseline + radius * 0.22f
        canvas.drawText(centiStr, cx, centiY, centisPaint)

        // 7. Live current-lap readout when laps exist
        if (showLap) {
            lapTextPaint.textSize = (radius * 0.115f).coerceIn(11f * dp, 14f * dp)
            val lapStr = "LAP  ${formatCompact(currentLapMs)}"
            canvas.drawText(lapStr, cx, cy + radius * 0.46f, lapTextPaint)
        }
    }

    private fun formatCompact(ms: Long): String {
        val totalSecs = ms / 1000L
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        val centis = (ms % 1000L) / 10L
        return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis)
    }
}