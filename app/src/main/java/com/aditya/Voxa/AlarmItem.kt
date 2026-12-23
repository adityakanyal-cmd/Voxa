package com.aditya.Voxa

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val repeatDays: Set<Int> = emptySet(),
    val enabled: Boolean = true
) {
    fun formattedTime(use24Hour: Boolean = false): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }
        val pattern = if (use24Hour) "HH:mm" else "hh:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(cal.timeInMillis))
    }

    fun repeatSummary(): String {
        if (repeatDays.isEmpty()) return "One-time"
        if (repeatDays.size == 7) return "Every day"

        val weekdays = setOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY
        )
        val weekends = setOf(Calendar.SATURDAY, Calendar.SUNDAY)

        if (repeatDays == weekdays) return "Weekdays"
        if (repeatDays == weekends) return "Weekends"

        val dayOrder = listOf(
            Calendar.MONDAY to "Mon",
            Calendar.TUESDAY to "Tue",
            Calendar.WEDNESDAY to "Wed",
            Calendar.THURSDAY to "Thu",
            Calendar.FRIDAY to "Fri",
            Calendar.SATURDAY to "Sat",
            Calendar.SUNDAY to "Sun"
        )
        return dayOrder
            .filter { it.first in repeatDays }
            .joinToString(", ") { it.second }
    }

    fun nextTriggerMillis(fromMillis: Long = System.currentTimeMillis()): Long {
        val base = Calendar.getInstance().apply {
            timeInMillis = fromMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDays.isEmpty()) {
            if (base.timeInMillis <= fromMillis) {
                base.add(Calendar.DAY_OF_YEAR, 1)
            }
            return base.timeInMillis
        }

        for (dayOffset in 0..7) {
            val candidate = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            if (candidate.get(Calendar.DAY_OF_WEEK) in repeatDays &&
                candidate.timeInMillis > fromMillis
            ) {
                return candidate.timeInMillis
            }
        }

        base.add(Calendar.DAY_OF_YEAR, 1)
        return base.timeInMillis
    }

    fun countdownText(fromMillis: Long = System.currentTimeMillis()): String {
        if (!enabled) return "Off"
        val diffMs = (nextTriggerMillis(fromMillis) - fromMillis).coerceAtLeast(0L)
        if (diffMs < 60_000L) return "Rings in less than 1m"

        val totalMins = ((diffMs + 59_999L) / 60_000L).toInt()
        val days = totalMins / (24 * 60)
        val hours = (totalMins % (24 * 60)) / 60
        val mins = totalMins % 60

        return when {
            days > 0 -> "Rings in ${days}d ${hours}h ${mins}m"
            hours > 0 && mins > 0 -> "Rings in ${hours}h ${mins}m"
            hours > 0 -> "Rings in ${hours}h"
            else -> "Rings in ${mins}m"
        }
    }

    fun toJson(): JSONObject {
        val daysArray = JSONArray()
        repeatDays.sorted().forEach { daysArray.put(it) }
        return JSONObject().apply {
            put("id", id)
            put("hour", hour)
            put("minute", minute)
            put("label", label)
            put("repeatDays", daysArray)
            put("enabled", enabled)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): AlarmItem {
            val daysSet = mutableSetOf<Int>()
            val arr = obj.optJSONArray("repeatDays")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    daysSet.add(arr.getInt(i))
                }
            }
            return AlarmItem(
                id = obj.getInt("id"),
                hour = obj.getInt("hour"),
                minute = obj.getInt("minute"),
                label = obj.optString("label", ""),
                repeatDays = daysSet,
                enabled = obj.optBoolean("enabled", true)
            )
        }
    }
}