package com.noorsalah.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.widget.SalahWidgetProvider
import java.time.LocalDate
import java.time.LocalTime

class AdhanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = PrayerName.fromKey(intent.getStringExtra(EXTRA_PRAYER)) ?: return
        val hour = intent.getIntExtra(EXTRA_HOUR, LocalTime.now().hour)
        val minute = intent.getIntExtra(EXTRA_MINUTE, LocalTime.now().minute)
        val date = runCatching {
            LocalDate.parse(intent.getStringExtra(EXTRA_DATE))
        }.getOrDefault(LocalDate.now())

        val selectedSound = SalahRepository.getInstance(context).settings.value.adhanSound
        NotificationHelper.triggerAdhanAlert(
            context = context,
            prayer = prayer,
            prayerTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
            date = date,
            sound = selectedSound
        )

        // Immediately schedule the next occurrence (tomorrow) and refresh home widgets
        AdhanScheduler.scheduleUpcomingAdhans(context)
        SalahWidgetProvider.refreshAllWidgets(context)
    }

    companion object {
        const val EXTRA_PRAYER = "extra_prayer"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_DATE = "extra_date"
    }
}
