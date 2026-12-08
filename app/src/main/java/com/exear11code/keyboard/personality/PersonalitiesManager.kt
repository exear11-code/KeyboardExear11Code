package com.exear11code.keyboard.personality

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class ContextProfile(val id: String, val displayName: String) {
    GENERAL("general", "General"),
    AMIGOS("amigos", "Amigos"),
    TRABAJO("trabajo", "Trabajo"),
    REDES("redes", "Redes sociales"),
    VIDEOJUEGOS("juegos", "Videojuegos"),
    CORREOS("correos", "Correos electrónicos");

    companion object {
        fun fromId(id: String?): ContextProfile = entries.firstOrNull { it.id == id } ?: GENERAL
    }
}

data class WritingPersonality(
    val id: String,
    val name: String,
    val icon: String,
    val colorHex: Int,
    val description: String,
    val learningEnabled: Boolean = true,
    val isBuiltIn: Boolean = true,
    val quickPhrases: List<String> = emptyList()
)

class PersonalitiesManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var activePersonalityId: String
        get() = prefs.getString(KEY_ACTIVE_ID, "casual") ?: "casual"
        set(value) = prefs.edit().putString(KEY_ACTIVE_ID, value).apply()

    var activeContext: ContextProfile
        get() = ContextProfile.fromId(prefs.getString(KEY_CONTEXT_ID, ContextProfile.GENERAL.id))
        set(value) = prefs.edit().putString(KEY_CONTEXT_ID, value.id).apply()

    fun getAllPersonalities(): List<WritingPersonality> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null)
        if (raw.isNullOrBlank()) {
            val defaults = defaultPersonalities()
            saveAllPersonalities(defaults)
            return defaults
        }
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<WritingPersonality>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val phrasesArr = o.optJSONArray("quickPhrases") ?: JSONArray()
                val phrases = (0 until phrasesArr.length()).map { phrasesArr.getString(it) }
                list.add(
                    WritingPersonality(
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
            if (list.isEmpty()) defaultPersonalities() else list
        } catch (_: Exception) {
            defaultPersonalities()
        }
    }

    fun getActivePersonality(): WritingPersonality {
        val all = getAllPersonalities()
        return all.firstOrNull { it.id == activePersonalityId } ?: all.first()
    }

    fun saveAllPersonalities(list: List<WritingPersonality>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("icon", p.icon)
                put("colorHex", p.colorHex)
                put("description", p.description)
                put("learningEnabled", p.learningEnabled)
                put("isBuiltIn", p.isBuiltIn)
                put("quickPhrases", JSONArray(p.quickPhrases))
            })
        }
        prefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply()
    }

    fun addOrUpdatePersonality(profile: WritingPersonality) {
        val list = getAllPersonalities().toMutableList()
        val idx = list.indexOfFirst { it.id == profile.id }
        if (idx >= 0) {
            list[idx] = profile
        } else {
            list.add(profile)
        }
        saveAllPersonalities(list)
    }

    fun deletePersonality(id: String): Boolean {
        val list = getAllPersonalities().toMutableList()
        val target = list.firstOrNull { it.id == id } ?: return false
        if (target.isBuiltIn) return false
        list.removeAll { it.id == id }
        saveAllPersonalities(list)
        if (activePersonalityId == id) {
            activePersonalityId = list.first().id
        }
        return true
    }

    fun cycleNextPersonality(): WritingPersonality {
        val list = getAllPersonalities()
        val idx = list.indexOfFirst { it.id == activePersonalityId }.coerceAtLeast(0)
        val next = list[(idx + 1) % list.size]
        activePersonalityId = next.id
        return next
    }

    private fun defaultPersonalities(): List<WritingPersonality> = listOf(
        WritingPersonality(
            id = "casual",
            name = "Casual",
            icon = "💬",
            colorHex = 0xFF0078D4.toInt(),
            description = "Lenguaje cotidiano y natural",
            isBuiltIn = true,
            quickPhrases = listOf("¡Todo bien! ¿Vos cómo andás?", "Dale, ahí te aviso.", "En un toque llego.")
        ),
        WritingPersonality(
            id = "formal",
            name = "Formal",
            icon = "💼",
            colorHex = 0xFF2B579A.toInt(),
            description = "Lenguaje profesional y cordial",
            isBuiltIn = true,
            quickPhrases = listOf(
                "Buenos días, le escribo para consultar sobre",
                "Muchas gracias por su atención. Saludos cordiales.",
                "Quedo a disposición ante cualquier consulta."
            )
        ),
        WritingPersonality(
            id = "argentino",
            name = "Argentino",
            icon = "🧉",
            colorHex = 0xFF00A4EF.toInt(),
            description = "Lunfardo y modismos argentinos",
            isBuiltIn = true,
            quickPhrases = listOf("¡Che, qué hacés! Todo joya?", "Re piola, dale que va.", "Ahí salgo del laburo.")
        ),
        WritingPersonality(
            id = "gamer",
            name = "Gamer",
            icon = "🎮",
            colorHex = 0xFF881798.toInt(),
            description = "Vocabulario gamer y partidas",
            isBuiltIn = true,
            quickPhrases = listOf("GG WP, buena partida!", "Sale squad en 5?", "Lag terrible hermano.")
        ),
        WritingPersonality(
            id = "uncensored",
            name = "Sin censura",
            icon = "🔥",
            colorHex = 0xFFD13438.toInt(),
            description = "Lenguaje informal, atrevido y sin filtros",
            isBuiltIn = true,
            quickPhrases = listOf("Ni en pedo hago eso.", "Qué quilombo se armó.", "Mandale mecha nomás.")
        ),
        WritingPersonality(
            id = "smart",
            name = "Inteligente",
            icon = "🧠",
            colorHex = 0xFF107C10.toInt(),
            description = "Predicciones contextuales avanzadas",
            isBuiltIn = true,
            quickPhrases = listOf("Analicemos las opciones paso a paso.", "Te paso el resumen concreto:")
        ),
        WritingPersonality(
            id = "romantic",
            name = "Romántico",
            icon = "❤️",
            colorHex = 0xFFE3008C.toInt(),
            description = "Expresiones afectivas y cálidas",
            isBuiltIn = true,
            quickPhrases = listOf("Te extraño mucho ❤️", "Que tengas un hermoso día.", "Sos lo mejor que me pasó.")
        ),
        WritingPersonality(
            id = "creative",
            name = "Creativo",
            icon = "✨",
            colorHex = 0xFFFF8C00.toInt(),
            description = "Expresiones originales e imaginativas",
            isBuiltIn = true,
            quickPhrases = listOf("Se me ocurrió una idea genial:", "Imaginemos algo distinto para hoy.")
        )
    )

    companion object {
        private const val PREFS_NAME = "exear_personalities_prefs"
        private const val KEY_ACTIVE_ID = "active_personality_id"
        private const val KEY_CONTEXT_ID = "active_context_id"
        private const val KEY_PROFILES_JSON = "personalities_json"
    }
}
