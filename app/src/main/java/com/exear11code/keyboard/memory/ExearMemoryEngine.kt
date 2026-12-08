package com.exear11code.keyboard.memory

import android.content.Context

data class SuggestionItem(
    val displayText: String,
    val insertText: String,
    val replaceCurrentWord: Boolean
)

class ExearMemoryEngine(context: Context) {

    val db = ExearMemoryDbHelper(context.applicationContext)

    fun learnFromCommittedText(textBeforeCursor: String, isSensitiveField: Boolean, isMemoryEnabled: Boolean) {
        if (!isMemoryEnabled || isSensitiveField) return
        val tokens = extractWordTokens(textBeforeCursor)
        if (tokens.isEmpty()) return

        val lastWord = tokens.last()
        if (looksSensitiveOrNumeric(lastWord)) return

        db.recordWord(lastWord)
        if (tokens.size >= 2) {
            val prev = tokens[tokens.size - 2]
            if (!looksSensitiveOrNumeric(prev)) {
                db.recordBigram(prev, lastWord)
            }
        }
    }

    fun getSuggestions(
        textBeforeCursor: String,
        isSensitiveField: Boolean,
        isMemoryEnabled: Boolean
    ): List<SuggestionItem> {
        if (!isMemoryEnabled || isSensitiveField) return emptyList()

        val suggestions = mutableListOf<SuggestionItem>()
        val endsWithSpace = textBeforeCursor.isEmpty() || textBeforeCursor.last().isWhitespace()

        if (!endsWithSpace) {
            val currentWord = extractCurrentWord(textBeforeCursor)
            if (currentWord.isNotEmpty() && !looksSensitiveOrNumeric(currentWord)) {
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
                val completions = db.getWordCompletions(currentWord, 3)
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
        } else {
            val tokens = extractWordTokens(textBeforeCursor)
            val prevWord = tokens.lastOrNull()
            if (prevWord != null && !looksSensitiveOrNumeric(prevWord)) {
                val nextWords = db.getNextWordPredictions(prevWord, 3)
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
                val topWords = db.getTopFrequentWords(3)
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
        // Evitar guardar códigos PIN, tarjetas bancarias o números largos
        return digits >= 4
    }
}
