package com.exear11code.keyboard.ui

import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.ai.AiConnectionsStore
import com.exear11code.keyboard.ai.AiProviderClient
import com.exear11code.keyboard.ai.AiProviderId
import com.exear11code.keyboard.ai.ProviderConfig
import com.exear11code.keyboard.databinding.ActivityAiConnectionsBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.concurrent.Executors

class AiConnectionsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAiConnectionsBinding
    private lateinit var store: AiConnectionsStore
    private val ioExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiConnectionsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        store = AiConnectionsStore(this)

        binding.btnAiBack.setOnClickListener { finish() }
        binding.btnDisconnectAll.setOnClickListener {
            store.disconnectAll()
            Toast.makeText(this, "Todas las conexiones y claves fueron revocadas", Toast.LENGTH_SHORT).show()
            renderAll()
        }

        renderAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }

    private fun renderAll() {
        val active = store.getActiveConnectedConfig()
        binding.tvAiGlobalStatus.text = if (active != null) {
            "Proveedor activo: ${active.provider.displayName} (${active.model})"
        } else {
            "Proveedor activo: Ninguno (Modo Offline)"
        }

        val online = AiProviderClient.isNetworkAvailable(this)
        binding.tvNetworkStatus.text = if (online) {
            "Estado de red: En línea (listo para verificar APIs)"
        } else {
            "Estado de red: Sin Internet (EXEAR OFFLINE activo)"
        }

        binding.providersContainer.removeAllViews()
        for (provider in AiProviderId.entries) {
            binding.providersContainer.addView(buildProviderCard(provider))
        }
    }

    private fun buildProviderCard(provider: AiProviderId): MaterialCardView {
        val cfg = store.getConfig(provider)
        val isActive = store.activeProviderId == provider.id && cfg.isConnected

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
            setCardBackgroundColor(ContextCompat.getColor(this@AiConnectionsActivity, R.color.card_bg))
            radius = dp(12).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            strokeColor = ContextCompat.getColor(
                this@AiConnectionsActivity,
                if (isActive) R.color.fluent_accent else R.color.card_stroke
            )
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val tvTitle = TextView(this).apply {
            text = if (isActive) "${provider.displayName}  ★ ACTIVO" else provider.displayName
            setTextColor(ContextCompat.getColor(this@AiConnectionsActivity, R.color.text_primary))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val tvStatus = TextView(this).apply {
            text = "Estado: ${cfg.lastStatusMessage}"
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setBackgroundColor(
                ContextCompat.getColor(
                    this@AiConnectionsActivity,
                    if (cfg.isConnected) R.color.status_ok_bg else R.color.status_warn_bg
                )
            )
            setTextColor(
                ContextCompat.getColor(
                    this@AiConnectionsActivity,
                    if (cfg.isConnected) R.color.status_ok_text else R.color.status_warn_text
                )
            )
            textSize = 12f
        }

        val etApiKey = EditText(this).apply {
            hint = "Pegá tu API Key de ${provider.displayName}"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(cfg.apiKey)
            textSize = 13f
        }

        val etModel = EditText(this).apply {
            hint = "Modelo (ej. ${provider.defaultModel})"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(cfg.model)
            textSize = 13f
        }

        val etEndpoint = if (provider.supportsCustomEndpoint) {
            EditText(this).apply {
                hint = "Endpoint URL compatible OpenAI"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                setText(cfg.endpoint)
                textSize = 13f
            }
        } else {
            null
        }

        val swAllowText = MaterialSwitch(this).apply {
            text = "Autorizar envío de texto en EXEAR QUICK AI"
            isChecked = cfg.allowTextSharing
            setTextColor(ContextCompat.getColor(this@AiConnectionsActivity, R.color.text_primary))
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnConnect = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            text = "Probar y Conectar"
        }

        val btnDisconnect = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            text = "Revocar"
        }

        btnConnect.setOnClickListener {
            val key = etApiKey.text.toString().trim()
            val model = etModel.text.toString().trim().ifBlank { provider.defaultModel }
            val endpoint = etEndpoint?.text?.toString()?.trim().orEmpty().ifBlank { provider.defaultEndpoint }
            val pendingCfg = ProviderConfig(
                provider = provider,
                apiKey = key,
                model = model,
                endpoint = endpoint,
                isConnected = false,
                allowTextSharing = swAllowText.isChecked,
                lastStatusMessage = "Verificando conexión…"
            )
            btnConnect.isEnabled = false
            btnConnect.text = "Conectando…"

            ioExecutor.execute {
                val result = AiProviderClient.verifyConnection(this, pendingCfg)
                runOnUiThread {
                    btnConnect.isEnabled = true
                    btnConnect.text = "Probar y Conectar"
                    if (result.success) {
                        val okCfg = pendingCfg.copy(
                            isConnected = true,
                            lastStatusMessage = "Conectado (${result.latencyMs} ms)"
                        )
                        store.saveConfig(okCfg)
                        store.activeProviderId = provider.id
                        Toast.makeText(
                            this,
                            "${provider.displayName} conectado (${result.latencyMs} ms)",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val errCfg = pendingCfg.copy(
                            isConnected = false,
                            lastStatusMessage = "Error: ${result.errorMessage}"
                        )
                        store.saveConfig(errCfg)
                        Toast.makeText(
                            this,
                            "Falló: ${result.errorMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    renderAll()
                }
            }
        }

        btnDisconnect.setOnClickListener {
            store.disconnectAndRevoke(provider)
            Toast.makeText(this, "${provider.displayName} desconectado", Toast.LENGTH_SHORT).show()
            renderAll()
        }

        btnRow.addView(btnConnect)
        btnRow.addView(btnDisconnect)

        body.addView(tvTitle)
        body.addView(tvStatus)
        body.addView(etApiKey)
        body.addView(etModel)
        if (etEndpoint != null) body.addView(etEndpoint)
        body.addView(swAllowText)
        body.addView(btnRow)

        card.addView(body)
        return card
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
