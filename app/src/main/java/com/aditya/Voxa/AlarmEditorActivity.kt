package com.aditya.Voxa

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.Calendar

class AlarmEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_EDIT_ALARM_ID = "extra_edit_alarm_id"
    }

    private lateinit var closeEditorBtn: TextView
    private lateinit var editorTitleText: TextView
    private lateinit var liveCountdownText: TextView
    private lateinit var amPmToggleBtn: TextView
    private lateinit var hourWheel: CurvedWheelPickerView
    private lateinit var minuteWheel: CurvedWheelPickerView
    private lateinit var soundControlBtn: LinearLayout
    private lateinit var soundValueText: TextView
    private lateinit var snoozeControlBtn: LinearLayout
    private lateinit var snoozeValueText: TextView
    private lateinit var repeatControlBtn: LinearLayout
    private lateinit var repeatValueText: TextView
    private lateinit var labelInput: EditText
    private lateinit var deleteAlarmBtn: Button
    private lateinit var saveAlarmBtn: Button

    private var editingAlarmId: Int = -1
    private var selectedHour12: Int = 7
    private var selectedMinute: Int = 0
    private var isPm: Boolean = false
    private val selectedRepeatDays = mutableSetOf<Int>()

    private fun c(resId: Int): Int = ContextCompat.getColor(this, resId)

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
            }.ifBlank { "System Tone" }

            AlarmHelper.saveRingtone(this, pickedUri.toString(), title)
            updateArcControlLabels()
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
        updateArcControlLabels()
        Toast.makeText(this, "Custom audio set: $fileName", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemePrefs.applySavedTheme(this)
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContentView(R.layout.activity_alarm_editor)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !ThemePrefs.isDarkMode(this@AlarmEditorActivity)
            isAppearanceLightNavigationBars = !ThemePrefs.isDarkMode(this@AlarmEditorActivity)
        }

        val root = findViewById<View>(R.id.editorRoot)
        val baseL = root.paddingLeft
        val baseT = root.paddingTop
        val baseR = root.paddingRight
        val baseB = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(baseL + bars.left, baseT + bars.top, baseR + bars.right, baseB + bars.bottom)
            insets
        }

        closeEditorBtn = findViewById(R.id.closeEditorBtn)
        editorTitleText = findViewById(R.id.editorTitleText)
        liveCountdownText = findViewById(R.id.liveCountdownText)
        amPmToggleBtn = findViewById(R.id.amPmToggleBtn)
        hourWheel = findViewById(R.id.hourWheel)
        minuteWheel = findViewById(R.id.minuteWheel)
        soundControlBtn = findViewById(R.id.soundControlBtn)
        soundValueText = findViewById(R.id.soundValueText)
        snoozeControlBtn = findViewById(R.id.snoozeControlBtn)
        snoozeValueText = findViewById(R.id.snoozeValueText)
        repeatControlBtn = findViewById(R.id.repeatControlBtn)
        repeatValueText = findViewById(R.id.repeatValueText)
        labelInput = findViewById(R.id.labelInput)
        deleteAlarmBtn = findViewById(R.id.deleteAlarmBtn)
        saveAlarmBtn = findViewById(R.id.saveAlarmBtn)

        applyCustomAccentUi()

        editingAlarmId = intent.getIntExtra(EXTRA_EDIT_ALARM_ID, -1)
        val existing = if (editingAlarmId > 0) {
            AlarmHelper.getAlarms(this).firstOrNull { it.id == editingAlarmId }
        } else {
            null
        }

        val initialHour24: Int
        val initialMinute: Int
        if (existing != null) {
            editorTitleText.text = "Edit Alarm"
            deleteAlarmBtn.visibility = View.VISIBLE
            initialHour24 = existing.hour
            initialMinute = existing.minute
            labelInput.setText(existing.label)
            selectedRepeatDays.addAll(existing.repeatDays)
        } else {
            editorTitleText.text = "New Alarm"
            deleteAlarmBtn.visibility = View.GONE
            val now = Calendar.getInstance()
            initialHour24 = now.get(Calendar.HOUR_OF_DAY)
            initialMinute = now.get(Calendar.MINUTE)
        }

        isPm = initialHour24 >= 12
        selectedHour12 = when {
            initialHour24 == 0 -> 12
            initialHour24 > 12 -> initialHour24 - 12
            else -> initialHour24
        }
        selectedMinute = initialMinute

        hourWheel.configure(
            min = 1,
            max = 12,
            initialValue = selectedHour12,
            direction = CurvedWheelPickerView.CURVE_LEFT_WHEEL
        )
        minuteWheel.configure(
            min = 0,
            max = 59,
            initialValue = selectedMinute,
            direction = CurvedWheelPickerView.CURVE_RIGHT_WHEEL
        )

        hourWheel.onValueChanged = { h ->
            selectedHour12 = h
            updateLiveCountdown()
        }
        minuteWheel.onValueChanged = { m ->
            selectedMinute = m
            updateLiveCountdown()
        }

        amPmToggleBtn.setOnClickListener {
            isPm = !isPm
            updateAmPmUi()
            updateLiveCountdown()
        }

        closeEditorBtn.setOnClickListener { finish() }
        soundControlBtn.setOnClickListener { showRingtoneDialog() }
        snoozeControlBtn.setOnClickListener { showSnoozeQuickDialog() }
        repeatControlBtn.setOnClickListener { showRepeatDaysDialog() }

        deleteAlarmBtn.setOnClickListener {
            if (editingAlarmId > 0) {
                AlarmHelper.deleteAlarm(this, editingAlarmId)
                Toast.makeText(this, "Alarm deleted", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        saveAlarmBtn.setOnClickListener {
            val item = AlarmItem(
                id = if (editingAlarmId > 0) editingAlarmId else 0,
                hour = currentHour24(),
                minute = selectedMinute,
                label = labelInput.text.toString().trim(),
                repeatDays = selectedRepeatDays.toSet(),
                enabled = true
            )
            val saved = AlarmHelper.upsertAlarm(this, item)
            Toast.makeText(
                this,
                "${saved.formattedTime()} — ${saved.countdownText()}",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }

        updateAmPmUi()
        updateArcControlLabels()
        updateLiveCountdown()
        playWheelEntranceAnimation()
    }

    private fun applyCustomAccentUi() {
        val accent = ThemePrefs.getAccentColor(this)
        val onAccent = ThemePrefs.getOnAccentColor(this)
        val accentText = ThemePrefs.getAccentTextColor(this)

        liveCountdownText.setTextColor(accentText)
        saveAlarmBtn.backgroundTintList = ColorStateList.valueOf(accent)
        saveAlarmBtn.setTextColor(onAccent)

        // Recolor the 3 circular icon glyphs (♪, zZ, ↻)
        (soundControlBtn.getChildAt(0) as? TextView)?.setTextColor(accentText)
        (snoozeControlBtn.getChildAt(0) as? TextView)?.setTextColor(accentText)
        (repeatControlBtn.getChildAt(0) as? TextView)?.setTextColor(accentText)
    }

    override fun onPause() {
        BuiltInToneHelper.stopPreview()
        super.onPause()
    }

    override fun onDestroy() {
        BuiltInToneHelper.stopPreview()
        super.onDestroy()
    }

    private fun playWheelEntranceAnimation() {
        val dp = resources.displayMetrics.density
        hourWheel.translationX = -90f * dp
        minuteWheel.translationX = 90f * dp
        hourWheel.alpha = 0f
        minuteWheel.alpha = 0f

        hourWheel.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(360L)
            .setInterpolator(DecelerateInterpolator(2.2f))
            .start()

        minuteWheel.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(360L)
            .setInterpolator(DecelerateInterpolator(2.2f))
            .start()
    }

    private fun currentHour24(): Int {
        return when {
            !isPm && selectedHour12 == 12 -> 0
            isPm && selectedHour12 != 12 -> selectedHour12 + 12
            else -> selectedHour12
        }
    }

    private fun updateAmPmUi() {
        val dp = resources.displayMetrics.density
        amPmToggleBtn.text = if (isPm) "PM" else "AM"
        if (isPm) {
            amPmToggleBtn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * dp
                setColor(ThemePrefs.getAccentColor(this@AlarmEditorActivity))
            }
            amPmToggleBtn.setTextColor(ThemePrefs.getOnAccentColor(this))
        } else {
            amPmToggleBtn.setBackgroundResource(R.drawable.bg_chip)
            amPmToggleBtn.setTextColor(c(R.color.voxa_text_primary))
        }
    }

    private fun updateLiveCountdown() {
        val preview = AlarmItem(
            id = 0,
            hour = currentHour24(),
            minute = selectedMinute,
            repeatDays = selectedRepeatDays.toSet(),
            enabled = true
        )
        liveCountdownText.text = preview.countdownText()
    }

    private fun updateArcControlLabels() {
        val toneName = AlarmHelper.getRingtoneName(this)
        soundValueText.text = toneName.substringBefore(" (")

        val secs = AlarmHelper.getSnoozeSeconds(this)
        val style = if (AlarmHelper.getSnoozeMode(this) == "slide") "Slide" else "Tap"
        snoozeValueText.text = "${secs}s • $style"

        val preview = AlarmItem(
            id = 0,
            hour = currentHour24(),
            minute = selectedMinute,
            repeatDays = selectedRepeatDays.toSet(),
            enabled = true
        )
        repeatValueText.text = preview.repeatSummary()
    }

    private fun showRingtoneDialog() {
        BuiltInToneHelper.showTonePickerDialog(
            context = this,
            onOpenSystemPicker = { launchSystemRingtonePicker() },
            onOpenAudioFile = { audioFileLauncher.launch(arrayOf("audio/*")) },
            onToneSaved = { updateArcControlLabels() }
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
            Toast.makeText(this, "System picker unavailable — try Audio File.", Toast.LENGTH_SHORT).show()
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

    private fun showSnoozeQuickDialog() {
        val durations = listOf(10, 15, 30, 45, 60)
        val labels = arrayOf(
            "10 seconds",
            "15 seconds",
            "30 seconds",
            "45 seconds",
            "60 seconds",
            "Switch Style (Currently: ${AlarmHelper.getSnoozeMode(this).uppercase()})"
        )
        val dialog = AlertDialog.Builder(this)
            .setTitle("Micro-Snooze (Max 3)")
            .setItems(labels) { _, which ->
                if (which < durations.size) {
                    AlarmHelper.saveSnoozeSeconds(this, durations[which])
                } else {
                    val next = if (AlarmHelper.getSnoozeMode(this) == "slide") "tap" else "slide"
                    AlarmHelper.saveSnoozeMode(this, next)
                }
                updateArcControlLabels()
            }
            .setNegativeButton("Done", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }

    private fun showRepeatDaysDialog() {
        val dp = resources.displayMetrics.density
        val pad = (18 * dp).toInt()
        val tempDays = selectedRepeatDays.toMutableSet()
        val accent = ThemePrefs.getAccentColor(this)
        val onAccent = ThemePrefs.getOnAccentColor(this)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * dp).toInt(), pad, (8 * dp).toInt())
        }

        val dayDefs = listOf(
            Calendar.SUNDAY to "S",
            Calendar.MONDAY to "M",
            Calendar.TUESDAY to "T",
            Calendar.WEDNESDAY to "W",
            Calendar.THURSDAY to "T",
            Calendar.FRIDAY to "F",
            Calendar.SATURDAY to "S"
        )

        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val dayButtons = mutableListOf<Pair<Int, Button>>()
        val refreshButtons = {
            for ((calDay, btn) in dayButtons) {
                val active = calDay in tempDays
                btn.backgroundTintList = ColorStateList.valueOf(
                    if (active) accent else c(R.color.voxa_surface)
                )
                btn.setTextColor(
                    if (active) onAccent else c(R.color.voxa_text_primary)
                )
            }
        }

        for ((calDay, shortLabel) in dayDefs) {
            val btn = Button(this).apply {
                text = shortLabel
                textSize = 12f
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, (42 * dp).toInt(), 1f).apply {
                    setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
                }
                setOnClickListener {
                    if (calDay in tempDays) tempDays.remove(calDay) else tempDays.add(calDay)
                    refreshButtons()
                }
            }
            dayButtons.add(calDay to btn)
            daysRow.addView(btn)
        }
        refreshButtons()
        container.addView(daysRow)

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * dp).toInt()
            }
        }

        fun presetBtn(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(c(R.color.voxa_text_primary))
            backgroundTintList = ColorStateList.valueOf(c(R.color.voxa_surface))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
            }
            setOnClickListener {
                action()
                refreshButtons()
            }
        }

        presetRow.addView(presetBtn("One-time") { tempDays.clear() })
        presetRow.addView(presetBtn("Weekdays") {
            tempDays.clear()
            tempDays.addAll(
                listOf(
                    Calendar.MONDAY,
                    Calendar.TUESDAY,
                    Calendar.WEDNESDAY,
                    Calendar.THURSDAY,
                    Calendar.FRIDAY
                )
            )
        })
        presetRow.addView(presetBtn("Every day") {
            tempDays.clear()
            tempDays.addAll(dayDefs.map { it.first })
        })
        container.addView(presetRow)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Repeat Days")
            .setView(container)
            .setPositiveButton("Apply") { _, _ ->
                selectedRepeatDays.clear()
                selectedRepeatDays.addAll(tempDays)
                updateArcControlLabels()
                updateLiveCountdown()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        ThemePrefs.styleDialog(this, dialog)
    }
}