package com.noorsalah.app.notifications

import android.Manifest
import android.annotation.SuppressLint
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
import com.noorsalah.app.data.DuaRepository
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.WeeklyReflection
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object NotificationHelper {
    const val ADHAN_CHANNEL_ID = "adhan_alerts_channel"
    const val WEEKLY_CHANNEL_ID = "weekly_reflection_channel"
    private const val WEEKLY_NOTIF_ID = 9001

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val adhanChannel = NotificationChannel(
            ADHAN_CHANNEL_ID,
            "Adhan Prayer Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled Adhan notifications at each Salah time"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 200, 350)
            setSound(alarmSound, audioAttributes)
        }

        val weeklyChannel = NotificationChannel(
            WEEKLY_CHANNEL_ID,
            "Weekly Salah Reflection",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Weekly summary of missed prayers, strengths, focus areas, and a daily Dua"
        }

        manager.createNotificationChannel(adhanChannel)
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

    @SuppressLint("MissingPermission")
    fun showAdhanNotification(
        context: Context,
        prayer: PrayerName,
        prayerTime: LocalTime,
        date: LocalDate = LocalDate.now()
    ) {
        if (!hasNotificationPermission(context)) return

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            prayer.ordinal + 100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markPrayedIntent = Intent(context, PrayerActionReceiver::class.java).apply {
            action = PrayerActionReceiver.ACTION_MARK_PRAYED
            putExtra(PrayerActionReceiver.EXTRA_PRAYER, prayer.name)
            putExtra(PrayerActionReceiver.EXTRA_DATE, date.toString())
            putExtra(PrayerActionReceiver.EXTRA_NOTIF_ID, 2000 + prayer.ordinal)
        }
        val markPrayedPending = PendingIntent.getBroadcast(
            context,
            3000 + prayer.ordinal,
            markPrayedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedTime = prayerTime.format(timeFormatter)
        val notification = NotificationCompat.Builder(context, ADHAN_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Adhan — ${prayer.displayName} ($formattedTime)")
            .setContentText("It is time for ${prayer.displayName} (${prayer.arabicName}).")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "Mark Prayed", markPrayedPending)
            .build()

        NotificationManagerCompat.from(context).notify(2000 + prayer.ordinal, notification)
    }

    @SuppressLint("MissingPermission")
    fun showWeeklyReflectionNotification(context: Context, reflection: WeeklyReflection) {
        if (!hasNotificationPermission(context)) return

        val dua = DuaRepository.duaForDate(LocalDate.now())
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            WEEKLY_NOTIF_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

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
}
