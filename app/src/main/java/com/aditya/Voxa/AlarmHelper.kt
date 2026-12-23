package com.aditya.Voxa

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object AlarmHelper {
    const val MAX_SNOOZES = 3
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_TEMP = "extra_is_temp"

    const val DEFAULT_RINGTONE_URI = "builtin://siren_alert"
    const val DEFAULT_RINGTONE_NAME = "Siren Alert (Heavy Sleeper)"
    const val SYSTEM_DEFAULT_URI = "system://default"
    const val SYSTEM_DEFAULT_NAME = "System Default Alarm"

    private const val PREFS_NAME = "voice_lock_prefs"
    private const val KEY_PHRASE = "saved_phrase"
    private const val KEY_PHRASES_JSON = "saved_phrases_json"
    private const val KEY_LAST_PHRASE_IDX = "last_phrase_idx"
    private const val KEY_ACTIVE_RING_PHRASE = "active_ring_phrase"
    private const val KEY_RINGTONE_URI = "ringtone_uri"
    private const val KEY_RINGTONE_NAME = "ringtone_name"
    private const val KEY_SNOOZE = "snooze_seconds"
    private const val KEY_SNOOZE_COUNT = "snooze_count"
    private const val KEY_SNOOZE_MODE = "snooze_mode"
    private const val KEY_RING_DURATION_MIN = "ring_duration_minutes"
    private const val KEY_GRADUAL_VOLUME = "gradual_alarm_volume"
    private const val KEY_USE_24H_FORMAT = "use_24h_time_format"
    private const val KEY_TEMP_ALARM_TIME = "temp_alarm_time_millis"
    private const val KEY_ALARMS_JSON = "alarms_list_json"
    private const val KEY_NEXT_ALARM_ID = "next_alarm_id"
    private const val KEY_DEFAULT_ALARMS_SEEDED = "default_alarms_seeded_v1"

    private const val TEMP_ALARM_REQUEST_CODE = 1001
    private const val ALARM_BASE_REQUEST_CODE = 10000

    private val emergencyTemplates = listOf(
        "I am fully awake and out of bed",
        "No more sleeping I am getting up",
        "My alarm won today I am awake",
        "Discipline beats comfort every morning",
        "Feet on the floor time to move"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Ring Duration, Gradual Volume & Time Format ---

    /** Ring duration in minutes. 0 means "Never auto-stop". Default is 5 minutes. */
    fun saveRingDurationMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_RING_DURATION_MIN, minutes.coerceIn(0, 60)).apply()
    }

    fun getRingDurationMinutes(context: Context): Int =
        prefs(context).getInt(KEY_RING_DURATION_MIN, 5)

    fun ringDurationLabel(minutes: Int): String = when (minutes) {
        0 -> "Never"
        1 -> "1 minute"
        else -> "$minutes minutes"
    }

    fun saveGradualVolume(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_GRADUAL_VOLUME, enabled).apply()
    }

    fun isGradualVolumeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GRADUAL_VOLUME, true)

    fun saveUse24HourFormat(context: Context, use24h: Boolean) {
        prefs(context).edit().putBoolean(KEY_USE_24H_FORMAT, use24h).apply()
    }

    fun isUse24HourFormat(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USE_24H_FORMAT, false)

    // --- Rotating Phrase Pool ---

    fun getPhrases(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_PHRASES_JSON, null)
        if (raw != null) {
            val list = mutableListOf<String>()
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i, "").trim()
                    if (p.isNotBlank()) list.add(p)
                }
            } catch (_: Exception) {
            }
            return list
        }

        val legacy = prefs(context).getString(KEY_PHRASE, "").orEmpty().trim()
        if (legacy.isNotBlank()) {
            val migrated = listOf(legacy)
            savePhrasesList(context, migrated)
            return migrated
        }
        return emptyList()
    }

    private fun savePhrasesList(context: Context, phrases: List<String>) {
        val arr = JSONArray()
        phrases.forEach { arr.put(it) }
        prefs(context).edit()
            .putString(KEY_PHRASES_JSON, arr.toString())
            .putString(KEY_PHRASE, phrases.firstOrNull().orEmpty())
            .apply()
    }

    fun hasAnyPhrase(context: Context): Boolean = getPhrases(context).isNotEmpty()

    fun addPhrase(context: Context, phrase: String): Boolean {
        val clean = phrase.trim()
        if (clean.isBlank()) return false

        val current = getPhrases(context).toMutableList()
        val normNew = normalize(clean)
        if (current.any { normalize(it) == normNew }) {
            return false
        }
        current.add(clean)
        savePhrasesList(context, current)
        return true
    }

    fun removePhrase(context: Context, index: Int) {
        val current = getPhrases(context).toMutableList()
        if (index !in current.indices) return
        val removed = current.removeAt(index)
        savePhrasesList(context, current)
        if (prefs(context).getString(KEY_ACTIVE_RING_PHRASE, "") == removed) {
            clearActiveRingPhrase(context)
        }
    }

    fun pickPhraseForNewRing(context: Context): String {
        val pool = getPhrases(context)
        if (pool.isEmpty()) return ""

        val picked = if (pool.size == 1) {
            prefs(context).edit().putInt(KEY_LAST_PHRASE_IDX, 0).apply()
            pool[0]
        } else {
            val lastIdx = prefs(context).getInt(KEY_LAST_PHRASE_IDX, -1)
            var nextIdx = pool.indices.random()
            if (nextIdx == lastIdx) {
                nextIdx = (lastIdx + 1) % pool.size
            }
            prefs(context).edit().putInt(KEY_LAST_PHRASE_IDX, nextIdx).apply()
            pool[nextIdx]
        }

        prefs(context).edit().putString(KEY_ACTIVE_RING_PHRASE, picked).apply()
        return picked
    }

    fun getActiveRingPhrase(context: Context): String {
        val active = prefs(context).getString(KEY_ACTIVE_RING_PHRASE, "").orEmpty().trim()
        if (active.isNotBlank()) return active
        return pickPhraseForNewRing(context)
    }

    fun clearActiveRingPhrase(context: Context) {
        prefs(context).edit().remove(KEY_ACTIVE_RING_PHRASE).apply()
    }

    fun getPhrase(context: Context): String = getPhrases(context).firstOrNull().orEmpty()

    // --- Custom Ringtone Storage ---

    fun saveRingtone(context: Context, uriString: String?, name: String) {
        val editor = prefs(context).edit()
        if (uriString.isNullOrBlank()) {
            editor.putString(KEY_RINGTONE_URI, DEFAULT_RINGTONE_URI)
            editor.putString(KEY_RINGTONE_NAME, DEFAULT_RINGTONE_NAME)
        } else {
            editor.putString(KEY_RINGTONE_URI, uriString)
            editor.putString(KEY_RINGTONE_NAME, name.ifBlank { "Custom Audio" })
        }
        editor.apply()
    }

    fun getRingtoneUri(context: Context): String? {
        val saved = prefs(context).getString(KEY_RINGTONE_URI, null)
        return if (saved.isNullOrBlank()) DEFAULT_RINGTONE_URI else saved
    }

    fun getRingtoneName(context: Context): String {
        val savedUri = prefs(context).getString(KEY_RINGTONE_URI, null)
        if (savedUri.isNullOrBlank()) return DEFAULT_RINGTONE_NAME
        return prefs(context).getString(KEY_RINGTONE_NAME, DEFAULT_RINGTONE_NAME)
            ?: DEFAULT_RINGTONE_NAME
    }

    fun resetRingtone(context: Context) {
        saveRingtone(context, DEFAULT_RINGTONE_URI, DEFAULT_RINGTONE_NAME)
    }

    // --- Snooze & Stop Mode Preferences ---

    fun saveSnoozeSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_SNOOZE, seconds.coerceIn(10, 60)).apply()
    }

    fun getSnoozeSeconds(context: Context): Int =
        prefs(context).getInt(KEY_SNOOZE, 30)

    /** "tap" = Button mode, "slide" = Gesture mode */
    fun saveSnoozeMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_SNOOZE_MODE, mode).apply()
    }

    fun getSnoozeMode(context: Context): String =
        prefs(context).getString(KEY_SNOOZE_MODE, "slide") ?: "slide"

    fun getSnoozeCount(context: Context): Int =
        prefs(context).getInt(KEY_SNOOZE_COUNT, 0)

    fun incrementSnoozeCount(context: Context): Int {
        val next = getSnoozeCount(context) + 1
        prefs(context).edit().putInt(KEY_SNOOZE_COUNT, next).apply()
        return next
    }

    fun resetSnoozeCount(context: Context) {
        prefs(context).edit().putInt(KEY_SNOOZE_COUNT, 0).apply()
    }

    // --- Multi-Alarm CRUD & Default Presets ---

    fun getAlarms(context: Context): List<AlarmItem> {
        val p = prefs(context)
        val raw = p.getString(KEY_ALARMS_JSON, null)
        val list = mutableListOf<AlarmItem>()
        if (raw != null) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    list.add(AlarmItem.fromJson(arr.getJSONObject(i)))
                }
            } catch (_: Exception) {
            }
        }

        if (list.isEmpty() && !p.getBoolean(KEY_DEFAULT_ALARMS_SEEDED, false)) {
            val everyDay = setOf(
                Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
                Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
            )
            val defaults = listOf(
                AlarmItem(
                    id = allocateAlarmId(context),
                    hour = 5,
                    minute = 0,
                    label = "Good Morning • Wake Up",
                    repeatDays = everyDay,
                    enabled = false
                ),
                AlarmItem(
                    id = allocateAlarmId(context),
                    hour = 6,
                    minute = 0,
                    label = "Morning Yoga",
                    repeatDays = everyDay,
                    enabled = false
                ),
                AlarmItem(
                    id = allocateAlarmId(context),
                    hour = 18,
                    minute = 0,
                    label = "Workout",
                    repeatDays = everyDay,
                    enabled = false
                )
            )
            p.edit().putBoolean(KEY_DEFAULT_ALARMS_SEEDED, true).apply()
            saveAlarmsList(context, defaults)
            return defaults
        }

        return list.sortedWith(compareBy<AlarmItem> { it.hour }.thenBy { it.minute }.thenBy { it.id })
    }

    private fun saveAlarmsList(context: Context, alarms: List<AlarmItem>) {
        val arr = JSONArray()
        alarms.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY_ALARMS_JSON, arr.toString()).apply()
    }

    private fun allocateAlarmId(context: Context): Int {
        val nextId = prefs(context).getInt(KEY_NEXT_ALARM_ID, 1)
        prefs(context).edit().putInt(KEY_NEXT_ALARM_ID, nextId + 1).apply()
        return nextId
    }

    fun upsertAlarm(context: Context, item: AlarmItem): AlarmItem {
        val finalItem = if (item.id <= 0) item.copy(id = allocateAlarmId(context)) else item
        val current = getAlarms(context).toMutableList()
        val existingIdx = current.indexOfFirst { it.id == finalItem.id }
        if (existingIdx >= 0) {
            current[existingIdx] = finalItem
        } else {
            current.add(finalItem)
        }
        saveAlarmsList(context, current)

        if (finalItem.enabled) {
            scheduleAlarmItem(context, finalItem)
        } else {
            cancelAlarmItem(context, finalItem.id)
        }
        return finalItem
    }

    fun toggleAlarm(context: Context, alarmId: Int, enabled: Boolean): AlarmItem? {
        val current = getAlarms(context).toMutableList()
        val idx = current.indexOfFirst { it.id == alarmId }
        if (idx == -1) return null

        val updated = current[idx].copy(enabled = enabled)
        current[idx] = updated
        saveAlarmsList(context, current)

        if (enabled) {
            scheduleAlarmItem(context, updated)
        } else {
            cancelAlarmItem(context, alarmId)
        }
        return updated
    }

    fun deleteAlarm(context: Context, alarmId: Int) {
        cancelAlarmItem(context, alarmId)
        val updated = getAlarms(context).filterNot { it.id == alarmId }
        saveAlarmsList(context, updated)
    }

    fun onAlarmFired(context: Context, alarmId: Int) {
        val current = getAlarms(context).toMutableList()
        val idx = current.indexOfFirst { it.id == alarmId }
        if (idx == -1) return

        val item = current[idx]
        if (item.repeatDays.isNotEmpty() && item.enabled) {
            val nextMillis = item.nextTriggerMillis(System.currentTimeMillis() + 65_000L)
            scheduleExactClock(context, item.id, nextMillis, isTemp = false)
        } else {
            current[idx] = item.copy(enabled = false)
            saveAlarmsList(context, current)
        }
    }

    private fun scheduleAlarmItem(context: Context, item: AlarmItem) {
        val triggerMillis = item.nextTriggerMillis()
        scheduleExactClock(context, item.id, triggerMillis, isTemp = false)
    }

    private fun cancelAlarmItem(context: Context, alarmId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(alarmPendingIntent(context, alarmId, isTemp = false))
    }

    fun scheduleAlarmInSeconds(
        context: Context,
        seconds: Int,
        resetSnoozes: Boolean = true
    ): Long {
        if (resetSnoozes) {
            resetSnoozeCount(context)
        }
        val triggerMillis = System.currentTimeMillis() + (seconds * 1000L)
        scheduleExactClock(context, -1, triggerMillis, isTemp = true)
        prefs(context).edit().putLong(KEY_TEMP_ALARM_TIME, triggerMillis).apply()
        return triggerMillis
    }

    fun clearAlarmTime(context: Context) {
        prefs(context).edit().remove(KEY_TEMP_ALARM_TIME).apply()
    }

    fun cancelTempAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(alarmPendingIntent(context, -1, isTemp = true))
        clearAlarmTime(context)
        resetSnoozeCount(context)
    }

    fun getAlarmTimeMillis(context: Context): Long {
        val now = System.currentTimeMillis()
        var earliest = Long.MAX_VALUE

        val tempMillis = prefs(context).getLong(KEY_TEMP_ALARM_TIME, 0L)
        if (tempMillis > now) {
            earliest = min(earliest, tempMillis)
        }

        for (item in getAlarms(context)) {
            if (item.enabled) {
                val next = item.nextTriggerMillis(now)
                if (next > now) {
                    earliest = min(earliest, next)
                }
            }
        }

        return if (earliest == Long.MAX_VALUE) 0L else earliest
    }

    fun rescheduleSavedAlarmIfNeeded(context: Context) {
        for (item in getAlarms(context)) {
            if (item.enabled) {
                scheduleAlarmItem(context, item)
            }
        }

        val tempMillis = prefs(context).getLong(KEY_TEMP_ALARM_TIME, 0L)
        if (tempMillis > 0L) {
            val now = System.currentTimeMillis()
            when {
                tempMillis > now -> scheduleExactClock(context, -1, tempMillis, isTemp = true)
                now - tempMillis <= 30 * 60 * 1000L -> scheduleExactClock(context, -1, now + 5_000L, isTemp = true)
                else -> clearAlarmTime(context)
            }
        }
    }

    private fun scheduleExactClock(
        context: Context,
        alarmId: Int,
        triggerMillis: Long,
        isTemp: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = alarmPendingIntent(context, alarmId, isTemp)
        val showReqCode = if (isTemp) TEMP_ALARM_REQUEST_CODE + 1 else ALARM_BASE_REQUEST_CODE + alarmId + 5000
        val showIntent = PendingIntent.getActivity(
            context,
            showReqCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val info = AlarmManager.AlarmClockInfo(triggerMillis, showIntent)
        try {
            alarmManager.setAlarmClock(info, pendingIntent)
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    private fun alarmPendingIntent(
        context: Context,
        alarmId: Int,
        isTemp: Boolean
    ): PendingIntent {
        val reqCode = if (isTemp) TEMP_ALARM_REQUEST_CODE else ALARM_BASE_REQUEST_CODE + alarmId
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_TEMP, isTemp)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun generateEmergencyChallenge(): String {
        val base = emergencyTemplates.random()
        val code = (100..999).random()
        return "$base $code"
    }

    fun normalize(input: String): String {
        return input
            .lowercase(Locale.ROOT)
            .replace("’", "'")
            .replace(Regex("\\bi'm\\b"), "i am")
            .replace(Regex("\\bdon't\\b"), "do not")
            .replace(Regex("\\bcan't\\b"), "cannot")
            .replace(Regex("\\bwon't\\b"), "will not")
            .replace(Regex("\\bit's\\b"), "it is")
            .replace(Regex("\\blet's\\b"), "let us")
            .replace(Regex("\\bgonna\\b"), "going to")
            .replace(Regex("\\bwanna\\b"), "want to")
            .replace(Regex("\\bgotta\\b"), "got to")
            .replace(Regex("[\\p{P}\\p{S}]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun charSimilarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val dp = Array(b.length + 1) { IntArray(a.length + 1) }
        for (i in 0..b.length) dp[i][0] = i
        for (j in 0..a.length) dp[0][j] = j

        for (i in 1..b.length) {
            for (j in 1..a.length) {
                val cost = if (b[i - 1] == a[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        val maxLen = max(a.length, b.length)
        return (maxLen - dp[b.length][a.length]).toDouble() / maxLen.toDouble()
    }

    private fun wordSimilarity(a: String, b: String): Double {
        val spokenWords = a.split(" ").filter { it.isNotBlank() }
        val expectedWords = b.split(" ").filter { it.isNotBlank() }
        if (spokenWords.isEmpty() || expectedWords.isEmpty()) return 0.0

        val used = BooleanArray(spokenWords.size)
        var scoreSum = 0.0

        for (ew in expectedWords) {
            var bestIdx = -1
            var bestWordScore = 0.0
            for (i in spokenWords.indices) {
                if (used[i]) continue
                val s = charSimilarity(spokenWords[i], ew)
                if (s > bestWordScore) {
                    bestWordScore = s
                    bestIdx = i
                }
            }
            if (bestIdx != -1 && bestWordScore >= 0.70) {
                used[bestIdx] = true
                scoreSum += bestWordScore
            }
        }

        val denom = max(expectedWords.size, spokenWords.size).toDouble()
        return scoreSum / denom
    }

    fun similarity(spoken: String, expected: String): Double {
        val a = normalize(spoken)
        val b = normalize(expected)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        return max(charSimilarity(a, b), wordSimilarity(a, b))
    }

    fun bestMatch(candidates: List<String>, expected: String): Pair<String, Double> {
        var bestText = ""
        var bestScore = 0.0
        for (candidate in candidates) {
            val score = similarity(candidate, expected)
            if (score > bestScore) {
                bestScore = score
                bestText = candidate
            }
        }
        return bestText to bestScore
    }
}