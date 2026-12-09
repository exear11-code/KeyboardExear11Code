package com.exear11code.keyboard.prefs

import android.content.Context
import android.content.SharedPreferences
import com.exear11code.keyboard.theme.ThemeConfig
import com.exear11code.keyboard.theme.WindowsStyle
import com.exear11code.keyboard.theme.WindowsThemePresets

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
        set(value) = prefs.edit().putInt(KEY_HEIGHT_DP, value.coerceIn(34, 64)).apply()

    var longPressMs: Int
        get() = prefs.getInt(KEY_LONG_PRESS_MS, 380)
        set(value) = prefs.edit().putInt(KEY_LONG_PRESS_MS, value.coerceIn(250, 700)).apply()

    var autoCapsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CAPS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CAPS, value).apply()

    var doubleSpacePeriodEnabled: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_SPACE, true)
        set(value) = prefs.edit().putBoolean(KEY_DOUBLE_SPACE, value).apply()

    var aiMemoryEnabled: Boolean
        get() = prefs.getBoolean(KEY_AI_MEMORY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AI_MEMORY_ENABLED, value).apply()

    var smartSuggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_SMART_SUGGESTIONS, value).apply()

    var voiceDictationEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_DICTATION, true)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_DICTATION, value).apply()

    var clipboardHistoryEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIPBOARD_HISTORY, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIPBOARD_HISTORY, value).apply()

    var strictOfflineMode: Boolean
        get() = prefs.getBoolean(KEY_STRICT_OFFLINE, false)
        set(value) = prefs.edit().putBoolean(KEY_STRICT_OFFLINE, value).apply()

    var autoCorrectEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CORRECT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CORRECT, value).apply()

    var gestureTypingEnabled: Boolean
        get() = prefs.getBoolean(KEY_GESTURE_TYPING, true)
        set(value) = prefs.edit().putBoolean(KEY_GESTURE_TYPING, value).apply()

    var localLlmEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_LLM_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCAL_LLM_ENABLED, value).apply()

    var localLlmModelPath: String?
        get() = prefs.getString(KEY_LOCAL_LLM_PATH, null)
        set(value) = prefs.edit().putString(KEY_LOCAL_LLM_PATH, value).apply()

    var localLlmFamily: String
        get() = prefs.getString(KEY_LOCAL_LLM_FAMILY, "gemma2_2b") ?: "gemma2_2b"
        set(value) = prefs.edit().putString(KEY_LOCAL_LLM_FAMILY, value).apply()

    var localLlmBackend: String
        get() = prefs.getString(KEY_LOCAL_LLM_BACKEND, "CPU") ?: "CPU"
        set(value) = prefs.edit().putString(KEY_LOCAL_LLM_BACKEND, value).apply()

    var pinnedTools: List<String>
        get() {
            val raw = prefs.getString(KEY_PINNED_TOOLS, DEFAULT_PINNED_TOOLS) ?: DEFAULT_PINNED_TOOLS
            return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
        set(value) = prefs.edit().putString(KEY_PINNED_TOOLS, value.distinct().joinToString(",")).apply()

    fun togglePinnedTool(toolId: String): Boolean {
        val current = pinnedTools.toMutableList()
        val added = if (current.contains(toolId)) {
            current.remove(toolId)
            false
        } else {
            current.add(toolId)
            true
        }
        pinnedTools = current
        return added
    }

    var layoutHandMode: String
        get() = prefs.getString(KEY_HAND_MODE, HAND_NORMAL) ?: HAND_NORMAL
        set(value) = prefs.edit().putString(KEY_HAND_MODE, value).apply()

    var themeConfig: ThemeConfig
        get() {
            val raw = prefs.getString(KEY_THEME_JSON, null)
            return if (raw != null) {
                ThemeConfig.fromJson(raw) ?: WindowsThemePresets.getPreset(WindowsStyle.WIN11)
            } else {
                WindowsThemePresets.getPreset(WindowsStyle.WIN11)
            }
        }
        set(value) = prefs.edit().putString(KEY_THEME_JSON, value.toJson()).apply()

    var spellCheckerEnabled: Boolean
        get() = prefs.getBoolean(KEY_SPELL_CHECKER, true)
        set(value) = prefs.edit().putBoolean(KEY_SPELL_CHECKER, value).apply()

    var grammarCheckEnabled: Boolean
        get() = prefs.getBoolean(KEY_GRAMMAR_CHECK, true)
        set(value) = prefs.edit().putBoolean(KEY_GRAMMAR_CHECK, value).apply()

    var blockOffensiveSuggestions: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_OFFENSIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_OFFENSIVE, value).apply()

    var suggestionBarEnabled: Boolean
        get() = prefs.getBoolean(KEY_SUGGESTION_BAR, true)
        set(value) = prefs.edit().putBoolean(KEY_SUGGESTION_BAR, value).apply()

    var wordSuggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_WORD_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_WORD_SUGGESTIONS, value).apply()

    var nextWordSuggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NEXT_WORD_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_NEXT_WORD_SUGGESTIONS, value).apply()

    var contactSuggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_CONTACT_SUGGESTIONS, false)
        set(value) = prefs.edit().putBoolean(KEY_CONTACT_SUGGESTIONS, value).apply()

    var gestureTrailEnabled: Boolean
        get() = prefs.getBoolean(KEY_GESTURE_TRAIL, true)
        set(value) = prefs.edit().putBoolean(KEY_GESTURE_TRAIL, value).apply()

    var swipeDeleteEnabled: Boolean
        get() = prefs.getBoolean(KEY_SWIPE_DELETE, true)
        set(value) = prefs.edit().putBoolean(KEY_SWIPE_DELETE, value).apply()

    var swipeCursorControlEnabled: Boolean
        get() = prefs.getBoolean(KEY_SWIPE_CURSOR, true)
        set(value) = prefs.edit().putBoolean(KEY_SWIPE_CURSOR, value).apply()

    var clipboardInSuggestionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIP_IN_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIP_IN_SUGGESTIONS, value).apply()

    var clipboardSmartExtractEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIP_SMART_EXTRACT, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIP_SMART_EXTRACT, value).apply()

    var clipboardSaveScreenshotsEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLIP_SAVE_SCREENSHOTS, true)
        set(value) = prefs.edit().putBoolean(KEY_CLIP_SAVE_SCREENSHOTS, value).apply()

    var floatingModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLOATING_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_FLOATING_MODE, value).apply()

    var floatingWidthDp: Int
        get() = prefs.getInt(KEY_FLOATING_WIDTH_DP, 310)
        set(value) = prefs.edit().putInt(KEY_FLOATING_WIDTH_DP, value.coerceIn(220, 420)).apply()

    var floatingX: Int
        get() = prefs.getInt(KEY_FLOATING_X, -1)
        set(value) = prefs.edit().putInt(KEY_FLOATING_X, value).apply()

    var floatingY: Int
        get() = prefs.getInt(KEY_FLOATING_Y, 0)
        set(value) = prefs.edit().putInt(KEY_FLOATING_Y, value).apply()

    fun resetFloatingLayout() {
        prefs.edit()
            .putInt(KEY_FLOATING_WIDTH_DP, 310)
            .putInt(KEY_HEIGHT_DP, 48)
            .putInt(KEY_FLOATING_X, -1)
            .putInt(KEY_FLOATING_Y, 0)
            .apply()
    }

    var customBgImagePath: String?
        get() = prefs.getString(KEY_CUSTOM_BG_PATH, null)
        set(value) = prefs.edit().putString(KEY_CUSTOM_BG_PATH, value).apply()

    companion object {
        private const val PREFS_NAME = "exear11_keyboard_prefs"
        const val LANG_ES = "es"
        const val LANG_EN = "en"
        const val HAND_NORMAL = "normal"
        const val HAND_LEFT = "left"
        const val HAND_RIGHT = "right"

        private const val KEY_LANGUAGE = "language"
        private const val KEY_VIBRATION_ENABLED = "vibration_enabled"
        private const val KEY_VIBRATION_MS = "vibration_ms"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_HEIGHT_DP = "key_height_dp"
        private const val KEY_LONG_PRESS_MS = "long_press_ms"
        private const val KEY_AUTO_CAPS = "auto_caps"
        private const val KEY_DOUBLE_SPACE = "double_space"
        private const val KEY_AI_MEMORY_ENABLED = "ai_memory_enabled"
        private const val KEY_SMART_SUGGESTIONS = "smart_suggestions_enabled"
        private const val KEY_VOICE_DICTATION = "voice_dictation_enabled"
        private const val KEY_CLIPBOARD_HISTORY = "clipboard_history_enabled"
        private const val KEY_STRICT_OFFLINE = "strict_offline_mode"
        private const val KEY_AUTO_CORRECT = "auto_correct_enabled"
        private const val KEY_GESTURE_TYPING = "gesture_typing_enabled"
        private const val KEY_LOCAL_LLM_ENABLED = "local_llm_enabled"
        private const val KEY_LOCAL_LLM_PATH = "local_llm_model_path"
        private const val KEY_LOCAL_LLM_FAMILY = "local_llm_family"
        private const val KEY_LOCAL_LLM_BACKEND = "local_llm_backend"
        private const val KEY_PINNED_TOOLS = "pinned_tools_csv"
        private const val DEFAULT_PINNED_TOOLS = "personality,mic,emoji,clipboard"
        private const val KEY_HAND_MODE = "layout_hand_mode"
        private const val KEY_THEME_JSON = "theme_config_json"
        private const val KEY_CUSTOM_BG_PATH = "custom_bg_image_path"
        private const val KEY_SPELL_CHECKER = "spell_checker_enabled"
        private const val KEY_GRAMMAR_CHECK = "grammar_check_enabled"
        private const val KEY_BLOCK_OFFENSIVE = "block_offensive_suggestions"
        private const val KEY_SUGGESTION_BAR = "suggestion_bar_enabled"
        private const val KEY_WORD_SUGGESTIONS = "word_suggestions_enabled"
        private const val KEY_NEXT_WORD_SUGGESTIONS = "next_word_suggestions_enabled"
        private const val KEY_CONTACT_SUGGESTIONS = "contact_suggestions_enabled"
        private const val KEY_GESTURE_TRAIL = "gesture_trail_enabled"
        private const val KEY_SWIPE_DELETE = "swipe_delete_enabled"
        private const val KEY_SWIPE_CURSOR = "swipe_cursor_control_enabled"
        private const val KEY_CLIP_IN_SUGGESTIONS = "clipboard_in_suggestions_enabled"
        private const val KEY_CLIP_SMART_EXTRACT = "clipboard_smart_extract_enabled"
        private const val KEY_CLIP_SAVE_SCREENSHOTS = "clipboard_save_screenshots_enabled"
        private const val KEY_FLOATING_MODE = "floating_mode_enabled"
        private const val KEY_FLOATING_WIDTH_DP = "floating_width_dp"
        private const val KEY_FLOATING_X = "floating_x_px"
        private const val KEY_FLOATING_Y = "floating_y_px"

    }
}
