package com.aditya.Voxa

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat

object ThemePrefs {
    private const val PREF_NAME = "voxa_prefs"
    private const val KEY_THEME = "app_theme_mode"
    private const val KEY_CUSTOM_ACCENT = "app_custom_accent_color"

    const val MODE_DARK = AppCompatDelegate.MODE_NIGHT_YES
    const val MODE_LIGHT = AppCompatDelegate.MODE_NIGHT_NO
    const val MODE_SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM

    data class AccentPreset(
        val name: String,
        val colorInt: Int
    )

    val presets: List<AccentPreset> = listOf(
        AccentPreset("Acid Lime", 0xFFD9F726.toInt()),
        AccentPreset("Electric Cyan", 0xFF22D3EE.toInt()),
        AccentPreset("Crimson Red", 0xFFFF4D5A.toInt()),
        AccentPreset("Royal Violet", 0xFFA855F7.toInt()),
        AccentPreset("Amber Gold", 0xFFF59E0B.toInt()),
        AccentPreset("Emerald Mint", 0xFF2EE59D.toInt()),
        AccentPreset("Cobalt Blue", 0xFF3B82F6.toInt()),
        AccentPreset("Hot Coral", 0xFFFF6B4A.toInt())
    )

    fun applySavedTheme(context: Context) {
        AppCompatDelegate.setDefaultNightMode(getThemeMode(context))
    }

    fun setThemeMode(context: Context, mode: Int) {
        context
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_THEME, mode)
            .apply()
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun getThemeMode(context: Context): Int {
        return context
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_THEME, MODE_DARK)
    }

    fun setAccentColor(context: Context, colorInt: Int) {
        context
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CUSTOM_ACCENT, colorInt)
            .apply()
    }

    fun resetAccentColor(context: Context) {
        context
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CUSTOM_ACCENT)
            .apply()
    }

    fun isDarkMode(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    fun getAccentColor(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_CUSTOM_ACCENT)) {
            return prefs.getInt(KEY_CUSTOM_ACCENT, 0xFFD9F726.toInt())
        }
        return ContextCompat.getColor(context, R.color.voxa_accent)
    }

    /** Automatically returns dark ink on bright accents or white ink on dark accents. */
    fun getOnAccentColor(context: Context): Int {
        val accent = getAccentColor(context)
        val lum = luminance(accent)
        return if (lum > 0.45) 0xFF0F0F0E.toInt() else 0xFFF5F5F2.toInt()
    }

    /** Readable version of the user's accent color for small labels in both Dark & Light mode. */
    fun getAccentTextColor(context: Context): Int {
        val accent = getAccentColor(context)
        val lum = luminance(accent)
        return if (isDarkMode(context)) {
            if (lum < 0.25) lighten(accent, 0.35f) else accent
        } else {
            if (lum > 0.50) darken(accent, 0.42f) else accent
        }
    }

    /** Guarantees AlertDialog buttons (OK / Cancel / Reset) are always crisp and visible. */
    fun styleDialog(context: Context, dialog: AlertDialog) {
        val accentText = getAccentTextColor(context)
        val secondaryText = ContextCompat.getColor(context, R.color.voxa_text_secondary)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(accentText)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(secondaryText)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(accentText)
    }

    private fun luminance(color: Int): Double {
        val r = Color.red(color) / 255.0
        val g = Color.green(color) / 255.0
        val b = Color.blue(color) / 255.0
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lighten(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}