package com.noorsalah.app.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.data.PrayerName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalTime

/**
 * Foreground service that plays the user's selected full Adhan audio reliably
 * (without getting cut short by OEM notification sound limits) and provides
 * "Stop Adhan" and "Mark Prayed" controls directly from the notification shade.
 */
class AdhanPlayerService : Service() {

    private var mediaPlayer: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopPlaybackAndService()
            return START_NOT_STICKY
        }

        val prayer = PrayerName.fromKey(intent?.getStringExtra(EXTRA_PRAYER)) ?: PrayerName.FAJR
        val hour = intent?.getIntExtra(EXTRA_HOUR, LocalTime.now().hour) ?: LocalTime.now().hour
        val minute = intent?.getIntExtra(EXTRA_MINUTE, LocalTime.now().minute) ?: LocalTime.now().minute
        val date = runCatching {
            LocalDate.parse(intent?.getStringExtra(EXTRA_DATE))
        }.getOrDefault(LocalDate.now())
        val sound = AdhanSound.fromKey(intent?.getStringExtra(EXTRA_SOUND))

        val prayerTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        val notifId = 2500 + prayer.ordinal

        NotificationHelper.createChannels(this)
        val notification = NotificationHelper.buildAdhanPlaybackNotification(
            context = this,
            prayer = prayer,
            prayerTime = prayerTime,
            date = date,
            sound = sound,
            notifId = notifId
        )

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, notifId, notification, fgsType)

        val rawRes = AdhanSoundRes.rawResIdFor(sound)
        if (rawRes == null) {
            stopPlaybackAndService()
            return START_NOT_STICKY
        }

        startAudio(rawRes)
        return START_NOT_STICKY
    }

    private fun startAudio(rawResId: Int) {
        releasePlayer()
        try {
            val afd = resources.openRawResourceFd(rawResId)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener {
                    stopPlaybackAndService()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlaybackAndService()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isPlaying.value = true
        } catch (_: Exception) {
            stopPlaybackAndService()
        }
    }

    private fun releasePlayer() {
        runCatching {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
        mediaPlayer = null
        _isPlaying.value = false
    }

    private fun stopPlaybackAndService() {
        releasePlayer()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.noorsalah.app.ACTION_PLAY_ADHAN"
        const val ACTION_STOP = "com.noorsalah.app.ACTION_STOP_ADHAN"
        const val EXTRA_PRAYER = "extra_prayer"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_SOUND = "extra_sound"

        private val _isPlaying = MutableStateFlow(false)
        val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

        fun start(
            context: Context,
            prayer: PrayerName,
            prayerTime: LocalTime,
            date: LocalDate,
            sound: AdhanSound
        ) {
            val intent = Intent(context, AdhanPlayerService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_PRAYER, prayer.name)
                putExtra(EXTRA_HOUR, prayerTime.hour)
                putExtra(EXTRA_MINUTE, prayerTime.minute)
                putExtra(EXTRA_DATE, date.toString())
                putExtra(EXTRA_SOUND, sound.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AdhanPlayerService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
