package com.aditya.Voxa

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Locale

class SoothePlayerSheet(
    private val context: Context,
    private val engine: SoothePlayerEngine,
    private val onPrevTrack: () -> Unit,
    private val onNextTrack: () -> Unit,
    private val onSleepTimerClick: () -> Unit
) {
    private var dialog: Dialog? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isUserSeeking = false

    private var glyphView: TextView? = null
    private var titleView: TextView? = null
    private var subtitleView: TextView? = null
    private var seekBar: SeekBar? = null
    private var elapsedText: TextView? = null
    private var totalText: TextView? = null
    private var playPauseBtn: TextView? = null
    private var loopBtn: TextView? = null
    private var sleepBtn: TextView? = null

    private val progressTicker = object : Runnable {
        override fun run() {
            if (dialog?.isShowing != true) return
            syncUi()
            handler.postDelayed(this, 250L)
        }
    }

    private fun c(resId: Int): Int = ContextCompat.getColor(context, resId)

    private fun pillDrawable(fill: Int, stroke: Int, radiusDp: Float, strokeDp: Float = 1f): GradientDrawable {
        val dp = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * dp
            setColor(fill)
            if (strokeDp > 0f) setStroke((strokeDp * dp).toInt().coerceAtLeast(1), stroke)
        }
    }

    fun show() {
        if (dialog?.isShowing == true) {
            syncUi()
            return
        }

        val dp = context.resources.displayMetrics.density
        val accent = ThemePrefs.getAccentColor(context)
        val onAccent = ThemePrefs.getOnAccentColor(context)
        val accentText = ThemePrefs.getAccentTextColor(context)
        val bg = c(R.color.voxa_bg)
        val card = c(R.color.voxa_card)
        val surface = c(R.color.voxa_surface)
        val border = c(R.color.voxa_border)
        val primary = c(R.color.voxa_text_primary)
        val secondary = c(R.color.voxa_text_secondary)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = pillDrawable(bg, border, 26f, 1.2f)
            setPadding((22 * dp).toInt(), (18 * dp).toInt(), (22 * dp).toInt(), (24 * dp).toInt())
        }

        // Top Bar: Minimize + "NOW PLAYING"
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val closeBtn = TextView(context).apply {
            text = "⌄"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(primary)
            background = pillDrawable(card, border, 22f)
            layoutParams = LinearLayout.LayoutParams((44 * dp).toInt(), (44 * dp).toInt())
            setOnClickListener { dialog?.dismiss() }
        }

        val headerTitle = TextView(context).apply {
            text = "NOW PLAYING"
            textSize = 11f
            letterSpacing = 0.16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(accentText)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val spacerRight = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams((44 * dp).toInt(), (44 * dp).toInt())
        }

        topRow.addView(closeBtn)
        topRow.addView(headerTitle)
        topRow.addView(spacerRight)
        root.addView(topRow)

        // Large Album / Track Artwork Card
        val artBox = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 28f * dp
                setColor(card)
                setStroke((1.5f * dp).toInt(), accent)
            }
            layoutParams = LinearLayout.LayoutParams((210 * dp).toInt(), (210 * dp).toInt()).apply {
                topMargin = (22 * dp).toInt()
            }
        }

        val glyph = TextView(context).apply {
            text = "♪"
            textSize = 68f
            gravity = Gravity.CENTER
            setTextColor(accentText)
        }
        glyphView = glyph
        artBox.addView(glyph)
        root.addView(artBox)

        // Track Title & Subtitle
        val titleTv = TextView(context).apply {
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 2
            setTextColor(primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (20 * dp).toInt()
            }
        }
        titleView = titleTv
        root.addView(titleTv)

        val subTv = TextView(context).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(secondary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4 * dp).toInt()
            }
        }
        subtitleView = subTv
        root.addView(subTv)

        // Interactive SeekBar
        val sb = SeekBar(context).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(border)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (22 * dp).toInt()
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val dur = engine.getDurationMs().coerceAtLeast(1L)
                        val previewMs = (dur * progress) / 1000L
                        elapsedText?.text = formatTime(previewMs)
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = false
                    val dur = engine.getDurationMs().coerceAtLeast(1L)
                    val targetMs = (dur * (seekBar?.progress ?: 0)) / 1000L
                    engine.seekTo(targetMs)
                    syncUi()
                }
            })
        }
        seekBar = sb
        root.addView(sb)

        // Timestamps Row (00:42 -------- 04:00)
        val timeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4 * dp).toInt()
            }
        }
        val elapsedTv = TextView(context).apply {
            text = "00:00"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(secondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val totalTv = TextView(context).apply {
            text = "04:00"
            textSize = 12f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.END
            setTextColor(secondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        elapsedText = elapsedTv
        totalText = totalTv
        timeRow.addView(elapsedTv)
        timeRow.addView(totalTv)
        root.addView(timeRow)

        // Transport Controls: Prev | -10s | Play/Pause | +10s | Next
        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (18 * dp).toInt()
            }
        }

        fun smallCtrl(label: String, textSp: Float, action: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                textSize = textSp
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(primary)
                background = pillDrawable(card, border, 24f)
                layoutParams = LinearLayout.LayoutParams((48 * dp).toInt(), (48 * dp).toInt()).apply {
                    marginStart = (6 * dp).toInt()
                    marginEnd = (6 * dp).toInt()
                }
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    action()
                    syncUi()
                }
            }
        }

        val prevBtn = smallCtrl("⏮", 18f) { onPrevTrack() }
        val rewBtn = smallCtrl("-10", 12f) { engine.seekBy(-10_000L) }
        val playBtn = TextView(context).apply {
            text = "❚❚"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(onAccent)
            background = pillDrawable(accent, accent, 34f, 0f)
            layoutParams = LinearLayout.LayoutParams((68 * dp).toInt(), (68 * dp).toInt()).apply {
                marginStart = (10 * dp).toInt()
                marginEnd = (10 * dp).toInt()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                engine.togglePlayPause(context)
                syncUi()
            }
        }
        playPauseBtn = playBtn
        val fwdBtn = smallCtrl("+10", 12f) { engine.seekBy(10_000L) }
        val nextBtn = smallCtrl("⏭", 18f) { onNextTrack() }

        controlsRow.addView(prevBtn)
        controlsRow.addView(rewBtn)
        controlsRow.addView(playBtn)
        controlsRow.addView(fwdBtn)
        controlsRow.addView(nextBtn)
        root.addView(controlsRow)

        // Utility Row: Loop Toggle + Sleep Timer
        val utilRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (20 * dp).toInt()
            }
        }

        val lpBtn = TextView(context).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = (10 * dp).toInt()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                engine.isLooping = !engine.isLooping
                syncUi()
            }
        }
        loopBtn = lpBtn

        val slpBtn = TextView(context).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(primary)
            background = pillDrawable(surface, border, 18f)
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onSleepTimerClick()
            }
        }
        sleepBtn = slpBtn

        utilRow.addView(lpBtn)
        utilRow.addView(slpBtn)
        root.addView(utilRow)

        val d = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(
                (context.resources.displayMetrics.widthPixels * 0.94f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnDismissListener {
                handler.removeCallbacks(progressTicker)
            }
        }
        dialog = d
        d.show()
        syncUi()
        handler.removeCallbacks(progressTicker)
        handler.post(progressTicker)
    }

    fun syncUi() {
        val track = engine.currentTrack ?: return
        val accent = ThemePrefs.getAccentColor(context)
        val onAccent = ThemePrefs.getOnAccentColor(context)
        val surface = c(R.color.voxa_surface)
        val border = c(R.color.voxa_border)
        val secondary = c(R.color.voxa_text_secondary)

        glyphView?.text = track.iconGlyph
        titleView?.text = track.title
        subtitleView?.text = track.subtitle
        playPauseBtn?.text = if (engine.isPlaying) "❚❚" else "▶"

        val durMs = engine.getDurationMs().coerceAtLeast(1L)
        val posMs = engine.getCurrentPositionMs().coerceIn(0L, durMs)
        totalText?.text = formatTime(durMs)
        if (!isUserSeeking) {
            elapsedText?.text = formatTime(posMs)
            seekBar?.progress = ((posMs * 1000L) / durMs).toInt().coerceIn(0, 1000)
        }

        loopBtn?.apply {
            text = if (engine.isLooping) "↻ Loop: ON" else "↻ Loop: OFF"
            background = pillDrawable(
                fill = if (engine.isLooping) accent else surface,
                stroke = if (engine.isLooping) accent else border,
                radiusDp = 18f
            )
            setTextColor(if (engine.isLooping) onAccent else secondary)
        }

        val remMins = engine.remainingSleepMinutes()
        sleepBtn?.text = if (remMins > 0) "⏱ Sleep: ${remMins}m" else "⏱ Sleep Timer"
    }

    fun dismiss() {
        handler.removeCallbacks(progressTicker)
        dialog?.dismiss()
        dialog = null
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}