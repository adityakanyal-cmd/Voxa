package com.aditya.Voxa

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RoastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            RoastHelper.ACTION_CHECK_IN -> RoastHelper.showCheckInNotification(context)
            RoastHelper.ACTION_DAYTIME -> RoastHelper.showDaytimeRoast(context)
            RoastHelper.ACTION_BEDTIME -> RoastHelper.showBedtimeNudge(context)
            RoastHelper.ACTION_MARK_AWAKE -> RoastHelper.handleMarkAwake(context)
            RoastHelper.ACTION_STILL_IN_BED -> RoastHelper.handleStillInBed(context)
        }
    }
}