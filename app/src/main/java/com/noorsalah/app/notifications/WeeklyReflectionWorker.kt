package com.noorsalah.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.engine.PrayerTimeCalculator
import com.noorsalah.app.engine.WeeklyReflectionEngine
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class WeeklyReflectionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = SalahRepository.getInstance(applicationContext)
        val settings = repo.settings.value
        val zone = settings.resolvedZoneId()
        val today = LocalDate.now(zone)
        val dates = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val logs = repo.getLogs(dates.first(), dates.last())
        val todayTimes = PrayerTimeCalculator.calculate(
            date = today,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        ).orderedEntries().toMap()

        val reflection = WeeklyReflectionEngine.evaluate(
            dates = dates,
            logsByDate = logs,
            today = today,
            now = LocalTime.now(zone),
            todayPrayerTimes = todayTimes
        )

        NotificationHelper.createChannels(applicationContext)
        NotificationHelper.showWeeklyReflectionNotification(applicationContext, reflection)
        return Result.success()
    }
}

object WeeklyReflectionScheduler {
    private const val UNIQUE_WORK_NAME = "noor_salah_weekly_reflection"

    fun syncSchedule(context: Context) {
        val settings = SalahRepository.getInstance(context).settings.value
        val workManager = WorkManager.getInstance(context)

        if (!settings.weeklyDigestEnabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val now = LocalDateTime.now()
        var nextRun = now.with(TemporalAdjusters.nextOrSame(settings.weeklyDigestDay))
            .withHour(settings.weeklyDigestHour)
            .withMinute(0)
            .withSecond(0)
            .withNano(0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusWeeks(1)
        }

        val initialDelayMinutes = Duration.between(now, nextRun).toMinutes().coerceAtLeast(1)

        val request = PeriodicWorkRequestBuilder<WeeklyReflectionWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
