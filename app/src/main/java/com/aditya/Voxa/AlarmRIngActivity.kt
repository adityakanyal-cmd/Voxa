package com.aditya.Voxa

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputFilter
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

class AlarmRingActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var isVisible: Boolean = false
    }

    private lateinit var targetPhraseText: TextView
    private lateinit var liveTranscriptText: TextView
    private lateinit var holdSpeakBtn: Button
    private lateinit var snoozeSlideView: SlideToSnoozeView
    private lateinit var snoozeHintText: TextView
    private lateinit var feedbackText: TextView
    private lateinit var emergencyOverrideBtn: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var startListenRunnable: Runnable? = null
    private var stopListenRunnable: Runnable? = null
    private var overrideTimeoutRunnable: Runnable? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var overrideDialog: AlertDialog? = null

    private var ringStartMs: Long = 0L
    private var lastPartial: String = ""
    private var isHolding = false
    private var isListeningActive = false
    private var overrideQuietUsed = false
    private var snoozeTriggered = false
    private var savedPhrase = ""
    private var snoozeSeconds = 30
    private var snoozeMode = "tap"

    private val matchThreshold = 0.72

    private val colorPine = 0xFF15574A.toInt()
    private val colorAmber = 0xFFB45309.toInt()
    private val colorMintReady = 0xFFB7E7CE.toInt()
    private val colorChecking = 0xFF1D3B34.toInt()
    private val textLight = 0xFFEDF7F2.toInt()
    private val textDark = 0xFF070C0B.toInt()

    private val volumeKeyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != "android.media.VOLUME_CHANGED_ACTION") return
            if (!isVisible || isHolding || snoozeTriggered) return
            if (System.currentTimeMillis() - AlarmService.lastAutoVolumeSetMs < 500L) return

            val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
            if (streamType == AudioManager.STREAM_ALARM || streamType == AudioManager.STREAM_RING) {
                triggerSnooze()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ringStartMs = System.currentTimeMillis()
        volumeControlStream = AudioManager.STREAM_ALARM

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        enableEdgeToEdge()
        setContentView(R.layout.activity_alarm_ring)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.ringRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                feedbackText.text = "Speak your phrase or use Micro-Snooze."
            }
        })

        targetPhraseText = findViewById(R.id.targetPhraseText)
        liveTranscriptText = findViewById(R.id.liveTranscriptText)
        holdSpeakBtn = findViewById(R.id.holdSpeakBtn)
        snoozeSlideView = findViewById(R.id.snoozeSlideView)
        snoozeHintText = findViewById(R.id.snoozeHintText)
        feedbackText = findViewById(R.id.feedbackText)
        emergencyOverrideBtn = findViewById(R.id.emergencyOverrideBtn)

        savedPhrase = AlarmHelper.getActiveRingPhrase(this)
        snoozeSeconds = AlarmHelper.getSnoozeSeconds(this)
        snoozeMode = AlarmHelper.getSnoozeMode(this)

        targetPhraseText.text = "\"$savedPhrase\""
        feedbackText.text = "Hold until SPEAK NOW glows, then speak normally."
        updateSnoozeUi()

        holdSpeakBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    onHoldStart()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    onHoldRelease()
                    true
                }
                else -> false
            }
        }

        snoozeSlideView.onSnoozeTriggered = {
            triggerSnooze()
        }

        emergencyOverrideBtn.setOnClickListener {
            showEmergencyOverrideDialog()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    triggerSnooze()
                }
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun triggerSnooze() {
        if (snoozeTriggered) return
        val remaining = AlarmHelper.MAX_SNOOZES - AlarmHelper.getSnoozeCount(this)
        if (remaining <= 0) {
            snoozeSlideView.resetSlider()
            updateSnoozeUi()
            feedbackText.text = "No snoozes left! Speak your phrase to stop."
            return
        }

        snoozeTriggered = true
        cancelPendingRunnables()
        AlarmHelper.incrementSnoozeCount(this)
        sendServiceAction(AlarmService.ACTION_STOP)
        AlarmHelper.scheduleAlarmInSeconds(this, snoozeSeconds, resetSnoozes = false)
        Toast.makeText(
            this,
            "Snoozed for ${snoozeSeconds}s (${remaining - 1} left)",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        snoozeTriggered = false
        snoozeMode = AlarmHelper.getSnoozeMode(this)
        updateSnoozeUi()

        ContextCompat.registerReceiver(
            this,
            volumeKeyReceiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onPause() {
        isVisible = false
        try {
            unregisterReceiver(volumeKeyReceiver)
        } catch (_: Exception) {
        }
        super.onPause()
    }

    private fun updateSnoozeUi() {
        val remaining = (AlarmHelper.MAX_SNOOZES - AlarmHelper.getSnoozeCount(this)).coerceAtLeast(0)
        val isSlide = snoozeMode == "slide"

        snoozeSlideView.setSnoozeState(snoozeSeconds, remaining, slideMode = isSlide)
        snoozeHintText.text = when {
            remaining <= 0 -> "No snoozes left — speak your phrase to stop"
            isSlide -> "Drag circle in any direction or press Volume • $remaining left"
            else -> "Tap circle or press Volume • $remaining left"
        }
    }

    private fun showEmergencyOverrideDialog() {
        if (overrideDialog?.isShowing == true) return

        val challenge = AlarmHelper.generateEmergencyChallenge()
        var dismissedByOverride = false

        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }

        val infoLabel = TextView(this).apply {
            text = if (!overrideQuietUsed) {
                "Alarm paused for 25s. Type this exact line (no copy-paste):"
            } else {
                "Type this exact line to stop the alarm (no copy-paste):"
            }
            textSize = 14f
        }

        val challengeView = TextView(this).apply {
            text = challenge
            textSize = 17f
            setPadding(0, (10 * dp).toInt(), 0, (12 * dp).toInt())
        }

        val input = EditText(this).apply {
            hint = "Type exact text here..."
            isLongClickable = false
            setTextIsSelectable(false)
            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                    InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            filters = arrayOf(
                InputFilter { _, start, end, _, _, _ ->
                    if (end - start > 2) "" else null
                }
            )
        }

        container.addView(infoLabel)
        container.addView(challengeView)
        container.addView(input)

        if (!overrideQuietUsed) {
            overrideQuietUsed = true
            sendServiceAction(AlarmService.ACTION_PAUSE_SOUND)
            val timeout = Runnable {
                overrideTimeoutRunnable = null
                if (!dismissedByOverride && !isFinishing && !isDestroyed) {
                    sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
                    infoLabel.text = "25s quiet window ended! Finish typing to stop:"
                }
            }
            overrideTimeoutRunnable = timeout
            handler.postDelayed(timeout, 25_000L)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Quiet Emergency Override")
            .setView(container)
            .setPositiveButton("Unlock", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val typed = input.text.toString().trim()
                if (typed.equals(challenge, ignoreCase = true)) {
                    dismissedByOverride = true
                    dialog.dismiss()
                    dismissAlarm("Alarm dismissed via Emergency Override", usedOverride = true)
                } else {
                    input.error = "Doesn't match yet — check spelling and the 3-digit code"
                }
            }
        }

        dialog.setOnDismissListener {
            overrideTimeoutRunnable?.let { handler.removeCallbacks(it) }
            overrideTimeoutRunnable = null
            overrideDialog = null
            if (!dismissedByOverride && !isFinishing && !isDestroyed) {
                sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
            }
        }

        overrideDialog = dialog
        dialog.show()
    }

    private fun dismissAlarm(message: String, usedOverride: Boolean = false) {
        cancelPendingRunnables()
        val snoozesUsed = AlarmHelper.getSnoozeCount(this)
        val dismissSec = ((System.currentTimeMillis() - ringStartMs) / 1000L).toInt().coerceAtLeast(1)

        StatsHelper.recordWakeUp(
            context = this,
            snoozesUsed = snoozesUsed,
            dismissSeconds = dismissSec,
            usedOverride = usedOverride
        )

        AlarmHelper.resetSnoozeCount(this)
        AlarmHelper.clearAlarmTime(this)
        AlarmHelper.clearActiveRingPhrase(this)
        RoastHelper.onAlarmDismissed(this, snoozesUsed)
        sendServiceAction(AlarmService.ACTION_STOP)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun onHoldStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            feedbackText.text = "Mic permission missing — grant it in app settings."
            return
        }

        cancelPendingRunnables()
        isHolding = true
        isListeningActive = false
        lastPartial = ""

        sendServiceAction(AlarmService.ACTION_PAUSE_SOUND)
        setHoldButtonState("OPENING MIC... WAIT", colorAmber, textLight)
        liveTranscriptText.text = "Wait for SPEAK NOW..."

        val runnable = Runnable {
            if (isHolding && !isFinishing && !isDestroyed) {
                beginSpeechRecognition()
            }
        }
        startListenRunnable = runnable
        handler.postDelayed(runnable, 120)
    }

    private fun onHoldRelease() {
        isHolding = false
        startListenRunnable?.let { handler.removeCallbacks(it) }
        startListenRunnable = null

        if (!isListeningActive || speechRecognizer == null) {
            resetHoldButton()
            feedbackText.text = "Hold until SPEAK NOW glows, then speak."
            sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
            return
        }

        setHoldButtonState("CHECKING...", colorChecking, textLight)

        val stopRunnable = Runnable {
            stopListenRunnable = null
            if (!isFinishing && !isDestroyed) {
                speechRecognizer?.stopListening()
            }
        }
        stopListenRunnable = stopRunnable
        handler.postDelayed(stopRunnable, 500)
    }

    private fun beginSpeechRecognition() {
        startListenRunnable = null
        isListeningActive = true
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    buzzMicReady()
                    setHoldButtonState("SPEAK NOW!", colorMintReady, textDark)
                    liveTranscriptText.text = "Listening..."
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (text.isNotBlank()) {
                        lastPartial = text
                        liveTranscriptText.text = "Hearing: \"$text\""
                    }
                }

                override fun onResults(results: Bundle?) {
                    cancelPendingRunnables()
                    isListeningActive = false
                    val candidates = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                        .toMutableList()
                    if (lastPartial.isNotBlank() && lastPartial !in candidates) {
                        candidates.add(lastPartial)
                    }
                    evaluateCandidates(candidates)
                }

                override fun onError(error: Int) {
                    cancelPendingRunnables()
                    isListeningActive = false
                    if (lastPartial.isNotBlank()) {
                        evaluateCandidates(listOf(lastPartial))
                    } else {
                        resetHoldButton()
                        feedbackText.text = "Didn't catch that (code $error). Wait for SPEAK NOW!"
                        sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun evaluateCandidates(candidates: List<String>) {
        resetHoldButton()
        if (candidates.isEmpty()) {
            feedbackText.text = "No speech detected. Hold until SPEAK NOW, then speak clearly."
            sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
            return
        }

        val (bestText, bestScore) = AlarmHelper.bestMatch(candidates, savedPhrase)
        val pct = (bestScore * 100).roundToInt()

        if (bestScore >= matchThreshold) {
            dismissAlarm("Alarm dismissed! ($pct% match)", usedOverride = false)
        } else {
            feedbackText.text = "Only $pct% match. Heard: \"$bestText\". Try again!"
            sendServiceAction(AlarmService.ACTION_RESUME_SOUND)
        }
    }

    private fun setHoldButtonState(label: String, bgColor: Int, txtColor: Int) {
        holdSpeakBtn.text = label
        holdSpeakBtn.backgroundTintList = ColorStateList.valueOf(bgColor)
        holdSpeakBtn.setTextColor(txtColor)
    }

    private fun resetHoldButton() {
        setHoldButtonState("HOLD TO SPEAK", colorPine, textLight)
    }

    private fun buzzMicReady() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vib.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun cancelPendingRunnables() {
        startListenRunnable?.let { handler.removeCallbacks(it) }
        startListenRunnable = null
        stopListenRunnable?.let { handler.removeCallbacks(it) }
        stopListenRunnable = null
        overrideTimeoutRunnable?.let { handler.removeCallbacks(it) }
        overrideTimeoutRunnable = null
    }

    private fun sendServiceAction(action: String) {
        val intent = Intent(this, AlarmService::class.java).apply { this.action = action }
        startService(intent)
    }

    override fun onDestroy() {
        isVisible = false
        overrideDialog?.dismiss()
        overrideDialog = null
        cancelPendingRunnables()
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}