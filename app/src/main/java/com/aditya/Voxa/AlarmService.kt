package com.aditya.Voxa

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

        private const val GRADUAL_RAMP_MS = 30_000L
        private const val GRADUAL_STEP_MS = 500L

        @Volatile
        var isRinging: Boolean = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isSoundPaused: Boolean = false
    private var currentPlayerGain: Float = 1.0f

    private val gradualRampRunnable = object : Runnable {
        override fun run() {
            if (!isRinging || isSoundPaused) return
            val step = (1.0f - 0.15f) / (GRADUAL_RAMP_MS / GRADUAL_STEP_MS).toFloat()
            currentPlayerGain = (currentPlayerGain + step).coerceAtMost(1.0f)
            try {
                mediaPlayer?.setVolume(currentPlayerGain, currentPlayerGain)
            } catch (_: Exception) {
            }
            if (currentPlayerGain < 1.0f) {
                handler.postDelayed(this, GRADUAL_STEP_MS)
            }
        }
    }

    private val ringDurationTimeoutRunnable = Runnable {
        if (isRinging) {
            stopAlarmAndSelf()
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startAlarm()
            ACTION_PAUSE_SOUND -> pauseAudioAndVibration()
            ACTION_RESUME_SOUND -> resumeAudioAndVibration()
            ACTION_STOP -> stopAlarmAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun stopAlarmAndSelf() {
        isRinging = false
        isSoundPaused = false
        handler.removeCallbacks(gradualRampRunnable)
        handler.removeCallbacks(ringDurationTimeoutRunnable)
        stopAudioAndVibration()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAlarm() {
        isRinging = true
        isSoundPaused = false
        handler.removeCallbacks(gradualRampRunnable)
        handler.removeCallbacks(ringDurationTimeoutRunnable)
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
            .setContentTitle("Voxa Alarm Ringing")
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

        val durationMin = AlarmHelper.getRingDurationMinutes(this)
        if (durationMin > 0) {
            handler.postDelayed(ringDurationTimeoutRunnable, durationMin * 60_000L)
        }
    }

    private fun startAudioAndVibration() {
        isSoundPaused = false
        val gradual = AlarmHelper.isGradualVolumeEnabled(this)
        currentPlayerGain = if (gradual) 0.15f else 1.0f

        if (mediaPlayer == null) {
            val savedUriStr = AlarmHelper.getRingtoneUri(this)
            val startedCustom = when {
                savedUriStr == AlarmHelper.SYSTEM_DEFAULT_URI -> false
                savedUriStr != null && BuiltInToneHelper.isBuiltInUri(savedUriStr) -> {
                    val rawUri = BuiltInToneHelper.getBundledRawUri(this, savedUriStr)
                    if (rawUri != null) {
                        tryPrepareAndStart(rawUri, currentPlayerGain)
                    } else {
                        val file = BuiltInToneHelper.getOrCreateToneFile(this, savedUriStr)
                        file != null && tryPrepareAndStartFile(file.absolutePath, currentPlayerGain)
                    }
                }
                savedUriStr != null -> {
                    val parsed = try {
                        Uri.parse(savedUriStr)
                    } catch (_: Exception) {
                        null
                    }
                    parsed != null && tryPrepareAndStart(parsed, currentPlayerGain)
                }
                else -> false
            }

            if (!startedCustom) {
                val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (defaultUri != null) {
                    tryPrepareAndStart(defaultUri, currentPlayerGain)
                }
            }
        } else if (mediaPlayer?.isPlaying == false) {
            mediaPlayer?.setVolume(currentPlayerGain, currentPlayerGain)
            mediaPlayer?.start()
        }

        if (gradual) {
            handler.removeCallbacks(gradualRampRunnable)
            handler.postDelayed(gradualRampRunnable, GRADUAL_STEP_MS)
        }
        startVibration()
    }

    private fun tryPrepareAndStartFile(filePath: String, initialGain: Float): Boolean {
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
                setVolume(initialGain, initialGain)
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

    private fun tryPrepareAndStart(uri: Uri, initialGain: Float): Boolean {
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
                setVolume(initialGain, initialGain)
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

    private fun pauseAudioAndVibration() {
        isSoundPaused = true
        handler.removeCallbacks(gradualRampRunnable)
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
            mediaPlayer?.setVolume(currentPlayerGain, currentPlayerGain)
            mediaPlayer?.start()
            if (AlarmHelper.isGradualVolumeEnabled(this) && currentPlayerGain < 1.0f) {
                handler.removeCallbacks(gradualRampRunnable)
                handler.postDelayed(gradualRampRunnable, GRADUAL_STEP_MS)
            }
            startVibration()
        }
    }

    private fun stopAudioAndVibration() {
        handler.removeCallbacks(gradualRampRunnable)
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
            cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Voxa::AlarmCpuWakeLock")
            cpuWakeLock?.acquire(10 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        if (cpuWakeLock?.isHeld == true) cpuWakeLock?.release()
        cpuWakeLock = null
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
        handler.removeCallbacks(gradualRampRunnable)
        handler.removeCallbacks(ringDurationTimeoutRunnable)
        stopAudioAndVibration()
        releaseWakeLock()
        super.onDestroy()
    }
}