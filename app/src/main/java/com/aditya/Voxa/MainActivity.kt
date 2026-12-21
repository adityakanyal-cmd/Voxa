package com.aditya.Voxa

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        const val TAB_ALARM = 0
        const val TAB_STOPWATCH = 1
        const val TAB_TIMER = 2
        const val TAB_STATS = 3

        const val EXTRA_OPEN_TAB = "extra_open_tab"
        private const val POWER_NAP_PREFIX = "Power Nap"
    }

    private data class LapEntry(
        val number: Int,
        val lapMs: Long,
        val totalMs: Long
    )

    // Alarm Tab Views
    private lateinit var settingsBtn: TextView
    private lateinit var alertBanner: TextView
    private lateinit var napStatusText: TextView
    private lateinit var napCancelBtn: TextView
    private lateinit var nap20Btn: LinearLayout
    private lateinit var nap45Btn: LinearLayout
    private lateinit var nap90Btn: LinearLayout
    private lateinit var emptyAlarmsText: TextView
    private lateinit var alarmsContainer: LinearLayout
    private lateinit var addAlarmBtn: TextView

    // Stopwatch Tab Views
    private lateinit var stopwatchDial: StopwatchDialView
    private lateinit var swStartPauseBtn: Button
    private lateinit var swLapResetBtn: Button
    private lateinit var swLapsHeader: TextView
    private lateinit var swEmptyLapsText: TextView
    private lateinit var swLapsContainer: LinearLayout

    // Timer Tab Views
    private lateinit var timerSetupGroup: LinearLayout
    private lateinit var timerActiveGroup: LinearLayout
    private lateinit var tmHourUpBtn: TextView
    private lateinit var tmHourDownBtn: TextView
    private lateinit var tmHourValText: TextView
    private lateinit var tmMinUpBtn: TextView
    private lateinit var tmMinDownBtn: TextView
    private lateinit var tmMinValText: TextView
    private lateinit var tmSecUpBtn: TextView
    private lateinit var tmSecDownBtn: TextView
    private lateinit var tmSecValText: TextView
    private lateinit var tmAddPresetBtn: TextView
    private lateinit var tmEmptyPresetsText: TextView
    private lateinit var tmPresetsListContainer: LinearLayout
    private lateinit var tmLabelInput: EditText
    private lateinit var tmRingtoneBtn: Button
    private lateinit var tmStartBtn: Button
    private lateinit var tmActiveLabelText: TextView
    private lateinit var timerDial: TimerDialView
    private lateinit var tmAddOneMinBtn: TextView
    private lateinit var tmActiveToneText: TextView
    private lateinit var tmResetBtn: Button
    private lateinit var tmPauseResumeBtn: Button

    // Discipline Stats Tab Views
    private lateinit var stResetBtn: TextView
    private lateinit var stGradeBadge: TextView
    private lateinit var stGradeTitleText: TextView
    private lateinit var stVerdictText: TextView
    private lateinit var stCurrentStreakText: TextView
    private lateinit var stBestStreakText: TextView
    private lateinit var stAvgSpeedText: TextView
    private lateinit var stFastestSpeedText: TextView
    private lateinit var stWeekStripRow: LinearLayout
    private lateinit var stSnoozesWeekText: TextView
    private lateinit var stSnoozesAllText: TextView
    private lateinit var stVoiceSplitText: TextView
    private lateinit var stVoiceBarFill: View
    private lateinit var stOverrideBarFill: View
    private lateinit var stRelapseCountText: TextView
    private lateinit var stEmptyRecentText: TextView
    private lateinit var stRecentContainer: LinearLayout

    // 4-Tab Containers & Bottom Nav
    private lateinit var tabContainers: List<View>
    private lateinit var navButtons: List<LinearLayout>
    private lateinit var navPills: List<FrameLayout>
    private lateinit var navIcons: List<ImageView>
    private lateinit var navLabels: List<TextView>

    private var activeTabIndex: Int = TAB_ALARM

    // Stopwatch State
    private var swRunning: Boolean = false
    private var swStartElapsedMs: Long = 0L
    private var swAccumulatedMs: Long = 0L
    private var swLastLapTotalMs: Long = 0L
    private val swLaps = mutableListOf<LapEntry>()

    // Timer Setup Draft State
    private var setupHours: Int = 0
    private var setupMinutes: Int = 45
    private var setupSeconds: Int = 0
    private var selectedPresetId: Long = -1L

    private val handler = Handler(Looper.getMainLooper())

    private val countdownTicker = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 30_000L)
        }
    }

    private val swTicker = object : Runnable {
        override fun run() {
            if (!swRunning || activeTabIndex != TAB_STOPWATCH) return
            updateStopwatchDial()
            handler.postDelayed(this, 25L)
        }
    }

    private val timerTicker = object : Runnable {
        override fun run() {
            if (activeTabIndex != TAB_TIMER) return
            val state = TimerHelper.getState(this@MainActivity)
            if (state.isActive && state.isRunning && state.remainingMs <= 0L && !TimerService.isRinging) {
                TimerService.startRinging(this@MainActivity)
            }
            syncTimerUi()
            if (state.isRunning || TimerService.isRinging) {
                handler.postDelayed(this, 40L)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val timerSystemRingtoneLauncher = registerForActivityResult(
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

            TimerHelper.saveRingtone(this, pickedUri.toString(), title)
            updateTimerToneLabels()
            Toast.makeText(this, "Timer sound set: $title", Toast.LENGTH_SHORT).show()
        }
    }

    private val timerAudioFileLauncher = registerForActivityResult(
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

        val fileName = resolveAudioDisplayName(uri)
        TimerHelper.saveRingtone(this, uri.toString(), fileName)
        updateTimerToneLabels()
        Toast.makeText(this, "Timer audio set: $fileName", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (AlarmService.isRinging) {
            openRingScreen()
            return
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Bind Alarm Tab Views
        settingsBtn = findViewById(R.id.settingsBtn)
        alertBanner = findViewById(R.id.alertBanner)
        napStatusText = findViewById(R.id.napStatusText)
        napCancelBtn = findViewById(R.id.napCancelBtn)
        nap20Btn = findViewById(R.id.nap20Btn)
        nap45Btn = findViewById(R.id.nap45Btn)
        nap90Btn = findViewById(R.id.nap90Btn)
        emptyAlarmsText = findViewById(R.id.emptyAlarmsText)
        alarmsContainer = findViewById(R.id.alarmsContainer)
        addAlarmBtn = findViewById(R.id.addAlarmBtn)

        // Bind Stopwatch Tab Views
        stopwatchDial = findViewById(R.id.stopwatchDial)
        swStartPauseBtn = findViewById(R.id.swStartPauseBtn)
        swLapResetBtn = findViewById(R.id.swLapResetBtn)
        swLapsHeader = findViewById(R.id.swLapsHeader)
        swEmptyLapsText = findViewById(R.id.swEmptyLapsText)
        swLapsContainer = findViewById(R.id.swLapsContainer)

        // Bind Timer Tab Views
        timerSetupGroup = findViewById(R.id.timerSetupGroup)
        timerActiveGroup = findViewById(R.id.timerActiveGroup)
        tmHourUpBtn = findViewById(R.id.tmHourUpBtn)
        tmHourDownBtn = findViewById(R.id.tmHourDownBtn)
        tmHourValText = findViewById(R.id.tmHourValText)
        tmMinUpBtn = findViewById(R.id.tmMinUpBtn)
        tmMinDownBtn = findViewById(R.id.tmMinDownBtn)
        tmMinValText = findViewById(R.id.tmMinValText)
        tmSecUpBtn = findViewById(R.id.tmSecUpBtn)
        tmSecDownBtn = findViewById(R.id.tmSecDownBtn)
        tmSecValText = findViewById(R.id.tmSecValText)
        tmAddPresetBtn = findViewById(R.id.tmAddPresetBtn)
        tmEmptyPresetsText = findViewById(R.id.tmEmptyPresetsText)
        tmPresetsListContainer = findViewById(R.id.tmPresetsListContainer)
        tmLabelInput = findViewById(R.id.tmLabelInput)
        tmRingtoneBtn = findViewById(R.id.tmRingtoneBtn)
        tmStartBtn = findViewById(R.id.tmStartBtn)
        tmActiveLabelText = findViewById(R.id.tmActiveLabelText)
        timerDial = findViewById(R.id.timerDial)
        tmAddOneMinBtn = findViewById(R.id.tmAddOneMinBtn)
        tmActiveToneText = findViewById(R.id.tmActiveToneText)
        tmResetBtn = findViewById(R.id.tmResetBtn)
        tmPauseResumeBtn = findViewById(R.id.tmPauseResumeBtn)

        // Bind Discipline Stats Tab Views
        stResetBtn = findViewById(R.id.stResetBtn)
        stGradeBadge = findViewById(R.id.stGradeBadge)
        stGradeTitleText = findViewById(R.id.stGradeTitleText)
        stVerdictText = findViewById(R.id.stVerdictText)
        stCurrentStreakText = findViewById(R.id.stCurrentStreakText)
        stBestStreakText = findViewById(R.id.stBestStreakText)
        stAvgSpeedText = findViewById(R.id.stAvgSpeedText)
        stFastestSpeedText = findViewById(R.id.stFastestSpeedText)
        stWeekStripRow = findViewById(R.id.stWeekStripRow)
        stSnoozesWeekText = findViewById(R.id.stSnoozesWeekText)
        stSnoozesAllText = findViewById(R.id.stSnoozesAllText)
        stVoiceSplitText = findViewById(R.id.stVoiceSplitText)
        stVoiceBarFill = findViewById(R.id.stVoiceBarFill)
        stOverrideBarFill = findViewById(R.id.stOverrideBarFill)
        stRelapseCountText = findViewById(R.id.stRelapseCountText)
        stEmptyRecentText = findViewById(R.id.stEmptyRecentText)
        stRecentContainer = findViewById(R.id.stRecentContainer)

        // Bind 4-Tab Navigation
        tabContainers = listOf(
            findViewById(R.id.tabAlarmContainer),
            findViewById(R.id.tabStopwatchContainer),
            findViewById(R.id.tabTimerContainer),
            findViewById(R.id.tabStatsContainer)
        )
        navButtons = listOf(
            findViewById(R.id.navAlarm),
            findViewById(R.id.navStopwatch),
            findViewById(R.id.navTimer),
            findViewById(R.id.navStats)
        )
        navPills = listOf(
            findViewById(R.id.navAlarmPill),
            findViewById(R.id.navStopwatchPill),
            findViewById(R.id.navTimerPill),
            findViewById(R.id.navStatsPill)
        )
        navIcons = listOf(
            findViewById(R.id.navAlarmIcon),
            findViewById(R.id.navStopwatchIcon),
            findViewById(R.id.navTimerIcon),
            findViewById(R.id.navStatsIcon)
        )
        navLabels = listOf(
            findViewById(R.id.navAlarmLabel),
            findViewById(R.id.navStopwatchLabel),
            findViewById(R.id.navTimerLabel),
            findViewById(R.id.navStatsLabel)
        )

        navButtons.forEachIndexed { index, btn ->
            btn.setOnClickListener {
                if (activeTabIndex != index) {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    selectTab(index, animate = true)
                }
            }
        }

        // Power Nap 1-Tap Voice-Locked Controls
        nap20Btn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            schedulePowerNap(20)
        }
        nap45Btn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            schedulePowerNap(45)
        }
        nap90Btn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            schedulePowerNap(90)
        }
        napCancelBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            cancelActivePowerNap()
        }

        // Stopwatch Controls
        swStartPauseBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            toggleStopwatch()
        }

        swLapResetBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (swRunning) {
                recordStopwatchLap()
            } else {
                resetStopwatch()
            }
        }

        // Stats Reset Button
        stResetBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showResetStatsDialog()
        }

        // Timer Controls
        setupTimerControls()

        RoastHelper.ensureBedtimeNudgeScheduled(this)
        requestStartupPermissions()

        settingsBtn.setOnClickListener { openSettings() }

        alertBanner.setOnClickListener {
            when {
                !hasFullScreenPermission() -> openFullScreenSettings()
                !hasOverlayPermission() -> openOverlaySettings()
                !AlarmHelper.hasAnyPhrase(this) -> openSettings()
            }
        }

        addAlarmBtn.setOnClickListener {
            if (!AlarmHelper.hasAnyPhrase(this)) {
                Toast.makeText(this, "Record a wake-up phrase in Settings first!", Toast.LENGTH_SHORT).show()
                openSettings()
                return@setOnClickListener
            }
            openAlarmEditor(alarmId = -1)
        }

        val initialTab = intent.getIntExtra(EXTRA_OPEN_TAB, TAB_ALARM)
            .takeIf { it in TAB_ALARM..TAB_STATS }
            ?: if (TimerService.isRinging) TAB_TIMER else TAB_ALARM

        selectTab(initialTab, animate = false)
        refreshUi()
        updateStopwatchControls()
        updateStopwatchDial()
        renderStopwatchLaps()
        updateTimerSetupDisplay()
        renderTimerPresetsList()
        updateTimerToneLabels()
        syncTimerUi()
        renderStatsTab()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedTab = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
        if (requestedTab in TAB_ALARM..TAB_STATS) {
            selectTab(requestedTab, animate = false)
        }
    }

    private fun selectTab(index: Int, animate: Boolean) {
        activeTabIndex = index

        val activeColor = 0xFFEDF7F2.toInt()
        val inactiveColor = 0xFF6B857C.toInt()

        tabContainers.forEachIndexed { i, container ->
            if (i == index) {
                container.visibility = View.VISIBLE
                if (animate) {
                    container.alpha = 0f
                    container.animate().alpha(1f).setDuration(140L).start()
                } else {
                    container.alpha = 1f
                }
            } else {
                container.visibility = View.GONE
            }
        }

        for (i in navButtons.indices) {
            val isSelected = i == index
            if (isSelected) {
                navPills[i].setBackgroundResource(R.drawable.bg_tab_active)
                navIcons[i].setColorFilter(activeColor)
                navLabels[i].setTextColor(activeColor)
                navLabels[i].typeface = Typeface.DEFAULT_BOLD
            } else {
                navPills[i].background = null
                navIcons[i].setColorFilter(inactiveColor)
                navLabels[i].setTextColor(inactiveColor)
                navLabels[i].typeface = Typeface.DEFAULT
            }
        }

        if (activeTabIndex == TAB_STOPWATCH) {
            updateStopwatchDial()
            if (swRunning) {
                handler.removeCallbacks(swTicker)
                handler.post(swTicker)
            }
        } else {
            handler.removeCallbacks(swTicker)
        }

        if (activeTabIndex == TAB_TIMER) {
            updateTimerToneLabels()
            renderTimerPresetsList()
            syncTimerUi()
            startTimerTickerIfNeeded()
        } else {
            handler.removeCallbacks(timerTicker)
        }

        if (activeTabIndex == TAB_STATS) {
            renderStatsTab()
        }
    }

    // --- Discipline Stats ---

    private fun renderStatsTab() {
        val snap = StatsHelper.getSnapshot(this)
        val dp = resources.displayMetrics.density

        stGradeBadge.text = snap.grade
        val gradeBgColor = when (snap.grade) {
            "S", "A" -> 0xFF15574A.toInt()
            "B" -> 0xFF1A463D.toInt()
            "C" -> 0xFF5A4318.toInt()
            "D", "F" -> 0xFF5C2824.toInt()
            else -> 0xFF122420.toInt()
        }
        val gradeTextColor = when (snap.grade) {
            "S" -> 0xFFB7E7CE.toInt()
            "A", "B" -> 0xFFEDF7F2.toInt()
            "C" -> 0xFFE5C185.toInt()
            "D", "F" -> 0xFFE5A97C.toInt()
            else -> 0xFF8FA9A0.toInt()
        }
        stGradeBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * dp
            setColor(gradeBgColor)
            setStroke((1.2f * dp).toInt(), gradeTextColor)
        }
        stGradeBadge.setTextColor(gradeTextColor)

        stGradeTitleText.text = snap.gradeTitle
        stVerdictText.text = snap.verdict

        stCurrentStreakText.text = "${snap.currentStreak}d"
        stBestStreakText.text = "Best: ${snap.bestStreak}d"

        stAvgSpeedText.text = if (snap.avgDismissSec > 0) "${snap.avgDismissSec}s" else "—"
        stFastestSpeedText.text = if (snap.fastestDismissSec > 0) {
            "Fastest: ${snap.fastestDismissSec}s"
        } else {
            "Fastest: —"
        }

        // 7-Day History Strip
        stWeekStripRow.removeAllViews()
        for (day in snap.lastSevenDays) {
            val fillColor = when (day.status) {
                StatsHelper.DayStatus.CLEAN -> 0xFF15574A.toInt()
                StatsHelper.DayStatus.SNOOZED -> 0xFF6B4F1A.toInt()
                StatsHelper.DayStatus.ROUGH -> 0xFF662C26.toInt()
                StatsHelper.DayStatus.NONE -> 0xFF11201C.toInt()
            }
            val textColor = when (day.status) {
                StatsHelper.DayStatus.CLEAN -> 0xFFEDF7F2.toInt()
                StatsHelper.DayStatus.SNOOZED -> 0xFFE5C185.toInt()
                StatsHelper.DayStatus.ROUGH -> 0xFFE5A97C.toInt()
                StatsHelper.DayStatus.NONE -> 0xFF546B63.toInt()
            }
            val strokeColor = if (day.isToday) 0xFFB7E7CE.toInt() else 0xFF1B322C.toInt()

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tile = TextView(this).apply {
                text = day.dayLetter
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(textColor)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 10f * dp
                    setColor(fillColor)
                    setStroke((if (day.isToday) 1.5f * dp else 1f * dp).toInt(), strokeColor)
                }
                layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt())
            }

            val dot = TextView(this).apply {
                text = if (day.isToday) "TODAY" else ""
                textSize = 8f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF2E9E7E.toInt())
                setPadding(0, (4 * dp).toInt(), 0, 0)
            }

            col.addView(tile)
            col.addView(dot)
            stWeekStripRow.addView(col)
        }

        // Accountability Breakdown
        stSnoozesWeekText.text = snap.weekSnoozes.toString()
        stSnoozesWeekText.setTextColor(
            when {
                snap.weekSnoozes == 0 -> 0xFF2E9E7E.toInt()
                snap.weekSnoozes <= 3 -> 0xFFE5C185.toInt()
                else -> 0xFFE5A97C.toInt()
            }
        )
        stSnoozesAllText.text = snap.allTimeSnoozes.toString()

        stVoiceSplitText.text = "${snap.voiceCount} voice • ${snap.overrideCount} override"
        val totalMethods = snap.voiceCount + snap.overrideCount
        val voiceWeight = if (totalMethods == 0) 1f else snap.voiceCount.toFloat()
        val overrideWeight = if (totalMethods == 0) 0f else snap.overrideCount.toFloat()
        stVoiceBarFill.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, voiceWeight)
        stOverrideBarFill.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, overrideWeight)

        stRelapseCountText.text = snap.relapseCount.toString()
        stRelapseCountText.setTextColor(
            if (snap.relapseCount == 0) 0xFF2E9E7E.toInt() else 0xFFE5A97C.toInt()
        )

        // Recent Wake-Ups List
        stRecentContainer.removeAllViews()
        if (snap.recentLogs.isEmpty()) {
            stEmptyRecentText.visibility = View.VISIBLE
            return
        }
        stEmptyRecentText.visibility = View.GONE

        val timeFmt = SimpleDateFormat("EEE, hh:mm a", Locale.getDefault())
        for (log in snap.recentLogs) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * dp).toInt()
                }
            }

            val leftCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val dateLabel = TextView(this).apply {
                text = timeFmt.format(Date(log.timestampMs))
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFFEDF7F2.toInt())
            }

            val detailLabel = TextView(this).apply {
                val snoozeText = if (log.snoozesUsed == 0) "Clean wake" else "${log.snoozesUsed} snooze(s)"
                text = "$snoozeText • ${log.dismissSeconds}s to dismiss"
                textSize = 12f
                setPadding(0, (2 * dp).toInt(), 0, 0)
                setTextColor(if (log.snoozesUsed == 0) 0xFF2E9E7E.toInt() else 0xFFE5C185.toInt())
            }

            leftCol.addView(dateLabel)
            leftCol.addView(detailLabel)

            val methodBadge = TextView(this).apply {
                text = if (log.usedOverride) "OVERRIDE" else "VOICE"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setBackgroundResource(R.drawable.bg_chip)
                setTextColor(if (log.usedOverride) 0xFFE5A97C.toInt() else 0xFFB7E7CE.toInt())
                setPadding((10 * dp).toInt(), (4 * dp).toInt(), (10 * dp).toInt(), (4 * dp).toInt())
            }

            row.addView(leftCol)
            row.addView(methodBadge)
            stRecentContainer.addView(row)
        }
    }

    private fun showResetStatsDialog() {
        AlertDialog.Builder(this)
            .setTitle("Reset Discipline Stats?")
            .setMessage("This clears your streaks, snooze history, and 7-day grade permanently.")
            .setPositiveButton("Reset") { _, _ ->
                StatsHelper.resetAll(this)
                renderStatsTab()
                Toast.makeText(this, "Discipline stats cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // --- 1-Tap Voice-Locked Power Nap ---

    private fun schedulePowerNap(minutes: Int) {
        if (!AlarmHelper.hasAnyPhrase(this)) {
            Toast.makeText(this, "Record a wake-up phrase in Settings first!", Toast.LENGTH_SHORT).show()
            openSettings()
            return
        }

        val cal = Calendar.getInstance()
        if (cal.get(Calendar.SECOND) >= 30) {
            cal.add(Calendar.MINUTE, 1)
        }
        cal.add(Calendar.MINUTE, minutes)

        val existingNap = AlarmHelper.getAlarms(this).firstOrNull {
            it.repeatDays.isEmpty() && it.label.startsWith(POWER_NAP_PREFIX)
        }

        val napItem = AlarmItem(
            id = existingNap?.id ?: 0,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            label = "$POWER_NAP_PREFIX (${minutes}m)",
            repeatDays = emptySet(),
            enabled = true
        )

        val saved = AlarmHelper.upsertAlarm(this, napItem)
        refreshUi()
        Toast.makeText(
            this,
            "Voice-Locked Power Nap set for ${saved.formattedTime()} (${saved.countdownText()})",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun cancelActivePowerNap() {
        val activeNap = AlarmHelper.getAlarms(this).firstOrNull {
            it.enabled && it.repeatDays.isEmpty() && it.label.startsWith(POWER_NAP_PREFIX)
        } ?: return

        AlarmHelper.deleteAlarm(this, activeNap.id)
        refreshUi()
        Toast.makeText(this, "Power Nap canceled", Toast.LENGTH_SHORT).show()
    }

    private fun updatePowerNapUi() {
        val activeNap = AlarmHelper.getAlarms(this).firstOrNull {
            it.enabled && it.repeatDays.isEmpty() && it.label.startsWith(POWER_NAP_PREFIX)
        }

        val active20 = activeNap?.label == "$POWER_NAP_PREFIX (20m)"
        val active45 = activeNap?.label == "$POWER_NAP_PREFIX (45m)"
        val active90 = activeNap?.label == "$POWER_NAP_PREFIX (90m)"

        nap20Btn.setBackgroundResource(if (active20) R.drawable.bg_tab_active else R.drawable.bg_chip)
        nap45Btn.setBackgroundResource(if (active45) R.drawable.bg_tab_active else R.drawable.bg_chip)
        nap90Btn.setBackgroundResource(if (active90) R.drawable.bg_tab_active else R.drawable.bg_chip)

        if (activeNap != null) {
            napStatusText.text = "Active • Wakes you at ${activeNap.formattedTime()} (${activeNap.countdownText()})"
            napStatusText.setTextColor(0xFFB7E7CE.toInt())
            napCancelBtn.visibility = View.VISIBLE
        } else {
            napStatusText.text = "1-tap nap alarm — requires your voice to turn off"
            napStatusText.setTextColor(0xFF8FA9A0.toInt())
            napCancelBtn.visibility = View.GONE
        }
    }

    // --- Timer Controls & Countdown ---

    private fun setupTimerControls() {
        tmHourUpBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupHours = (setupHours + 1) % 24
            clearPresetSelection()
            updateTimerSetupDisplay()
        }
        tmHourDownBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupHours = (setupHours + 23) % 24
            clearPresetSelection()
            updateTimerSetupDisplay()
        }
        tmMinUpBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupMinutes = (setupMinutes + 1) % 60
            clearPresetSelection()
            updateTimerSetupDisplay()
        }
        tmMinDownBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupMinutes = (setupMinutes + 59) % 60
            clearPresetSelection()
            updateTimerSetupDisplay()
        }
        tmSecUpBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupSeconds = (setupSeconds + 5) % 60
            clearPresetSelection()
            updateTimerSetupDisplay()
        }
        tmSecDownBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            setupSeconds = (setupSeconds + 55) % 60
            clearPresetSelection()
            updateTimerSetupDisplay()
        }

        tmHourValText.setOnClickListener {
            showTimerNumberInput("Hours (0–23)", setupHours, 23) {
                setupHours = it
                clearPresetSelection()
                updateTimerSetupDisplay()
            }
        }
        tmMinValText.setOnClickListener {
            showTimerNumberInput("Minutes (0–59)", setupMinutes, 59) {
                setupMinutes = it
                clearPresetSelection()
                updateTimerSetupDisplay()
            }
        }
        tmSecValText.setOnClickListener {
            showTimerNumberInput("Seconds (0–59)", setupSeconds, 59) {
                setupSeconds = it
                clearPresetSelection()
                updateTimerSetupDisplay()
            }
        }

        tmAddPresetBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            showAddTimerPresetDialog()
        }

        tmRingtoneBtn.setOnClickListener {
            showTimerRingtoneDialog()
        }

        tmActiveToneText.setOnClickListener {
            showTimerRingtoneDialog()
        }

        tmStartBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            val totalMs = ((setupHours * 3600L) + (setupMinutes * 60L) + setupSeconds) * 1000L
            if (totalMs <= 0L) {
                Toast.makeText(this, "Set a duration greater than 0 seconds", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val label = tmLabelInput.text.toString().trim()
            TimerHelper.startNew(this, totalMs, label)
            syncTimerUi()
            startTimerTickerIfNeeded()
        }

        tmAddOneMinBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            TimerHelper.addOneMinute(this)
            syncTimerUi()
            startTimerTickerIfNeeded()
        }

        tmResetBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            TimerHelper.reset(this)
            handler.removeCallbacks(timerTicker)
            syncTimerUi()
        }

        tmPauseResumeBtn.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (TimerService.isRinging) {
                TimerHelper.reset(this)
                handler.removeCallbacks(timerTicker)
                syncTimerUi()
                return@setOnClickListener
            }

            val state = TimerHelper.getState(this)
            if (state.isRunning) {
                TimerHelper.pause(this)
                handler.removeCallbacks(timerTicker)
            } else {
                TimerHelper.resume(this)
                startTimerTickerIfNeeded()
            }
            syncTimerUi()
        }
    }

    private fun clearPresetSelection() {
        if (selectedPresetId != -1L) {
            selectedPresetId = -1L
            renderTimerPresetsList()
        }
    }

    private fun renderTimerPresetsList() {
        tmPresetsListContainer.removeAllViews()
        val presets = TimerHelper.getPresets(this)

        if (presets.isEmpty()) {
            tmEmptyPresetsText.visibility = View.VISIBLE
            return
        }
        tmEmptyPresetsText.visibility = View.GONE

        val dp = resources.displayMetrics.density

        for (preset in presets) {
            val isSelected = preset.id == selectedPresetId

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (isSelected) R.drawable.bg_tab_active else R.drawable.bg_card)
                setPadding((18 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt())
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * dp).toInt()
                }
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    setupHours = preset.hours
                    setupMinutes = preset.minutes
                    setupSeconds = preset.seconds
                    selectedPresetId = preset.id
                    tmLabelInput.setText(preset.label)
                    updateTimerSetupDisplay()
                    renderTimerPresetsList()
                }
                setOnLongClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    setupHours = preset.hours
                    setupMinutes = preset.minutes
                    setupSeconds = preset.seconds
                    selectedPresetId = preset.id
                    tmLabelInput.setText(preset.label)
                    updateTimerSetupDisplay()
                    renderTimerPresetsList()

                    val ms = preset.totalMillis()
                    if (ms > 0L) {
                        TimerHelper.startNew(this@MainActivity, ms, preset.label)
                        syncTimerUi()
                        startTimerTickerIfNeeded()
                    }
                    true
                }
            }

            val nameText = TextView(this).apply {
                text = preset.label
                textSize = 16f
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(0xFFEDF7F2.toInt())
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val durationText = TextView(this).apply {
                text = preset.formattedDuration()
                textSize = 17f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(if (isSelected) 0xFFEDF7F2.toInt() else 0xFFB7E7CE.toInt())
            }

            val deleteBtn = TextView(this).apply {
                text = "✕"
                textSize = 14f
                setTextColor(if (isSelected) 0xFFB7E7CE.toInt() else 0xFF6B857C.toInt())
                setPadding((14 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    TimerHelper.deletePreset(this@MainActivity, preset.id)
                    if (selectedPresetId == preset.id) selectedPresetId = -1L
                    renderTimerPresetsList()
                }
            }

            card.addView(nameText)
            card.addView(durationText)
            card.addView(deleteBtn)
            tmPresetsListContainer.addView(card)
        }
    }

    private fun showAddTimerPresetDialog() {
        val dp = resources.displayMetrics.density
        val pad = (18 * dp).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, (4 * dp).toInt())
        }

        val nameInput = EditText(this).apply {
            hint = "Timer name (e.g. Physics, Reading)"
            setSingleLine(true)
            val draft = tmLabelInput.text.toString().trim()
            if (draft.isNotEmpty()) setText(draft)
        }

        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * dp).toInt()
            }
        }

        fun makeTimeField(hintText: String, initialVal: Int): EditText {
            return EditText(this).apply {
                hint = hintText
                inputType = InputType.TYPE_CLASS_NUMBER
                gravity = Gravity.CENTER
                setText(initialVal.toString())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins((4 * dp).toInt(), 0, (4 * dp).toInt(), 0)
                }
            }
        }

        val hInput = makeTimeField("Hr", setupHours)
        val mInput = makeTimeField("Min", setupMinutes)
        val sInput = makeTimeField("Sec", setupSeconds)

        timeRow.addView(hInput)
        timeRow.addView(mInput)
        timeRow.addView(sInput)

        val hintCaption = TextView(this).apply {
            text = "Hours : Minutes : Seconds (Long-press any card to start immediately)"
            textSize = 11f
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }

        container.addView(nameInput)
        container.addView(timeRow)
        container.addView(hintCaption)

        AlertDialog.Builder(this)
            .setTitle("Add Frequently Used Timer")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val label = nameInput.text.toString().trim().ifBlank { "Custom Timer" }
                val h = (hInput.text.toString().toIntOrNull() ?: 0).coerceIn(0, 23)
                val m = (mInput.text.toString().toIntOrNull() ?: 0).coerceIn(0, 59)
                val s = (sInput.text.toString().toIntOrNull() ?: 0).coerceIn(0, 59)

                if (h == 0 && m == 0 && s == 0) {
                    Toast.makeText(this, "Duration must be greater than 0", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val added = TimerHelper.addPreset(this, label, h, m, s)
                setupHours = added.hours
                setupMinutes = added.minutes
                setupSeconds = added.seconds
                selectedPresetId = added.id
                tmLabelInput.setText(added.label)
                updateTimerSetupDisplay()
                renderTimerPresetsList()
                Toast.makeText(this, "Saved \"${added.label}\" (${added.formattedDuration()})", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTimerRingtoneDialog() {
        val options = arrayOf(
            "System Alarm Tone (Default)",
            "Gentle Notification Chime",
            "Vibrate Only (Silent)",
            "Pick from System Ringtones...",
            "Pick Custom Audio File (MP3 / WAV)..."
        )
        AlertDialog.Builder(this)
            .setTitle("Timer Alert Sound")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        TimerHelper.saveRingtone(this, TimerHelper.TONE_DEFAULT, "System Alarm Tone")
                        updateTimerToneLabels()
                    }
                    1 -> {
                        TimerHelper.saveRingtone(this, TimerHelper.TONE_GENTLE, "Gentle Chime")
                        updateTimerToneLabels()
                    }
                    2 -> {
                        TimerHelper.saveRingtone(this, TimerHelper.TONE_SILENT, "Vibrate Only")
                        updateTimerToneLabels()
                    }
                    3 -> launchTimerSystemRingtonePicker()
                    4 -> timerAudioFileLauncher.launch(arrayOf("audio/*"))
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchTimerSystemRingtonePicker() {
        val saved = TimerHelper.getRingtoneUri(this)
        val existingUri = when (saved) {
            TimerHelper.TONE_DEFAULT, TimerHelper.TONE_GENTLE, TimerHelper.TONE_SILENT ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            else -> try {
                Uri.parse(saved)
            } catch (_: Exception) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            }
        }

        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Timer Sound")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        try {
            timerSystemRingtoneLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "System picker unavailable — try Custom Audio File.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resolveAudioDisplayName(uri: Uri): String {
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

    private fun updateTimerToneLabels() {
        val name = TimerHelper.getRingtoneName(this)
        tmRingtoneBtn.text = "♪ Sound: $name"
        tmActiveToneText.text = "♪ $name  (tap to change)"
    }

    private fun showTimerNumberInput(title: String, current: Int, maxVal: Int, onApply: (Int) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(current.toString())
            setSelection(text.length)
            gravity = Gravity.CENTER
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Set") { _, _ ->
                val value = (input.text.toString().toIntOrNull() ?: current).coerceIn(0, maxVal)
                onApply(value)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateTimerSetupDisplay() {
        tmHourValText.text = String.format(Locale.US, "%02d", setupHours)
        tmMinValText.text = String.format(Locale.US, "%02d", setupMinutes)
        tmSecValText.text = String.format(Locale.US, "%02d", setupSeconds)
    }

    private fun syncTimerUi() {
        val state = TimerHelper.getState(this)
        val ringing = TimerService.isRinging

        if (!state.isActive && !ringing) {
            timerSetupGroup.visibility = View.VISIBLE
            timerActiveGroup.visibility = View.GONE
            return
        }

        timerSetupGroup.visibility = View.GONE
        timerActiveGroup.visibility = View.VISIBLE

        if (state.label.isNotBlank()) {
            tmActiveLabelText.visibility = View.VISIBLE
            tmActiveLabelText.text = state.label
        } else {
            tmActiveLabelText.visibility = View.GONE
        }

        timerDial.updateState(
            remaining = if (ringing) 0L else state.remainingMs,
            total = state.totalMs,
            endAtWallMs = state.endWallMs,
            running = state.isRunning,
            ringing = ringing
        )

        when {
            ringing -> {
                tmPauseResumeBtn.text = "Stop"
                tmPauseResumeBtn.backgroundTintList = ColorStateList.valueOf(0xFFE5C185.toInt())
                tmPauseResumeBtn.setTextColor(0xFF070C0B.toInt())
                tmResetBtn.text = "Dismiss"
            }
            state.isRunning -> {
                tmPauseResumeBtn.text = "Pause"
                tmPauseResumeBtn.backgroundTintList = ColorStateList.valueOf(0xFF1D3B34.toInt())
                tmPauseResumeBtn.setTextColor(0xFFB7E7CE.toInt())
                tmResetBtn.text = "Reset"
            }
            else -> {
                tmPauseResumeBtn.text = "Resume"
                tmPauseResumeBtn.backgroundTintList = ColorStateList.valueOf(0xFF15574A.toInt())
                tmPauseResumeBtn.setTextColor(0xFFEDF7F2.toInt())
                tmResetBtn.text = "Reset"
            }
        }
    }

    private fun startTimerTickerIfNeeded() {
        handler.removeCallbacks(timerTicker)
        val state = TimerHelper.getState(this)
        if (activeTabIndex == TAB_TIMER && (state.isRunning || TimerService.isRinging)) {
            handler.post(timerTicker)
        }
    }

    // --- Stopwatch & Lap Tracking ---

    private fun currentStopwatchMs(): Long {
        return if (swRunning) {
            swAccumulatedMs + (SystemClock.elapsedRealtime() - swStartElapsedMs)
        } else {
            swAccumulatedMs
        }
    }

    private fun toggleStopwatch() {
        if (swRunning) {
            swAccumulatedMs += SystemClock.elapsedRealtime() - swStartElapsedMs
            swRunning = false
            handler.removeCallbacks(swTicker)
        } else {
            swStartElapsedMs = SystemClock.elapsedRealtime()
            swRunning = true
            handler.removeCallbacks(swTicker)
            handler.post(swTicker)
        }
        updateStopwatchControls()
        updateStopwatchDial()
    }

    private fun recordStopwatchLap() {
        val total = currentStopwatchMs()
        val split = (total - swLastLapTotalMs).coerceAtLeast(0L)
        swLastLapTotalMs = total
        swLaps.add(LapEntry(number = swLaps.size + 1, lapMs = split, totalMs = total))
        renderStopwatchLaps()
        updateStopwatchDial()
    }

    private fun resetStopwatch() {
        swRunning = false
        swAccumulatedMs = 0L
        swStartElapsedMs = 0L
        swLastLapTotalMs = 0L
        swLaps.clear()
        handler.removeCallbacks(swTicker)
        updateStopwatchControls()
        updateStopwatchDial()
        renderStopwatchLaps()
    }

    private fun updateStopwatchDial() {
        val total = currentStopwatchMs()
        val currentLap = (total - swLastLapTotalMs).coerceAtLeast(0L)
        stopwatchDial.updateState(
            elapsed = total,
            lapElapsed = currentLap,
            hasLaps = swLaps.isNotEmpty(),
            running = swRunning
        )
    }

    private fun updateStopwatchControls() {
        val hasTime = currentStopwatchMs() > 0L

        if (swRunning) {
            swStartPauseBtn.text = "Pause"
            swStartPauseBtn.backgroundTintList = ColorStateList.valueOf(0xFF1D3B34.toInt())
            swStartPauseBtn.setTextColor(0xFFB7E7CE.toInt())

            swLapResetBtn.text = "Lap"
            swLapResetBtn.isEnabled = true
            swLapResetBtn.alpha = 1.0f
            swLapResetBtn.setTextColor(0xFFEDF7F2.toInt())
        } else if (hasTime) {
            swStartPauseBtn.text = "Resume"
            swStartPauseBtn.backgroundTintList = ColorStateList.valueOf(0xFF15574A.toInt())
            swStartPauseBtn.setTextColor(0xFFEDF7F2.toInt())

            swLapResetBtn.text = "Reset"
            swLapResetBtn.isEnabled = true
            swLapResetBtn.alpha = 1.0f
            swLapResetBtn.setTextColor(0xFFE5A97C.toInt())
        } else {
            swStartPauseBtn.text = "Start"
            swStartPauseBtn.backgroundTintList = ColorStateList.valueOf(0xFF15574A.toInt())
            swStartPauseBtn.setTextColor(0xFFEDF7F2.toInt())

            swLapResetBtn.text = "Lap"
            swLapResetBtn.isEnabled = false
            swLapResetBtn.alpha = 0.42f
            swLapResetBtn.setTextColor(0xFF8FA9A0.toInt())
        }
    }

    private fun renderStopwatchLaps() {
        swLapsContainer.removeAllViews()
        swLapsHeader.text = if (swLaps.isEmpty()) "LAPS" else "LAPS (${swLaps.size})"

        if (swLaps.isEmpty()) {
            swEmptyLapsText.visibility = View.VISIBLE
            return
        }
        swEmptyLapsText.visibility = View.GONE

        val dp = resources.displayMetrics.density
        val minLap = if (swLaps.size >= 2) swLaps.minOf { it.lapMs } else -1L
        val maxLap = if (swLaps.size >= 2) swLaps.maxOf { it.lapMs } else -1L

        for (entry in swLaps.asReversed()) {
            val isFastest = minLap >= 0L && entry.lapMs == minLap && minLap != maxLap
            val isSlowest = maxLap >= 0L && entry.lapMs == maxLap && minLap != maxLap

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * dp).toInt()
                }
            }

            val indexLabel = TextView(this).apply {
                text = String.format(Locale.US, "Lap %02d", entry.number)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(
                    when {
                        isFastest -> 0xFF2E9E7E.toInt()
                        isSlowest -> 0xFFE5C185.toInt()
                        else -> 0xFFEDF7F2.toInt()
                    }
                )
            }
            row.addView(indexLabel)

            if (isFastest || isSlowest) {
                val badge = TextView(this).apply {
                    text = if (isFastest) "FAST" else "SLOW"
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setBackgroundResource(R.drawable.bg_chip)
                    setTextColor(if (isFastest) 0xFFB7E7CE.toInt() else 0xFFE5C185.toInt())
                    setPadding((7 * dp).toInt(), (2 * dp).toInt(), (7 * dp).toInt(), (2 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = (8 * dp).toInt()
                    }
                }
                row.addView(badge)
            }

            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
            row.addView(spacer)

            val splitText = TextView(this).apply {
                text = "+${formatStopwatchTime(entry.lapMs)}"
                textSize = 13f
                typeface = Typeface.MONOSPACE
                setTextColor(if (isFastest) 0xFF2E9E7E.toInt() else 0xFF8FA9A0.toInt())
                setPadding(0, 0, (12 * dp).toInt(), 0)
            }
            row.addView(splitText)

            val totalText = TextView(this).apply {
                text = formatStopwatchTime(entry.totalMs)
                textSize = 14f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                setTextColor(0xFFEDF7F2.toInt())
            }
            row.addView(totalText)

            swLapsContainer.addView(row)
        }
    }

    private fun formatStopwatchTime(ms: Long): String {
        val totalSecs = ms / 1000L
        val hours = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        val centis = (ms % 1000L) / 10L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d.%02d", hours, mins, secs, centis)
        } else {
            String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis)
        }
    }

    // --- Lifecycle ---

    override fun onResume() {
        super.onResume()
        if (AlarmService.isRinging) {
            openRingScreen()
            return
        }
        if (TimerService.isRinging && activeTabIndex != TAB_TIMER) {
            selectTab(TAB_TIMER, animate = false)
        }
        refreshUi()
        updateTimerToneLabels()
        renderTimerPresetsList()
        syncTimerUi()
        renderStatsTab()

        handler.removeCallbacks(countdownTicker)
        handler.postDelayed(countdownTicker, 30_000L)

        if (swRunning && activeTabIndex == TAB_STOPWATCH) {
            handler.removeCallbacks(swTicker)
            handler.post(swTicker)
        }

        startTimerTickerIfNeeded()
    }

    override fun onPause() {
        handler.removeCallbacks(countdownTicker)
        handler.removeCallbacks(swTicker)
        handler.removeCallbacks(timerTicker)
        super.onPause()
    }

    // --- Alarm Dashboard ---

    private fun openAlarmEditor(alarmId: Int) {
        val intent = Intent(this, AlarmEditorActivity::class.java).apply {
            if (alarmId > 0) {
                putExtra(AlarmEditorActivity.EXTRA_EDIT_ALARM_ID, alarmId)
            }
        }
        startActivity(intent)
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun openRingScreen() {
        val intent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun refreshUi() {
        renderAlarmsList()
        updateAlertBanner()
        updatePowerNapUi()
    }

    private fun updateAlertBanner() {
        val phraseCount = AlarmHelper.getPhrases(this).size
        when {
            !hasFullScreenPermission() -> {
                alertBanner.visibility = View.VISIBLE
                alertBanner.text = "⚠ Full-Screen Alarm is OFF — Tap here to enable"
            }
            !hasOverlayPermission() -> {
                alertBanner.visibility = View.VISIBLE
                alertBanner.text = "⚠ Display Over Apps is OFF — Tap here to enable"
            }
            phraseCount == 0 -> {
                alertBanner.visibility = View.VISIBLE
                alertBanner.text = "⚠ No wake-up phrase saved — Tap here to record one"
            }
            else -> {
                alertBanner.visibility = View.GONE
            }
        }
    }

    private fun renderAlarmsList() {
        alarmsContainer.removeAllViews()
        val alarms = AlarmHelper.getAlarms(this)

        if (alarms.isEmpty()) {
            emptyAlarmsText.visibility = View.VISIBLE
            return
        }
        emptyAlarmsText.visibility = View.GONE

        val dp = resources.displayMetrics.density
        val now = System.currentTimeMillis()

        val thumbStates = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(-android.R.attr.state_checked)
        )
        val thumbColors = intArrayOf(0xFFEDF7F2.toInt(), 0xFF7A948B.toInt())
        val trackColors = intArrayOf(0xFF15574A.toInt(), 0xFF1A2B26.toInt())

        for (alarm in alarms) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding((16 * dp).toInt(), (16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * dp).toInt()
                }
                setOnClickListener {
                    openAlarmEditor(alarmId = alarm.id)
                }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val timeText = TextView(this).apply {
                text = alarm.formattedTime()
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (alarm.enabled) 0xFFEDF7F2.toInt() else 0xFF4B625B.toInt())
            }

            val metaParts = mutableListOf<String>()
            if (alarm.label.isNotBlank()) metaParts.add(alarm.label)
            metaParts.add(alarm.repeatSummary())

            val metaText = TextView(this).apply {
                text = metaParts.joinToString(" • ")
                textSize = 13f
                setPadding(0, (2 * dp).toInt(), 0, 0)
                setTextColor(if (alarm.enabled) 0xFF8FA9A0.toInt() else 0xFF4B625B.toInt())
            }

            val countdownView = TextView(this).apply {
                text = alarm.countdownText(now)
                textSize = 12f
                setPadding(0, (4 * dp).toInt(), 0, 0)
                setTextColor(if (alarm.enabled) 0xFF2E9E7E.toInt() else 0xFF3A4E47.toInt())
            }

            infoCol.addView(timeText)
            infoCol.addView(metaText)
            infoCol.addView(countdownView)

            val toggle = SwitchCompat(this).apply {
                isChecked = alarm.enabled
                thumbTintList = ColorStateList(thumbStates, thumbColors)
                trackTintList = ColorStateList(thumbStates, trackColors)
                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked && !AlarmHelper.hasAnyPhrase(this@MainActivity)) {
                        this.isChecked = false
                        Toast.makeText(
                            this@MainActivity,
                            "Record a wake-up phrase in Settings first!",
                            Toast.LENGTH_SHORT
                        ).show()
                        openSettings()
                        return@setOnCheckedChangeListener
                    }
                    val updated = AlarmHelper.toggleAlarm(this@MainActivity, alarm.id, isChecked)
                    refreshUi()
                    if (updated != null && isChecked) {
                        Toast.makeText(
                            this@MainActivity,
                            updated.countdownText(),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            val deleteBtn = TextView(this).apply {
                text = "✕"
                textSize = 15f
                setTextColor(0xFF6B857C.toInt())
                setPadding((10 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt())
                setOnClickListener {
                    AlarmHelper.deleteAlarm(this@MainActivity, alarm.id)
                    refreshUi()
                    Toast.makeText(this@MainActivity, "Alarm deleted", Toast.LENGTH_SHORT).show()
                }
            }

            card.addView(infoCol)
            card.addView(toggle)
            card.addView(deleteBtn)
            alarmsContainer.addView(card)
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

    private fun hasFullScreenPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    private fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(this)

    private fun openFullScreenSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")
                    )
                )
                return
            }
        } catch (_: Exception) {
        }
        openAppDetails()
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: Exception) {
            openAppDetails()
        }
    }

    private fun openAppDetails() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun requestStartupPermissions() {
        val needed = mutableListOf<String>()
        if (!hasMicPermission()) needed.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownTicker)
        handler.removeCallbacks(swTicker)
        handler.removeCallbacks(timerTicker)
        super.onDestroy()
    }
}