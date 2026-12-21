package com.aditya.Voxa

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object TimerHelper {

    private const val PREFS_NAME = "voicelock_timer_prefs"
    private const val KEY_TOTAL_MS = "timer_total_ms"
    private const val KEY_REMAINING_MS = "timer_remaining_ms"
    private const val KEY_END_WALL_MS = "timer_end_wall_ms"
    private const val KEY_IS_RUNNING = "timer_is_running"
    private const val KEY_IS_ACTIVE = "timer_is_active"
    private const val KEY_LABEL = "timer_label"
    private const val KEY_RINGTONE_URI = "timer_ringtone_uri"
    private const val KEY_RINGTONE_NAME = "timer_ringtone_name"
    private const val KEY_PRESETS_JSON = "timer_presets_json"

    const val TONE_DEFAULT = "timer_tone_default"
    const val TONE_GENTLE = "timer_tone_gentle"
    const val TONE_SILENT = "timer_tone_silent"

    private const val REQ_CODE_TIMER_DONE = 9401

    data class TimerState(
        val isActive: Boolean,
        val isRunning: Boolean,
        val totalMs: Long,
        val remainingMs: Long,
        val endWallMs: Long,
        val label: String
    )

    data class TimerPreset(
        val id: Long,
        val label: String,
        val hours: Int,
        val minutes: Int,
        val seconds: Int
    ) {
        fun formattedDuration(): String =
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)

        fun totalMillis(): Long =
            ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Frequently Used Timer Presets ---

    fun getPresets(context: Context): List<TimerPreset> {
        val p = prefs(context)
        if (!p.contains(KEY_PRESETS_JSON)) {
            val defaults = listOf(
                TimerPreset(id = 1L, label = "Study", hours = 0, minutes = 45, seconds = 0),
                TimerPreset(id = 2L, label = "Break", hours = 0, minutes = 15, seconds = 0),
                TimerPreset(id = 3L, label = "Workout", hours = 1, minutes = 0, seconds = 0)
            )
            savePresets(context, defaults)
            return defaults
        }

        val raw = p.getString(KEY_PRESETS_JSON, "[]") ?: "[]"
        val list = mutableListOf<TimerPreset>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TimerPreset(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        label = obj.optString("label", "Timer"),
                        hours = obj.optInt("hours", 0).coerceIn(0, 23),
                        minutes = obj.optInt("minutes", 0).coerceIn(0, 59),
                        seconds = obj.optInt("seconds", 0).coerceIn(0, 59)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun addPreset(context: Context, label: String, hours: Int, minutes: Int, seconds: Int): TimerPreset {
        val current = getPresets(context).toMutableList()
        val cleanLabel = label.trim().ifBlank { "Timer" }
        val newItem = TimerPreset(
            id = System.currentTimeMillis(),
            label = cleanLabel,
            hours = hours.coerceIn(0, 23),
            minutes = minutes.coerceIn(0, 59),
            seconds = seconds.coerceIn(0, 59)
        )
        current.add(newItem)
        savePresets(context, current)
        return newItem
    }

    fun deletePreset(context: Context, id: Long) {
        val updated = getPresets(context).filterNot { it.id == id }
        savePresets(context, updated)
    }

    private fun savePresets(context: Context, presets: List<TimerPreset>) {
        val arr = JSONArray()
        for (preset in presets) {
            val obj = JSONObject().apply {
                put("id", preset.id)
                put("label", preset.label)
                put("hours", preset.hours)
                put("minutes", preset.minutes)
                put("seconds", preset.seconds)
            }
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_PRESETS_JSON, arr.toString()).apply()
    }

    // --- Active Timer State ---

    fun getState(context: Context): TimerState {
        val p = prefs(context)
        val isActive = p.getBoolean(KEY_IS_ACTIVE, false)
        val isRunning = p.getBoolean(KEY_IS_RUNNING, false)
        val totalMs = p.getLong(KEY_TOTAL_MS, 0L)
        val endWallMs = p.getLong(KEY_END_WALL_MS, 0L)
        val savedRemaining = p.getLong(KEY_REMAINING_MS, 0L)
        val label = p.getString(KEY_LABEL, "").orEmpty()

        val remaining = if (isRunning) {
            (endWallMs - System.currentTimeMillis()).coerceAtLeast(0L)
        } else {
            savedRemaining.coerceAtLeast(0L)
        }

        return TimerState(
            isActive = isActive,
            isRunning = isRunning,
            totalMs = totalMs.coerceAtLeast(1L),
            remainingMs = remaining,
            endWallMs = endWallMs,
            label = label
        )
    }

    fun getLabel(context: Context): String =
        prefs(context).getString(KEY_LABEL, "").orEmpty()

    fun getRingtoneUri(context: Context): String =
        prefs(context).getString(KEY_RINGTONE_URI, TONE_DEFAULT) ?: TONE_DEFAULT

    fun getRingtoneName(context: Context): String =
        prefs(context).getString(KEY_RINGTONE_NAME, "System Alarm Tone") ?: "System Alarm Tone"

    fun saveRingtone(context: Context, uriString: String, displayName: String) {
        prefs(context).edit()
            .putString(KEY_RINGTONE_URI, uriString)
            .putString(KEY_RINGTONE_NAME, displayName.ifBlank { "Custom Tone" })
            .apply()
    }

    fun startNew(context: Context, durationMs: Long, label: String = "") {
        if (durationMs <= 0L) return
        val endWall = System.currentTimeMillis() + durationMs
        prefs(context).edit()
            .putBoolean(KEY_IS_ACTIVE, true)
            .putBoolean(KEY_IS_RUNNING, true)
            .putLong(KEY_TOTAL_MS, durationMs)
            .putLong(KEY_REMAINING_MS, durationMs)
            .putLong(KEY_END_WALL_MS, endWall)
            .putString(KEY_LABEL, label.trim())
            .apply()
        scheduleCompletionAlarm(context, endWall)
    }

    fun pause(context: Context) {
        val state = getState(context)
        if (!state.isActive || !state.isRunning) return
        cancelCompletionAlarm(context)
        prefs(context).edit()
            .putBoolean(KEY_IS_RUNNING, false)
            .putLong(KEY_REMAINING_MS, state.remainingMs)
            .putLong(KEY_END_WALL_MS, 0L)
            .apply()
    }

    fun resume(context: Context) {
        val state = getState(context)
        if (!state.isActive || state.isRunning || state.remainingMs <= 0L) return
        val endWall = System.currentTimeMillis() + state.remainingMs
        prefs(context).edit()
            .putBoolean(KEY_IS_RUNNING, true)
            .putLong(KEY_END_WALL_MS, endWall)
            .apply()
        scheduleCompletionAlarm(context, endWall)
    }

    fun addOneMinute(context: Context) {
        val extra = 60_000L
        if (TimerService.isRinging) {
            val existingLabel = getLabel(context)
            TimerService.stopRinging(context)
            startNew(context, extra, existingLabel)
            return
        }

        val state = getState(context)
        if (!state.isActive) return

        val newTotal = state.totalMs + extra
        if (state.isRunning) {
            val newEnd = (state.endWallMs.coerceAtLeast(System.currentTimeMillis())) + extra
            prefs(context).edit()
                .putLong(KEY_TOTAL_MS, newTotal)
                .putLong(KEY_END_WALL_MS, newEnd)
                .apply()
            scheduleCompletionAlarm(context, newEnd)
        } else {
            val newRemaining = state.remainingMs + extra
            prefs(context).edit()
                .putLong(KEY_TOTAL_MS, newTotal)
                .putLong(KEY_REMAINING_MS, newRemaining)
                .apply()
        }
    }

    fun markFinished(context: Context) {
        cancelCompletionAlarm(context)
        prefs(context).edit()
            .putBoolean(KEY_IS_ACTIVE, true)
            .putBoolean(KEY_IS_RUNNING, false)
            .putLong(KEY_REMAINING_MS, 0L)
            .putLong(KEY_END_WALL_MS, 0L)
            .apply()
    }

    fun reset(context: Context) {
        cancelCompletionAlarm(context)
        TimerService.stopRinging(context)
        prefs(context).edit()
            .putBoolean(KEY_IS_ACTIVE, false)
            .putBoolean(KEY_IS_RUNNING, false)
            .putLong(KEY_TOTAL_MS, 0L)
            .putLong(KEY_REMAINING_MS, 0L)
            .putLong(KEY_END_WALL_MS, 0L)
            .putString(KEY_LABEL, "")
            .apply()
    }

    private fun completionPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_TIMER_DONE
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQ_CODE_TIMER_DONE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleCompletionAlarm(context: Context, triggerAtWallMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = completionPendingIntent(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallMs, pi)
        }
    }

    private fun cancelCompletionAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(completionPendingIntent(context))
    }
}