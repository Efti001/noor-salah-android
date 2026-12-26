package com.noorsalah.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.SalahRepository
import java.time.LocalDate

class PrayerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_PRAYED) return
        val prayer = PrayerName.fromKey(intent.getStringExtra(EXTRA_PRAYER)) ?: return
        val date = runCatching {
            LocalDate.parse(intent.getStringExtra(EXTRA_DATE))
        }.getOrDefault(LocalDate.now())
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)

        SalahRepository.getInstance(context).setPrayerStatus(date, prayer, PrayerStatus.ON_TIME)
        AdhanPlayerService.stop(context)
        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }
    }

    companion object {
        const val ACTION_MARK_PRAYED = "com.noorsalah.app.ACTION_MARK_PRAYED"
        const val EXTRA_PRAYER = "extra_prayer"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
