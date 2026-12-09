package com.exear11code.keyboard.ai

import android.content.Context
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File

enum class LocalLlmFamily(
    val id: String,
    val displayName: String,
    val hintFile: String
) {
    GEMMA_2_2B("gemma2_2b", "Gemma 2 (2B)", "gemma2-2b-it-cpu-int8.task"),
    QWEN_25_15B("qwen25_1_5b", "Qwen 2.5 (1.5B)", "qwen2.5-1.5b-instruct.task"),
    QWEN_25_05B("qwen25_0_5b", "Qwen 2.5 (0.5B)", "qwen2.5-0.5b-instruct.task");

    companion object {
        fun fromId(id: String?): LocalLlmFamily = entries.firstOrNull { it.id == id } ?: GEMMA_2_2B
    }
}

data class LocalLlmResult(
    val success: Boolean,
    val text: String = "",
    val errorMessage: String? = null
)

object LocalLlmEngine {

    private var cachedEngine: LlmInference? = null
    private var cachedModelPath: String? = null
    private var cachedBackend: String? = null

    @Synchronized
    fun isReady(context: Context): Boolean {
        val prefs = KeyboardPrefs(context)
        val path = prefs.localLlmModelPath ?: return false
        return prefs.localLlmEnabled && File(path).exists()
    }

    @Synchronized
    fun unload() {
        try {
            cachedEngine?.close()
        } catch (_: Exception) {
        }
        cachedEngine = null
        cachedModelPath = null
        cachedBackend = null
    }

    @Synchronized
    private fun getOrCreateEngine(context: Context): LlmInference {
        val prefs = KeyboardPrefs(context)
        val path = prefs.localLlmModelPath
            ?: throw IllegalStateException("No hay ningún archivo de modelo (.task/.bin) cargado.")
        val file = File(path)
        if (!file.exists()) {
            throw IllegalStateException("El archivo del modelo no existe en el dispositivo.")
        }

        val backendName = prefs.localLlmBackend
        if (cachedEngine != null && cachedModelPath == path && cachedBackend == backendName) {
            return cachedEngine!!
        }

        unload()

        val backend = if (backendName == "GPU") LlmInference.Backend.GPU else LlmInference.Backend.CPU
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(file.absolutePath)
            .setMaxTokens(512)
            .setPreferredBackend(backend)
            .build()

        val engine = LlmInference.createFromOptions(context.applicationContext, options)
        cachedEngine = engine
        cachedModelPath = path
        cachedBackend = backendName
        return engine
    }

    @Synchronized
    fun runPrompt(
        context: Context,
        systemInstruction: String,
        userText: String
    ): LocalLlmResult {
        return try {
            val prefs = KeyboardPrefs(context)
            val family = LocalLlmFamily.fromId(prefs.localLlmFamily)
            val engine = getOrCreateEngine(context)

            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(40)
                .setTemperature(0.25f)
                .build()

            val formattedPrompt = formatPrompt(family, systemInstruction, userText)
            val session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
            val response = try {
                session.addQueryChunk(formattedPrompt)
                session.generateResponse().orEmpty().trim()
            } finally {
                session.close()
            }
            val cleaned = cleanModelOutput(response)
            if (cleaned.isEmpty()) {
                LocalLlmResult(false, errorMessage = "El modelo local no devolvió texto.")
            } else {
                LocalLlmResult(true, text = cleaned)
            }
        } catch (t: Throwable) {
            LocalLlmResult(
                success = false,
                errorMessage = "Error MediaPipe LLM: ${t.message ?: t.javaClass.simpleName}"
            )
        }
    }

    fun correctSpellingAndGrammar(context: Context, text: String): LocalLlmResult {
        val instruction = "Corregí la ortografía, tildes y gramática de este texto en español (respetando modismos argentinos o palabras en quechua si aparecen). Devolvé únicamente el texto corregido sin explicaciones:"
        return runPrompt(context, instruction, text)
    }

    private fun formatPrompt(
        family: LocalLlmFamily,
        instruction: String,
        userText: String
    ): String {
        return when (family) {
            LocalLlmFamily.GEMMA_2_2B ->
                "<start_of_turn>user\n$instruction\n\n$userText<end_of_turn>\n<start_of_turn>model\n"
            LocalLlmFamily.QWEN_25_15B, LocalLlmFamily.QWEN_25_05B ->
                "<|im_start|>system\n$instruction<|im_end|>\n<|im_start|>user\n$userText<|im_end|>\n<|im_start|>assistant\n"
        }
    }

    private fun cleanModelOutput(raw: String): String {
        return raw
            .replace("<end_of_turn>", "")
            .replace("<|im_end|>", "")
            .trim()
    }
}
