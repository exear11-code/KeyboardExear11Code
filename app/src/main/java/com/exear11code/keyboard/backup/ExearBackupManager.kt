package com.exear11code.keyboard.backup

import android.content.Context
import android.util.Base64
import com.exear11code.keyboard.memory.ExearMemoryDbHelper
import com.exear11code.keyboard.personality.PersonalitiesManager
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.theme.ThemeConfig
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupOptions(
    val includePreferences: Boolean = true,
    val includeTheme: Boolean = true,
    val includePersonalities: Boolean = true,
    val includeAiMemory: Boolean = false
)

object ExearBackupManager {

    private const val FORMAT_HEADER = "EXEAR11_BAK_V1"
    private const val PBKDF2_ITERATIONS = 15000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128

    fun createEncryptedBackup(
        context: Context,
        password: String,
        options: BackupOptions
    ): String {
        require(password.length >= 4) { "La contraseña debe tener al menos 4 caracteres." }

        val prefs = KeyboardPrefs(context)
        val personalities = PersonalitiesManager(context)
        val db = ExearMemoryDbHelper(context)

        val payload = JSONObject().apply {
            put("app", "com.exear11code.keyboard")
            put("createdAt", System.currentTimeMillis())

            if (options.includePreferences) {
                put("preferences", JSONObject().apply {
                    put("language", prefs.language)
                    put("vibrationEnabled", prefs.vibrationEnabled)
                    put("vibrationMs", prefs.vibrationMs)
                    put("soundEnabled", prefs.soundEnabled)
                    put("keyHeightDp", prefs.keyHeightDp)
                    put("longPressMs", prefs.longPressMs)
                    put("autoCapsEnabled", prefs.autoCapsEnabled)
                    put("doubleSpacePeriodEnabled", prefs.doubleSpacePeriodEnabled)
                    put("aiMemoryEnabled", prefs.aiMemoryEnabled)
                    put("smartSuggestionsEnabled", prefs.smartSuggestionsEnabled)
                    put("voiceDictationEnabled", prefs.voiceDictationEnabled)
                    put("clipboardHistoryEnabled", prefs.clipboardHistoryEnabled)
                    put("strictOfflineMode", prefs.strictOfflineMode)
                    put("layoutHandMode", prefs.layoutHandMode)
                    put("autoCorrectEnabled", prefs.autoCorrectEnabled)
                    put("gestureTypingEnabled", prefs.gestureTypingEnabled)
                    put("pinnedTools", prefs.pinnedTools.joinToString(","))
                })
            }

            if (options.includeTheme) {
                put("theme", JSONObject(prefs.themeConfig.toJson()))
            }

            if (options.includePersonalities) {
                val profilesArr = org.json.JSONArray()
                for (p in personalities.getAllPersonalities()) {
                    profilesArr.put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("icon", p.icon)
                        put("colorHex", p.colorHex)
                        put("description", p.description)
                        put("learningEnabled", p.learningEnabled)
                        put("isBuiltIn", p.isBuiltIn)
                        put("quickPhrases", org.json.JSONArray(p.quickPhrases))
                    })
                }
                put("personalities", JSONObject().apply {
                    put("activeId", personalities.activePersonalityId)
                    put("activeContext", personalities.activeContext.id)
                    put("profiles", profilesArr)
                })
            }

            if (options.includeAiMemory) {
                put("aiMemory", JSONObject(db.exportToJson()))
            }
        }

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))

        val envelope = JSONObject().apply {
            put("format", FORMAT_HEADER)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }
        return envelope.toString(2)
    }

    fun restoreEncryptedBackup(
        context: Context,
        rawEnvelope: String,
        password: String
    ): String {
        val envelope = JSONObject(rawEnvelope.trim())
        if (envelope.optString("format") != FORMAT_HEADER) {
            throw IllegalArgumentException("El archivo no es un respaldo válido de Keyboard exear11-code.")
        }

        val salt = Base64.decode(envelope.getString("salt"), Base64.DEFAULT)
        val iv = Base64.decode(envelope.getString("iv"), Base64.DEFAULT)
        val encrypted = Base64.decode(envelope.getString("data"), Base64.DEFAULT)

        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(encrypted)
        val payload = JSONObject(String(plainBytes, Charsets.UTF_8))

        val restoredParts = mutableListOf<String>()
        val prefs = KeyboardPrefs(context)

        payload.optJSONObject("preferences")?.let { p ->
            prefs.language = p.optString("language", prefs.language)
            prefs.vibrationEnabled = p.optBoolean("vibrationEnabled", prefs.vibrationEnabled)
            prefs.vibrationMs = p.optInt("vibrationMs", prefs.vibrationMs)
            prefs.soundEnabled = p.optBoolean("soundEnabled", prefs.soundEnabled)
            prefs.keyHeightDp = p.optInt("keyHeightDp", prefs.keyHeightDp)
            prefs.longPressMs = p.optInt("longPressMs", prefs.longPressMs)
            prefs.autoCapsEnabled = p.optBoolean("autoCapsEnabled", prefs.autoCapsEnabled)
            prefs.doubleSpacePeriodEnabled = p.optBoolean("doubleSpacePeriodEnabled", prefs.doubleSpacePeriodEnabled)
            prefs.aiMemoryEnabled = p.optBoolean("aiMemoryEnabled", prefs.aiMemoryEnabled)
            prefs.smartSuggestionsEnabled = p.optBoolean("smartSuggestionsEnabled", prefs.smartSuggestionsEnabled)
            prefs.voiceDictationEnabled = p.optBoolean("voiceDictationEnabled", prefs.voiceDictationEnabled)
            prefs.clipboardHistoryEnabled = p.optBoolean("clipboardHistoryEnabled", prefs.clipboardHistoryEnabled)
            prefs.strictOfflineMode = p.optBoolean("strictOfflineMode", prefs.strictOfflineMode)
            prefs.layoutHandMode = p.optString("layoutHandMode", prefs.layoutHandMode)
            prefs.autoCorrectEnabled = p.optBoolean("autoCorrectEnabled", prefs.autoCorrectEnabled)
            prefs.gestureTypingEnabled = p.optBoolean("gestureTypingEnabled", prefs.gestureTypingEnabled)
            p.optString("pinnedTools", "").takeIf { it.isNotBlank() }?.let { raw -> prefs.pinnedTools = raw.split(",").filter { it.isNotBlank() } }
            restoredParts.add("Preferencias")
        }

        payload.optJSONObject("theme")?.let { t ->
            ThemeConfig.fromJson(t.toString())?.let {
                prefs.themeConfig = it
                restoredParts.add("Tema")
            }
        }

        payload.optJSONObject("personalities")?.let { pers ->
            val manager = PersonalitiesManager(context)
            val arr = pers.optJSONArray("profiles")
            if (arr != null) {
                val list = mutableListOf<com.exear11code.keyboard.personality.WritingPersonality>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val qArr = o.optJSONArray("quickPhrases") ?: org.json.JSONArray()
                    val phrases = (0 until qArr.length()).map { qArr.getString(it) }
                    list.add(
                        com.exear11code.keyboard.personality.WritingPersonality(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            icon = o.optString("icon", "✨"),
                            colorHex = o.optInt("colorHex", 0xFF0078D4.toInt()),
                            description = o.optString("description", ""),
                            learningEnabled = o.optBoolean("learningEnabled", true),
                            isBuiltIn = o.optBoolean("isBuiltIn", false),
                            quickPhrases = phrases
                        )
                    )
                }
                if (list.isNotEmpty()) manager.saveAllPersonalities(list)
            }
            manager.activePersonalityId = pers.optString("activeId", manager.activePersonalityId)
            manager.activeContext = com.exear11code.keyboard.personality.ContextProfile.fromId(
                pers.optString("activeContext", manager.activeContext.id)
            )
            restoredParts.add("Personalidades")
        }

        payload.optJSONObject("aiMemory")?.let { mem ->
            val db = ExearMemoryDbHelper(context)
            if (db.importFromJson(mem.toString())) {
                restoredParts.add("Memoria IA")
            }
        }

        return if (restoredParts.isEmpty()) "Sin datos nuevos" else restoredParts.joinToString(", ")
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
