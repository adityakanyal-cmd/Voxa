package com.aditya.Voxa

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class SettingsActivity : AppCompatActivity() {

    private lateinit var backBtn: TextView
    private lateinit var alarmsSectionLabel: TextView
    private lateinit var voiceSectionLabel: TextView
    private lateinit var appearanceSectionLabel: TextView
    private lateinit var otherSectionLabel: TextView

    // Alarms Group
    private lateinit var ringDurationRow: LinearLayout
    private lateinit var ringDurationValue: TextView
    private lateinit var stopWithRow: LinearLayout
    private lateinit var stopWithValue: TextView
    private lateinit var soundRow: LinearLayout
    private lateinit var soundValue: TextView
    private lateinit var snoozeDurationRow: LinearLayout
    private lateinit var snoozeDurationValue: TextView
    private lateinit var gradualVolumeRow: LinearLayout
    private lateinit var gradualVolumeSwitch: SwitchCompat

    // Voice-Lock & Roasts Group
    private lateinit var savedPhraseText: TextView
    private lateinit var recordPhraseBtn: Button
    private lateinit var managePhrasesRow: LinearLayout
    private lateinit var managePhrasesCount: TextView
    private lateinit var roastRow: LinearLayout
    private lateinit var roastLevelValue: TextView
    private lateinit var roastDescText: TextView

    // Appearance Group
    private lateinit var themeDarkBtn: Button
    private lateinit var themeLightBtn: Button
    private lateinit var themeSystemBtn: Button
    private lateinit var accentSwatchesRow: LinearLayout
    private lateinit var customColorPickerBtn: Button
    private lateinit var resetColorBtn: Button

    // Other & About Group
    private lateinit var dateTimeRow: LinearLayout
    private lateinit var dateTimeSub: TextView
    private lateinit var versionValue: TextView
    private lateinit var aboutVoxaRow: LinearLayout
    private lateinit var privacyRow: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private var stopRecordRunnable: Runnable? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastPartial: String = ""

    private fun c(resId: Int): Int = ContextCompat.getColor(this, resId)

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
            updateAlarmRowsUi()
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
        updateAlarmRowsUi()
        Toast.makeText(this, "Custom audio set: $fileName", Toast.LENGTH_SHORT).show()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePrefs.applySavedTheme(this)
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !ThemePrefs.isDarkMode(this@SettingsActivity)
            isAppearanceLightNavigationBars = !ThemePrefs.isDarkMode(this@SettingsActivity)
        }

        val root = findViewById<View>(R.id.settingsRoot)
        val baseL = root.paddingLeft
        val baseT = root.paddingTop
        val baseR = root.paddingRight
        val baseB = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                baseL + systemBars.left,
                baseT + systemBars.top,
                baseR + systemBars.right,
                baseB + systemBars.bottom
            )
            insets
        }

        // Bind Views
        backBtn = findViewById(R.id.backBtn)
        alarmsSectionLabel = findViewById(R.id.alarmsSectionLabel)
        voiceSectionLabel = findViewById(R.id.voiceSectionLabel)
        appearanceSectionLabel = findViewById(R.id.appearanceSectionLabel)
        otherSectionLabel = findViewById(R.id.otherSectionLabel)

        ringDurationRow = findViewById(R.id.ringDurationRow)
        ringDurationValue = findViewById(R.id.ringDurationValue)
        stopWithRow = findViewById(R.id.stopWithRow)
        stopWithValue = findViewById(R.id.stopWithValue)
        soundRow = findViewById(R.id.soundRow)
        soundValue = findViewById(R.id.soundValue)
        snoozeDurationRow = findViewById(R.id.snoozeDurationRow)
        snoozeDurationValue = findViewById(R.id.snoozeDurationValue)
        gradualVolumeRow = findViewById(R.id.gradualVolumeRow)
        gradualVolumeSwitch = findViewById(R.id.gradualVolumeSwitch)

        savedPhraseText = findViewById(R.id.savedPhraseText)
        recordPhraseBtn = findViewById(R.id.recordPhraseBtn)
        managePhrasesRow = findViewById(R.id.managePhrasesRow)
        managePhrasesCount = findViewById(R.id.managePhrasesCount)
        roastRow = findViewById(R.id.roastRow)
        roastLevelValue = findViewById(R.id.roastLevelValue)
        roastDescText = findViewById(R.id.roastDescText)

        themeDarkBtn = findViewById(R.id.themeDarkBtn)
        themeLightBtn = findViewById(R.id.themeLightBtn)
        themeSystemBtn = findViewById(R.id.themeSystemBtn)
        accentSwatchesRow = findViewById(R.id.accentSwatchesRow)
        customColorPickerBtn = findViewById(R.id.customColorPickerBtn)
        resetColorBtn = findViewById(R.id.resetColorBtn)

        dateTimeRow = findViewById(R.id.dateTimeRow)
        dateTimeSub = findViewById(R.id.dateTimeSub)
        versionValue = findViewById(R.id.versionValue)
        aboutVoxaRow = findViewById(R.id.aboutVoxaRow)
        privacyRow = findViewById(R.id.privacyRow)

        // Click Listeners
        backBtn.setOnClickListener { finish() }

        ringDurationRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showRingDurationDialog()
        }

        stopWithRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showStopAlarmWithDialog()
        }

        soundRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showRingtoneOptionsDialog()
        }

        snoozeDurationRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showSnoozeDurationDialog()
        }

        gradualVolumeRow.setOnClickListener {
            gradualVolumeSwitch.isChecked = !gradualVolumeSwitch.isChecked
        }
        gradualVolumeSwitch.setOnCheckedChangeListener { _, isChecked ->
            AlarmHelper.saveGradualVolume(this, isChecked)
        }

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

        managePhrasesRow.setOnClickListener { showManagePhrasesDialog() }

        roastRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val current = RoastHelper.getRoastLevel(this)
            val next = RoastHelper.nextRoastLevel(current)
            RoastHelper.saveRoastLevel(this, next)
            updateRoastUi()
        }

        themeDarkBtn.setOnClickListener {
            ThemePrefs.setThemeMode(this, ThemePrefs.MODE_DARK)
            updateThemeButtons()
        }
        themeLightBtn.setOnClickListener {
            ThemePrefs.setThemeMode(this, ThemePrefs.MODE_LIGHT)
            updateThemeButtons()
        }
        themeSystemBtn.setOnClickListener {
            ThemePrefs.setThemeMode(this, ThemePrefs.MODE_SYSTEM)
            updateThemeButtons()
        }

        customColorPickerBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showCustomColorPickerDialog()
        }

        resetColorBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            ThemePrefs.resetAccentColor(this)
            applyCustomAccentUi()
            Toast.makeText(this, "Reset to default Acid-Lime color", Toast.LENGTH_SHORT).show()
        }

        dateTimeRow.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showDateAndTimeDialog()
        }

        aboutVoxaRow.setOnClickListener { showAboutDialog() }
        privacyRow.setOnClickListener { showPrivacyDialog() }

        populateVersionText()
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
        super.onPause()
    }

    private fun populateVersionText() {
        try {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            versionValue.text = "${pInfo.versionName} (build $code)"
        } catch (_: Exception) {
            versionValue.text = "1.1"
        }
    }

    private fun refreshUi() {
        applyCustomAccentUi()
        updateAlarmRowsUi()
        refreshPhraseUi()
        updateRoastUi()
        updateDateTimeSubtitle()
    }

    private fun applyCustomAccentUi() {
        val accent = ThemePrefs.getAccentColor(this)
        val onAccent = ThemePrefs.getOnAccentColor(this)
        val accentText = ThemePrefs.getAccentTextColor(this)

        alarmsSectionLabel.setTextColor(accentText)
        voiceSectionLabel.setTextColor(accentText)
        appearanceSectionLabel.setTextColor(accentText)
        otherSectionLabel.setTextColor(accentText)
        roastLevelValue.setTextColor(accentText)

        recordPhraseBtn.backgroundTintList = ColorStateList.valueOf(accent)
        recordPhraseBtn.setTextColor(onAccent)

        val thumbStates = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )
        val isDark = ThemePrefs.isDarkMode(this)
        val thumbColors = if (isDark) {
            intArrayOf(onAccent, c(R.color.voxa_text_secondary))
        } else {
            intArrayOf(accent, c(R.color.voxa_card))
        }
        val trackColors = if (isDark) {
            intArrayOf(accent, c(R.color.voxa_border))
        } else {
            intArrayOf(c(R.color.voxa_text_primary), c(R.color.voxa_border))
        }
        gradualVolumeSwitch.thumbTintList = ColorStateList(thumbStates, thumbColors)
        gradualVolumeSwitch.trackTintList = ColorStateList(thumbStates, trackColors)

        updateThemeButtons()
        renderAccentSwatches()
    }

    private fun updateAlarmRowsUi() {
        val ringMins = AlarmHelper.getRingDurationMinutes(this)
        ringDurationValue.text = "${AlarmHelper.ringDurationLabel(ringMins)}  ⌄"

        val isGesture = AlarmHelper.getSnoozeMode(this) == "slide"
        stopWithValue.text = if (isGesture) "Gesture  ›" else "Button  ›"

        val tone = AlarmHelper.getRingtoneName(this).substringBefore(" (")
        soundValue.text = "$tone  ›"

        val snoozeSec = AlarmHelper.getSnoozeSeconds(this)
        snoozeDurationValue.text = "$snoozeSec seconds  ⌄"

        gradualVolumeSwitch.isChecked = AlarmHelper.isGradualVolumeEnabled(this)
    }

    private fun updateDateTimeSubtitle() {
        val tz = TimeZone.getDefault()
        val fmtLabel = if (AlarmHelper.isUse24HourFormat(this)) "24-hour" else "12-hour"
        dateTimeSub.text = "$fmtLabel • ${tz.displayName}"
    }

    // --- Ring Duration Picker ---

    private fun showRingDurationDialog() {
        val options = intArrayOf(1, 5, 10, 15, 30, 0)
        val labels = options.map { AlarmHelper.ringDurationLabel(it) }.toTypedArray()
        val current = AlarmHelper.getRingDurationMinutes(this)
        val checkedIdx = options.indexOf(current).coerceAtLeast(1)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Ring duration")
            .setSingleChoiceItems(labels, checkedIdx) { d, which ->
                AlarmHelper.saveRingDurationMinutes(this, options[which])
                updateAlarmRowsUi()
                d.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    // --- Visual "Stop alarm with" (Button vs Gesture) Dialog ---

    private fun showStopAlarmWithDialog() {
        val dp = resources.displayMetrics.density
        val accent = ThemePrefs.getAccentColor(this)
        val onAccent = ThemePrefs.getOnAccentColor(this)
        val accentText = ThemePrefs.getAccentTextColor(this)
        val card = c(R.color.voxa_card)
        val surface = c(R.color.voxa_surface)
        val border = c(R.color.voxa_border)
        val primary = c(R.color.voxa_text_primary)
        val secondary = c(R.color.voxa_text_secondary)

        var selectedIsGesture = AlarmHelper.getSnoozeMode(this) == "slide"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * dp).toInt(), (16 * dp).toInt(), (18 * dp).toInt(), (8 * dp).toInt())
        }

        val hintText = TextView(this).apply {
            text = "Choose how the Snooze & Alarm control behaves when ringing:"
            textSize = 13f
            setTextColor(secondary)
            setPadding(0, 0, 0, (14 * dp).toInt())
        }
        root.addView(hintText)

        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        lateinit var buttonCardFrame: LinearLayout
        lateinit var buttonLabel: TextView
        lateinit var buttonRadio: TextView
        lateinit var gestureCardFrame: LinearLayout
        lateinit var gestureLabel: TextView
        lateinit var gestureRadio: TextView

        fun makePhoneMock(isGesturePreview: Boolean): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding((10 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt(), (16 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams((118 * dp).toInt(), (186 * dp).toInt())

                val clockPreview = TextView(this@SettingsActivity).apply {
                    text = "07:00"
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primary)
                }
                addView(clockPreview)

                val spacer = View(this@SettingsActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
                }
                addView(spacer)

                if (isGesturePreview) {
                    val arrowUp = TextView(this@SettingsActivity).apply {
                        text = "↑"
                        textSize = 18f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(accentText)
                    }
                    val dot = TextView(this@SettingsActivity).apply {
                        text = "zZ"
                        textSize = 11f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(onAccent)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(accent)
                        }
                        layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()).apply {
                            topMargin = (4 * dp).toInt()
                            bottomMargin = (14 * dp).toInt()
                        }
                    }
                    addView(arrowUp)
                    addView(dot)
                } else {
                    val pill = TextView(this@SettingsActivity).apply {
                        text = "TAP"
                        textSize = 11f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(onAccent)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 18f * dp
                            setColor(accent)
                        }
                        layoutParams = LinearLayout.LayoutParams((78 * dp).toInt(), (32 * dp).toInt()).apply {
                            bottomMargin = (10 * dp).toInt()
                        }
                    }
                    addView(pill)
                }
            }
        }

        fun refreshPreviewSelection() {
            val btnSelected = !selectedIsGesture
            val gestSelected = selectedIsGesture

            buttonCardFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * dp
                setColor(surface)
                setStroke(((if (btnSelected) 2.2f else 1f) * dp).toInt(), if (btnSelected) accent else border)
            }
            buttonLabel.setTextColor(if (btnSelected) accentText else secondary)
            buttonRadio.text = if (btnSelected) "●" else "○"
            buttonRadio.setTextColor(if (btnSelected) accent else secondary)

            gestureCardFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * dp
                setColor(surface)
                setStroke(((if (gestSelected) 2.2f else 1f) * dp).toInt(), if (gestSelected) accent else border)
            }
            gestureLabel.setTextColor(if (gestSelected) accentText else secondary)
            gestureRadio.text = if (gestSelected) "●" else "○"
            gestureRadio.setTextColor(if (gestSelected) accent else secondary)
        }

        // Left Column: Button
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                selectedIsGesture = false
                refreshPreviewSelection()
            }
        }
        buttonCardFrame = makePhoneMock(isGesturePreview = false)
        buttonLabel = TextView(this).apply {
            text = "Button"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
        }
        buttonRadio = TextView(this).apply { textSize = 20f }
        leftCol.addView(buttonCardFrame)
        leftCol.addView(buttonLabel)
        leftCol.addView(buttonRadio)

        // Right Column: Gesture
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (8 * dp).toInt()
            }
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                selectedIsGesture = true
                refreshPreviewSelection()
            }
        }
        gestureCardFrame = makePhoneMock(isGesturePreview = true)
        gestureLabel = TextView(this).apply {
            text = "Gesture"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, (10 * dp).toInt(), 0, (4 * dp).toInt())
        }
        gestureRadio = TextView(this).apply { textSize = 20f }
        rightCol.addView(gestureCardFrame)
        rightCol.addView(gestureLabel)
        rightCol.addView(gestureRadio)

        cardsRow.addView(leftCol)
        cardsRow.addView(rightCol)
        root.addView(cardsRow)
        refreshPreviewSelection()

        val dialog = AlertDialog.Builder(this)
            .setTitle("Stop alarm with")
            .setView(root)
            .setPositiveButton("Save") { _, _ ->
                AlarmHelper.saveSnoozeMode(this, if (selectedIsGesture) "slide" else "tap")
                updateAlarmRowsUi()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    // --- Micro-Snooze Duration Picker ---

    private fun showSnoozeDurationDialog() {
        val options = intArrayOf(10, 15, 30, 45, 60)
        val labels = options.map { "$it seconds" }.toTypedArray()
        val current = AlarmHelper.getSnoozeSeconds(this)
        val checkedIdx = options.indexOf(current).coerceAtLeast(2)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Micro-snooze duration")
            .setSingleChoiceItems(labels, checkedIdx) { d, which ->
                AlarmHelper.saveSnoozeSeconds(this, options[which])
                updateAlarmRowsUi()
                d.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    // --- Date & Time / Time Zone Screen ---

    private fun showDateAndTimeDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val tz = TimeZone.getDefault()
        val now = Date()
        val use24 = AlarmHelper.isUse24HourFormat(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (8 * dp).toInt())
        }

        // Row 1: 24-Hour Time Format Toggle
        val fmtRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * dp).toInt(), 0, (12 * dp).toInt())
        }
        val fmtTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val fmtTitle = TextView(this).apply {
            text = "24-hour format"
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(c(R.color.voxa_text_primary))
        }
        val fmtExample = TextView(this).apply {
            text = if (use24) "Showing 17:12" else "Showing 05:12 PM"
            textSize = 12f
            setTextColor(c(R.color.voxa_text_secondary))
        }
        fmtTextCol.addView(fmtTitle)
        fmtTextCol.addView(fmtExample)

        val fmtSwitch = SwitchCompat(this).apply {
            isChecked = use24
            thumbTintList = gradualVolumeSwitch.thumbTintList
            trackTintList = gradualVolumeSwitch.trackTintList
        }
        fmtRow.addView(fmtTextCol)
        fmtRow.addView(fmtSwitch)
        root.addView(fmtRow)

        fun addInfoLine(label: String, value: String): TextView {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            }
            val lTv = TextView(this).apply {
                text = label
                textSize = 13.5f
                setTextColor(c(R.color.voxa_text_secondary))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val vTv = TextView(this).apply {
                text = value
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.END
                setTextColor(c(R.color.voxa_text_primary))
            }
            row.addView(lTv)
            row.addView(vTv)
            root.addView(row)
            return vTv
        }

        val dateStr = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(now)
        val timeFmt = SimpleDateFormat(if (use24) "HH:mm" else "hh:mm a", Locale.getDefault())
        addInfoLine("Date", dateStr)
        val liveTimeVal = addInfoLine("Time", timeFmt.format(now))

        val offsetMs = tz.getOffset(now.time)
        val offsetH = offsetMs / 3_600_000
        val offsetM = kotlin.math.abs((offsetMs / 60_000) % 60)
        val sign = if (offsetMs >= 0) "+" else "-"
        val gmtStr = String.format(Locale.US, "GMT%s%02d:%02d", sign, kotlin.math.abs(offsetH), offsetM)
        addInfoLine("Time zone", "${tz.displayName}\n$gmtStr")

        fmtSwitch.setOnCheckedChangeListener { _, isChecked ->
            AlarmHelper.saveUse24HourFormat(this, isChecked)
            val pattern = if (isChecked) "HH:mm" else "hh:mm a"
            val updatedStr = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
            fmtExample.text = "Showing $updatedStr"
            liveTimeVal.text = updatedStr
            updateDateTimeSubtitle()
        }

        val sysHint = TextView(this).apply {
            text = "Automatic time & time zone are controlled by Android system settings."
            textSize = 11.5f
            setTextColor(c(R.color.voxa_text_secondary))
            setPadding(0, (12 * dp).toInt(), 0, (4 * dp).toInt())
        }
        root.addView(sysHint)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Date & time")
            .setView(root)
            .setPositiveButton("System Time Zone") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this, "Could not open system Date & Time settings.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Done", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    // --- About & Privacy ---

    private fun showAboutDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("About Voxa")
            .setMessage(
                "Voxa — Voice-Locked Alarm & Discipline Clock\n\n" +
                        "Version: ${versionValue.text}\n" +
                        "Developed by: Aditya Kanyal\n" +
                        "License: MIT Open Source\n\n" +
                        "100% offline voice-locked alarms, Power Nap, Stopwatch, Timer, Soothe sleep soundscapes, and Wake-Up Discipline tracking."
            )
            .setPositiveButton("Close", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    private fun showPrivacyDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Privacy")
            .setMessage(
                "Voxa runs completely offline on your device.\n\n" +
                        "• Zero accounts, zero ads, and zero cloud tracking.\n" +
                        "• Alarms, wake-up phrases, playlists, and discipline stats are stored only in your phone's local storage.\n" +
                        "• Microphone access is used strictly while holding the speak button to verify your wake-up phrase."
            )
            .setPositiveButton("OK", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    // --- Custom UI Accent Swatches & RGB Picker ---

    private fun renderAccentSwatches() {
        accentSwatchesRow.removeAllViews()
        val dp = resources.displayMetrics.density
        val currentAccent = ThemePrefs.getAccentColor(this)
        val ringStroke = c(R.color.voxa_text_primary)

        for (preset in ThemePrefs.presets) {
            val isSelected = preset.colorInt == currentAccent
            val swatch = TextView(this).apply {
                text = if (isSelected) "✓" else ""
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                val lum = (0.299 * Color.red(preset.colorInt) +
                        0.587 * Color.green(preset.colorInt) +
                        0.114 * Color.blue(preset.colorInt)) / 255.0
                setTextColor(if (lum > 0.45) 0xFF0F0F0E.toInt() else 0xFFFFFFFF.toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.colorInt)
                    if (isSelected) {
                        setStroke((2.5f * dp).toInt(), ringStroke)
                    } else {
                        setStroke((1f * dp).toInt(), c(R.color.voxa_border))
                    }
                }
                layoutParams = LinearLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt()).apply {
                    marginEnd = (10 * dp).toInt()
                }
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    ThemePrefs.setAccentColor(this@SettingsActivity, preset.colorInt)
                    applyCustomAccentUi()
                    Toast.makeText(this@SettingsActivity, "UI Color: ${preset.name}", Toast.LENGTH_SHORT).show()
                }
            }
            accentSwatchesRow.addView(swatch)
        }
    }

    private fun showCustomColorPickerDialog() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val current = ThemePrefs.getAccentColor(this)

        var r = Color.red(current)
        var g = Color.green(current)
        var b = Color.blue(current)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (6 * dp).toInt())
        }

        val previewBox = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.MONOSPACE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (64 * dp).toInt()
            ).apply {
                bottomMargin = (14 * dp).toInt()
            }
        }
        container.addView(previewBox)

        fun updatePreview() {
            val col = Color.rgb(r, g, b)
            val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            previewBox.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * dp
                setColor(col)
                setStroke((1f * dp).toInt(), c(R.color.voxa_border))
            }
            previewBox.setTextColor(if (lum > 0.45) 0xFF0F0F0E.toInt() else 0xFFFFFFFF.toInt())
            previewBox.text = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        }

        fun addChannelSlider(label: String, initial: Int, tint: Int, onChange: (Int) -> Unit) {
            val tv = TextView(this).apply {
                text = "$label: $initial"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(c(R.color.voxa_text_secondary))
                setPadding(0, (6 * dp).toInt(), 0, (2 * dp).toInt())
            }
            val sb = SeekBar(this).apply {
                max = 255
                progress = initial
                progressTintList = ColorStateList.valueOf(tint)
                thumbTintList = ColorStateList.valueOf(tint)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        tv.text = "$label: $progress"
                        onChange(progress)
                        updatePreview()
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                })
            }
            container.addView(tv)
            container.addView(sb)
        }

        addChannelSlider("Red", r, 0xFFEF4444.toInt()) { r = it }
        addChannelSlider("Green", g, 0xFF22C55E.toInt()) { g = it }
        addChannelSlider("Blue", b, 0xFF3B82F6.toInt()) { b = it }
        updatePreview()

        val dialog = AlertDialog.Builder(this)
            .setTitle("Custom UI Color")
            .setView(container)
            .setPositiveButton("Apply Color") { _, _ ->
                val picked = Color.rgb(r, g, b)
                ThemePrefs.setAccentColor(this, picked)
                applyCustomAccentUi()
                Toast.makeText(this, "Custom UI color applied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    private fun updateThemeButtons() {
        val current = ThemePrefs.getThemeMode(this)
        val accent = ThemePrefs.getAccentColor(this)
        val onAccent = ThemePrefs.getOnAccentColor(this)

        fun style(btn: Button, selected: Boolean) {
            btn.backgroundTintList = ColorStateList.valueOf(
                if (selected) accent else c(R.color.voxa_surface)
            )
            btn.setTextColor(
                if (selected) onAccent else c(R.color.voxa_text_secondary)
            )
        }
        style(themeDarkBtn, current == ThemePrefs.MODE_DARK)
        style(themeLightBtn, current == ThemePrefs.MODE_LIGHT)
        style(themeSystemBtn, current == ThemePrefs.MODE_SYSTEM)
    }

    // --- Phrases, Sound & Roasts ---

    private fun refreshPhraseUi() {
        val phrases = AlarmHelper.getPhrases(this)
        managePhrasesCount.text = "${phrases.size} saved  ›"
        when {
            phrases.isEmpty() -> {
                savedPhraseText.text = "No phrases recorded yet"
                savedPhraseText.setTextColor(c(R.color.voxa_text_secondary))
            }
            phrases.size == 1 -> {
                savedPhraseText.text = "\"${phrases[0]}\""
                savedPhraseText.setTextColor(c(R.color.voxa_text_primary))
            }
            else -> {
                savedPhraseText.text = "${phrases.size} rotating phrases • Latest: \"${phrases.last()}\""
                savedPhraseText.setTextColor(c(R.color.voxa_text_primary))
            }
        }
    }

    private fun updateRoastUi() {
        val level = RoastHelper.getRoastLevel(this)
        roastLevelValue.text = "${RoastHelper.levelLabel(level)}  ›"
        roastDescText.text = when (level) {
            RoastHelper.LEVEL_BRUTAL -> "Zero-mercy roasts, 15m check-ins & brutal daytime reality checks."
            RoastHelper.LEVEL_FRIENDLY -> "Supportive morning nudges and light daytime encouragement."
            RoastHelper.LEVEL_OFF -> "All roast notifications, check-ins, and bedtime nudges disabled."
            else -> "Playful taunts, 15m check-ins & sarcastic daytime reality checks."
        }
    }

    private fun showRingtoneOptionsDialog() {
        BuiltInToneHelper.showTonePickerDialog(
            context = this,
            onOpenSystemPicker = { launchSystemRingtonePicker() },
            onOpenAudioFile = { audioFileLauncher.launch(arrayOf("audio/*")) },
            onToneSaved = { updateAlarmRowsUi() }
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
                    setTextColor(c(R.color.voxa_danger))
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
        ThemePrefs.styleDialog(this, dialog)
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

        setRecordBtnState("Opening mic... wait", c(R.color.voxa_warning_bg), c(R.color.voxa_warning_text))
        savedPhraseText.text = "Wait for SPEAK NOW..."
        savedPhraseText.setTextColor(c(R.color.voxa_text_primary))

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    setRecordBtnState(
                        "SPEAK NOW! Release when done",
                        ThemePrefs.getAccentColor(this@SettingsActivity),
                        ThemePrefs.getOnAccentColor(this@SettingsActivity)
                    )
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
                        setRecordBtnState(
                            "Hold to Record & Add Phrase",
                            ThemePrefs.getAccentColor(this@SettingsActivity),
                            ThemePrefs.getOnAccentColor(this@SettingsActivity)
                        )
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
        setRecordBtnState("Saving...", c(R.color.voxa_surface), c(R.color.voxa_text_primary))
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
        setRecordBtnState(
            "Hold to Record & Add Phrase",
            ThemePrefs.getAccentColor(this),
            ThemePrefs.getOnAccentColor(this)
        )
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