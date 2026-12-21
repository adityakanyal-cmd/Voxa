package com.aditya.Voxa

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class SettingsActivity : AppCompatActivity() {

    private lateinit var backBtn: TextView
    private lateinit var savedPhraseText: TextView
    private lateinit var recordPhraseBtn: Button
    private lateinit var managePhrasesBtn: Button
    private lateinit var ringtoneBtn: Button
    private lateinit var snoozeInput: EditText
    private lateinit var snoozeModeBtn: Button
    private lateinit var roastModeBtn: Button
    private lateinit var roastDescText: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var stopRecordRunnable: Runnable? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastPartial: String = ""

    private val colorPine = 0xFF15574A.toInt()
    private val colorAmber = 0xFFB45309.toInt()
    private val colorMintReady = 0xFFB7E7CE.toInt()
    private val textLight = 0xFFEDF7F2.toInt()
    private val textDark = 0xFF070C0B.toInt()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission()
        if (!micGranted) {
            Toast.makeText(this, "Microphone permission is required to record phrases.", Toast.LENGTH_SHORT).show()
        }
    }

    private val systemRingtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val pickedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }

        if (pickedUri != null) {
            val title = try {
                RingtoneManager.getRingtone(this, pickedUri)?.getTitle(this).orEmpty()
            } catch (_: Exception) {
                ""
            }.ifBlank { "System Alarm Tone" }

            AlarmHelper.saveRingtone(this, pickedUri.toString(), title)
            updateRingtoneLabel()
            Toast.makeText(this, "Ringtone set: $title", Toast.LENGTH_SHORT).show()
        }
    }

    private val audioFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        }

        val fileName = resolveDisplayName(uri)
        AlarmHelper.saveRingtone(this, uri.toString(), fileName)
        updateRingtoneLabel()
        Toast.makeText(this, "Custom audio set: $fileName", Toast.LENGTH_SHORT).show()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        backBtn = findViewById(R.id.backBtn)
        savedPhraseText = findViewById(R.id.savedPhraseText)
        recordPhraseBtn = findViewById(R.id.recordPhraseBtn)
        managePhrasesBtn = findViewById(R.id.managePhrasesBtn)
        ringtoneBtn = findViewById(R.id.ringtoneBtn)
        snoozeInput = findViewById(R.id.snoozeInput)
        snoozeModeBtn = findViewById(R.id.snoozeModeBtn)
        roastModeBtn = findViewById(R.id.roastModeBtn)
        roastDescText = findViewById(R.id.roastDescText)

        backBtn.setOnClickListener { finish() }

        recordPhraseBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startPhraseRecording()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopPhraseRecording()
                    true
                }
                else -> false
            }
        }

        managePhrasesBtn.setOnClickListener { showManagePhrasesDialog() }
        ringtoneBtn.setOnClickListener { showRingtoneOptionsDialog() }

        snoozeModeBtn.setOnClickListener {
            val next = if (AlarmHelper.getSnoozeMode(this) == "slide") "tap" else "slide"
            AlarmHelper.saveSnoozeMode(this, next)
            updateSnoozeModeLabel()
        }

        roastModeBtn.setOnClickListener {
            val current = RoastHelper.getRoastLevel(this)
            val next = RoastHelper.nextRoastLevel(current)
            RoastHelper.saveRoastLevel(this, next)
            updateRoastUi()
        }

        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        if (AlarmService.isRinging) {
            startActivity(
                Intent(this, AlarmRingActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
            return
        }
        refreshUi()
    }

    override fun onPause() {
        BuiltInToneHelper.stopPreview()
        readAndSaveSnooze()
        super.onPause()
    }

    private fun refreshUi() {
        refreshPhraseUi()
        snoozeInput.setText(AlarmHelper.getSnoozeSeconds(this).toString())
        updateRingtoneLabel()
        updateSnoozeModeLabel()
        updateRoastUi()
    }

    private fun refreshPhraseUi() {
        val phrases = AlarmHelper.getPhrases(this)
        managePhrasesBtn.text = "Manage Phrase Pool (${phrases.size})"
        when {
            phrases.isEmpty() -> {
                savedPhraseText.text = "No phrases recorded yet"
                savedPhraseText.setTextColor(0xFF8FA9A0.toInt())
            }
            phrases.size == 1 -> {
                savedPhraseText.text = "\"${phrases[0]}\""
                savedPhraseText.setTextColor(0xFFEDF7F2.toInt())
            }
            else -> {
                savedPhraseText.text = "${phrases.size} rotating phrases • Latest: \"${phrases.last()}\""
                savedPhraseText.setTextColor(0xFFEDF7F2.toInt())
            }
        }
    }

    private fun updateRingtoneLabel() {
        ringtoneBtn.text = "Ringtone: ${AlarmHelper.getRingtoneName(this)}"
    }

    private fun updateSnoozeModeLabel() {
        val isSlide = AlarmHelper.getSnoozeMode(this) == "slide"
        snoozeModeBtn.text = if (isSlide) {
            "Snooze Style: SLIDE (Tap to switch)"
        } else {
            "Snooze Style: TAP (Tap to switch)"
        }
    }

    private fun updateRoastUi() {
        val level = RoastHelper.getRoastLevel(this)
        roastModeBtn.text = "Roast Level: ${RoastHelper.levelLabel(level)}"
        val (tint, desc) = when (level) {
            RoastHelper.LEVEL_BRUTAL -> 0xFF15574A.toInt() to
                    "Zero-mercy roasts, 15m check-ins & brutal daytime reality checks."
            RoastHelper.LEVEL_FRIENDLY -> 0xFF1A352E.toInt() to
                    "Supportive morning nudges and light daytime encouragement."
            RoastHelper.LEVEL_OFF -> 0xFF101D1A.toInt() to
                    "All roast notifications, check-ins, and bedtime nudges disabled."
            else -> 0xFF104036.toInt() to
                    "Playful taunts, 15m check-ins & sarcastic daytime reality checks."
        }
        roastModeBtn.backgroundTintList = ColorStateList.valueOf(tint)
        roastDescText.text = desc
    }

    private fun readAndSaveSnooze(): Int {
        val parsed = snoozeInput.text.toString().toIntOrNull() ?: 30
        val clamped = parsed.coerceIn(10, 60)
        snoozeInput.setText(clamped.toString())
        AlarmHelper.saveSnoozeSeconds(this, clamped)
        return clamped
    }

    private fun showRingtoneOptionsDialog() {
        BuiltInToneHelper.showTonePickerDialog(
            context = this,
            onOpenSystemPicker = { launchSystemRingtonePicker() },
            onOpenAudioFile = { audioFileLauncher.launch(arrayOf("audio/*")) },
            onToneSaved = { updateRingtoneLabel() }
        )
    }

    private fun launchSystemRingtonePicker() {
        val savedUri = AlarmHelper.getRingtoneUri(this)
        val existingUri = if (savedUri != null &&
            savedUri != AlarmHelper.SYSTEM_DEFAULT_URI &&
            !BuiltInToneHelper.isBuiltInUri(savedUri)
        ) {
            try {
                Uri.parse(savedUri)
            } catch (_: Exception) {
                null
            }
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }

        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alarm Tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        try {
            systemRingtoneLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "System ringtone picker unavailable — try Audio File.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Custom Audio"
    }

    private fun showManagePhrasesDialog() {
        val phrases = AlarmHelper.getPhrases(this)
        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()

        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (10 * dp).toInt(), pad, (8 * dp).toInt())
        }
        scroll.addView(container)

        val info = TextView(this).apply {
            text = if (phrases.size > 1) {
                "Each new alarm picks a random non-repeating phrase from this list:"
            } else {
                "Add 2+ phrases to rotate them automatically each morning:"
            }
            textSize = 13f
            setPadding(0, 0, 0, (10 * dp).toInt())
        }
        container.addView(info)

        val dialogHolder = arrayOfNulls<AlertDialog>(1)

        if (phrases.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No phrases saved yet."
                textSize = 14f
                setPadding(0, (6 * dp).toInt(), 0, (10 * dp).toInt())
            }
            container.addView(empty)
        } else {
            phrases.forEachIndexed { index, phrase ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
                }

                val label = TextView(this).apply {
                    text = "${index + 1}. \"$phrase\""
                    textSize = 15f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }

                val delBtn = TextView(this).apply {
                    text = "✕"
                    textSize = 16f
                    setTextColor(0xFFE5A97C.toInt())
                    setPadding((12 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
                    setOnClickListener {
                        AlarmHelper.removePhrase(this@SettingsActivity, index)
                        refreshPhraseUi()
                        dialogHolder[0]?.dismiss()
                        showManagePhrasesDialog()
                    }
                }

                row.addView(label)
                row.addView(delBtn)
                container.addView(row)
            }
        }

        val typeInput = EditText(this).apply {
            hint = "Or type a new phrase to add..."
            setSingleLine(true)
        }
        container.addView(typeInput)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Wake-Up Phrase Pool (${phrases.size})")
            .setView(scroll)
            .setPositiveButton("Add Typed") { _, _ ->
                val typed = typeInput.text.toString().trim()
                if (typed.isNotBlank()) {
                    val added = AlarmHelper.addPhrase(this, typed)
                    refreshPhraseUi()
                    Toast.makeText(
                        this,
                        if (added) "Phrase added to pool!" else "Phrase already in pool.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Done", null)
            .create()

        dialogHolder[0] = dialog
        dialog.show()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

    private fun startPhraseRecording() {
        if (!hasMicPermission()) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition service unavailable.", Toast.LENGTH_SHORT).show()
            return
        }

        stopRecordRunnable?.let { handler.removeCallbacks(it) }
        stopRecordRunnable = null
        lastPartial = ""

        setRecordBtnState("Opening mic... wait", colorAmber, textLight)
        savedPhraseText.text = "Wait for SPEAK NOW..."
        savedPhraseText.setTextColor(0xFFEDF7F2.toInt())

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    setRecordBtnState("SPEAK NOW! Release when done", colorMintReady, textDark)
                    savedPhraseText.text = "Listening..."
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
                        savedPhraseText.text = "\"$text\""
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .ifBlank { lastPartial }
                    finishPhraseSave(text)
                }

                override fun onError(error: Int) {
                    if (lastPartial.isNotBlank()) {
                        finishPhraseSave(lastPartial)
                    } else {
                        setRecordBtnState("Hold to Record & Add Phrase", colorPine, textLight)
                        refreshPhraseUi()
                        Toast.makeText(
                            this@SettingsActivity,
                            "Didn't catch that (code $error). Wait for SPEAK NOW!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun stopPhraseRecording() {
        setRecordBtnState("Saving...", colorPine, textLight)
        val runnable = Runnable {
            stopRecordRunnable = null
            if (!isFinishing && !isDestroyed) {
                speechRecognizer?.stopListening()
            }
        }
        stopRecordRunnable = runnable
        handler.postDelayed(runnable, 450)
    }

    private fun finishPhraseSave(text: String) {
        setRecordBtnState("Hold to Record & Add Phrase", colorPine, textLight)
        if (text.isNotBlank()) {
            val added = AlarmHelper.addPhrase(this, text)
            refreshPhraseUi()
            Toast.makeText(
                this,
                if (added) "Added to phrase pool!" else "Phrase already in pool.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            refreshPhraseUi()
        }
    }

    private fun setRecordBtnState(label: String, bgColor: Int, txtColor: Int) {
        recordPhraseBtn.text = label
        recordPhraseBtn.backgroundTintList = ColorStateList.valueOf(bgColor)
        recordPhraseBtn.setTextColor(txtColor)
    }

    override fun onDestroy() {
        BuiltInToneHelper.stopPreview()
        stopRecordRunnable?.let { handler.removeCallbacks(it) }
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}