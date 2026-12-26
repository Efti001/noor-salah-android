package com.noorsalah.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanScheduler.scheduleUpcomingAdhans(context)
        WeeklyReflectionScheduler.syncSchedule(context)
    }
}
