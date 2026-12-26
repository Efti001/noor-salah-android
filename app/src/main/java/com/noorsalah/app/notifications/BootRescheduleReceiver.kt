package com.noorsalah.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noorsalah.app.widget.SalahWidgetProvider

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanScheduler.scheduleUpcomingAdhans(context)
        WeeklyReflectionScheduler.syncSchedule(context)
        SalahWidgetProvider.refreshAllWidgets(context)
    }
}
