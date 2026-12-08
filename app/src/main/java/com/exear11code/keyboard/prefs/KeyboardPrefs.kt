package com.exear11code.keyboard.prefs

import android.content.Context
import android.content.SharedPreferences

class KeyboardPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, LANG_ES) ?: LANG_ES
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_VIBRATION_ENABLED, value).apply()

    var vibrationMs: Int
        get() = prefs.getInt(KEY_VIBRATION_MS, 20)
        set(value) = prefs.edit().putInt(KEY_VIBRATION_MS, value.coerceIn(10, 60)).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()

    var keyHeightDp: Int
        get() = prefs.getInt(KEY_HEIGHT_DP, 48)
        set(value) = prefs.edit().putInt(KEY_HEIGHT_DP, value.coerceIn(40, 64)).apply()

    var autoCapsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CAPS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CAPS, value).apply()

    var doubleSpacePeriodEnabled: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_SPACE, true)
        set(value) = prefs.edit().putBoolean(KEY_DOUBLE_SPACE, value).apply()

    companion object {
        private const val PREFS_NAME = "exear11_keyboard_prefs"
        const val LANG_ES = "es"
        const val LANG_EN = "en"

        private const val KEY_LANGUAGE = "language"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_VIBRATION_MS = "vibration_ms"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_HEIGHT_DP = "key_height_dp"
        private const val KEY_AUTO_CAPS = "auto_caps"
        private const val KEY_DOUBLE_SPACE = "double_space"
    }
}
