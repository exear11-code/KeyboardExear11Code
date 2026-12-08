package com.exear11code.keyboard.tools

import android.content.Context
import org.json.JSONArray

class ClipboardHistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun addClip(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > 1000) return
        val list = getClips().toMutableList()
        list.remove(clean)
        list.add(0, clean)
        val arr = JSONArray(list.take(MAX_ITEMS))
        prefs.edit().putString(KEY_CLIPS, arr.toString()).apply()
    }

    fun getClips(): List<String> {
        val raw = prefs.getString(KEY_CLIPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_CLIPS).apply()
    }

    companion object {
        private const val PREFS_NAME = "exear_clipboard_history"
        private const val KEY_CLIPS = "clips_json"
        private const val MAX_ITEMS = 15
    }
}
