package com.aditya.Voxa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object StatsHelper {

    private const val PREFS_NAME = "voicelock_stats_prefs"
    private const val KEY_LOGS_JSON = "stats_wake_logs_json"
    private const val KEY_RELAPSE_DATES_JSON = "stats_relapse_dates_json"
    private const val KEY_TOTAL_WAKEUPS = "stats_total_wakeups"
    private const val KEY_TOTAL_SNOOZES = "stats_total_snoozes"
    private const val KEY_VOICE_COUNT = "stats_voice_count"
    private const val KEY_OVERRIDE_COUNT = "stats_override_count"
    private const val KEY_RELAPSE_COUNT = "stats_relapse_count"
    private const val KEY_FASTEST_SEC = "stats_fastest_sec"
    private const val KEY_BEST_STREAK = "stats_best_streak"
    private const val KEY_TOTAL_DISMISS_SEC = "stats_total_dismiss_sec"

    private const val MAX_STORED_LOGS = 180

    enum class DayStatus { NONE, CLEAN, SNOOZED, ROUGH }

    data class WakeLog(
        val timestampMs: Long,
        val dateKey: String,
        val snoozesUsed: Int,
        val dismissSeconds: Int,
        val usedOverride: Boolean
    )

    data class DaySummary(
        val dayLetter: String,
        val dateKey: String,
        val isToday: Boolean,
        val status: DayStatus
    )

    data class StatsSnapshot(
        val grade: String,
        val gradeTitle: String,
        val verdict: String,
        val currentStreak: Int,
        val bestStreak: Int,
        val avgDismissSec: Int,
        val fastestDismissSec: Int,
        val weekSnoozes: Int,
        val allTimeSnoozes: Int,
        val voiceCount: Int,
        val overrideCount: Int,
        val relapseCount: Int,
        val totalWakeUps: Int,
        val lastSevenDays: List<DaySummary>,
        val recentLogs: List<WakeLog>
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun dateKeyFor(timeMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMs))

    fun recordWakeUp(
        context: Context,
        snoozesUsed: Int,
        dismissSeconds: Int,
        usedOverride: Boolean
    ) {
        val now = System.currentTimeMillis()
        val safeSnoozes = snoozesUsed.coerceAtLeast(0)
        val safeSeconds = dismissSeconds.coerceIn(1, 3600)
        val todayKey = dateKeyFor(now)

        val logs = loadLogs(context).toMutableList()
        logs.add(
            WakeLog(
                timestampMs = now,
                dateKey = todayKey,
                snoozesUsed = safeSnoozes,
                dismissSeconds = safeSeconds,
                usedOverride = usedOverride
            )
        )
        while (logs.size > MAX_STORED_LOGS) {
            logs.removeAt(0)
        }
        saveLogs(context, logs)

        val p = prefs(context)
        val totalWakeUps = p.getInt(KEY_TOTAL_WAKEUPS, 0) + 1
        val totalSnoozes = p.getInt(KEY_TOTAL_SNOOZES, 0) + safeSnoozes
        val voiceCount = p.getInt(KEY_VOICE_COUNT, 0) + if (usedOverride) 0 else 1
        val overrideCount = p.getInt(KEY_OVERRIDE_COUNT, 0) + if (usedOverride) 1 else 0
        val totalDismissSec = p.getLong(KEY_TOTAL_DISMISS_SEC, 0L) + safeSeconds.toLong()
        val prevFastest = p.getInt(KEY_FASTEST_SEC, 0)
        val newFastest = if (prevFastest <= 0 || safeSeconds < prevFastest) safeSeconds else prevFastest

        val relapses = loadRelapseDates(context)
        val currentStreak = computeCurrentStreak(logs, relapses)
        val bestStreak = maxOf(p.getInt(KEY_BEST_STREAK, 0), currentStreak)

        p.edit()
            .putInt(KEY_TOTAL_WAKEUPS, totalWakeUps)
            .putInt(KEY_TOTAL_SNOOZES, totalSnoozes)
            .putInt(KEY_VOICE_COUNT, voiceCount)
            .putInt(KEY_OVERRIDE_COUNT, overrideCount)
            .putLong(KEY_TOTAL_DISMISS_SEC, totalDismissSec)
            .putInt(KEY_FASTEST_SEC, newFastest)
            .putInt(KEY_BEST_STREAK, bestStreak)
            .apply()
    }

    fun recordStillInBed(context: Context) {
        val todayKey = dateKeyFor(System.currentTimeMillis())
        val relapses = loadRelapseDates(context).toMutableSet()
        relapses.add(todayKey)
        saveRelapseDates(context, relapses)

        val p = prefs(context)
        p.edit()
            .putInt(KEY_RELAPSE_COUNT, p.getInt(KEY_RELAPSE_COUNT, 0) + 1)
            .apply()
    }

    fun resetAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun getSnapshot(context: Context): StatsSnapshot {
        val p = prefs(context)
        val logs = loadLogs(context)
        val relapseDates = loadRelapseDates(context)

        val totalWakeUps = p.getInt(KEY_TOTAL_WAKEUPS, logs.size)
        val allTimeSnoozes = p.getInt(KEY_TOTAL_SNOOZES, 0)
        val voiceCount = p.getInt(KEY_VOICE_COUNT, 0)
        val overrideCount = p.getInt(KEY_OVERRIDE_COUNT, 0)
        val relapseCount = p.getInt(KEY_RELAPSE_COUNT, 0)
        val fastestSec = p.getInt(KEY_FASTEST_SEC, 0)
        val totalDismissSec = p.getLong(KEY_TOTAL_DISMISS_SEC, 0L)
        val avgDismissSec = if (totalWakeUps > 0) (totalDismissSec / totalWakeUps).toInt() else 0

        // Build last 7 calendar days ending today
        val dayLetters = arrayOf("", "S", "M", "T", "W", "T", "F", "S")
        val logsByDate = logs.groupBy { it.dateKey }
        val last7Keys = mutableListOf<String>()
        val sevenDays = mutableListOf<DaySummary>()

        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val todayKey = dateKeyFor(System.currentTimeMillis())

        for (i in 0 until 7) {
            val key = dateKeyFor(cal.timeInMillis)
            last7Keys.add(key)
            val letter = dayLetters[cal.get(Calendar.DAY_OF_WEEK)]
            val dayLogs = logsByDate[key].orEmpty()
            val hadRelapse = key in relapseDates

            val status = when {
                hadRelapse -> DayStatus.ROUGH
                dayLogs.isEmpty() -> DayStatus.NONE
                dayLogs.any { it.snoozesUsed >= AlarmHelper.MAX_SNOOZES } -> DayStatus.ROUGH
                dayLogs.any { it.snoozesUsed > 0 || it.usedOverride } -> DayStatus.SNOOZED
                else -> DayStatus.CLEAN
            }

            sevenDays.add(
                DaySummary(
                    dayLetter = letter,
                    dateKey = key,
                    isToday = key == todayKey,
                    status = status
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val last7KeySet = last7Keys.toSet()
        val weekLogs = logs.filter { it.dateKey in last7KeySet }
        val weekSnoozes = weekLogs.sumOf { it.snoozesUsed }
        val weekOverrides = weekLogs.count { it.usedOverride }
        val weekRelapses = last7KeySet.count { it in relapseDates }

        val currentStreak = computeCurrentStreak(logs, relapseDates)
        val bestStreak = maxOf(p.getInt(KEY_BEST_STREAK, 0), currentStreak)

        val (grade, gradeTitle) = computeGrade(
            weekLogsCount = weekLogs.size,
            weekSnoozes = weekSnoozes,
            weekOverrides = weekOverrides,
            weekRelapses = weekRelapses
        )
        val roastLevel = RoastHelper.getRoastLevel(context)
        val verdict = buildVerdict(grade, roastLevel, weekSnoozes, weekRelapses, currentStreak)

        return StatsSnapshot(
            grade = grade,
            gradeTitle = gradeTitle,
            verdict = verdict,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            avgDismissSec = avgDismissSec,
            fastestDismissSec = fastestSec,
            weekSnoozes = weekSnoozes,
            allTimeSnoozes = allTimeSnoozes,
            voiceCount = voiceCount,
            overrideCount = overrideCount,
            relapseCount = relapseCount,
            totalWakeUps = totalWakeUps,
            lastSevenDays = sevenDays,
            recentLogs = logs.takeLast(5).reversed()
        )
    }

    private fun computeCurrentStreak(logs: List<WakeLog>, relapseDates: Set<String>): Int {
        if (logs.isEmpty()) return 0
        val byDate = logs.groupBy { it.dateKey }
        val sortedDates = byDate.keys.sortedDescending()
        var streak = 0
        for (date in sortedDates) {
            if (date in relapseDates) break
            val entries = byDate[date].orEmpty()
            val allClean = entries.isNotEmpty() && entries.all { it.snoozesUsed == 0 }
            if (allClean) {
                streak++
            } else {
                break
            }
        }
        return streak
    }

    private fun computeGrade(
        weekLogsCount: Int,
        weekSnoozes: Int,
        weekOverrides: Int,
        weekRelapses: Int
    ): Pair<String, String> {
        if (weekLogsCount == 0 && weekRelapses == 0) {
            return "—" to "No Data Yet"
        }

        val denom = weekLogsCount.coerceAtLeast(1).toDouble()
        val avgSnooze = weekSnoozes / denom
        val overrideRate = weekOverrides / denom
        val score = (100.0 - (avgSnooze * 22.0) - (overrideRate * 25.0) - (weekRelapses * 20.0))
            .coerceIn(0.0, 100.0)

        return when {
            score >= 95.0 && weekSnoozes == 0 && weekRelapses == 0 -> "S" to "Unbreakable"
            score >= 82.0 -> "A" to "Locked In"
            score >= 68.0 -> "B" to "Solid Effort"
            score >= 52.0 -> "C" to "Slipping"
            score >= 35.0 -> "D" to "Pillow Dependent"
            else -> "F" to "Chronically Snoozed"
        }
    }

    private fun buildVerdict(
        grade: String,
        roastLevel: Int,
        weekSnoozes: Int,
        weekRelapses: Int,
        streak: Int
    ): String {
        if (grade == "—") {
            return "Dismiss your first voice-locked alarm to start tracking your discipline."
        }
        if (roastLevel == RoastHelper.LEVEL_OFF) {
            return "7-day summary: $weekSnoozes snooze(s), $streak clean day streak."
        }

        return when (roastLevel) {
            RoastHelper.LEVEL_BRUTAL -> when (grade) {
                "S" -> "Zero snoozes. Honestly terrifying levels of self-control."
                "A" -> "Almost spotless. Don't get comfortable or the blanket wins tomorrow."
                "B" -> "$weekSnoozes snooze(s) this week. Mediocre is still losing to a mattress."
                "C" -> "You negotiated with your alarm $weekSnoozes times. Embarrassing."
                "D" -> "Lost a fistfight with your pillow all week. Try actually standing up."
                else -> "Total collapse. $weekSnoozes snoozes and $weekRelapses relapse(s). Buy a louder siren."
            }
            RoastHelper.LEVEL_FRIENDLY -> when (grade) {
                "S" -> "Incredible consistency! $streak clean day(s) straight with zero snoozes."
                "A" -> "Strong week! You're beating the alarm almost every morning."
                "B" -> "Good momentum — shave off those last $weekSnoozes snooze(s) for an A."
                "C" -> "A few groggy mornings this week. You've got a cleaner streak in you!"
                "D" -> "Tough week getting up. Try putting your phone across the room tonight."
                else -> "Rough stretch, but tomorrow morning is a brand-new reset."
            }
            else -> when (grade) {
                "S" -> "Machine mode. Not a single snooze all week."
                "A" -> "Respectable. Only a minor blink against the snooze button."
                "B" -> "Decent, though your blanket definitely put up a fight ($weekSnoozes snoozes)."
                "C" -> "$weekSnoozes snoozes this week. Your bed has serious leverage over you."
                "D" -> "You hit snooze like it's a side quest. Time to lock back in."
                else -> "Certified professional napper. Your alarm deserves hazard pay."
            }
        }
    }

    private fun loadLogs(context: Context): List<WakeLog> {
        val raw = prefs(context).getString(KEY_LOGS_JSON, "[]") ?: "[]"
        val list = mutableListOf<WakeLog>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    WakeLog(
                        timestampMs = obj.optLong("ts", 0L),
                        dateKey = obj.optString("date", ""),
                        snoozesUsed = obj.optInt("snoozes", 0),
                        dismissSeconds = obj.optInt("sec", 1),
                        usedOverride = obj.optBoolean("override", false)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun saveLogs(context: Context, logs: List<WakeLog>) {
        val arr = JSONArray()
        for (log in logs) {
            arr.put(
                JSONObject().apply {
                    put("ts", log.timestampMs)
                    put("date", log.dateKey)
                    put("snoozes", log.snoozesUsed)
                    put("sec", log.dismissSeconds)
                    put("override", log.usedOverride)
                }
            )
        }
        prefs(context).edit().putString(KEY_LOGS_JSON, arr.toString()).apply()
    }

    private fun loadRelapseDates(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_RELAPSE_DATES_JSON, "[]") ?: "[]"
        val set = mutableSetOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val date = arr.optString(i, "")
                if (date.isNotBlank()) set.add(date)
            }
        } catch (_: Exception) {
        }
        return set
    }

    private fun saveRelapseDates(context: Context, dates: Set<String>) {
        val trimmed = dates.sorted().takeLast(90)
        val arr = JSONArray()
        for (d in trimmed) arr.put(d)
        prefs(context).edit().putString(KEY_RELAPSE_DATES_JSON, arr.toString()).apply()
    }
}