package com.noorsalah.app

import android.app.Application
import com.noorsalah.app.notifications.AdhanScheduler
import com.noorsalah.app.notifications.NotificationHelper
import com.noorsalah.app.notifications.WeeklyReflectionScheduler
import com.noorsalah.app.sync.CloudSyncManager
import com.noorsalah.app.widget.SalahWidgetProvider

class NoorSalahApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        AdhanScheduler.scheduleUpcomingAdhans(this)
        WeeklyReflectionScheduler.syncSchedule(this)
        CloudSyncManager.getInstance(this)
        SalahWidgetProvider.refreshAllWidgets(this)
    }
}
