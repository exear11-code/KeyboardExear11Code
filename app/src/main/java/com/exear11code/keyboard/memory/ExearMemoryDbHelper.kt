package com.exear11code.keyboard.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

data class LearnedWord(
    val word: String,
    val frequency: Int,
    val lastUsed: Long
)

data class AbbreviationEntry(
    val shortcut: String,
    val expansion: String
)

class ExearMemoryDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE learned_words (
                word TEXT NOT NULL,
                profile_id TEXT NOT NULL DEFAULT 'casual',
                frequency INTEGER NOT NULL DEFAULT 1,
                last_used INTEGER NOT NULL,
                PRIMARY KEY (word, profile_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE learned_phrases (
                prev_word TEXT NOT NULL,
                next_word TEXT NOT NULL,
                profile_id TEXT NOT NULL DEFAULT 'casual',
                frequency INTEGER NOT NULL DEFAULT 1,
                last_used INTEGER NOT NULL,
                PRIMARY KEY (prev_word, next_word, profile_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE abbreviations (
                shortcut TEXT PRIMARY KEY,
                expansion TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE suggestion_feedback (
                suggestion TEXT NOT NULL,
                profile_id TEXT NOT NULL DEFAULT 'casual',
                accepted_count INTEGER NOT NULL DEFAULT 0,
                rejected_count INTEGER NOT NULL DEFAULT 0,
                last_updated INTEGER NOT NULL,
                PRIMARY KEY (suggestion, profile_id)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE learned_words ADD COLUMN profile_id TEXT NOT NULL DEFAULT 'casual'")
            db.execSQL("ALTER TABLE learned_phrases ADD COLUMN profile_id TEXT NOT NULL DEFAULT 'casual'")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS suggestion_feedback (
                    suggestion TEXT NOT NULL,
                    profile_id TEXT NOT NULL DEFAULT 'casual',
                    accepted_count INTEGER NOT NULL DEFAULT 0,
                    rejected_count INTEGER NOT NULL DEFAULT 0,
                    last_updated INTEGER NOT NULL,
                    PRIMARY KEY (suggestion, profile_id)
                )
                """.trimIndent()
            )
        }
    }

    fun recordWord(word: String, profileId: String = "casual") {
        val clean = word.trim()
        if (clean.length < 2 || clean.length > 48) return
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.rawQuery(
            "SELECT frequency FROM learned_words WHERE word = ? AND profile_id = ?",
            arrayOf(clean, profileId)
        ).use { c ->
            if (c.moveToFirst()) {
                val freq = c.getInt(0) + 1
                val cv = ContentValues().apply {
                    put("frequency", freq)
                    put("last_used", now)
                }
                db.update("learned_words", cv, "word = ? AND profile_id = ?", arrayOf(clean, profileId))
            } else {
                val cv = ContentValues().apply {
                    put("word", clean)
                    put("profile_id", profileId)
                    put("frequency", 1)
                    put("last_used", now)
                }
                db.insert("learned_words", null, cv)
            }
        }
    }

    fun recordBigram(prevWord: String, nextWord: String, profileId: String = "casual") {
        val p = prevWord.trim().lowercase()
        val n = nextWord.trim()
        if (p.length < 2 || n.length < 2 || p.length > 40 || n.length > 48) return
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.rawQuery(
            "SELECT frequency FROM learned_phrases WHERE prev_word = ? AND next_word = ? AND profile_id = ?",
            arrayOf(p, n, profileId)
        ).use { c ->
            if (c.moveToFirst()) {
                val freq = c.getInt(0) + 1
                val cv = ContentValues().apply {
                    put("frequency", freq)
                    put("last_used", now)
                }
                db.update(
                    "learned_phrases",
                    cv,
                    "prev_word = ? AND next_word = ? AND profile_id = ?",
                    arrayOf(p, n, profileId)
                )
            } else {
                val cv = ContentValues().apply {
                    put("prev_word", p)
                    put("next_word", n)
                    put("profile_id", profileId)
                    put("frequency", 1)
                    put("last_used", now)
                }
                db.insert("learned_phrases", null, cv)
            }
        }
    }

    fun recordSuggestionFeedback(suggestion: String, profileId: String, accepted: Boolean) {
        val clean = suggestion.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.rawQuery(
            "SELECT accepted_count, rejected_count FROM suggestion_feedback WHERE suggestion = ? AND profile_id = ?",
            arrayOf(clean, profileId)
        ).use { c ->
            if (c.moveToFirst()) {
                val acc = c.getInt(0) + if (accepted) 1 else 0
                val rej = c.getInt(1) + if (!accepted) 1 else 0
                val cv = ContentValues().apply {
                    put("accepted_count", acc)
                    put("rejected_count", rej)
                    put("last_updated", now)
                }
                db.update(
                    "suggestion_feedback",
                    cv,
                    "suggestion = ? AND profile_id = ?",
                    arrayOf(clean, profileId)
                )
            } else {
                val cv = ContentValues().apply {
                    put("suggestion", clean)
                    put("profile_id", profileId)
                    put("accepted_count", if (accepted) 1 else 0)
                    put("rejected_count", if (!accepted) 1 else 0)
                    put("last_updated", now)
                }
                db.insert("suggestion_feedback", null, cv)
            }
        }
    }

    fun isSuggestionRejectedOften(suggestion: String, profileId: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT accepted_count, rejected_count FROM suggestion_feedback WHERE suggestion = ? AND profile_id = ?",
            arrayOf(suggestion.trim(), profileId)
        ).use { c ->
            if (c.moveToFirst()) {
                val acc = c.getInt(0)
                val rej = c.getInt(1)
                return rej >= 2 && rej > acc
            }
        }
        return false
    }

    fun getWordCompletions(prefix: String, profileId: String = "casual", limit: Int = 3): List<String> {
        val p = prefix.trim()
        if (p.isEmpty()) return emptyList()
        val results = mutableListOf<String>()
        readableDatabase.rawQuery(
            """
            SELECT word FROM learned_words
            WHERE profile_id = ? AND LOWER(word) LIKE LOWER(?) AND LOWER(word) != LOWER(?)
            ORDER BY frequency DESC, last_used DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(profileId, "$p%", p, limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursor.getString(0))
            }
        }
        return results
    }

    fun getNextWordPredictions(prevWord: String, profileId: String = "casual", limit: Int = 3): List<String> {
        val p = prevWord.trim().lowercase()
        if (p.isEmpty()) return emptyList()
        val results = mutableListOf<String>()
        readableDatabase.rawQuery(
            """
            SELECT next_word FROM learned_phrases
            WHERE profile_id = ? AND prev_word = ?
            ORDER BY frequency DESC, last_used DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(profileId, p, limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursor.getString(0))
            }
        }
        return results
    }

    fun getTopFrequentWords(profileId: String = "casual", limit: Int = 3): List<String> {
        val results = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT word FROM learned_words WHERE profile_id = ? ORDER BY frequency DESC, last_used DESC LIMIT ?",
            arrayOf(profileId, limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(cursor.getString(0))
            }
        }
        return results
    }

    fun findAbbreviation(shortcut: String): String? {
        val s = shortcut.trim().lowercase()
        if (s.isEmpty()) return null
        readableDatabase.rawQuery(
            "SELECT expansion FROM abbreviations WHERE LOWER(shortcut) = ?",
            arrayOf(s)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0)
            }
        }
        return null
    }

    fun saveAbbreviation(shortcut: String, expansion: String) {
        val s = shortcut.trim()
        val e = expansion.trim()
        if (s.isEmpty() || e.isEmpty()) return
        val cv = ContentValues().apply {
            put("shortcut", s)
            put("expansion", e)
        }
        writableDatabase.insertWithOnConflict("abbreviations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteAbbreviation(shortcut: String) {
        writableDatabase.delete("abbreviations", "shortcut = ?", arrayOf(shortcut))
    }

    fun listAbbreviations(): List<AbbreviationEntry> {
        val list = mutableListOf<AbbreviationEntry>()
        readableDatabase.rawQuery(
            "SELECT shortcut, expansion FROM abbreviations ORDER BY shortcut ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(AbbreviationEntry(c.getString(0), c.getString(1)))
            }
        }
        return list
    }

    fun searchWords(query: String = "", limit: Int = 100): List<LearnedWord> {
        val list = mutableListOf<LearnedWord>()
        val q = query.trim()
        val sql = if (q.isEmpty()) {
            "SELECT word, frequency, last_used FROM learned_words ORDER BY frequency DESC, last_used DESC LIMIT ?"
        } else {
            "SELECT word, frequency, last_used FROM learned_words WHERE LOWER(word) LIKE LOWER(?) ORDER BY frequency DESC LIMIT ?"
        }
        val args = if (q.isEmpty()) arrayOf(limit.toString()) else arrayOf("%$q%", limit.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                list.add(LearnedWord(c.getString(0), c.getInt(1), c.getLong(2)))
            }
        }
        return list
    }

    fun updateWord(oldWord: String, newWord: String) {
        val cleanNew = newWord.trim()
        if (cleanNew.isEmpty()) return
        val db = writableDatabase
        db.delete("learned_words", "word = ?", arrayOf(oldWord))
        recordWord(cleanNew, "casual")
    }

    fun deleteWord(word: String) {
        writableDatabase.delete("learned_words", "word = ?", arrayOf(word))
    }

    fun getStats(): Triple<Int, Int, Int> {
        val db = readableDatabase
        var words = 0
        var phrases = 0
        var abbr = 0
        db.rawQuery("SELECT COUNT(*) FROM learned_words", null).use { if (it.moveToFirst()) words = it.getInt(0) }
        db.rawQuery("SELECT COUNT(*) FROM learned_phrases", null).use { if (it.moveToFirst()) phrases = it.getInt(0) }
        db.rawQuery("SELECT COUNT(*) FROM abbreviations", null).use { if (it.moveToFirst()) abbr = it.getInt(0) }
        return Triple(words, phrases, abbr)
    }

    fun getFeedbackStats(): Pair<Int, Int> {
        var acc = 0
        var rej = 0
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(accepted_count), 0), COALESCE(SUM(rejected_count), 0) FROM suggestion_feedback",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                acc = c.getInt(0)
                rej = c.getInt(1)
            }
        }
        return acc to rej
    }

    fun clearAllMemory() {
        val db = writableDatabase
        db.delete("learned_words", null, null)
        db.delete("learned_phrases", null, null)
        db.delete("abbreviations", null, null)
        db.delete("suggestion_feedback", null, null)
    }

    fun exportToJson(): String {
        val root = JSONObject()
        val wordsArr = JSONArray()
        for (w in searchWords("", 5000)) {
            wordsArr.put(JSONObject().apply {
                put("word", w.word)
                put("frequency", w.frequency)
                put("lastUsed", w.lastUsed)
            })
        }
        val phrasesArr = JSONArray()
        readableDatabase.rawQuery(
            "SELECT prev_word, next_word, frequency, last_used FROM learned_phrases ORDER BY frequency DESC LIMIT 5000",
            null
        ).use { c ->
            while (c.moveToNext()) {
                phrasesArr.put(JSONObject().apply {
                    put("prev", c.getString(0))
                    put("next", c.getString(1))
                    put("frequency", c.getInt(2))
                    put("lastUsed", c.getLong(3))
                })
            }
        }
        val abbrArr = JSONArray()
        for (a in listAbbreviations()) {
            abbrArr.put(JSONObject().apply {
                put("shortcut", a.shortcut)
                put("expansion", a.expansion)
            })
        }
        root.put("words", wordsArr)
        root.put("phrases", phrasesArr)
        root.put("abbreviations", abbrArr)
        return root.toString(2)
    }

    fun importFromJson(raw: String): Boolean {
        return try {
            val root = JSONObject(raw)
            val db = writableDatabase
            db.beginTransaction()
            try {
                val words = root.optJSONArray("words")
                if (words != null) {
                    for (i in 0 until words.length()) {
                        val o = words.getJSONObject(i)
                        val cv = ContentValues().apply {
                            put("word", o.getString("word"))
                            put("profile_id", "casual")
                            put("frequency", o.optInt("frequency", 1))
                            put("last_used", o.optLong("lastUsed", System.currentTimeMillis()))
                        }
                        db.insertWithOnConflict("learned_words", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                val phrases = root.optJSONArray("phrases")
                if (phrases != null) {
                    for (i in 0 until phrases.length()) {
                        val o = phrases.getJSONObject(i)
                        val cv = ContentValues().apply {
                            put("prev_word", o.getString("prev"))
                            put("next_word", o.getString("next"))
                            put("profile_id", "casual")
                            put("frequency", o.optInt("frequency", 1))
                            put("last_used", o.optLong("lastUsed", System.currentTimeMillis()))
                        }
                        db.insertWithOnConflict("learned_phrases", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                val abbrs = root.optJSONArray("abbreviations")
                if (abbrs != null) {
                    for (i in 0 until abbrs.length()) {
                        val o = abbrs.getJSONObject(i)
                        val cv = ContentValues().apply {
                            put("shortcut", o.getString("shortcut"))
                            put("expansion", o.getString("expansion"))
                        }
                        db.insertWithOnConflict("abbreviations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val DB_NAME = "exear_ai_memory.db"
        private const val DB_VERSION = 2
    }
}
