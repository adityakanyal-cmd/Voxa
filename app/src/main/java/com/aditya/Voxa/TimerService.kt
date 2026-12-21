package com.aditya.Voxa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class TimerService : Service() {

    companion object {
        const val ACTION_START_RING = "com.aditya.Voxa.TIMER_START_RING"
        const val ACTION_STOP_RING = "com.aditya.Voxa.TIMER_STOP_RING"

        private const val CHANNEL_ID = "voicelock_timer_alert_v1"
        private const val NOTIF_ID = 9402

        @Volatile
        var isRinging: Boolean = false

        fun startRinging(context: Context) {
            if (isRinging) return
            val intent = Intent(context.applicationContext, TimerService::class.java).apply {
                action = ACTION_START_RING
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun stopRinging(context: Context) {
            if (!isRinging) return
            val intent = Intent(context.applicationContext, TimerService::class.java).apply {
                action = ACTION_STOP_RING
            }
            context.applicationContext.startService(intent)
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RING -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_RING -> {
                if (!isRinging) {
                    isRinging = true
                    TimerHelper.markFinished(this)
                    ensureChannel()
                    val notif = buildNotification()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIF_ID,
                            notif,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(NOTIF_ID, notif)
                    }
                    startSoundAndVibration()
                }
            }
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Timer Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Ringing alerts when a countdown timer finishes"
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(): Notification {
        val label = TimerHelper.getLabel(this)
        val title = if (label.isNotBlank()) label else "Timer Finished"
        val body = if (label.isNotBlank()) "Timer finished • 00:00" else "Your countdown reached 00:00"

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TIMER)
        }
        val openPi = PendingIntent.getActivity(
            this,
            9410,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_TIMER_STOP
        }
        val stopPi = PendingIntent.getBroadcast(
            this,
            9411,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addOneIntent = Intent(this, TimerReceiver::class.java).apply {
            action = TimerReceiver.ACTION_TIMER_ADD_MIN
        }
        val addOnePi = PendingIntent.getBroadcast(
            this,
            9412,
            addOneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tab_timer)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPi)
            .addAction(0, "Stop", stopPi)
            .addAction(0, "+1 Min", addOnePi)
            .build()
    }

    private fun startSoundAndVibration() {
        val savedTone = TimerHelper.getRingtoneUri(this)

        if (savedTone != TimerHelper.TONE_SILENT) {
            val primaryUri = when (savedTone) {
                TimerHelper.TONE_DEFAULT -> defaultAlarmUri()
                TimerHelper.TONE_GENTLE -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: defaultAlarmUri()
                else -> try {
                    Uri.parse(savedTone)
                } catch (_: Exception) {
                    defaultAlarmUri()
                }
            }

            if (!playUri(primaryUri)) {
                playUri(defaultAlarmUri())
            }
        }

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 450, 350, 450, 900)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun defaultAlarmUri(): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }

    private fun playUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@TimerService, uri)
                isLooping = true
                prepare()
                start()
            }
            true
        } catch (_: Exception) {
            try {
                mediaPlayer?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
            false
        }
    }

    private fun stopPlaybackAndSelf() {
        isRinging = false
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRinging = false
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}