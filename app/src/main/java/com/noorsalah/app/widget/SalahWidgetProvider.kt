package com.noorsalah.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.noorsalah.app.MainActivity
import com.noorsalah.app.R
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.engine.PrayerTimeCalculator
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class SalahWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_QUICK_TICK -> handleQuickTick(context)
            ACTION_TOGGLE_PRAYER -> {
                val prayer = PrayerName.fromKey(intent.getStringExtra(EXTRA_PRAYER)) ?: return
                handleTogglePrayer(context, prayer)
            }
        }
    }

    private fun handleQuickTick(context: Context) {
        val repo = SalahRepository.getInstance(context)
        val settings = repo.settings.value
        val zone = settings.resolvedZoneId()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val times = PrayerTimeCalculator.calculate(
            date = today,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )

        val current = PrayerTimeCalculator.currentPrayer(times, now)
        if (current == null) {
            Toast.makeText(
                context,
                "Fajr hasn't started yet (${times.fajr.format(TIME_12H)}).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val currentStatus = repo.getLogs(today, today)[today]?.get(current) ?: PrayerStatus.UNLOGGED
        val nextStatus = if (currentStatus == PrayerStatus.ON_TIME || currentStatus == PrayerStatus.LATE) {
            PrayerStatus.UNLOGGED
        } else {
            PrayerStatus.ON_TIME
        }
        repo.setPrayerStatus(today, current, nextStatus)
        refreshAllWidgets(context)
    }

    private fun handleTogglePrayer(context: Context, prayer: PrayerName) {
        val repo = SalahRepository.getInstance(context)
        val settings = repo.settings.value
        val zone = settings.resolvedZoneId()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val times = PrayerTimeCalculator.calculate(
            date = today,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )

        val prayerTime = times.timeFor(prayer)
        if (PrayerTimeCalculator.isFuturePrayer(today, prayerTime, today, now)) {
            Toast.makeText(
                context,
                "${prayer.displayName} hasn't started yet (${prayerTime.format(TIME_12H)}).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val existing = repo.getLogs(today, today)[today]?.get(prayer) ?: PrayerStatus.UNLOGGED
        repo.setPrayerStatus(today, prayer, existing.next())
        refreshAllWidgets(context)
    }

    companion object {
        const val ACTION_QUICK_TICK = "com.noorsalah.app.widget.ACTION_QUICK_TICK"
        const val ACTION_TOGGLE_PRAYER = "com.noorsalah.app.widget.ACTION_TOGGLE_PRAYER"
        const val EXTRA_PRAYER = "extra_prayer"

        private val TIME_COMPACT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm")
        private val TIME_12H: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

        fun refreshAllWidgets(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(appContext, SalahWidgetProvider::class.java))
                if (ids.isEmpty()) return
                for (id in ids) {
                    updateSingleWidget(appContext, manager, id)
                }
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val repo = SalahRepository.getInstance(context)
            val settings = repo.settings.value
            val zone = settings.resolvedZoneId()
            val today = LocalDate.now(zone)
            val now = LocalTime.now(zone)

            val times = PrayerTimeCalculator.calculate(
                date = today,
                latitude = settings.latitude,
                longitude = settings.longitude,
                zoneId = zone,
                method = settings.calculationMethod,
                asrSchool = settings.asrSchool
            )
            val todayLogs = repo.getLogs(today, today)[today].orEmpty()
            val currentPrayer = PrayerTimeCalculator.currentPrayer(times, now)
            val nextEntry = times.orderedEntries().firstOrNull { (_, t) -> t.isAfter(now) }

            val prayedCount = todayLogs.values.count {
                it == PrayerStatus.ON_TIME || it == PrayerStatus.LATE
            }

            val views = RemoteViews(context.packageName, R.layout.widget_salah_daily)

            // Header title & subtitle
            val locationShort = settings.locationLabel.substringBefore(",").take(16)
            views.setTextViewText(
                R.id.widgetTitle,
                if (settings.hasResolvedLocation) "Salah · $locationShort" else "Noor Salah"
            )
            val nextLabel = if (nextEntry != null) {
                "Next: ${nextEntry.first.displayName} ${nextEntry.second.format(TIME_12H)}"
            } else {
                "All prayers entered"
            }
            views.setTextViewText(R.id.widgetSubtitle, "$prayedCount/5 prayed · $nextLabel")

            // Open app on header tap
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                7000 + appWidgetId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetHeaderOpenApp, openAppPending)

            // Quick Tick Current Prayer button
            val accentText = ContextCompat.getColor(context, R.color.widget_accent_text)
            val accentColor = ContextCompat.getColor(context, R.color.widget_accent)
            val secondaryText = ContextCompat.getColor(context, R.color.widget_text_secondary)
            val lateColor = ContextCompat.getColor(context, R.color.widget_late)
            val missedColor = ContextCompat.getColor(context, R.color.widget_missed)

            if (currentPrayer != null) {
                val curStatus = todayLogs[currentPrayer] ?: PrayerStatus.UNLOGGED
                val isDone = curStatus == PrayerStatus.ON_TIME || curStatus == PrayerStatus.LATE
                views.setTextViewText(
                    R.id.widgetQuickTickBtn,
                    if (isDone) "✓ ${currentPrayer.displayName} Done" else "✓ Tick ${currentPrayer.displayName}"
                )
                views.setInt(
                    R.id.widgetQuickTickBtn,
                    "setBackgroundResource",
                    if (isDone) R.drawable.widget_action_btn_done_bg else R.drawable.widget_action_btn_bg
                )
                views.setTextColor(
                    R.id.widgetQuickTickBtn,
                    if (isDone) accentColor else accentText
                )

                val quickIntent = Intent(context, SalahWidgetProvider::class.java).apply {
                    action = ACTION_QUICK_TICK
                }
                val quickPending = PendingIntent.getBroadcast(
                    context,
                    7100 + appWidgetId,
                    quickIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widgetQuickTickBtn, quickPending)
            } else {
                // Before Fajr: open app instead of logging future prayer
                views.setTextViewText(R.id.widgetQuickTickBtn, "Fajr ${times.fajr.format(TIME_COMPACT)}")
                views.setInt(R.id.widgetQuickTickBtn, "setBackgroundResource", R.drawable.widget_action_btn_done_bg)
                views.setTextColor(R.id.widgetQuickTickBtn, secondaryText)
                views.setOnClickPendingIntent(R.id.widgetQuickTickBtn, openAppPending)
            }

            // Populate all 5 prayer glance tiles
            val tileSpecs = listOf(
                Triple(PrayerName.FAJR, R.id.tileFajr, Pair(R.id.timeFajr, R.id.statusFajr)),
                Triple(PrayerName.DHUHR, R.id.tileDhuhr, Pair(R.id.timeDhuhr, R.id.statusDhuhr)),
                Triple(PrayerName.ASR, R.id.tileAsr, Pair(R.id.timeAsr, R.id.statusAsr)),
                Triple(PrayerName.MAGHRIB, R.id.tileMaghrib, Pair(R.id.timeMaghrib, R.id.statusMaghrib)),
                Triple(PrayerName.ISHA, R.id.tileIsha, Pair(R.id.timeIsha, R.id.statusIsha))
            )

            for ((prayer, tileId, textIds) in tileSpecs) {
                val (timeId, statusId) = textIds
                val pTime = times.timeFor(prayer)
                val isFuture = PrayerTimeCalculator.isFuturePrayer(today, pTime, today, now)
                val isCurrent = prayer == currentPrayer
                val status = todayLogs[prayer] ?: PrayerStatus.UNLOGGED

                views.setTextViewText(timeId, pTime.format(TIME_COMPACT))
                views.setInt(
                    tileId,
                    "setBackgroundResource",
                    if (isCurrent) R.drawable.widget_tile_active_bg else R.drawable.widget_tile_bg
                )

                val (symbol, symbolColor) = when {
                    isFuture -> "◷" to secondaryText
                    status == PrayerStatus.ON_TIME -> "✓" to accentColor
                    status == PrayerStatus.LATE -> "◔" to lateColor
                    status == PrayerStatus.MISSED -> "✕" to missedColor
                    else -> "○" to secondaryText
                }
                views.setTextViewText(statusId, symbol)
                views.setTextColor(statusId, symbolColor)

                val toggleIntent = Intent(context, SalahWidgetProvider::class.java).apply {
                    action = ACTION_TOGGLE_PRAYER
                    putExtra(EXTRA_PRAYER, prayer.name)
                }
                val togglePending = PendingIntent.getBroadcast(
                    context,
                    7200 + prayer.ordinal * 10 + (appWidgetId % 10),
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(tileId, togglePending)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
