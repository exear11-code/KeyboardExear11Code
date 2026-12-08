package com.exear11code.keyboard.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.databinding.ActivityPersonalitiesBinding
import com.exear11code.keyboard.personality.ContextProfile
import com.exear11code.keyboard.personality.PersonalitiesManager
import com.exear11code.keyboard.personality.WritingPersonality
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.UUID

class PersonalitiesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPersonalitiesBinding
    private lateinit var manager: PersonalitiesManager
    private lateinit var prefs: KeyboardPrefs
    private var suppressContextSpinner = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPersonalitiesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        manager = PersonalitiesManager(this)
        prefs = KeyboardPrefs(this)

        binding.btnPersBack.setOnClickListener { finish() }
        binding.btnCreatePersonality.setOnClickListener { showCreateDialog() }

        binding.swSmartSuggestions.isChecked = prefs.smartSuggestionsEnabled
        binding.swSmartSuggestions.setOnCheckedChangeListener { _, isChecked ->
            prefs.smartSuggestionsEnabled = isChecked
        }

        setupContextSpinner()
        renderPersonalities()
    }

    private fun setupContextSpinner() {
        val contexts = ContextProfile.entries
        binding.spinnerContextProfile.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            contexts.map { it.displayName }
        )
        suppressContextSpinner = true
        val idx = contexts.indexOfFirst { it == manager.activeContext }.coerceAtLeast(0)
        binding.spinnerContextProfile.setSelection(idx, false)
        suppressContextSpinner = false

        binding.spinnerContextProfile.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (suppressContextSpinner) return
                    manager.activeContext = contexts[pos]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
    }

    private fun renderPersonalities() {
        binding.personalitiesContainer.removeAllViews()
        val activeId = manager.activePersonalityId
        for (p in manager.getAllPersonalities()) {
            binding.personalitiesContainer.addView(buildCard(p, p.id == activeId))
        }
    }

    private fun buildCard(p: WritingPersonality, isActive: Boolean): MaterialCardView {
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
            setCardBackgroundColor(ContextCompat.getColor(this@PersonalitiesActivity, R.color.card_bg))
            radius = dp(12).toFloat()
            cardElevation = 0f
            strokeWidth = dp(if (isActive) 2 else 1)
            strokeColor = if (isActive) p.colorHex else ContextCompat.getColor(this@PersonalitiesActivity, R.color.card_stroke)
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        val tvTitle = TextView(this).apply {
            text = "${p.icon}  ${p.name}" + if (isActive) "  ★ ACTIVO" else ""
            setTextColor(ContextCompat.getColor(this@PersonalitiesActivity, R.color.text_primary))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val tvDesc = TextView(this).apply {
            text = p.description
            setTextColor(ContextCompat.getColor(this@PersonalitiesActivity, R.color.text_secondary))
            textSize = 12.5f
        }

        val swLearn = MaterialSwitch(this).apply {
            text = "Aprendizaje independiente en este perfil"
            isChecked = p.learningEnabled
            setTextColor(ContextCompat.getColor(this@PersonalitiesActivity, R.color.text_primary))
            setOnCheckedChangeListener { _, checked ->
                manager.addOrUpdatePersonality(p.copy(learningEnabled = checked))
            }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val btnActivate = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            text = if (isActive) "Activo" else "Activar"
            isEnabled = !isActive
            setOnClickListener {
                manager.activePersonalityId = p.id
                renderPersonalities()
                Toast.makeText(this@PersonalitiesActivity, "Perfil ${p.name} activado", Toast.LENGTH_SHORT).show()
            }
        }

        btnRow.addView(btnActivate)

        if (!p.isBuiltIn) {
            val btnDel = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Eliminar"
                setOnClickListener {
                    manager.deletePersonality(p.id)
                    renderPersonalities()
                }
            }
            btnRow.addView(btnDel)
        }

        body.addView(tvTitle)
        body.addView(tvDesc)
        body.addView(swLearn)
        body.addView(btnRow)
        card.addView(body)
        return card
    }

    private fun showCreateDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(4))
        }
        val etName = EditText(this).apply { hint = "Nombre (ej. Estudio)" }
        val etIcon = EditText(this).apply { hint = "Ícono emoji (ej. 📚)"; setText("⚡") }
        val etDesc = EditText(this).apply { hint = "Descripción corta" }
        val etPhrase = EditText(this).apply { hint = "Frase rápida inicial (opcional)" }
        layout.addView(etName)
        layout.addView(etIcon)
        layout.addView(etDesc)
        layout.addView(etPhrase)

        AlertDialog.Builder(this)
            .setTitle("Nueva personalidad")
            .setView(layout)
            .setPositiveButton("Crear") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                val profile = WritingPersonality(
                    id = "custom_" + UUID.randomUUID().toString().take(8),
                    name = name,
                    icon = etIcon.text.toString().trim().ifEmpty { "⚡" },
                    colorHex = 0xFF0078D4.toInt(),
                    description = etDesc.text.toString().trim().ifEmpty { "Perfil personalizado" },
                    learningEnabled = true,
                    isBuiltIn = false,
                    quickPhrases = listOfNotNull(etPhrase.text.toString().trim().takeIf { it.isNotEmpty() })
                )
                manager.addOrUpdatePersonality(profile)
                manager.activePersonalityId = profile.id
                renderPersonalities()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
