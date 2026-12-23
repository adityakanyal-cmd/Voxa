package com.aditya.Voxa

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

object BuiltInToneHelper {

    private const val SCHEME_PREFIX = "builtin://"
    private const val SAMPLE_RATE = 22050

    data class BuiltInTone(
        val id: String,
        val displayName: String,
        val rawResourceName: String? = null
    ) {
        val uriString: String get() = "$SCHEME_PREFIX$id"
    }

    val tones: List<BuiltInTone> = listOf(
        BuiltInTone("siren_alert", "Siren Alert (Heavy Sleeper)"),
        BuiltInTone("wakeup_wakeup", "wakeup, wakeup", rawResourceName = "wakeup_wakeup"),
        BuiltInTone("digital_classic", "Digital Classic (Beep-Beep)"),
        BuiltInTone("radar_pulse", "Radar Pulse"),
        BuiltInTone("morning_chime", "Morning Chime (Calm)"),
        BuiltInTone("retro_arcade", "Retro Arcade (8-Bit)")
    )

    private var previewPlayer: MediaPlayer? = null

    fun isBuiltInUri(uriString: String?): Boolean =
        uriString != null && uriString.startsWith(SCHEME_PREFIX)

    /** Returns a res/raw android.resource:// URI if this built-in tone uses a bundled audio file. */
    fun getBundledRawUri(context: Context, uriString: String): Uri? {
        if (!isBuiltInUri(uriString)) return null
        val id = uriString.removePrefix(SCHEME_PREFIX)
        val tone = tones.firstOrNull { it.id == id } ?: return null
        val rawName = tone.rawResourceName ?: return null
        val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
        return if (resId != 0) Uri.parse("android.resource://${context.packageName}/$resId") else null
    }

    fun getOrCreateToneFile(context: Context, uriString: String): File? {
        if (!isBuiltInUri(uriString)) return null
        val id = uriString.removePrefix(SCHEME_PREFIX)
        val tone = tones.firstOrNull { it.id == id } ?: return null
        if (tone.rawResourceName != null) return null

        val dir = File(context.filesDir, "builtin_tones")
        if (!dir.exists()) dir.mkdirs()

        val file = File(dir, "$id.wav")
        if (file.exists() && file.length() > 44L) {
            return file
        }

        return try {
            val samples = synthesizeTone(id)
            writeWavFile(file, samples)
            file
        } catch (_: Exception) {
            null
        }
    }

    fun showTonePickerDialog(
        context: Context,
        onOpenSystemPicker: () -> Unit,
        onOpenAudioFile: () -> Unit,
        onToneSaved: () -> Unit
    ) {
        val labels = mutableListOf<String>()
        tones.forEachIndexed { idx, tone ->
            labels.add(if (idx == 0) "${tone.displayName} — Default" else tone.displayName)
        }
        val systemDefaultIndex = labels.size
        labels.add(AlarmHelper.SYSTEM_DEFAULT_NAME)
        val systemPickerIndex = labels.size
        labels.add("Browse Phone Alarm Tones...")
        val audioFileIndex = labels.size
        labels.add("Choose MP3 / Audio File...")

        val currentUri = AlarmHelper.getRingtoneUri(context)
        var selectedIndex = when {
            currentUri == AlarmHelper.SYSTEM_DEFAULT_URI -> systemDefaultIndex
            isBuiltInUri(currentUri) -> {
                val idx = tones.indexOfFirst { it.uriString == currentUri }
                if (idx >= 0) idx else 0
            }
            else -> -1
        }

        val dialogHolder = arrayOfNulls<AlertDialog>(1)

        val dialog = AlertDialog.Builder(context)
            .setTitle("Select Alarm Sound")
            .setSingleChoiceItems(labels.toTypedArray(), selectedIndex) { _, which ->
                when (which) {
                    systemPickerIndex -> {
                        stopPreview()
                        dialogHolder[0]?.dismiss()
                        onOpenSystemPicker()
                    }
                    audioFileIndex -> {
                        stopPreview()
                        dialogHolder[0]?.dismiss()
                        onOpenAudioFile()
                    }
                    systemDefaultIndex -> {
                        selectedIndex = systemDefaultIndex
                        playDefaultPreview(context)
                    }
                    else -> {
                        val tone = tones.getOrNull(which) ?: return@setSingleChoiceItems
                        selectedIndex = which
                        playBuiltInPreview(context, tone.uriString)
                    }
                }
            }
            .setPositiveButton("Save") { _, _ ->
                stopPreview()
                when {
                    selectedIndex == systemDefaultIndex -> {
                        AlarmHelper.saveRingtone(
                            context,
                            AlarmHelper.SYSTEM_DEFAULT_URI,
                            AlarmHelper.SYSTEM_DEFAULT_NAME
                        )
                        onToneSaved()
                        Toast.makeText(context, "Ringtone: ${AlarmHelper.SYSTEM_DEFAULT_NAME}", Toast.LENGTH_SHORT).show()
                    }
                    selectedIndex in tones.indices -> {
                        val tone = tones[selectedIndex]
                        if (tone.rawResourceName == null) {
                            getOrCreateToneFile(context, tone.uriString)
                        }
                        AlarmHelper.saveRingtone(context, tone.uriString, tone.displayName)
                        onToneSaved()
                        Toast.makeText(context, "Ringtone: ${tone.displayName}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                stopPreview()
            }
            .create()

        dialog.setOnDismissListener {
            stopPreview()
        }

        dialogHolder[0] = dialog
        dialog.show()
    }

    private fun playBuiltInPreview(context: Context, uriString: String) {
        stopPreview()

        val rawUri = getBundledRawUri(context, uriString)
        if (rawUri != null) {
            try {
                previewPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, rawUri)
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (_: Exception) {
                stopPreview()
            }
            return
        }

        val id = uriString.removePrefix(SCHEME_PREFIX)
        if (tones.firstOrNull { it.id == id }?.rawResourceName != null) {
            Toast.makeText(context, "Add wakeup_wakeup.mp3 to res/raw/ to preview", Toast.LENGTH_SHORT).show()
            return
        }

        val file = getOrCreateToneFile(context, uriString) ?: return
        try {
            previewPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            stopPreview()
        }
    }

    private fun playDefaultPreview(context: Context) {
        stopPreview()
        val uri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return
        try {
            previewPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            stopPreview()
        }
    }

    fun stopPreview() {
        try {
            previewPlayer?.stop()
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
    }

    private fun synthesizeTone(id: String): ShortArray = when (id) {
        "digital_classic" -> buildDigitalClassic()
        "radar_pulse" -> buildRadarPulse()
        "siren_alert" -> buildSirenAlert()
        "morning_chime" -> buildMorningChime()
        "retro_arcade" -> buildRetroArcade()
        else -> buildSirenAlert()
    }

    private fun buildDigitalClassic(): ShortArray {
        val duration = 1.15
        val count = (duration * SAMPLE_RATE).toInt()
        val out = ShortArray(count)
        val beeps = listOf(0.00 to 0.09, 0.14 to 0.23, 0.28 to 0.37, 0.42 to 0.51)

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var amp = 0.0
            for ((start, end) in beeps) {
                if (t in start..end) {
                    val localT = t - start
                    val len = end - start
                    val env = envelope(localT, len, 0.006, 0.010)
                    val wave = 0.72 * sin(2.0 * PI * 1046.5 * t) +
                            0.28 * sin(2.0 * PI * 2093.0 * t)
                    amp = wave * env * 0.85
                    break
                }
            }
            out[i] = toPcm16(amp)
        }
        return out
    }

    private fun buildRadarPulse(): ShortArray {
        val duration = 1.60
        val count = (duration * SAMPLE_RATE).toInt()
        val out = ShortArray(count)
        val hits = listOf(0.00, 0.28, 0.56, 0.84)

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var sum = 0.0
            for (hit in hits) {
                val dt = t - hit
                if (dt >= 0.0 && dt < 0.34) {
                    val attack = (dt / 0.008).coerceAtMost(1.0)
                    val decay = exp(-10.5 * dt)
                    val ping = 0.65 * sin(2.0 * PI * 783.99 * dt) +
                            0.30 * sin(2.0 * PI * 1174.66 * dt) +
                            0.12 * sin(2.0 * PI * 1567.98 * dt)
                    sum += ping * attack * decay
                }
            }
            out[i] = toPcm16(sum * 0.82)
        }
        return out
    }

    private fun buildSirenAlert(): ShortArray {
        val duration = 1.20
        val count = (duration * SAMPLE_RATE).toInt()
        val out = ShortArray(count)
        var phase = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val sweep = 0.5 - 0.5 * cos(2.0 * PI * t / duration)
            val freq = 640.0 + 520.0 * sweep
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val wave = 0.75 * sin(phase) + 0.25 * sin(2.0 * phase)
            val env = envelope(t, duration, 0.015, 0.015)
            out[i] = toPcm16(wave * env * 0.85)
        }
        return out
    }

    private fun buildMorningChime(): ShortArray {
        val duration = 2.10
        val count = (duration * SAMPLE_RATE).toInt()
        val out = ShortArray(count)
        val notes = listOf(
            0.00 to 523.25,
            0.28 to 659.25,
            0.56 to 783.99,
            0.84 to 1046.50
        )

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var sum = 0.0
            for ((start, freq) in notes) {
                val dt = t - start
                if (dt >= 0.0 && dt < 1.15) {
                    val attack = (dt / 0.012).coerceAtMost(1.0)
                    val decay = exp(-3.8 * dt)
                    val bell = 0.72 * sin(2.0 * PI * freq * dt) +
                            0.22 * sin(2.0 * PI * (freq * 2.0) * dt) * exp(-6.0 * dt)
                    sum += bell * attack * decay
                }
            }
            out[i] = toPcm16(sum * 0.62)
        }
        return out
    }

    private fun buildRetroArcade(): ShortArray {
        val duration = 1.25
        val count = (duration * SAMPLE_RATE).toInt()
        val out = ShortArray(count)
        val step = 0.13
        val freqs = listOf(659.25, 783.99, 987.77, 1318.51, 987.77, 1318.51)

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val idx = (t / step).toInt()
            var amp = 0.0
            if (idx in freqs.indices) {
                val localT = t - idx * step
                val noteLen = step * 0.82
                if (localT <= noteLen) {
                    val f = freqs[idx]
                    val env = envelope(localT, noteLen, 0.005, 0.012)
                    val sq = sin(2.0 * PI * f * localT) +
                            0.33 * sin(6.0 * PI * f * localT) +
                            0.18 * sin(10.0 * PI * f * localT)
                    amp = sq * env * 0.58
                }
            }
            out[i] = toPcm16(amp)
        }
        return out
    }

    private fun envelope(t: Double, len: Double, attack: Double, release: Double): Double {
        return when {
            t < attack -> (t / attack).coerceIn(0.0, 1.0)
            t > len - release -> ((len - t) / release).coerceIn(0.0, 1.0)
            else -> 1.0
        }
    }

    private fun toPcm16(value: Double): Short {
        val clamped = value.coerceIn(-0.98, 0.98)
        return (clamped * 32767.0).roundToInt().toShort()
    }

    private fun writeWavFile(file: File, samples: ShortArray) {
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(SAMPLE_RATE)
        buffer.putInt(SAMPLE_RATE * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)

        for (s in samples) {
            buffer.putShort(s)
        }

        FileOutputStream(file).use { fos ->
            fos.write(buffer.array())
        }
    }
}