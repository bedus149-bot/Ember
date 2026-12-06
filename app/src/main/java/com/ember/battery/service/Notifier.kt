package com.ember.battery.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.ember.battery.MainActivity
import com.ember.battery.R

object Notifier {
    const val CH_MONITOR = "monitor"
    const val CH_ALERTS = "alerts"
    const val CH_ALARM = "alarm"
    const val CH_SUMMARY = "summary"
    const val CH_OVERNIGHT = "overnight"
    const val CH_TEMPERATURE = "temperature"
    const val CH_HEALTH = "health"
    const val CH_AOD = "aod"

    const val ID_MONITOR = 1
    const val ID_LIMIT = 2
    const val ID_SUMMARY = 3
    const val ID_OVERNIGHT = 4
    const val ID_TEMPERATURE = 5
    const val ID_HEALTH = 6
    const val ID_AOD = 7

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val channels = listOf(
            NotificationChannel(CH_MONITOR, "Live battery status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing notification with level, current, wattage and temperature"
                setShowBadge(false)
            },
            NotificationChannel(CH_ALERTS, "Battery alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Charge and discharge limit notifications"
            },
            NotificationChannel(CH_ALARM, "Battery alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Looping alarms that play until you tap Stop. Respects Do Not Disturb."
                setSound(null, null)
            },
            NotificationChannel(CH_SUMMARY, "Charge summaries", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A short summary after each charging session"
            },
            NotificationChannel(CH_OVERNIGHT, "Overnight report", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "How much battery was used overnight"
            },
            NotificationChannel(CH_TEMPERATURE, "High temperature alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when the battery stays hot for a few minutes"
            },
            NotificationChannel(CH_HEALTH, "Battery health estimate", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Lets you know when your battery health estimate is ready"
            },
        )
        val aod = NotificationChannel(CH_AOD, "Charging display", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Used to open the always-on charging display on the lock screen"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannels(channels + aod)
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun builder(context: Context, channel: String, title: String, text: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_battery)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context))
            .setColor(0xFFD97757.toInt())
            .setAutoCancel(true)

    fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        try {
            context.getSystemService(NotificationManager::class.java).notify(id, builder.build())
        } catch (e: SecurityException) {
            // Notifications permission not granted.
        }
    }

    fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java).cancel(id)
    }

    fun limitAlert(context: Context, title: String, text: String, alarm: Boolean) {
        val b = builder(context, if (alarm) CH_ALARM else CH_ALERTS, title, text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
        if (alarm) {
            val stop = PendingIntent.getBroadcast(
                context, 10, Intent(context, StopAlarmReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, "Stop", stop).setOngoing(true).setAutoCancel(false).setDeleteIntent(stop)
            AlarmPlayer.start(context)
        }
        post(context, ID_LIMIT, b)
    }
}

/** Loud, looping alarm for limit alerts. Stays silent when Do Not Disturb is filtering. */
object AlarmPlayer {
    private var player: MediaPlayer? = null

    @Synchronized
    fun start(context: Context) {
        if (player != null) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val dndActive = nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        vibrate(context)
        if (dndActive) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        player = try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context.applicationContext, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun stop(context: Context) {
        player?.runCatching { stop(); release() }
        player = null
        vibrator(context)?.cancel()
        Notifier.cancel(context, Notifier.ID_LIMIT)
    }

    val isPlaying: Boolean get() = player != null

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun vibrate(context: Context) {
        vibrator(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0))
    }
}
