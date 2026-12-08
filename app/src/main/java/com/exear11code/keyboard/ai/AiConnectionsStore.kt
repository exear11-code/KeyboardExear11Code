package com.exear11code.keyboard.ai

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class AiProviderId(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val defaultEndpoint: String,
    val supportsCustomEndpoint: Boolean
) {
    OPENAI(
        id = "openai",
        displayName = "ChatGPT / OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        supportsCustomEndpoint = false
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta",
        supportsCustomEndpoint = false
    ),
    CLAUDE(
        id = "claude",
        displayName = "Anthropic Claude",
        defaultModel = "claude-3-5-sonnet-latest",
        defaultEndpoint = "https://api.anthropic.com/v1/messages",
        supportsCustomEndpoint = false
    ),
    CUSTOM_COMPAT(
        id = "custom",
        displayName = "Otro compatible / Copilot API",
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        supportsCustomEndpoint = true
    );

    companion object {
        fun fromId(id: String?): AiProviderId? = entries.firstOrNull { it.id == id }
    }
}

data class ProviderConfig(
    val provider: AiProviderId,
    val apiKey: String,
    val model: String,
    val endpoint: String,
    val isConnected: Boolean,
    val allowTextSharing: Boolean,
    val lastStatusMessage: String
)

class AiConnectionsStore(context: Context) {

    private val securePrefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context.applicationContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.applicationContext.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    var activeProviderId: String?
        get() = securePrefs.getString(KEY_ACTIVE_PROVIDER, null)
        set(value) = securePrefs.edit().putString(KEY_ACTIVE_PROVIDER, value).apply()

    fun getConfig(provider: AiProviderId): ProviderConfig {
        val p = provider.id
        return ProviderConfig(
            provider = provider,
            apiKey = securePrefs.getString("${p}_api_key", "") ?: "",
            model = securePrefs.getString("${p}_model", provider.defaultModel) ?: provider.defaultModel,
            endpoint = securePrefs.getString("${p}_endpoint", provider.defaultEndpoint) ?: provider.defaultEndpoint,
            isConnected = securePrefs.getBoolean("${p}_connected", false),
            allowTextSharing = securePrefs.getBoolean("${p}_allow_text", false),
            lastStatusMessage = securePrefs.getString("${p}_status", "No configurado") ?: "No configurado"
        )
    }

    fun saveConfig(config: ProviderConfig) {
        val p = config.provider.id
        securePrefs.edit()
            .putString("${p}_api_key", config.apiKey)
            .putString("${p}_model", config.model)
            .putString("${p}_endpoint", config.endpoint)
            .putBoolean("${p}_connected", config.isConnected)
            .putBoolean("${p}_allow_text", config.allowTextSharing)
            .putString("${p}_status", config.lastStatusMessage)
            .apply()
    }

    fun disconnectAndRevoke(provider: AiProviderId) {
        val p = provider.id
        securePrefs.edit()
            .remove("${p}_api_key")
            .putBoolean("${p}_connected", false)
            .putBoolean("${p}_allow_text", false)
            .putString("${p}_status", "Desconectado y permisos revocados")
            .apply()
        if (activeProviderId == p) {
            activeProviderId = null
        }
    }

    fun disconnectAll() {
        for (provider in AiProviderId.entries) {
            disconnectAndRevoke(provider)
        }
        activeProviderId = null
    }

    fun getActiveConnectedConfig(): ProviderConfig? {
        val active = AiProviderId.fromId(activeProviderId) ?: return null
        val cfg = getConfig(active)
        return if (cfg.isConnected && cfg.apiKey.isNotBlank()) cfg else null
    }

    companion object {
        private const val SECURE_PREFS_NAME = "exear_ai_secure_connections"
        private const val KEY_ACTIVE_PROVIDER = "active_provider_id"
    }
}
