package com.exear11code.keyboard.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class AiResult(
    val success: Boolean,
    val text: String,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

object AiProviderClient {

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun verifyConnection(context: Context, config: ProviderConfig): AiResult {
        if (!isNetworkAvailable(context)) {
            return AiResult(false, "", errorMessage = "Sin conexión a Internet en el dispositivo.")
        }
        if (config.apiKey.isBlank()) {
            return AiResult(false, "", errorMessage = "Ingresá una API Key válida.")
        }
        return sendPrompt(
            context = context,
            config = config,
            systemPrompt = "Sos un verificador de conexión.",
            userPrompt = "Respondé únicamente con: OK"
        )
    }

    fun sendPrompt(
        context: Context,
        config: ProviderConfig,
        systemPrompt: String,
        userPrompt: String
    ): AiResult {
        if (!isNetworkAvailable(context)) {
            return AiResult(false, "", errorMessage = "Sin conexión a Internet. El teclado sigue funcionando en modo offline.")
        }
        val start = System.currentTimeMillis()
        return try {
            val responseText = when (config.provider) {
                AiProviderId.OPENAI, AiProviderId.CUSTOM_COMPAT ->
                    callOpenAiCompatible(config, systemPrompt, userPrompt)
                AiProviderId.GEMINI ->
                    callGemini(config, systemPrompt, userPrompt)
                AiProviderId.CLAUDE ->
                    callClaude(config, systemPrompt, userPrompt)
            }
            val elapsed = System.currentTimeMillis() - start
            AiResult(success = true, text = responseText.trim(), latencyMs = elapsed)
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            AiResult(
                success = false,
                text = "",
                latencyMs = elapsed,
                errorMessage = e.message ?: "Error desconocido al conectar"
            )
        }
    }

    private fun callOpenAiCompatible(
        config: ProviderConfig,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val endpoint = config.endpoint.ifBlank { config.provider.defaultEndpoint }
        val payload = JSONObject().apply {
            put("model", config.model.ifBlank { config.provider.defaultModel })
            put("temperature", 0.4)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }
        val raw = postJson(
            urlStr = endpoint,
            headers = mapOf("Authorization" to "Bearer ${config.apiKey.trim()}"),
            body = payload.toString()
        )
        val json = JSONObject(raw)
        val choices = json.getJSONArray("choices")
        return choices.getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun callGemini(
        config: ProviderConfig,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val model = config.model.ifBlank { config.provider.defaultModel }
        val urlStr = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${config.apiKey.trim()}"
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }))
        }
        val raw = postJson(urlStr = urlStr, headers = emptyMap(), body = payload.toString())
        val json = JSONObject(raw)
        val candidates = json.getJSONArray("candidates")
        val parts = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return parts.getJSONObject(0).getString("text")
    }

    private fun callClaude(
        config: ProviderConfig,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val payload = JSONObject().apply {
            put("model", config.model.ifBlank { config.provider.defaultModel })
            put("max_tokens", 512)
            put("system", systemPrompt)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", userPrompt)))
        }
        val raw = postJson(
            urlStr = config.provider.defaultEndpoint,
            headers = mapOf(
                "x-api-key" to config.apiKey.trim(),
                "anthropic-version" to "2023-06-01"
            ),
            body = payload.toString()
        )
        val json = JSONObject(raw)
        val content = json.getJSONArray("content")
        return content.getJSONObject(0).getString("text")
    }

    private fun postJson(
        urlStr: String,
        headers: Map<String, String>,
        body: String
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            conn.outputStream.use { os ->
                os.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${extractApiError(text)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun extractApiError(raw: String): String {
        return try {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message").ifBlank { raw.take(180) }
        } catch (_: Exception) {
            raw.take(180).ifBlank { "Respuesta de error vacía" }
        }
    }
}
