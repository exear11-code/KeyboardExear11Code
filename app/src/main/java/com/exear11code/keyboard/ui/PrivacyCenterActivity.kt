package com.exear11code.keyboard.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.exear11code.keyboard.ai.AiConnectionsStore
import com.exear11code.keyboard.ai.AiProviderId
import com.exear11code.keyboard.databinding.ActivityPrivacyCenterBinding
import com.exear11code.keyboard.memory.ExearMemoryDbHelper
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.tools.ClipboardHistoryStore

class PrivacyCenterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPrivacyCenterBinding
    private lateinit var prefs: KeyboardPrefs
    private lateinit var aiStore: AiConnectionsStore
    private lateinit var clipboardStore: ClipboardHistoryStore
    private lateinit var memoryDb: ExearMemoryDbHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrivacyCenterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        aiStore = AiConnectionsStore(this)
        clipboardStore = ClipboardHistoryStore(this)
        memoryDb = ExearMemoryDbHelper(this)

        binding.btnPrivacyBack.setOnClickListener { finish() }

        loadSwitches()
        bindSwitchListeners()
        bindActionButtons()
        refreshProvidersSummary()
    }

    override fun onResume() {
        super.onResume()
        refreshProvidersSummary()
    }

    private fun loadSwitches() {
        binding.swPrivStrictOffline.isChecked = prefs.strictOfflineMode
        binding.swPrivAiMemory.isChecked = prefs.aiMemoryEnabled
        binding.swPrivSmartSug.isChecked = prefs.smartSuggestionsEnabled
        binding.swPrivClipboard.isChecked = prefs.clipboardHistoryEnabled
    }

    private fun bindSwitchListeners() {
        binding.swPrivStrictOffline.setOnCheckedChangeListener { _, isChecked ->
            prefs.strictOfflineMode = isChecked
            refreshProvidersSummary()
            val msg = if (isChecked) {
                "Modo EXEAR OFFLINE estricto activado: toda salida a IA está bloqueada."
            } else {
                "Modo EXEAR OFFLINE estricto desactivado."
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        binding.swPrivAiMemory.setOnCheckedChangeListener { _, isChecked ->
            prefs.aiMemoryEnabled = isChecked
        }

        binding.swPrivSmartSug.setOnCheckedChangeListener { _, isChecked ->
            prefs.smartSuggestionsEnabled = isChecked
        }

        binding.swPrivClipboard.setOnCheckedChangeListener { _, isChecked ->
            prefs.clipboardHistoryEnabled = isChecked
        }
    }

    private fun bindActionButtons() {
        binding.btnPrivRevokeAllAi.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Revocar todas las API Keys")
                .setMessage("Se desconectarán todos los proveedores de IA y se eliminarán las claves guardadas de forma segura en este dispositivo.")
                .setPositiveButton("Revocar todo") { _, _ ->
                    aiStore.disconnectAll()
                    refreshProvidersSummary()
                    Toast.makeText(this, "Todas las API Keys fueron revocadas.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        binding.btnPrivClearClipboard.setOnClickListener {
            clipboardStore.clear()
            Toast.makeText(this, "Historial local del portapapeles borrado.", Toast.LENGTH_SHORT).show()
        }

        binding.btnPrivClearMemory.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Borrar toda la memoria aprendida")
                .setMessage("Se eliminarán todas las palabras, frases, abreviaturas y estadísticas de sugerencias guardadas en EXEAR AI MEMORY.")
                .setPositiveButton("Borrar todo") { _, _ ->
                    memoryDb.clearAllMemory()
                    Toast.makeText(this, "Memoria personal eliminada por completo.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun refreshProvidersSummary() {
        val activeId = aiStore.activeProviderId
        val sb = StringBuilder()
        if (prefs.strictOfflineMode) {
            sb.append("🔒 Modo OFFLINE estricto activo (todas las salidas de red están bloqueadas).\n\n")
        }
        for (provider in AiProviderId.entries) {
            val cfg = aiStore.getConfig(provider)
            val isActive = provider.id == activeId
            val state = when {
                !cfg.isConnected || cfg.apiKey.isBlank() -> "No conectado"
                isActive && cfg.allowTextSharing -> "Activo · Envío autorizado (${cfg.model})"
                isActive -> "Activo · Solo conexión (${cfg.model})"
                cfg.allowTextSharing -> "Conectado · Envío autorizado (${cfg.model})"
                else -> "Conectado (${cfg.model})"
            }
            sb.append("• ${provider.displayName}: $state\n")
        }
        binding.tvPrivProvidersSummary.text = sb.toString().trim()
    }
}
