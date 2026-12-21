package com.aditya.Voxa

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class AlarmService : Service() {

    companion object {
        const val ACTION_START = "com.aditya.Voxa.ACTION_START"
        const val ACTION_PAUSE_SOUND = "com.aditya.Voxa.ACTION_PAUSE_SOUND"
        const val ACTION_RESUME_SOUND = "com.aditya.Voxa.ACTION_RESUME_SOUND"
        const val ACTION_STOP = "com.aditya.Voxa.ACTION_STOP"
        private const val CHANNEL_ID = "voice_lock_alarm_channel_v3"
        private const val NOTIFICATION_ID = 4001

        @Volatile
        var isRinging: Boolean = false

        @Volatile
        var lastAutoVolumeSetMs: Long = 0L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var fallbackLaunchRunnable: Runnable? = null
    private var isSoundPaused: Boolean = false

    private val volumeGuardRunnable = object : Runnable {
        override fun run() {
            if (isRinging && !isSoundPaused) {
                enforceAlarmVolume()
                handler.postDelayed(this, 800L)
            }
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startAlarm()
            ACTION_PAUSE_SOUND -> pauseAudioAndVibration()
            ACTION_RESUME_SOUND -> resumeAudioAndVibration()
            ACTION_STOP -> {
                isRinging = false
                isSoundPaused = false
                stopVolumeGuard()
                cancelFallbackLaunch()
                stopAudioAndVibration()
                releaseWakeLocks()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAlarm() {
        isRinging = true
        isSoundPaused = false
        cancelFallbackLaunch()
        acquireCpuWakeLock()
        createChannel()

        val ringIntent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            2001,
            ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Voice-Lock Alarm Ringing")
            .setContentText("Hold to speak your wake-up phrase.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)

        startAudioAndVibration()

        val runnable = Runnable {
            fallbackLaunchRunnable = null
            if (isRinging && !AlarmRingActivity.isVisible) {
                acquireScreenWakeLock()
                try {
                    startActivity(ringIntent)
                } catch (_: Exception) {
                }
            }
        }
        fallbackLaunchRunnable = runnable
        handler.postDelayed(runnable, 1000L)
    }

    private fun startAudioAndVibration() {
        isSoundPaused = false
        enforceAlarmVolume()
        if (mediaPlayer == null) {
            val savedUriStr = AlarmHelper.getRingtoneUri(this)
            val startedCustom = when {
                savedUriStr == AlarmHelper.SYSTEM_DEFAULT_URI -> false
                savedUriStr != null && BuiltInToneHelper.isBuiltInUri(savedUriStr) -> {
                    val file = BuiltInToneHelper.getOrCreateToneFile(this, savedUriStr)
                    file != null && tryPrepareAndStartFile(file.absolutePath)
                }
                savedUriStr != null -> {
                    val parsed = try {
                        Uri.parse(savedUriStr)
                    } catch (_: Exception) {
                        null
                    }
                    parsed != null && tryPrepareAndStart(parsed)
                }
                else -> false
            }

            if (!startedCustom) {
                val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (defaultUri != null) {
                    tryPrepareAndStart(defaultUri)
                }
            }
        } else if (mediaPlayer?.isPlaying == false) {
            mediaPlayer?.start()
        }
        startVibration()
        startVolumeGuard()
    }

    private fun tryPrepareAndStartFile(filePath: String): Boolean {
        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(filePath)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
            true
        } catch (_: Exception) {
            try {
                player?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
            false
        }
    }

    private fun tryPrepareAndStart(uri: Uri): Boolean {
        var player: MediaPlayer? = null
        return try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
            true
        } catch (_: Exception) {
            try {
                player?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
            false
        }
    }

    private fun enforceAlarmVolume() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val targetVol = (maxVol * 0.85).toInt().coerceAtLeast(1)
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        if (currentVol < targetVol) {
            try {
                lastAutoVolumeSetMs = System.currentTimeMillis()
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
            } catch (_: SecurityException) {
            }
        }
    }

    private fun startVolumeGuard() {
        handler.removeCallbacks(volumeGuardRunnable)
        handler.postDelayed(volumeGuardRunnable, 800L)
    }

    private fun stopVolumeGuard() {
        handler.removeCallbacks(volumeGuardRunnable)
    }

    private fun pauseAudioAndVibration() {
        isSoundPaused = true
        stopVolumeGuard()
        if (mediaPlayer?.isPlaying == true) {
            mediaPlayer?.pause()
        }
        stopVibration()
    }

    private fun resumeAudioAndVibration() {
        if (!isRinging) return
        isSoundPaused = false
        if (mediaPlayer == null) {
            startAudioAndVibration()
        } else if (mediaPlayer?.isPlaying == false) {
            enforceAlarmVolume()
            mediaPlayer?.start()
            startVibration()
            startVolumeGuard()
        }
    }

    private fun stopAudioAndVibration() {
        stopVolumeGuard()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        stopVibration()
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 600, 400)
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun stopVibration() {
        vibrator?.cancel()
    }

    private fun acquireCpuWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (cpuWakeLock?.isHeld != true) {
            cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoiceLockAlarm::CpuWakeLock")
            cpuWakeLock?.acquire(10 * 60 * 1000L)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireScreenWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (screenWakeLock?.isHeld != true) {
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "VoiceLockAlarm::ScreenWakeLock"
            )
            screenWakeLock?.acquire(15_000L)
        }
    }

    private fun releaseWakeLocks() {
        if (cpuWakeLock?.isHeld == true) cpuWakeLock?.release()
        cpuWakeLock = null
        if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        screenWakeLock = null
    }

    private fun cancelFallbackLaunch() {
        fallbackLaunchRunnable?.let { handler.removeCallbacks(it) }
        fallbackLaunchRunnable = null
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Voice-Lock Alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen ringing alarm alerts"
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        isRinging = false
        isSoundPaused = false
        stopVolumeGuard()
        cancelFallbackLaunch()
        stopAudioAndVibration()
        releaseWakeLocks()
        super.onDestroy()
    }
}