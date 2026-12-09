package com.exear11code.keyboard.memory

import android.content.Context
import com.exear11code.keyboard.dictionary.ExearDictionary
import com.exear11code.keyboard.personality.ContextProfile
import com.exear11code.keyboard.personality.WritingPersonality

data class SuggestionItem(
    val displayText: String,
    val insertText: String,
    val replaceCurrentWord: Boolean
)

class ExearMemoryEngine(context: Context) {

    val db = ExearMemoryDbHelper(context.applicationContext)

    fun learnFromCommittedText(
        textBeforeCursor: String,
        isSensitiveField: Boolean,
        isMemoryEnabled: Boolean,
        profileId: String = "casual",
        profileLearningEnabled: Boolean = true
    ) {
        if (!isMemoryEnabled || !profileLearningEnabled || isSensitiveField) return
        val tokens = extractWordTokens(textBeforeCursor)
        if (tokens.isEmpty()) return

        val lastWord = tokens.last()
        if (looksSensitiveOrNumeric(lastWord)) return

        db.recordWord(lastWord, profileId)
        if (tokens.size >= 2) {
            val prev = tokens[tokens.size - 2]
            if (!looksSensitiveOrNumeric(prev)) {
                db.recordBigram(prev, lastWord, profileId)
            }
        }
    }

    fun getSuggestions(
        textBeforeCursor: String,
        isSensitiveField: Boolean,
        isMemoryEnabled: Boolean,
        profileId: String = "casual"
    ): List<SuggestionItem> {
        if (isSensitiveField) return emptyList()

        val suggestions = mutableListOf<SuggestionItem>()
        val endsWithSpace = textBeforeCursor.isEmpty() || textBeforeCursor.last().isWhitespace()

        if (!endsWithSpace) {
            val currentWord = extractCurrentWord(textBeforeCursor)
            if (currentWord.isNotEmpty() && !looksSensitiveOrNumeric(currentWord)) {
                if (isMemoryEnabled) {
                    val abbr = db.findAbbreviation(currentWord)
                    if (abbr != null) {
                        suggestions.add(
                            SuggestionItem(
                                displayText = "⚡ $abbr",
                                insertText = abbr,
                                replaceCurrentWord = true
                            )
                        )
                    }
                    val completions = db.getWordCompletions(currentWord, profileId, 2)
                    for (c in completions) {
                        if (suggestions.size >= 3) break
                        if (suggestions.none { it.insertText.equals(c, ignoreCase = true) }) {
                            suggestions.add(
                                SuggestionItem(
                                    displayText = c,
                                    insertText = c,
                                    replaceCurrentWord = true
                                )
                            )
                        }
                    }
                }
                // Sugerencias de autocorrección y diccionario RAE + Argentino + Quechua
                val dictMatches = ExearDictionary.suggestCorrections(currentWord, 3)
                for (m in dictMatches) {
                    if (suggestions.size >= 3) break
                    if (suggestions.none { it.insertText.equals(m.word, ignoreCase = true) }) {
                        val badge = if (m.score == 0) "✓ ${m.word}" else m.word
                        suggestions.add(
                            SuggestionItem(
                                displayText = badge,
                                insertText = m.word,
                                replaceCurrentWord = true
                            )
                        )
                    }
                }
            }
        } else if (isMemoryEnabled) {
            val tokens = extractWordTokens(textBeforeCursor)
            val prevWord = tokens.lastOrNull()
            if (prevWord != null && !looksSensitiveOrNumeric(prevWord)) {
                val nextWords = db.getNextWordPredictions(prevWord, profileId, 3)
                for (nw in nextWords) {
                    suggestions.add(
                        SuggestionItem(
                            displayText = nw,
                            insertText = nw,
                            replaceCurrentWord = false
                        )
                    )
                }
            }
            if (suggestions.isEmpty()) {
                val topWords = db.getTopFrequentWords(profileId, 3)
                for (tw in topWords) {
                    suggestions.add(
                        SuggestionItem(
                            displayText = tw,
                            insertText = tw,
                            replaceCurrentWord = false
                        )
                    )
                }
            }
        }

        return suggestions.take(3)
    }

    fun getSmartPhraseSuggestion(
        textBeforeCursor: String,
        personality: WritingPersonality,
        contextProfile: ContextProfile,
        isSensitiveField: Boolean,
        sessionRejected: Set<String>
    ): String? {
        if (isSensitiveField) return null
        val trimmed = textBeforeCursor.trim()
        if (trimmed.length < 2) return null

        val matchFromProfile = personality.quickPhrases.firstOrNull { phrase ->
            !sessionRejected.contains(phrase) &&
                !db.isSuggestionRejectedOften(phrase, personality.id) &&
                phrase.startsWith(trimmed, ignoreCase = true) &&
                phrase.length > trimmed.length + 2
        }
        if (matchFromProfile != null) {
            return matchFromProfile.substring(trimmed.length).trimStart()
        }

        val lastWord = extractWordTokens(textBeforeCursor).lastOrNull() ?: return null
        val next = db.getNextWordPredictions(lastWord, personality.id, 3)
            .firstOrNull { !sessionRejected.contains(it) && !db.isSuggestionRejectedOften(it, personality.id) }
        if (next != null) {
            val second = db.getNextWordPredictions(next, personality.id, 1).firstOrNull()
            val candidate = if (second != null) "$next $second" else next
            if (!sessionRejected.contains(candidate)) return candidate
        }

        if (trimmed.endsWith("hola", ignoreCase = true) || trimmed.endsWith("buen día", ignoreCase = true)) {
            val greeting = when (contextProfile) {
                ContextProfile.TRABAJO, ContextProfile.CORREOS -> "¿Cómo se encuentra? Le escribo por"
                ContextProfile.VIDEOJUEGOS -> "¿Sale partida ahora?"
                else -> if (personality.id == "argentino") "¿Cómo andás? Todo joya?" else "¿Cómo estás?"
            }
            if (!sessionRejected.contains(greeting)) return greeting
        }
        return null
    }

    fun recordSmartFeedback(suggestion: String, profileId: String, accepted: Boolean) {
        db.recordSuggestionFeedback(suggestion, profileId, accepted)
    }

    fun extractCurrentWord(textBeforeCursor: String): String {
        if (textBeforeCursor.isEmpty()) return ""
        var i = textBeforeCursor.length - 1
        while (i >= 0 && isWordChar(textBeforeCursor[i])) {
            i--
        }
        return textBeforeCursor.substring(i + 1)
    }

    private fun extractWordTokens(text: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            if (isWordChar(ch)) {
                sb.append(ch)
            } else if (sb.isNotEmpty()) {
                result.add(sb.toString())
                sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) {
            result.add(sb.toString())
        }
        return result
    }

    private fun isWordChar(ch: Char): Boolean {
        return ch.isLetterOrDigit() || ch == '\'' || ch == '_' || ch == '-'
    }

    private fun looksSensitiveOrNumeric(token: String): Boolean {
        val digits = token.count { it.isDigit() }
        return digits >= 4
    }
}
