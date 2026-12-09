package com.exear11code.keyboard.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.ai.AiConnectionsStore
import com.exear11code.keyboard.ai.LocalLlmEngine
import com.exear11code.keyboard.ai.LocalLlmFamily
import com.exear11code.keyboard.databinding.ActivityMainBinding
import com.exear11code.keyboard.ime.ExearInputMethodService
import com.exear11code.keyboard.personality.PersonalitiesManager
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.theme.WindowsStyle
import com.exear11code.keyboard.theme.WindowsThemePresets

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: KeyboardPrefs
    private lateinit var aiStore: AiConnectionsStore
    private lateinit var personalitiesManager: PersonalitiesManager
    private var suppressThemeSpinner = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        aiStore = AiConnectionsStore(this)
        personalitiesManager = PersonalitiesManager(this)
        setupAccordions()
        setupButtons()
        setupWindowsThemeSpinner()
        loadSettings()
        bindSettingsListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshKeyboardStatus()
        syncThemeSummary()
        syncAiStatus()
        syncPersonalityStatus()
        syncPrivacyStatus()
        binding.swMainAiMemory.isChecked = prefs.aiMemoryEnabled
        binding.swMainAutoCorrect.isChecked = prefs.autoCorrectEnabled
        binding.swVoiceDictation.isChecked = prefs.voiceDictationEnabled
        binding.swGestureTyping.isChecked = prefs.gestureTypingEnabled
    }

    private fun setupAccordions() {
        val sections = listOf(
            Triple(binding.headerSecPersonalities, binding.contentSecPersonalities, binding.arrowSecPersonalities),
            Triple(binding.headerSecAi, binding.contentSecAi, binding.arrowSecAi),
            Triple(binding.headerSecTheme, binding.contentSecTheme, binding.arrowSecTheme),
            Triple(binding.headerSecPrivacy, binding.contentSecPrivacy, binding.arrowSecPrivacy),
            Triple(binding.headerSecKeyboard, binding.contentSecKeyboard, binding.arrowSecKeyboard),
            Triple(binding.headerSecCorrections, binding.contentSecCorrections, binding.arrowSecCorrections),
            Triple(binding.headerSecGestures, binding.contentSecGestures, binding.arrowSecGestures),
            Triple(binding.headerSecClipboard, binding.contentSecClipboard, binding.arrowSecClipboard),
            Triple(binding.headerSecFloating, binding.contentSecFloating, binding.arrowSecFloating)
        )
        for ((header, content, arrow) in sections) {
            header.setOnClickListener {
                val willOpen = content.visibility != View.VISIBLE
                for ((_, otherContent, otherArrow) in sections) {
                    otherContent.visibility = View.GONE
                    otherArrow.text = "▾"
                }
                if (willOpen) {
                    content.visibility = View.VISIBLE
                    arrow.text = "▴"
                }
            }
        }
    }

    private fun setupButtons() {
        binding.btnEnableKeyboard.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        binding.btnSelectKeyboard.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }

        binding.btnEditQuickBar.setOnClickListener {
            showQuickBarEditorDialog()
        }

        binding.btnOpenPersonalities.setOnClickListener {
            startActivity(Intent(this, PersonalitiesActivity::class.java))
        }

        binding.btnOpenLocalLlm.setOnClickListener {
            startActivity(Intent(this, LocalLlmActivity::class.java))
        }

        binding.btnOpenAiConnections.setOnClickListener {
            startActivity(Intent(this, AiConnectionsActivity::class.java))
        }

        binding.btnOpenMemoryControl.setOnClickListener {
            startActivity(Intent(this, MemoryControlActivity::class.java))
        }

        binding.btnOpenThemeEditor.setOnClickListener {
            startActivity(Intent(this, ThemeEditorActivity::class.java))
        }

        binding.btnOpenPrivacyCenter.setOnClickListener {
            startActivity(Intent(this, PrivacyCenterActivity::class.java))
        }

        binding.btnOpenBackup.setOnClickListener {
            startActivity(Intent(this, BackupActivity::class.java))
        }

        binding.btnAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun showQuickBarEditorDialog() {
        val options = listOf(
            "personality" to "💬 Perfil / Personalidad",
            "mic" to "🎙️ Dictado por voz",
            "emoji" to "😀 Emojis",
            "clipboard" to "📋 Portapapeles / Editar",
            "calc" to "🧮 Calculadora",
            "quick_ai" to "✨ Quick IA",
            "hand" to "📐 Modo una mano",
            "puteada" to "🤬 PUTEADA (4 idiomas)",
            "stickers" to "🎵 Stickers WhatsApp",
            "theme" to "🎨 Cambiar Tema",
            "lang" to "🌐 Cambiar Idioma",
            "settings" to "⚙ Ajustes de la app"
        )
        val currentPinned = prefs.pinnedTools.toMutableSet()
        val labels = options.map { it.second }.toTypedArray()
        val checked = options.map { currentPinned.contains(it.first) }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("Botones visibles en la barra rápida")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val id = options[which].first
                if (isChecked) currentPinned.add(id) else currentPinned.remove(id)
            }
            .setPositiveButton("Guardar") { _, _ ->
                prefs.pinnedTools = options.map { it.first }.filter { currentPinned.contains(it) }
                Toast.makeText(this, "Barra rápida actualizada.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun setupWindowsThemeSpinner() {
        val styles = WindowsStyle.entries
        binding.spinnerQuickWindows.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            styles.map { it.displayName }
        )

        binding.spinnerQuickWindows.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (suppressThemeSpinner) return
                    val selected = styles[position]
                    val keepCustomBg = prefs.themeConfig.useCustomBgImage
                    prefs.themeConfig = WindowsThemePresets.getPreset(selected).copy(
                        useCustomBgImage = keepCustomBg
                    )
                    binding.tvCurrentThemeSummary.text = "Estilo activo: ${selected.displayName}"
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
    }

    private fun syncThemeSummary() {
        suppressThemeSpinner = true
        val current = prefs.themeConfig
        val style = WindowsStyle.fromId(current.styleId)
        val idx = WindowsStyle.entries.indexOfFirst { it == style }.coerceAtLeast(0)
        binding.spinnerQuickWindows.setSelection(idx, false)
        binding.tvCurrentThemeSummary.text = "Estilo activo: ${style.displayName}"
        suppressThemeSpinner = false
    }

    private fun syncAiStatus() {
        val active = aiStore.getActiveConnectedConfig()
        val localReady = LocalLlmEngine.isReady(this)
        val localLabel = if (localReady) " · MediaPipe: ${LocalLlmFamily.fromId(prefs.localLlmFamily).displayName}" else ""
        binding.tvMainAiStatus.text = if (active != null) {
            "Conectado: ${active.provider.displayName} (${active.model})$localLabel"
        } else if (localReady) {
            "Offline con MediaPipe (${LocalLlmFamily.fromId(prefs.localLlmFamily).displayName})"
        } else {
            "Sin IA conectada (Diccionario local activo)"
        }
    }

    private fun syncPersonalityStatus() {
        val p = personalitiesManager.getActivePersonality()
        val ctx = personalitiesManager.activeContext
        binding.tvMainPersonalityStatus.text = "Perfil activo: ${p.icon} ${p.name} · Contexto: ${ctx.displayName}"
    }

    private fun syncPrivacyStatus() {
        val mode = if (prefs.strictOfflineMode) "🔒 Modo OFFLINE estricto" else "Modo estándar"
        val clip = if (prefs.clipboardHistoryEnabled) "Portapapeles activo" else "Portapapeles pausado"
        binding.tvMainPrivacyStatus.text = "$mode · $clip · Backup AES-256"
    }

    private fun loadSettings() {
        binding.swMainAiMemory.isChecked = prefs.aiMemoryEnabled
        binding.swMainAutoCorrect.isChecked = prefs.autoCorrectEnabled
        binding.swVoiceDictation.isChecked = prefs.voiceDictationEnabled
        binding.swGestureTyping.isChecked = prefs.gestureTypingEnabled

        if (prefs.language == KeyboardPrefs.LANG_EN) {
            binding.rbLangEn.isChecked = true
        } else {
            binding.rbLangEs.isChecked = true
        }

        binding.swVibration.isChecked = prefs.vibrationEnabled
        binding.sliderVibration.value = prefs.vibrationMs.toFloat()
        binding.sliderVibration.isEnabled = prefs.vibrationEnabled
        binding.tvVibrationValue.text = getString(R.string.pref_vibration_strength) + ": ${prefs.vibrationMs} ms"

        binding.swSound.isChecked = prefs.soundEnabled

        binding.sliderHeight.value = prefs.keyHeightDp.toFloat()
        binding.tvHeightValue.text = getString(R.string.pref_height_title) + ": ${prefs.keyHeightDp} dp"

        binding.swAutoCaps.isChecked = prefs.autoCapsEnabled
        binding.swDoubleSpace.isChecked = prefs.doubleSpacePeriodEnabled

        binding.swSpellChecker.isChecked = prefs.spellCheckerEnabled
        binding.swGrammarCheck.isChecked = prefs.grammarCheckEnabled
        binding.swBlockOffensive.isChecked = prefs.blockOffensiveSuggestions
        binding.swSuggestionBar.isChecked = prefs.suggestionBarEnabled
        binding.swWordSuggestions.isChecked = prefs.wordSuggestionsEnabled
        binding.swNextWordSuggestions.isChecked = prefs.nextWordSuggestionsEnabled
        binding.swContactSuggestions.isChecked = prefs.contactSuggestionsEnabled

        binding.swGestureTrail.isChecked = prefs.gestureTrailEnabled
        binding.swSwipeDelete.isChecked = prefs.swipeDeleteEnabled
        binding.swSwipeCursor.isChecked = prefs.swipeCursorControlEnabled

        binding.swClipInSuggestions.isChecked = prefs.clipboardInSuggestionsEnabled
        binding.swClipSmartExtract.isChecked = prefs.clipboardSmartExtractEnabled
        binding.swClipScreenshots.isChecked = prefs.clipboardSaveScreenshotsEnabled

        binding.swFloatingMode.isChecked = prefs.floatingModeEnabled
        binding.sliderFloatingWidth.value = prefs.floatingWidthDp.toFloat()
        binding.tvFloatingWidthValue.text = "Ancho flotante: ${prefs.floatingWidthDp} dp"
    }

    private fun bindSettingsListeners() {
        binding.swMainAutoCorrect.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCorrectEnabled = isChecked
        }

        binding.swMainAiMemory.setOnCheckedChangeListener { _, isChecked ->
            prefs.aiMemoryEnabled = isChecked
        }

        binding.swVoiceDictation.setOnCheckedChangeListener { _, isChecked ->
            prefs.voiceDictationEnabled = isChecked
        }

        binding.swGestureTyping.setOnCheckedChangeListener { _, isChecked ->
            prefs.gestureTypingEnabled = isChecked
        }

        binding.rgLanguage.setOnCheckedChangeListener { _, checkedId ->
            prefs.language = if (checkedId == R.id.rbLangEn) {
                KeyboardPrefs.LANG_EN
            } else {
                KeyboardPrefs.LANG_ES
            }
        }

        binding.swVibration.setOnCheckedChangeListener { _, isChecked ->
            prefs.vibrationEnabled = isChecked
            binding.sliderVibration.isEnabled = isChecked
        }

        binding.sliderVibration.addOnChangeListener { _, value, _ ->
            val ms = value.toInt()
            prefs.vibrationMs = ms
            binding.tvVibrationValue.text = getString(R.string.pref_vibration_strength) + ": $ms ms"
        }

        binding.swSound.setOnCheckedChangeListener { _, isChecked ->
            prefs.soundEnabled = isChecked
        }

        binding.sliderHeight.addOnChangeListener { _, value, _ ->
            val dp = value.toInt()
            prefs.keyHeightDp = dp
            binding.tvHeightValue.text = getString(R.string.pref_height_title) + ": $dp dp"
        }

        binding.swAutoCaps.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoCapsEnabled = isChecked
        }

        binding.swDoubleSpace.setOnCheckedChangeListener { _, isChecked ->
            prefs.doubleSpacePeriodEnabled = isChecked
        }
        binding.swSpellChecker.setOnCheckedChangeListener { _, isChecked -> prefs.spellCheckerEnabled = isChecked }
        binding.swGrammarCheck.setOnCheckedChangeListener { _, isChecked -> prefs.grammarCheckEnabled = isChecked }
        binding.swBlockOffensive.setOnCheckedChangeListener { _, isChecked -> prefs.blockOffensiveSuggestions = isChecked }
        binding.swSuggestionBar.setOnCheckedChangeListener { _, isChecked -> prefs.suggestionBarEnabled = isChecked }
        binding.swWordSuggestions.setOnCheckedChangeListener { _, isChecked -> prefs.wordSuggestionsEnabled = isChecked }
        binding.swNextWordSuggestions.setOnCheckedChangeListener { _, isChecked -> prefs.nextWordSuggestionsEnabled = isChecked }
        binding.swContactSuggestions.setOnCheckedChangeListener { _, isChecked -> prefs.contactSuggestionsEnabled = isChecked }

        binding.swGestureTrail.setOnCheckedChangeListener { _, isChecked -> prefs.gestureTrailEnabled = isChecked }
        binding.swSwipeDelete.setOnCheckedChangeListener { _, isChecked -> prefs.swipeDeleteEnabled = isChecked }
        binding.swSwipeCursor.setOnCheckedChangeListener { _, isChecked -> prefs.swipeCursorControlEnabled = isChecked }

        binding.swClipInSuggestions.setOnCheckedChangeListener { _, isChecked -> prefs.clipboardInSuggestionsEnabled = isChecked }
        binding.swClipSmartExtract.setOnCheckedChangeListener { _, isChecked -> prefs.clipboardSmartExtractEnabled = isChecked }
        binding.swClipScreenshots.setOnCheckedChangeListener { _, isChecked -> prefs.clipboardSaveScreenshotsEnabled = isChecked }

        binding.swFloatingMode.setOnCheckedChangeListener { _, isChecked -> prefs.floatingModeEnabled = isChecked }
        binding.sliderFloatingWidth.addOnChangeListener { _, value, _ ->
            val dp = value.toInt()
            prefs.floatingWidthDp = dp
            binding.tvFloatingWidthValue.text = "Ancho flotante: $dp dp"
        }
        binding.btnResetFloating.setOnClickListener {
            prefs.resetFloatingLayout()
            binding.sliderFloatingWidth.value = prefs.floatingWidthDp.toFloat()
            binding.tvFloatingWidthValue.text = "Ancho flotante: ${prefs.floatingWidthDp} dp"
            Toast.makeText(this, "Tamaño y posición restablecidos.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshKeyboardStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val ourComponent = ComponentName(this, ExearInputMethodService::class.java)
        val isEnabled = imm.enabledInputMethodList.any {
            it.component == ourComponent || it.packageName == packageName
        }

        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val isDefault = defaultIme == ourComponent.flattenToShortString() ||
            defaultIme == ourComponent.flattenToString()

        if (isEnabled) {
            binding.tvStatusEnabled.text = getString(R.string.status_enabled_yes)
            binding.tvStatusEnabled.setBackgroundColor(ContextCompat.getColor(this, R.color.status_ok_bg))
            binding.tvStatusEnabled.setTextColor(ContextCompat.getColor(this, R.color.status_ok_text))
        } else {
            binding.tvStatusEnabled.text = getString(R.string.status_enabled_no)
            binding.tvStatusEnabled.setBackgroundColor(ContextCompat.getColor(this, R.color.status_warn_bg))
            binding.tvStatusEnabled.setTextColor(ContextCompat.getColor(this, R.color.status_warn_text))
        }

        if (isDefault) {
            binding.tvStatusDefault.text = getString(R.string.status_default_yes)
            binding.tvStatusDefault.setBackgroundColor(ContextCompat.getColor(this, R.color.status_ok_bg))
            binding.tvStatusDefault.setTextColor(ContextCompat.getColor(this, R.color.status_ok_text))
        } else {
            binding.tvStatusDefault.text = getString(R.string.status_default_no)
            binding.tvStatusDefault.setBackgroundColor(ContextCompat.getColor(this, R.color.status_warn_bg))
            binding.tvStatusDefault.setTextColor(ContextCompat.getColor(this, R.color.status_warn_text))
        }
    }
}
