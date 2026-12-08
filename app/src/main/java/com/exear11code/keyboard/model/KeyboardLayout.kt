package com.exear11code.keyboard.model

enum class KeyType {
    CHAR,
    SHIFT,
    BACKSPACE,
    MODE_SYMBOLS,
    MODE_SYMBOLS_EXTRA,
    MODE_LETTERS,
    SPACE,
    ACTION
}

enum class KeyboardMode {
    LETTERS_ES,
    LETTERS_EN,
    SYMBOLS_1,
    SYMBOLS_2
}

data class KeySpec(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val accents: List<String> = emptyList()
)

object KeyboardLayoutProvider {

    private val accentMap = mapOf(
        "a" to listOf("á", "à", "ä", "â", "@"),
        "e" to listOf("é", "è", "ë", "ê"),
        "i" to listOf("í", "ì", "ï", "î"),
        "o" to listOf("ó", "ò", "ö", "ô"),
        "u" to listOf("ú", "ü", "ù", "û"),
        "n" to listOf("ñ"),
        "c" to listOf("ç"),
        "?" to listOf("¿"),
        "!" to listOf("¡")
    )

    private fun charKey(label: String, weight: Float = 1f): KeySpec {
        return KeySpec(
            label = label,
            type = KeyType.CHAR,
            weight = weight,
            accents = accentMap[label.lowercase()].orEmpty()
        )
    }

    private fun numberRow(): List<KeySpec> =
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { charKey(it) }

    fun getRows(mode: KeyboardMode): List<List<KeySpec>> {
        return when (mode) {
            KeyboardMode.LETTERS_ES -> listOf(
                numberRow(),
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { charKey(it) },
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ").map { charKey(it) },
                listOf(KeySpec("⇧", KeyType.SHIFT, 1.45f)) +
                    listOf("z", "x", "c", "v", "b", "n", "m").map { charKey(it) } +
                    listOf(KeySpec("⌫", KeyType.BACKSPACE, 1.45f)),
                listOf(
                    KeySpec("?123", KeyType.MODE_SYMBOLS, 1.4f),
                    charKey(",", 0.9f),
                    KeySpec("Keyboard exear11-code", KeyType.SPACE, 4.4f),
                    charKey(".", 0.9f),
                    KeySpec("↵", KeyType.ACTION, 1.6f)
                )
            )

            KeyboardMode.LETTERS_EN -> listOf(
                numberRow(),
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { charKey(it) },
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { charKey(it) },
                listOf(KeySpec("⇧", KeyType.SHIFT, 1.5f)) +
                    listOf("z", "x", "c", "v", "b", "n", "m").map { charKey(it) } +
                    listOf(KeySpec("⌫", KeyType.BACKSPACE, 1.5f)),
                listOf(
                    KeySpec("?123", KeyType.MODE_SYMBOLS, 1.4f),
                    charKey(",", 0.9f),
                    KeySpec("Keyboard exear11-code", KeyType.SPACE, 4.4f),
                    charKey(".", 0.9f),
                    KeySpec("↵", KeyType.ACTION, 1.6f)
                )
            )

            KeyboardMode.SYMBOLS_1 -> listOf(
                numberRow(),
                listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map { charKey(it) },
                listOf(KeySpec("=\\<", KeyType.MODE_SYMBOLS_EXTRA, 1.4f)) +
                    listOf("*", "\"", "'", ":", ";", "!", "?").map { charKey(it) } +
                    listOf(KeySpec("⌫", KeyType.BACKSPACE, 1.4f)),
                listOf(
                    KeySpec("ABC", KeyType.MODE_LETTERS, 1.4f),
                    charKey(",", 0.9f),
                    KeySpec("Espacio", KeyType.SPACE, 4.4f),
                    charKey(".", 0.9f),
                    KeySpec("↵", KeyType.ACTION, 1.6f)
                )
            )

            KeyboardMode.SYMBOLS_2 -> listOf(
                listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "Δ").map { charKey(it) },
                listOf("£", "€", "¥", "¢", "^", "°", "=", "{", "}", "\\").map { charKey(it) },
                listOf(KeySpec("?123", KeyType.MODE_SYMBOLS, 1.4f)) +
                    listOf("%", "©", "®", "™", "[", "]", "<", ">").map { charKey(it) } +
                    listOf(KeySpec("⌫", KeyType.BACKSPACE, 1.4f)),
                listOf(
                    KeySpec("ABC", KeyType.MODE_LETTERS, 1.4f),
                    charKey("¿", 0.9f),
                    KeySpec("Espacio", KeyType.SPACE, 4.4f),
                    charKey("¡", 0.9f),
                    KeySpec("↵", KeyType.ACTION, 1.6f)
                )
            )
        }
    }
}
