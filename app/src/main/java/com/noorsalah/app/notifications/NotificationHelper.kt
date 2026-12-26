package com.noorsalah.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.noorsalah.app.MainActivity
import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.data.DuaRepository
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.WeeklyReflection
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object NotificationHelper {
    const val ADHAN_BASIC_CHANNEL_ID = "adhan_alerts_channel"
    const val ADHAN_PLAYBACK_CHANNEL_ID = "adhan_audio_playback_channel"
    const val ADHAN_SILENT_CHANNEL_ID = "adhan_silent_channel"
    const val WEEKLY_CHANNEL_ID = "weekly_reflection_channel"
    private const val WEEKLY_NOTIF_ID = 9001

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Basic notification channel (system chime + vibration)
        val basicAdhanChannel = NotificationChannel(
            ADHAN_BASIC_CHANNEL_ID,
            "Adhan Basic Notifications",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Standard notification chime at each Salah time"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 180, 300)
            setSound(defaultSound, audioAttributes)
        }

        // Full Adhan audio playback channel (silent channel so system ping doesn't overlap the Adhan MP3)
        val playbackChannel = NotificationChannel(
            ADHAN_PLAYBACK_CHANNEL_ID,
            "Full Adhan Audio Playback",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Heads-up controls while the full Adhan audio plays"
            enableVibration(true)
            setSound(null, null)
        }

        // Silent visual-only channel
        val silentChannel = NotificationChannel(
            ADHAN_SILENT_CHANNEL_ID,
            "Silent Prayer Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Visual prayer reminder banner with no sound or vibration"
            enableVibration(false)
            setSound(null, null)
        }

        val weeklyChannel = NotificationChannel(
            WEEKLY_CHANNEL_ID,
            "Weekly Salah Reflection",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Weekly summary of missed prayers, strengths, focus areas, and a daily Dua"
        }

        manager.createNotificationChannel(basicAdhanChannel)
        manager.createNotificationChannel(playbackChannel)
        manager.createNotificationChannel(silentChannel)
        manager.createNotificationChannel(weeklyChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Triggers either full Adhan audio playback (via AdhanPlayerService) or
     * a Basic / Silent notification based on the user's chosen AdhanSound.
     */
    fun triggerAdhanAlert(
        context: Context,
        prayer: PrayerName,
        prayerTime: LocalTime,
        date: LocalDate = LocalDate.now(),
        sound: AdhanSound = AdhanSound.MAKKAH
    ) {
        createChannels(context)
        if (sound.hasFullAdhanAudio) {
            AdhanPlayerService.start(context, prayer, prayerTime, date, sound)
        } else {
            showSimpleAdhanNotification(
                context = context,
                prayer = prayer,
                prayerTime = prayerTime,
                date = date,
                silent = (sound == AdhanSound.SILENT)
            )
        }
    }

    fun buildAdhanPlaybackNotification(
        context: Context,
        prayer: PrayerName,
        prayerTime: LocalTime,
        date: LocalDate,
        sound: AdhanSound,
        notifId: Int
    ): Notification {
        val openPending = openAppPendingIntent(context, prayer.ordinal + 100)
        val markPrayedPending = markPrayedPendingIntent(context, prayer, date, notifId)

        val stopIntent = Intent(context, AdhanPlayerService::class.java).apply {
            action = AdhanPlayerService.ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            context,
            4000 + prayer.ordinal,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedTime = prayerTime.format(timeFormatter)
        return NotificationCompat.Builder(context, ADHAN_PLAYBACK_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Adhan — ${prayer.displayName} ($formattedTime)")
            .setContentText("Playing ${sound.displayName} · ${prayer.arabicName}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop Adhan", stopPending)
            .addAction(0, "Mark Prayed", markPrayedPending)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun showSimpleAdhanNotification(
        context: Context,
        prayer: PrayerName,
        prayerTime: LocalTime,
        date: LocalDate = LocalDate.now(),
        silent: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        val notifId = 2000 + prayer.ordinal
        val channelId = if (silent) ADHAN_SILENT_CHANNEL_ID else ADHAN_BASIC_CHANNEL_ID
        val formattedTime = prayerTime.format(timeFormatter)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("${prayer.displayName} Time ($formattedTime)")
            .setContentText("It is time for ${prayer.displayName} (${prayer.arabicName}).")
            .setPriority(if (silent) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent(context, prayer.ordinal + 100))
            .addAction(0, "Mark Prayed", markPrayedPendingIntent(context, prayer, date, notifId))

        if (silent) {
            builder.setSilent(true)
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    @SuppressLint("MissingPermission")
    fun showWeeklyReflectionNotification(context: Context, reflection: WeeklyReflection) {
        if (!hasNotificationPermission(context)) return

        val dua = DuaRepository.duaForDate(LocalDate.now())
        val openPending = openAppPendingIntent(context, WEEKLY_NOTIF_ID)

        val summaryTitle = "Weekly Salah Check-In · ${reflection.missedCount} Missed"
        val bigText = buildString {
            appendLine("Completed: ${reflection.completionPercent}% (${reflection.onTimeCount} on time, ${reflection.lateCount} late, ${reflection.missedCount} missed)")
            appendLine()
            appendLine("Doing right: ${reflection.whatIsGoingRight}")
            appendLine()
            appendLine("Focus area: ${reflection.whatToImprove}")
            appendLine()
            append("Dua for today: \"${dua.english}\" (${dua.source})")
        }

        val notification = NotificationCompat.Builder(context, WEEKLY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(summaryTitle)
            .setContentText(reflection.whatIsGoingRight)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        NotificationManagerCompat.from(context).notify(WEEKLY_NOTIF_ID, notification)
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun markPrayedPendingIntent(
        context: Context,
        prayer: PrayerName,
        date: LocalDate,
        notifId: Int
    ): PendingIntent {
        val markPrayedIntent = Intent(context, PrayerActionReceiver::class.java).apply {
            action = PrayerActionReceiver.ACTION_MARK_PRAYED
            putExtra(PrayerActionReceiver.EXTRA_PRAYER, prayer.name)
            putExtra(PrayerActionReceiver.EXTRA_DATE, date.toString())
            putExtra(PrayerActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        return PendingIntent.getBroadcast(
            context,
            3000 + prayer.ordinal,
            markPrayedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
