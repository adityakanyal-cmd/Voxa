package com.aditya.Voxa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TimerReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TIMER_DONE = "com.aditya.Voxa.ACTION_TIMER_DONE"
        const val ACTION_TIMER_STOP = "com.aditya.Voxa.ACTION_TIMER_STOP"
        const val ACTION_TIMER_ADD_MIN = "com.aditya.Voxa.ACTION_TIMER_ADD_MIN"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_TIMER_DONE -> {
                val state = TimerHelper.getState(context)
                if (state.isActive && state.isRunning) {
                    TimerService.startRinging(context)
                }
            }
            ACTION_TIMER_STOP -> {
                TimerHelper.reset(context)
            }
            ACTION_TIMER_ADD_MIN -> {
                TimerHelper.addOneMinute(context)
            }
        }
    }
}