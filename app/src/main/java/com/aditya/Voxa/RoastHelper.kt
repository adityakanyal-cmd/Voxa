package com.aditya.Voxa

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Calendar

object RoastHelper {

    const val LEVEL_OFF = 0
    const val LEVEL_FRIENDLY = 1
    const val LEVEL_SARCASTIC = 2
    const val LEVEL_BRUTAL = 3

    const val ACTION_CHECK_IN = "com.aditya.Voxa.ROAST_CHECK_IN"
    const val ACTION_DAYTIME = "com.aditya.Voxa.ROAST_DAYTIME"
    const val ACTION_BEDTIME = "com.aditya.Voxa.ROAST_BEDTIME"
    const val ACTION_MARK_AWAKE = "com.aditya.Voxa.ROAST_MARK_AWAKE"
    const val ACTION_STILL_IN_BED = "com.aditya.Voxa.ROAST_STILL_IN_BED"

    private const val PREFS_NAME = "voicelock_roast_prefs"
    private const val KEY_ROAST_LEVEL = "roast_level"

    private const val CHANNEL_ID = "voicelock_roasts_v2"

    private const val REQ_CHECK_IN = 9501
    private const val REQ_DAYTIME = 9502
    private const val REQ_BEDTIME = 9503
    private const val REQ_OPEN_APP = 9504
    private const val REQ_MARK_AWAKE = 9505
    private const val REQ_STILL_IN_BED = 9506

    private const val NOTIF_MORNING = 9601
    private const val NOTIF_CHECK_IN = 9602
    private const val NOTIF_DAYTIME = 9603
    private const val NOTIF_BEDTIME = 9604
    private const val NOTIF_RELAPSE = 9605

    private val FRIENDLY_MORNING = listOf(
        "Good morning! You beat the alarm — grab a glass of water and own the day.",
        "Nice work getting up. Keep that momentum going!",
        "Clean start! Today is yours to win."
    )

    private val FRIENDLY_CHECK_IN = listOf(
        "15-minute check-in: still awake and moving?",
        "Quick morning check-in — hope you're up and off to a great start!"
    )

    private val FRIENDLY_DAYTIME = listOf(
        "Midday check-in: take a breath, refocus, and knock out your next task.",
        "Hope your day is going smoothly — stay locked in on what matters most."
    )

    private val FRIENDLY_BEDTIME = listOf(
        "Time to wind down — getting solid sleep tonight makes tomorrow's alarm effortless.",
        "Put the screen away soon so your morning self wakes up sharp."
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getRoastLevel(context: Context): Int =
        prefs(context).getInt(KEY_ROAST_LEVEL, LEVEL_SARCASTIC)

    fun saveRoastLevel(context: Context, level: Int) {
        val clamped = level.coerceIn(LEVEL_OFF, LEVEL_BRUTAL)
        prefs(context).edit().putInt(KEY_ROAST_LEVEL, clamped).apply()
        if (clamped == LEVEL_OFF) {
            cancelAllScheduled(context)
        } else {
            ensureBedtimeNudgeScheduled(context)
        }
    }

    fun nextRoastLevel(current: Int): Int = when (current) {
        LEVEL_SARCASTIC -> LEVEL_BRUTAL
        LEVEL_BRUTAL -> LEVEL_FRIENDLY
        LEVEL_FRIENDLY -> LEVEL_OFF
        else -> LEVEL_SARCASTIC
    }

    fun levelLabel(level: Int): String = when (level) {
        LEVEL_OFF -> "OFF"
        LEVEL_FRIENDLY -> "FRIENDLY"
        LEVEL_BRUTAL -> "BRUTAL"
        else -> "SARCASTIC"
    }

    fun onAlarmDismissed(context: Context, snoozesUsed: Int) {
        val level = getRoastLevel(context)
        if (level == LEVEL_OFF) return

        // 1. Immediate morning post-dismiss notification
        val title = when {
            level == LEVEL_FRIENDLY && snoozesUsed == 0 -> "Clean Wake-Up!"
            level == LEVEL_FRIENDLY -> "Up After $snoozesUsed Snooze(s)"
            snoozesUsed == 0 && level == LEVEL_BRUTAL -> "Finally Vertical."
            snoozesUsed == 0 -> "Oh Look, You're Awake"
            level == LEVEL_BRUTAL -> "$snoozesUsed Snooze(s)? Embarrassing."
            else -> "$snoozesUsed Snooze(s) Later..."
        }
        val body = if (level == LEVEL_FRIENDLY) {
            FRIENDLY_MORNING.random()
        } else {
            RoastLibrary.nextMorningRoast(context)
        }
        postNotification(context, NOTIF_MORNING, title, body, withCheckInActions = false)

        // 2. Schedule 15-minute "Still in Bed?" check-in
        val now = System.currentTimeMillis()
        scheduleBroadcast(context, ACTION_CHECK_IN, REQ_CHECK_IN, now + 15L * 60_000L)

        // 3. Schedule daytime reality check (3 to 4.5 hours later, if before 9 PM)
        val delayMinutes = (180..270).random()
        val daytimeCal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.MINUTE, delayMinutes)
        }
        if (daytimeCal.get(Calendar.HOUR_OF_DAY) < 21) {
            scheduleBroadcast(context, ACTION_DAYTIME, REQ_DAYTIME, daytimeCal.timeInMillis)
        }

        ensureBedtimeNudgeScheduled(context)
    }

    fun ensureBedtimeNudgeScheduled(context: Context) {
        if (getRoastLevel(context) == LEVEL_OFF) {
            cancelBroadcast(context, ACTION_BEDTIME, REQ_BEDTIME)
            return
        }

        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now + 60_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        scheduleBroadcast(context, ACTION_BEDTIME, REQ_BEDTIME, cal.timeInMillis)
    }

    fun showCheckInNotification(context: Context) {
        val level = getRoastLevel(context)
        if (level == LEVEL_OFF) return

        val title = when (level) {
            LEVEL_FRIENDLY -> "15-Minute Check-In"
            LEVEL_BRUTAL -> "15-Minute Audit"
            else -> "Be Honest With Me"
        }
        val body = if (level == LEVEL_FRIENDLY) {
            FRIENDLY_CHECK_IN.random()
        } else {
            RoastLibrary.nextCheckInRoast(context)
        }
        postNotification(context, NOTIF_CHECK_IN, title, body, withCheckInActions = true)
    }

    fun showDaytimeRoast(context: Context) {
        val level = getRoastLevel(context)
        if (level == LEVEL_OFF) return

        val title = when (level) {
            LEVEL_FRIENDLY -> "Midday Check-In"
            LEVEL_BRUTAL -> "Reality Check"
            else -> "Quick Productivity Audit"
        }
        val body = if (level == LEVEL_FRIENDLY) {
            FRIENDLY_DAYTIME.random()
        } else {
            RoastLibrary.nextDaytimeRoast(context)
        }
        postNotification(context, NOTIF_DAYTIME, title, body, withCheckInActions = false)
    }

    fun showBedtimeNudge(context: Context) {
        val level = getRoastLevel(context)
        if (level == LEVEL_OFF) return

        val title = when (level) {
            LEVEL_FRIENDLY -> "Bedtime Reminder"
            LEVEL_BRUTAL -> "Put The Phone Down."
            else -> "Still Scrolling?"
        }
        val body = if (level == LEVEL_FRIENDLY) {
            FRIENDLY_BEDTIME.random()
        } else {
            RoastLibrary.nextBedtimeRoast(context)
        }
        postNotification(context, NOTIF_BEDTIME, title, body, withCheckInActions = false)

        // Reschedule for tomorrow night
        ensureBedtimeNudgeScheduled(context)
    }

    fun handleMarkAwake(context: Context) {
        cancelNotification(context, NOTIF_CHECK_IN)
    }

    fun handleStillInBed(context: Context) {
        cancelNotification(context, NOTIF_CHECK_IN)
        StatsHelper.recordStillInBed(context)

        val level = getRoastLevel(context)
        if (level == LEVEL_OFF) return

        val title = when (level) {
            LEVEL_FRIENDLY -> "Time to Get Moving!"
            LEVEL_BRUTAL -> "Caught Lacking 💀"
            else -> "Exposed Yourself 💀"
        }
        val body = if (level == LEVEL_FRIENDLY) {
            "No worries — throw the blanket off right now and stand up for 10 seconds!"
        } else {
            RoastLibrary.nextCheckInRoast(context)
        }
        postNotification(context, NOTIF_RELAPSE, title, body, withCheckInActions = false)
    }

    fun showTestRoast(context: Context) {
        val level = getRoastLevel(context)
        val title = "Roast Preview (${levelLabel(level)})"
        val body = if (level == LEVEL_FRIENDLY) {
            FRIENDLY_MORNING.random()
        } else {
            RoastLibrary.nextAnyRoast(context)
        }
        postNotification(context, NOTIF_DAYTIME, title, body, withCheckInActions = false)
    }

    private fun cancelAllScheduled(context: Context) {
        cancelBroadcast(context, ACTION_CHECK_IN, REQ_CHECK_IN)
        cancelBroadcast(context, ACTION_DAYTIME, REQ_DAYTIME)
        cancelBroadcast(context, ACTION_BEDTIME, REQ_BEDTIME)
    }

    private fun scheduleBroadcast(context: Context, action: String, reqCode: Int, triggerAtMs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context.applicationContext, RoastReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    private fun cancelBroadcast(context: Context, action: String, reqCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context.applicationContext, RoastReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context.applicationContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Voice-Lock Roasts & Check-Ins",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Sarcastic wake-up roasts, 15-minute check-ins, and bedtime nudges"
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun postNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String,
        withCheckInActions: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)

        val openIntent = Intent(context.applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (notifId == NOTIF_RELAPSE) {
                putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_STATS)
            }
        }
        val openPi = PendingIntent.getActivity(
            context.applicationContext,
            REQ_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context.applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tab_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        if (withCheckInActions) {
            val upIntent = Intent(context.applicationContext, RoastReceiver::class.java).apply {
                action = ACTION_MARK_AWAKE
            }
            val upPi = PendingIntent.getBroadcast(
                context.applicationContext,
                REQ_MARK_AWAKE,
                upIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val bedIntent = Intent(context.applicationContext, RoastReceiver::class.java).apply {
                action = ACTION_STILL_IN_BED
            }
            val bedPi = PendingIntent.getBroadcast(
                context.applicationContext,
                REQ_STILL_IN_BED,
                bedIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(0, "I'm Up ✅", upPi)
            builder.addAction(0, "Still in Bed 💀", bedPi)
        }

        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(notifId, builder.build())
        } catch (_: Exception) {
        }
    }

    private fun cancelNotification(context: Context, notifId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notifId)
    }
}