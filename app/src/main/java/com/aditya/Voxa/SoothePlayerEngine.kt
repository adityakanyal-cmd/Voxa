package com.aditya.Voxa

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

class SoothePlayerEngine {

    companion object {
        private const val SAMPLE_RATE = 22050
    }

    var currentTrack: SootheHelper.SootheTrack? = null
        private set

    var isPlaying: Boolean = false
        private set

    var isLooping: Boolean = true
        set(value) {
            field = value
            try {
                mediaPlayer?.isLooping = value
            } catch (_: Exception) {
            }
            onStateChanged?.invoke()
        }

    var sleepTimerEndMs: Long = 0L
        private set

    var onStateChanged: (() -> Unit)? = null
    var onTrackFinished: (() -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var synthRunning: Boolean = false
    private var synthThread: Thread? = null
    private val synthSamplePos = AtomicLong(0L)
    private var synthTotalSamples: Long = SAMPLE_RATE * 240L

    private val sleepStopRunnable = Runnable {
        sleepTimerEndMs = 0L
        stop()
    }

    fun play(context: Context, track: SootheHelper.SootheTrack) {
        stopInternal(clearTrack = false)
        currentTrack = track
        synthSamplePos.set(0L)
        synthTotalSamples = (track.durationSec.coerceAtLeast(60) * SAMPLE_RATE.toLong())

        if (track.isUserAudio && !track.uriString.isNullOrBlank()) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(context.applicationContext, Uri.parse(track.uriString))
                    isLooping = this@SoothePlayerEngine.isLooping
                    setOnCompletionListener {
                        if (!this@SoothePlayerEngine.isLooping) {
                            mainHandler.post { onTrackFinished?.invoke() }
                        }
                    }
                    prepare()
                    start()
                }
                isPlaying = true
                onStateChanged?.invoke()
            } catch (_: Exception) {
                stop()
            }
        } else {
            startSynth(track)
            isPlaying = true
            onStateChanged?.invoke()
        }
    }

    fun togglePlayPause(context: Context) {
        val track = currentTrack ?: return
        if (isPlaying) {
            if (track.isUserAudio) {
                try {
                    mediaPlayer?.pause()
                } catch (_: Exception) {
                }
            } else {
                stopSynthOnly()
            }
            isPlaying = false
            onStateChanged?.invoke()
        } else {
            if (track.isUserAudio && mediaPlayer != null) {
                try {
                    mediaPlayer?.start()
                    isPlaying = true
                    onStateChanged?.invoke()
                } catch (_: Exception) {
                    play(context, track)
                }
            } else {
                startSynth(track)
                isPlaying = true
                onStateChanged?.invoke()
            }
        }
    }

    fun getDurationMs(): Long {
        val track = currentTrack ?: return 0L
        return if (track.isUserAudio) {
            try {
                mediaPlayer?.duration?.toLong()?.coerceAtLeast(1L) ?: 0L
            } catch (_: Exception) {
                0L
            }
        } else {
            (synthTotalSamples * 1000L) / SAMPLE_RATE
        }
    }

    fun getCurrentPositionMs(): Long {
        val track = currentTrack ?: return 0L
        return if (track.isUserAudio) {
            try {
                mediaPlayer?.currentPosition?.toLong()?.coerceAtLeast(0L) ?: 0L
            } catch (_: Exception) {
                0L
            }
        } else {
            (synthSamplePos.get() * 1000L) / SAMPLE_RATE
        }
    }

    fun seekTo(positionMs: Long) {
        val track = currentTrack ?: return
        val dur = getDurationMs().coerceAtLeast(1L)
        val clamped = positionMs.coerceIn(0L, dur)
        if (track.isUserAudio) {
            try {
                mediaPlayer?.seekTo(clamped.toInt())
            } catch (_: Exception) {
            }
        } else {
            val targetSample = (clamped * SAMPLE_RATE) / 1000L
            synthSamplePos.set(targetSample.coerceIn(0L, synthTotalSamples - 1))
        }
        onStateChanged?.invoke()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(getCurrentPositionMs() + deltaMs)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        mainHandler.removeCallbacks(sleepStopRunnable)
        if (minutes <= 0) {
            sleepTimerEndMs = 0L
        } else {
            val ms = minutes * 60_000L
            sleepTimerEndMs = System.currentTimeMillis() + ms
            mainHandler.postDelayed(sleepStopRunnable, ms)
        }
        onStateChanged?.invoke()
    }

    fun remainingSleepMinutes(): Int {
        if (sleepTimerEndMs <= 0L) return 0
        val diff = sleepTimerEndMs - System.currentTimeMillis()
        if (diff <= 0L) {
            sleepTimerEndMs = 0L
            return 0
        }
        return ((diff + 59_999L) / 60_000L).toInt()
    }

    fun stop() {
        mainHandler.removeCallbacks(sleepStopRunnable)
        sleepTimerEndMs = 0L
        stopInternal(clearTrack = false)
        onStateChanged?.invoke()
    }

    fun release() {
        mainHandler.removeCallbacks(sleepStopRunnable)
        sleepTimerEndMs = 0L
        stopInternal(clearTrack = true)
    }

    private fun stopInternal(clearTrack: Boolean) {
        isPlaying = false
        stopSynthOnly()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        if (clearTrack) currentTrack = null
    }

    private fun stopSynthOnly() {
        synthRunning = false
        try {
            synthThread?.join(180L)
        } catch (_: Exception) {
        }
        synthThread = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    private fun hashNoise(n: Long, seed: Int): Double {
        var x = n xor (seed.toLong() * 0x9E3779B97F4A7C15UL.toLong())
        x = (x xor (x ushr 30)) * (-0x40a7b892e31b1a47L)
        x = (x xor (x ushr 27)) * (-0x6b2fb644ecceee15L)
        x = x xor (x ushr 31)
        return ((x and 0xFFFF).toDouble() / 32768.0) - 1.0
    }

    private fun startSynth(track: SootheHelper.SootheTrack) {
        stopSynthOnly()

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val at = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .build()

        audioTrack = at
        at.play()
        synthRunning = true

        // Distinct 4-chord progressions (semitone offsets from root)
        val progressions = arrayOf(
            arrayOf(intArrayOf(0, 4, 7, 11), intArrayOf(9, 12, 16, 19), intArrayOf(5, 9, 12, 16), intArrayOf(7, 11, 14, 17)),
            arrayOf(intArrayOf(0, 3, 7, 10), intArrayOf(8, 12, 15, 19), intArrayOf(3, 7, 10, 14), intArrayOf(10, 14, 17, 22)),
            arrayOf(intArrayOf(0, 7, 12, 16), intArrayOf(5, 12, 16, 19), intArrayOf(9, 12, 16, 21), intArrayOf(7, 11, 14, 19)),
            arrayOf(intArrayOf(0, 3, 7, 14), intArrayOf(5, 8, 12, 17), intArrayOf(7, 10, 14, 19), intArrayOf(3, 7, 10, 15))
        )
        val pentatonic = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19)
        val minorPenta = intArrayOf(0, 3, 5, 7, 10, 12, 15, 17, 19)
        val activeProg = progressions[track.seed % progressions.size]
        val activeScale = if (track.seed % 2 == 0) pentatonic else minorPenta

        synthThread = thread(start = true, name = "VoxaMusicSynth") {
            val buffer = ShortArray(minBuf / 2)
            var lpNoiseL = 0.0
            var lpNoiseR = 0.0
            var subNoise = 0.0
            var fade = 0.0

            val beatSec = (60.0 / track.tempoBpm.coerceIn(32.0, 110.0))
            val barSec = beatSec * 4.0

            while (synthRunning) {
                var pos = synthSamplePos.get()
                var finishedTrack = false

                for (i in 0 until buffer.size step 2) {
                    if (pos >= synthTotalSamples) {
                        if (isLooping) {
                            pos = 0L
                        } else {
                            finishedTrack = true
                            buffer[i] = 0
                            buffer[i + 1] = 0
                            continue
                        }
                    }

                    fade = (fade + 0.00025).coerceAtMost(1.0)
                    val t = pos.toDouble() / SAMPLE_RATE

                    val nL = hashNoise(pos, track.seed)
                    val nR = hashNoise(pos + 7919L, track.seed + 13)
                    lpNoiseL += 0.08 * (nL - lpNoiseL)
                    lpNoiseR += 0.08 * (nR - lpNoiseR)
                    subNoise += 0.012 * (nL - subNoise)

                    var left = 0.0
                    var right = 0.0

                    when (track.mode) {
                        SootheHelper.InstrumentMode.LOFI_CHORDS -> {
                            val barIndex = floor(t / barSec).toInt()
                            val localT = t % barSec
                            val chord = activeProg[barIndex % activeProg.size]
                            val env = (localT / 0.045).coerceAtMost(1.0) * exp(-0.75 * localT)
                            var chordL = 0.0
                            var chordR = 0.0
                            for (nIdx in chord.indices) {
                                val f = track.rootHz * Math.pow(2.0, chord[nIdx] / 12.0)
                                val detune = 1.0 + (if (nIdx % 2 == 0) 0.002 else -0.002)
                                val tone = sin(2.0 * PI * f * t) * 0.65 + sin(2.0 * PI * f * 2.0 * t) * 0.18 * exp(-2.5 * localT)
                                val toneR = sin(2.0 * PI * f * detune * t) * 0.65 + sin(2.0 * PI * f * 2.0 * detune * t) * 0.18 * exp(-2.5 * localT)
                                chordL += tone
                                chordR += toneR
                            }
                            val vinylCrackle = if (nL > 0.996) nL * 0.25 else 0.0
                            left = (chordL * 0.22 * env) + lpNoiseL * track.noiseMix + vinylCrackle
                            right = (chordR * 0.22 * env) + lpNoiseR * track.noiseMix
                        }

                        SootheHelper.InstrumentMode.KALIMBA_ARPEGGIO -> {
                            val stepSec = beatSec * 0.75
                            val stepIdx = floor(t / stepSec).toInt()
                            val localT = t % stepSec
                            val patternPos = ((stepIdx * 3 + track.seed) % activeScale.size + activeScale.size) % activeScale.size
                            val semi = activeScale[patternPos]
                            val f = track.rootHz * Math.pow(2.0, semi / 12.0)
                            val pluckEnv = (localT / 0.008).coerceAtMost(1.0) * exp(-3.6 * localT)
                            val pluck = (sin(2.0 * PI * f * localT) * 0.75 +
                                    sin(2.0 * PI * f * 2.98 * localT) * 0.22 * exp(-9.0 * localT)) * pluckEnv
                            val padRoot = track.rootHz * 0.5
                            val warmPad = sin(2.0 * PI * padRoot * t) * 0.18 * (0.7 + 0.3 * sin(2.0 * PI * 0.12 * t))
                            val pan = 0.5 + 0.35 * sin(stepIdx * 1.1)
                            left = pluck * pan * 0.75 + warmPad + lpNoiseL * track.noiseMix
                            right = pluck * (1.0 - pan) * 0.75 + warmPad + lpNoiseR * track.noiseMix
                        }

                        SootheHelper.InstrumentMode.RAIN_THUNDER -> {
                            // High rain hiss + soft roof patter + occasional low rolling thunder
                            val rainL = (nL * 0.18 + lpNoiseL * 0.85)
                            val rainR = (nR * 0.18 + lpNoiseR * 0.85)
                            val thunderCycle = t % 19.0
                            val thunderEnv = if (thunderCycle in 7.0..13.5) {
                                val dt = thunderCycle - 7.0
                                (dt / 0.7).coerceAtMost(1.0) * exp(-0.55 * dt)
                            } else 0.0
                            val rumble = (subNoise * 4.2 + sin(2.0 * PI * 48.0 * t) * 0.22) * thunderEnv
                            left = rainL * 0.62 + rumble * 0.65
                            right = rainR * 0.62 + rumble * 0.58
                        }

                        SootheHelper.InstrumentMode.OCEAN_SURF -> {
                            val wavePeriod = 8.5 + (track.seed % 4) * 1.2
                            val phase = (t % wavePeriod) / wavePeriod
                            val waveEnv = 0.22 + 0.78 * Math.pow(sin(PI * phase), 2.2)
                            val foam = (nL * 0.12 + lpNoiseL * 1.35) * waveEnv
                            val foamR = (nR * 0.12 + lpNoiseR * 1.35) * (0.22 + 0.78 * Math.pow(sin(PI * ((phase + 0.06) % 1.0)), 2.2))
                            val undertow = subNoise * 2.5 * (0.5 + 0.5 * waveEnv)
                            left = foam * 0.65 + undertow * 0.45
                            right = foamR * 0.65 + undertow * 0.45
                        }

                        SootheHelper.InstrumentMode.CAMPFIRE_NIGHT -> {
                            val fireBase = subNoise * 3.2 + lpNoiseL * 0.42
                            val fireBaseR = subNoise * 3.0 + lpNoiseR * 0.42
                            val popL = if (nL > 0.992) (nL - 0.992) * 58.0 else 0.0
                            val popR = if (nR > 0.993) (nR - 0.993) * 54.0 else 0.0
                            val cricketEnv = 0.5 + 0.5 * sin(2.0 * PI * 0.35 * t)
                            val cricket = sin(2.0 * PI * 3650.0 * t) * (0.5 + 0.5 * sin(2.0 * PI * 18.0 * t)) * 0.025 * cricketEnv
                            left = fireBase * 0.55 + popL + cricket
                            right = fireBaseR * 0.55 + popR + cricket * 0.6
                        }

                        SootheHelper.InstrumentMode.TIBETAN_BOWLS -> {
                            val strikePeriod = 6.2 + (track.seed % 3) * 1.5
                            val strikeIdx = floor(t / strikePeriod).toInt()
                            val localT = t % strikePeriod
                            val f = track.rootHz * (if (strikeIdx % 3 == 0) 1.0 else if (strikeIdx % 3 == 1) 1.25 else 1.5)
                            val env = (localT / 0.14).coerceAtMost(1.0) * exp(-0.48 * localT)
                            val shimmer = 1.0 + 0.004 * sin(2.0 * PI * 2.4 * t)
                            val bowlL = (sin(2.0 * PI * f * t) * 0.62 +
                                    sin(2.0 * PI * f * 2.756 * t) * 0.24 * exp(-0.7 * localT) +
                                    sin(2.0 * PI * f * 0.5 * t) * 0.18) * env
                            val bowlR = (sin(2.0 * PI * f * shimmer * t) * 0.62 +
                                    sin(2.0 * PI * f * 2.756 * shimmer * t) * 0.24 * exp(-0.7 * localT) +
                                    sin(2.0 * PI * f * 0.5 * t) * 0.18) * env
                            left = bowlL * 0.72 + lpNoiseL * track.noiseMix
                            right = bowlR * 0.72 + lpNoiseR * track.noiseMix
                        }

                        SootheHelper.InstrumentMode.FLUTE_MEDITATION -> {
                            val noteLen = 2.6 + (track.seed % 3) * 0.4
                            val noteIdx = floor(t / noteLen).toInt()
                            val localT = t % noteLen
                            val deg = activeScale[((noteIdx * 2 + track.seed) % 6 + 6) % 6]
                            val f = track.rootHz * Math.pow(2.0, deg / 12.0)
                            val vibrato = 1.0 + 0.006 * sin(2.0 * PI * 4.6 * localT) * (localT / 0.8).coerceAtMost(1.0)
                            val breathEnv = sin(PI * (localT / noteLen).coerceIn(0.0, 1.0))
                            val flute = (sin(2.0 * PI * f * vibrato * t) * 0.68 +
                                    sin(2.0 * PI * f * 2.0 * vibrato * t) * 0.16) * breathEnv
                            val airBreath = lpNoiseL * 0.16 * breathEnv
                            val tanpura = (sin(2.0 * PI * (track.rootHz * 0.5) * t) +
                                    sin(2.0 * PI * (track.rootHz * 0.75) * t) * 0.6) * 0.14
                            left = flute * 0.55 + airBreath + tanpura
                            right = flute * 0.50 + lpNoiseR * 0.14 * breathEnv + tanpura
                        }

                        SootheHelper.InstrumentMode.DEEP_SLEEP_PAD -> {
                            val barIdx = floor(t / (barSec * 2.0)).toInt()
                            val chord = activeProg[barIdx % activeProg.size]
                            val swell = 0.55 + 0.45 * sin(2.0 * PI * 0.09 * t)
                            var pL = 0.0
                            var pR = 0.0
                            for (semi in chord) {
                                val f = track.rootHz * Math.pow(2.0, semi / 12.0)
                                pL += sin(2.0 * PI * f * t)
                                pR += sin(2.0 * PI * (f + 1.8) * t)
                            }
                            left = pL * 0.18 * swell + subNoise * 1.4 * track.noiseMix
                            right = pR * 0.18 * swell + subNoise * 1.4 * track.noiseMix
                        }

                        SootheHelper.InstrumentMode.ALPHA_STUDY_FLOW -> {
                            val pulse = 0.65 + 0.35 * sin(2.0 * PI * 0.25 * t)
                            val baseL = sin(2.0 * PI * track.rootHz * t) * 0.36 +
                                    sin(2.0 * PI * (track.rootHz * 1.5) * t) * 0.16
                            val baseR = sin(2.0 * PI * (track.rootHz + 9.5) * t) * 0.36 +
                                    sin(2.0 * PI * (track.rootHz * 1.5 + 9.5) * t) * 0.16
                            left = baseL * pulse * 0.55 + lpNoiseL * track.noiseMix * 1.15
                            right = baseR * pulse * 0.55 + lpNoiseR * track.noiseMix * 1.15
                        }
                    }

                    val gain = 13500.0 * fade
                    buffer[i] = (left.coerceIn(-1.0, 1.0) * gain).toInt().toShort()
                    buffer[i + 1] = (right.coerceIn(-1.0, 1.0) * gain).toInt().toShort()
                    pos++
                }

                synthSamplePos.set(pos)
                if (finishedTrack) {
                    synthRunning = false
                    isPlaying = false
                    mainHandler.post {
                        onStateChanged?.invoke()
                        onTrackFinished?.invoke()
                    }
                    break
                }

                try {
                    at.write(buffer, 0, buffer.size)
                } catch (_: Exception) {
                    break
                }
            }
        }
    }
}