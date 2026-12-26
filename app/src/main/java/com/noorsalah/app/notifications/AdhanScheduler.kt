package com.noorsalah.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.engine.PrayerTimeCalculator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object AdhanScheduler {

    fun scheduleUpcomingAdhans(context: Context) {
        val repo = SalahRepository.getInstance(context)
        val settings = repo.settings.value
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        val zone = settings.resolvedZoneId()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)

        val todayTimes = PrayerTimeCalculator.calculate(
            date = today,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )
        val tomorrowTimes = PrayerTimeCalculator.calculate(
            date = tomorrow,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        for (prayer in PrayerName.entries) {
            val requestCode = 5000 + prayer.ordinal
            val enabled = settings.adhanEnabled[prayer] ?: true

            if (!enabled) {
                cancelPrayerAlarm(context, alarmManager, prayer, requestCode)
                continue
            }

            val todayPrayerDateTime = LocalDateTime.of(today, todayTimes.timeFor(prayer))
            val targetDateTime = if (todayPrayerDateTime.isAfter(now.plusSeconds(15))) {
                todayPrayerDateTime
            } else {
                LocalDateTime.of(tomorrow, tomorrowTimes.timeFor(prayer))
            }

            val triggerAtMillis = targetDateTime.atZone(zone).toInstant().toEpochMilli()
            val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
                putExtra(AdhanAlarmReceiver.EXTRA_PRAYER, prayer.name)
                putExtra(AdhanAlarmReceiver.EXTRA_HOUR, targetDateTime.hour)
                putExtra(AdhanAlarmReceiver.EXTRA_MINUTE, targetDateTime.minute)
                putExtra(AdhanAlarmReceiver.EXTRA_DATE, targetDateTime.toLocalDate().toString())
            }

            val pending = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        }
    }

    private fun cancelPrayerAlarm(
        context: Context,
        alarmManager: AlarmManager,
        prayer: PrayerName,
        requestCode: Int
    ) {
        val intent = Intent(context, AdhanAlarmReceiver::class.java).apply {
            putExtra(AdhanAlarmReceiver.EXTRA_PRAYER, prayer.name)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
    }
}
