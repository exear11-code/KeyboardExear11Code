package com.exear11code.keyboard.ui

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.exear11code.keyboard.R
import com.exear11code.keyboard.ai.LocalLlmEngine
import com.exear11code.keyboard.ai.LocalLlmFamily
import com.exear11code.keyboard.databinding.ActivityLocalLlmBinding
import com.exear11code.keyboard.prefs.KeyboardPrefs
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class LocalLlmActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLocalLlmBinding
    private lateinit var prefs: KeyboardPrefs
    private val executor = Executors.newSingleThreadExecutor()

    private val pickModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        importModelFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocalLlmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)

        binding.btnLocalLlmBack.setOnClickListener { finish() }
        loadState()
        bindListeners()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun loadState() {
        binding.swLocalLlmEnabled.isChecked = prefs.localLlmEnabled

        when (LocalLlmFamily.fromId(prefs.localLlmFamily)) {
            LocalLlmFamily.GEMMA_2_2B -> binding.rbGemma2_2b.isChecked = true
            LocalLlmFamily.QWEN_25_15B -> binding.rbQwen25_15b.isChecked = true
            LocalLlmFamily.QWEN_25_05B -> binding.rbQwen25_05b.isChecked = true
        }

        if (prefs.localLlmBackend == "GPU") {
            binding.rbBackendGpu.isChecked = true
        } else {
            binding.rbBackendCpu.isChecked = true
        }

        refreshModelFileStatus()
    }

    private fun bindListeners() {
        binding.swLocalLlmEnabled.setOnCheckedChangeListener { _, isChecked ->
            prefs.localLlmEnabled = isChecked
        }

        binding.rgLocalLlmFamily.setOnCheckedChangeListener { _, checkedId ->
            prefs.localLlmFamily = when (checkedId) {
                R.id.rbQwen25_15b -> LocalLlmFamily.QWEN_25_15B.id
                R.id.rbQwen25_05b -> LocalLlmFamily.QWEN_25_05B.id
                else -> LocalLlmFamily.GEMMA_2_2B.id
            }
        }

        binding.rgLocalLlmBackend.setOnCheckedChangeListener { _, checkedId ->
            prefs.localLlmBackend = if (checkedId == R.id.rbBackendGpu) "GPU" else "CPU"
            LocalLlmEngine.unload()
        }

        binding.btnImportLocalModel.setOnClickListener {
            pickModelLauncher.launch(arrayOf("*/*"))
        }

        binding.btnRemoveLocalModel.setOnClickListener {
            LocalLlmEngine.unload()
            prefs.localLlmModelPath?.let { File(it).delete() }
            prefs.localLlmModelPath = null
            prefs.localLlmEnabled = false
            binding.swLocalLlmEnabled.isChecked = false
            refreshModelFileStatus()
            Toast.makeText(this, "Modelo eliminado del dispositivo.", Toast.LENGTH_SHORT).show()
        }

        binding.btnTestLocalLlm.setOnClickListener {
            val sample = binding.etLocalLlmTest.text?.toString().orEmpty().trim()
            if (sample.isEmpty()) return@setOnClickListener
            if (!LocalLlmEngine.isReady(this)) {
                Toast.makeText(this, "Activá e importá primero un modelo .task o .bin.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnTestLocalLlm.isEnabled = false
            binding.tvLocalLlmTestOutput.text = "Ejecutando inferencia local con MediaPipe…"
            executor.execute {
                val res = LocalLlmEngine.correctSpellingAndGrammar(this, sample)
                runOnUiThread {
                    binding.btnTestLocalLlm.isEnabled = true
                    binding.tvLocalLlmTestOutput.text = if (res.success) {
                        "✅ Resultado:\n${res.text}"
                    } else {
                        "❌ ${res.errorMessage}"
                    }
                }
            }
        }
    }

    private fun importModelFile(uri: Uri) {
        binding.btnImportLocalModel.isEnabled = false
        binding.tvLocalLlmFileStatus.text = "Copiando modelo al almacenamiento interno…"
        executor.execute {
            try {
                val dir = File(filesDir, "llm_models").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val outFile = File(dir, "active_model.task")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("No se pudo abrir el archivo.")

                LocalLlmEngine.unload()
                prefs.localLlmModelPath = outFile.absolutePath
                prefs.localLlmEnabled = true

                runOnUiThread {
                    binding.btnImportLocalModel.isEnabled = true
                    binding.swLocalLlmEnabled.isChecked = true
                    refreshModelFileStatus()
                    Toast.makeText(this, "Modelo importado y activado.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    binding.btnImportLocalModel.isEnabled = true
                    refreshModelFileStatus()
                    Toast.makeText(this, "Error al importar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun refreshModelFileStatus() {
        val path = prefs.localLlmModelPath
        val f = if (path != null) File(path) else null
        binding.tvLocalLlmFileStatus.text = if (f != null && f.exists()) {
            val mb = f.length() / (1024 * 1024)
            "✅ Modelo cargado (${mb} MB) · ${LocalLlmFamily.fromId(prefs.localLlmFamily).displayName}"
        } else {
            "Ningún archivo .task / .bin cargado"
        }
    }
}
