package com.aditya.Voxa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val isTemp = intent?.getBooleanExtra(AlarmHelper.EXTRA_IS_TEMP, false) ?: false
        val alarmId = intent?.getIntExtra(AlarmHelper.EXTRA_ALARM_ID, -1) ?: -1

        if (!isTemp && alarmId != -1) {
            AlarmHelper.resetSnoozeCount(context)
            AlarmHelper.pickPhraseForNewRing(context)
            AlarmHelper.onAlarmFired(context, alarmId)
        } else if (isTemp) {
            AlarmHelper.clearAlarmTime(context)
            if (AlarmHelper.getSnoozeCount(context) == 0) {
                AlarmHelper.pickPhraseForNewRing(context)
            }
        }

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}