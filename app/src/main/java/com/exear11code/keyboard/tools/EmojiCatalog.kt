package com.exear11code.keyboard.tools

import android.content.Context

object EmojiCatalog {

    private const val PREFS_NAME = "exear_emoji_prefs"
    private const val KEY_RECENT = "recent_emojis"

    val categories: LinkedHashMap<String, List<String>> = linkedMapOf(
        "Caras" to listOf(
            "😀", "😂", "🤣", "😊", "😍", "😘", "😎", "🥳",
            "🤔", "🤨", "😐", "😴", "😭", "😡", "🤯", "🥺",
            "😏", "😇", "🤗", "🤭", "🤫", "🫡", "🫠", "😈"
        ),
        "Gestos" to listOf(
            "👍", "👎", "👏", "🙌", "🤝", "🙏", "💪", "✌️",
            "🤞", "🤟", "👌", "🫵", "👀", "🔥", "⚡", "💯",
            "🎉", "✨", "❤️", "💙", "🖤", "💔", "⭐", "🚀"
        ),
        "Arg / Gaming" to listOf(
            "🧉", "🇦🇷", "⚽", "🏆", "🎮", "🕹️", "🎧", "💻",
            "📱", "⌨️", "☕", "🍕", "🍔", "🥩", "🍻", "🍷",
            "🎵", "🎬", "📸", "🚗", "✈️", "🌙", "☀️", "🌧️"
        )
    )

    fun getRecent(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECENT, "") ?: ""
        return if (raw.isBlank()) {
            listOf("😂", "❤️", "👍", "🔥", "🧉", "😎", "🙏", "✨")
        } else {
            raw.split("|").filter { it.isNotBlank() }
        }
    }

    fun recordUsed(context: Context, emoji: String) {
        val list = getRecent(context).toMutableList()
        list.remove(emoji)
        list.add(0, emoji)
        val trimmed = list.take(24)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT, trimmed.joinToString("|"))
            .apply()
    }
}
