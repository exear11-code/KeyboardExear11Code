package com.exear11code.keyboard.ime

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.ai.AiConnectionsStore
import com.exear11code.keyboard.ai.AiProviderClient
import com.exear11code.keyboard.memory.ExearMemoryEngine
import com.exear11code.keyboard.memory.SuggestionItem
import com.exear11code.keyboard.model.KeySpec
import com.exear11code.keyboard.model.KeyType
import com.exear11code.keyboard.model.KeyboardLayoutProvider
import com.exear11code.keyboard.model.KeyboardMode
import com.exear11code.keyboard.personality.PersonalitiesManager
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.theme.ThemeConfig
import com.exear11code.keyboard.theme.ThemeDrawableFactory
import com.exear11code.keyboard.theme.WindowsStyle
import com.exear11code.keyboard.theme.WindowsThemePresets
import com.exear11code.keyboard.tools.ClipboardHistoryStore
import com.exear11code.keyboard.tools.EmojiCatalog
import com.exear11code.keyboard.tools.MiniCalculator
import com.exear11code.keyboard.ui.MainActivity
import com.exear11code.keyboard.ui.VoicePermissionActivity
import java.io.File
import java.util.concurrent.Executors

class ExearInputMethodService : InputMethodService() {

    private enum class ShiftState { OFF, ON, CAPS_LOCK }
    private enum class ActiveToolPanel { NONE, EMOJI, CLIPBOARD_EDIT, CALCULATOR, QUICK_AI }

    private lateinit var prefs: KeyboardPrefs
    private lateinit var memoryEngine: ExearMemoryEngine
    private lateinit var personalitiesManager: PersonalitiesManager
    private lateinit var aiStore: AiConnectionsStore
    private lateinit var clipboardStore: ClipboardHistoryStore
    private lateinit var clipboardManager: ClipboardManager

    private lateinit var rootView: View
    private lateinit var keyboardFrame: FrameLayout
    private lateinit var keyboardRoot: LinearLayout
    private lateinit var ivKeyboardBg: ImageView
    private lateinit var keyboardToolbar: LinearLayout
    private lateinit var rowsContainer: LinearLayout
    private lateinit var toolPanelContainer: LinearLayout
    private lateinit var smartSuggestionBanner: LinearLayout
    private lateinit var tvSmartPhrase: TextView
    private lateinit var btnSmartAccept: TextView
    private lateinit var btnSmartReject: TextView

    private lateinit var btnTopPersonality: TextView
    private lateinit var btnTopMic: TextView
    private lateinit var btnTopTheme: TextView
    private lateinit var btnTopLang: TextView
    private lateinit var btnTopSettings: TextView
    private lateinit var btnTopHide: TextView
    private lateinit var tvBrand: TextView

    private lateinit var btnToolEmoji: TextView
    private lateinit var btnToolClipboard: TextView
    private lateinit var btnToolCalc: TextView
    private lateinit var btnToolQuickAi: TextView
    private lateinit var btnToolHandMode: TextView

    private lateinit var suggestionViews: List<TextView>

    private var activeTheme: ThemeConfig = ThemeConfig()
    private var currentMode: KeyboardMode = KeyboardMode.LETTERS_ES
    private var activePanel: ActiveToolPanel = ActiveToolPanel.NONE
    private var shiftState: ShiftState = ShiftState.OFF
    private var lastShiftTapTime: Long = 0L
    private var lastSpaceTapTime: Long = 0L
    private var isSensitiveField: Boolean = false
    private var currentSmartSuggestion: String? = null
    private val sessionRejectedSuggestions = mutableSetOf<String>()

    private var calcExpression: String = ""
    private var quickAiPendingOutput: String = ""
    private val aiExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningVoice = false

    private val keyViews = mutableListOf<Pair<KeySpec, TextView>>()
    private var accentPopup: PopupWindow? = null

    private var isRepeatingBackspace = false
    private val backspaceRunnable = object : Runnable {
        override fun run() {
            if (!isRepeatingBackspace) return
            performBackspace()
            mainHandler.postDelayed(this, 55L)
        }
    }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (isSensitiveField || !prefs.clipboardHistoryEnabled) return@OnPrimaryClipChangedListener
        val clip = clipboardManager.primaryClip ?: return@OnPrimaryClipChangedListener
        if (clip.itemCount > 0) {
            val txt = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
            if (txt.isNotBlank()) {
                clipboardStore.addClip(txt)
                if (activePanel == ActiveToolPanel.CLIPBOARD_EDIT) {
                    renderToolPanel()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = KeyboardPrefs(this)
        memoryEngine = ExearMemoryEngine(this)
        personalitiesManager = PersonalitiesManager(this)
        aiStore = AiConnectionsStore(this)
        clipboardStore = ClipboardHistoryStore(this)
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager.addPrimaryClipChangedListener(clipListener)
        activeTheme = prefs.themeConfig
    }

    @SuppressLint("InflateParams")
    override fun onCreateInputView(): View {
        rootView = layoutInflater.inflate(R.layout.keyboard_view, null)
        keyboardFrame = rootView.findViewById(R.id.keyboardFrame)
        keyboardRoot = rootView.findViewById(R.id.keyboardRoot)
        ivKeyboardBg = rootView.findViewById(R.id.ivKeyboardBg)
        keyboardToolbar = rootView.findViewById(R.id.keyboardToolbar)
        rowsContainer = rootView.findViewById(R.id.rowsContainer)
        toolPanelContainer = rootView.findViewById(R.id.toolPanelContainer)
        smartSuggestionBanner = rootView.findViewById(R.id.smartSuggestionBanner)
        tvSmartPhrase = rootView.findViewById(R.id.tvSmartPhrase)
        btnSmartAccept = rootView.findViewById(R.id.btnSmartAccept)
        btnSmartReject = rootView.findViewById(R.id.btnSmartReject)

        btnTopPersonality = rootView.findViewById(R.id.btnTopPersonality)
        btnTopMic = rootView.findViewById(R.id.btnTopMic)
        btnTopTheme = rootView.findViewById(R.id.btnTopTheme)
        btnTopLang = rootView.findViewById(R.id.btnTopLang)
        btnTopSettings = rootView.findViewById(R.id.btnTopSettings)
        btnTopHide = rootView.findViewById(R.id.btnTopHide)
        tvBrand = rootView.findViewById(R.id.tvBrand)

        btnToolEmoji = rootView.findViewById(R.id.btnToolEmoji)
        btnToolClipboard = rootView.findViewById(R.id.btnToolClipboard)
        btnToolCalc = rootView.findViewById(R.id.btnToolCalc)
        btnToolQuickAi = rootView.findViewById(R.id.btnToolQuickAi)
        btnToolHandMode = rootView.findViewById(R.id.btnToolHandMode)

        suggestionViews = listOf(
            rootView.findViewById(R.id.tvSug1),
            rootView.findViewById(R.id.tvSug2),
            rootView.findViewById(R.id.tvSug3)
        )

        btnTopPersonality.setOnClickListener {
            provideFeedback()
            val next = personalitiesManager.cycleNextPersonality()
            Toast.makeText(this, "${next.icon} Perfil: ${next.name}", Toast.LENGTH_SHORT).show()
            syncModeWithPrefs()
            refreshSuggestions()
        }
        btnTopMic.setOnClickListener { provideFeedback(); toggleVoiceDictation() }
        btnTopTheme.setOnClickListener { provideFeedback(); cycleWindowsTheme() }
        btnTopLang.setOnClickListener { provideFeedback(); toggleLanguage() }
        btnTopSettings.setOnClickListener {
            provideFeedback()
            startActivity(Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }
        btnTopHide.setOnClickListener { provideFeedback(); requestHideSelf(0) }

        btnToolEmoji.setOnClickListener { provideFeedback(); toggleToolPanel(ActiveToolPanel.EMOJI) }
        btnToolClipboard.setOnClickListener { provideFeedback(); toggleToolPanel(ActiveToolPanel.CLIPBOARD_EDIT) }
        btnToolCalc.setOnClickListener { provideFeedback(); toggleToolPanel(ActiveToolPanel.CALCULATOR) }
        btnToolQuickAi.setOnClickListener { provideFeedback(); toggleToolPanel(ActiveToolPanel.QUICK_AI) }
        btnToolHandMode.setOnClickListener { provideFeedback(); cycleHandMode() }

        btnSmartAccept.setOnClickListener {
            provideFeedback()
            val phrase = currentSmartSuggestion ?: return@setOnClickListener
            val ic = currentInputConnection ?: return@setOnClickListener
            val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
            val prefixSpace = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
            ic.commitText("$prefixSpace$phrase ", 1)
            val profile = personalitiesManager.getActivePersonality()
            memoryEngine.recordSmartFeedback(phrase, profile.id, accepted = true)
            val updated = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
            memoryEngine.learnFromCommittedText(updated, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
            currentSmartSuggestion = null
            smartSuggestionBanner.visibility = View.GONE
            refreshSuggestions()
        }

        btnSmartReject.setOnClickListener {
            provideFeedback()
            val phrase = currentSmartSuggestion ?: return@setOnClickListener
            val profile = personalitiesManager.getActivePersonality()
            sessionRejectedSuggestions.add(phrase)
            memoryEngine.recordSmartFeedback(phrase, profile.id, accepted = false)
            currentSmartSuggestion = null
            smartSuggestionBanner.visibility = View.GONE
        }

        syncModeWithPrefs()
        applyHandModeLayout()
        applyThemeToChrome()
        renderKeyboard()
        refreshSuggestions()
        return rootView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        activeTheme = prefs.themeConfig
        activePanel = ActiveToolPanel.NONE
        isSensitiveField = isPasswordInput(info)
        sessionRejectedSuggestions.clear()
        syncModeWithPrefs()
        applyHandModeLayout()
        updateAutoCaps(info)
        applyThemeToChrome()
        renderToolPanel()
        renderKeyboard()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopBackspaceRepeat()
        stopVoiceDictation()
        dismissAccentPopup()
    }

    override fun onDestroy() {
        super.onDestroy()
        clipboardManager.removePrimaryClipChangedListener(clipListener)
        aiExecutor.shutdown()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun toggleToolPanel(panel: ActiveToolPanel) {
        activePanel = if (activePanel == panel) ActiveToolPanel.NONE else panel
        renderToolPanel()
    }

    private fun cycleHandMode() {
        prefs.layoutHandMode = when (prefs.layoutHandMode) {
            KeyboardPrefs.HAND_NORMAL -> KeyboardPrefs.HAND_LEFT
            KeyboardPrefs.HAND_LEFT -> KeyboardPrefs.HAND_RIGHT
            else -> KeyboardPrefs.HAND_NORMAL
        }
        applyHandModeLayout()
        syncModeWithPrefs()
    }

    private fun applyHandModeLayout() {
        if (!::keyboardRoot.isInitialized) return
        val screenW = resources.displayMetrics.widthPixels
        val lp = keyboardRoot.layoutParams as? FrameLayout.LayoutParams ?: FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        when (prefs.layoutHandMode) {
            KeyboardPrefs.HAND_LEFT -> {
                lp.width = (screenW * 0.82f).toInt()
                lp.gravity = Gravity.START
            }
            KeyboardPrefs.HAND_RIGHT -> {
                lp.width = (screenW * 0.82f).toInt()
                lp.gravity = Gravity.END
            }
            else -> {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        keyboardRoot.layoutParams = lp
    }

    private fun renderToolPanel() {
        if (!::toolPanelContainer.isInitialized) return
        if (activePanel == ActiveToolPanel.NONE) {
            toolPanelContainer.visibility = View.GONE
            rowsContainer.visibility = View.VISIBLE
            return
        }

        rowsContainer.visibility = View.GONE
        toolPanelContainer.visibility = View.VISIBLE
        toolPanelContainer.removeAllViews()

        // Header del panel con botón volver al teclado
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(4f), 0, dpToPx(4f), dpToPx(6f))
        }
        val title = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = when (activePanel) {
                ActiveToolPanel.EMOJI -> "😀 Biblioteca de Emojis"
                ActiveToolPanel.CLIPBOARD_EDIT -> "📋 Portapapeles y Edición"
                ActiveToolPanel.CALCULATOR -> "🧮 Calculadora Integrada"
                ActiveToolPanel.QUICK_AI -> "✨ EXEAR QUICK AI"
                ActiveToolPanel.NONE -> ""
            }
            setTextColor(activeTheme.keyTextColor)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val btnBack = TextView(this).apply {
            text = "← Teclado"
            setTextColor(Color.WHITE)
            setPadding(dpToPx(10f), dpToPx(5f), dpToPx(10f), dpToPx(5f))
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.actionKeyColor,
                ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f)
            )
            textSize = 12f
            setOnClickListener {
                provideFeedback()
                activePanel = ActiveToolPanel.NONE
                renderToolPanel()
            }
        }
        header.addView(title)
        header.addView(btnBack)
        toolPanelContainer.addView(header)

        when (activePanel) {
            ActiveToolPanel.EMOJI -> buildEmojiPanel()
            ActiveToolPanel.CLIPBOARD_EDIT -> buildClipboardEditPanel()
            ActiveToolPanel.CALCULATOR -> buildCalculatorPanel()
            ActiveToolPanel.QUICK_AI -> buildQuickAiPanel()
            ActiveToolPanel.NONE -> Unit
        }
    }

    private fun buildEmojiPanel() {
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(205f))
        }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val sections = LinkedHashMap<String, List<String>>()
        sections["Recientes"] = EmojiCatalog.getRecent(this)
        sections.putAll(EmojiCatalog.categories)

        for ((catName, emojis) in sections) {
            val tvCat = TextView(this).apply {
                text = catName
                setTextColor(activeTheme.subTextColor)
                textSize = 11.5f
                setPadding(dpToPx(4f), dpToPx(4f), 0, dpToPx(2f))
            }
            inner.addView(tvCat)

            for (chunk in emojis.chunked(8)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                for (emoji in chunk) {
                    val btn = TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dpToPx(38f), 1f).apply {
                            setMargins(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                        }
                        gravity = Gravity.CENTER
                        text = emoji
                        textSize = 20f
                        background = ThemeDrawableFactory.buildKeyDrawable(
                            this@ExearInputMethodService,
                            activeTheme,
                            activeTheme.keyColor,
                            activeTheme.keyPressedColor
                        )
                        setOnClickListener {
                            provideFeedback()
                            currentInputConnection?.commitText(emoji, 1)
                            EmojiCatalog.recordUsed(this@ExearInputMethodService, emoji)
                        }
                    }
                    row.addView(btn)
                }
                inner.addView(row)
            }
        }
        scroll.addView(inner)
        toolPanelContainer.addView(scroll)
    }

    private fun buildClipboardEditPanel() {
        // Fila de edición de texto y cursor
        val editRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val actions = listOf(
            "◀" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) },
            "▶" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) },
            "Todo" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll); Unit },
            "Copiar" to { currentInputConnection?.performContextMenuAction(android.R.id.copy); Unit },
            "Cortar" to { currentInputConnection?.performContextMenuAction(android.R.id.cut); Unit },
            "Pegar" to { currentInputConnection?.performContextMenuAction(android.R.id.paste); Unit }
        )
        for ((label, action) in actions) {
            val btn = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, dpToPx(36f), 1f).apply {
                    setMargins(dpToPx(2f), 0, dpToPx(2f), dpToPx(6f))
                }
                gravity = Gravity.CENTER
                text = label
                textSize = 11.5f
                setTextColor(activeTheme.keyTextColor)
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                )
                setOnClickListener { provideFeedback(); action() }
            }
            editRow.addView(btn)
        }
        toolPanelContainer.addView(editRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(160f))
        }
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val clips = clipboardStore.getClips()
        if (clips.isEmpty()) {
            listLayout.addView(TextView(this).apply {
                text = "Todavía no hay elementos copiados en el historial."
                setTextColor(activeTheme.subTextColor)
                textSize = 12.5f
                setPadding(dpToPx(6f), dpToPx(12f), dpToPx(6f), dpToPx(12f))
            })
        } else {
            for (clip in clips) {
                val itemView = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(4f) }
                    text = clip
                    maxLines = 2
                    setTextColor(activeTheme.keyTextColor)
                    textSize = 12.5f
                    setPadding(dpToPx(10f), dpToPx(8f), dpToPx(10f), dpToPx(8f))
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        activeTheme.keyColor,
                        activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        currentInputConnection?.commitText(clip, 1)
                    }
                }
                listLayout.addView(itemView)
            }
        }
        scroll.addView(listLayout)
        toolPanelContainer.addView(scroll)
    }

    private fun buildCalculatorPanel() {
        val display = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(42f)
            ).apply { bottomMargin = dpToPx(6f) }
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(10f), 0, dpToPx(10f), 0)
            setTextColor(activeTheme.keyTextColor)
            textSize = 17f
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.specialKeyColor,
                activeTheme.specialKeyColor
            )
        }

        fun updateDisplay() {
            val res = MiniCalculator.evaluate(calcExpression)
            display.text = when {
                calcExpression.isEmpty() -> "0"
                res != null -> "$calcExpression = $res"
                else -> calcExpression
            }
        }
        updateDisplay()
        toolPanelContainer.addView(display)

        val rows = listOf(
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "-"),
            listOf("0", ".", "C", "+"),
            listOf("(", ")", "⌫", "Insertar")
        )
        for (r in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            for (token in r) {
                val isInsert = token == "Insertar"
                val btn = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dpToPx(36f), if (isInsert) 1.5f else 1f).apply {
                        setMargins(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                    }
                    gravity = Gravity.CENTER
                    text = token
                    textSize = if (isInsert) 12.5f else 16f
                    setTextColor(if (isInsert) Color.WHITE else activeTheme.keyTextColor)
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        if (isInsert) activeTheme.actionKeyColor else activeTheme.keyColor,
                        activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        when (token) {
                            "C" -> calcExpression = ""
                            "⌫" -> if (calcExpression.isNotEmpty()) calcExpression = calcExpression.dropLast(1)
                            "Insertar" -> {
                                val out = MiniCalculator.evaluate(calcExpression) ?: calcExpression
                                if (out.isNotEmpty()) {
                                    currentInputConnection?.commitText(out, 1)
                                }
                            }
                            else -> calcExpression += token
                        }
                        updateDisplay()
                    }
                }
                rowLayout.addView(btn)
            }
            toolPanelContainer.addView(rowLayout)
        }
    }

    private fun buildQuickAiPanel() {
        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString().orEmpty()
        val before = ic?.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        val sourceText = selected.ifBlank { before }.trim()

        val cfg = aiStore.getActiveConnectedConfig()
        val statusLabel = TextView(this).apply {
            text = when {
                prefs.strictOfflineMode -> "🔒 Modo EXEAR OFFLINE estricto activo. Desactivalo en EXEAR PRIVACY CENTER."
                cfg == null -> "⚠️ Sin proveedor conectado. Configuralo en EXEAR AI CONNECTIONS."
                !cfg.allowTextSharing -> "⚠️ Activá 'Autorizar envío de texto' en EXEAR AI CONNECTIONS para usar Quick IA."
                sourceText.isEmpty() -> "Escribí o seleccioná un texto para procesarlo con ${cfg.provider.displayName}."
                else -> "Texto listo (${sourceText.length} car.) · Tocá una acción para enviar a ${cfg.provider.displayName}:"
            }
            setTextColor(activeTheme.subTextColor)
            textSize = 12f
            setPadding(dpToPx(4f), 0, dpToPx(4f), dpToPx(6f))
        }
        toolPanelContainer.addView(statusLabel)

        val resultBox = TextView(this).apply {
            text = quickAiPendingOutput
            visibility = if (quickAiPendingOutput.isBlank()) View.GONE else View.VISIBLE
            setTextColor(activeTheme.keyTextColor)
            textSize = 12.5f
            setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.specialKeyColor,
                activeTheme.specialKeyColor
            )
        }

        val applyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = if (quickAiPendingOutput.isBlank()) View.GONE else View.VISIBLE
        }
        val btnReplace = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(34f), 1f).apply {
                setMargins(dpToPx(2f), dpToPx(4f), dpToPx(2f), dpToPx(4f))
            }
            gravity = Gravity.CENTER
            text = "Reemplazar"
            setTextColor(Color.WHITE)
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService, activeTheme, activeTheme.actionKeyColor, activeTheme.actionKeyColor
            )
            setOnClickListener {
                provideFeedback()
                val conn = currentInputConnection ?: return@setOnClickListener
                if (selected.isNotBlank()) {
                    conn.commitText(quickAiPendingOutput, 1)
                } else if (before.isNotBlank()) {
                    conn.deleteSurroundingText(before.length, 0)
                    conn.commitText(quickAiPendingOutput, 1)
                }
                quickAiPendingOutput = ""
                renderToolPanel()
            }
        }
        val btnInsert = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dpToPx(34f), 1f).apply {
                setMargins(dpToPx(2f), dpToPx(4f), dpToPx(2f), dpToPx(4f))
            }
            gravity = Gravity.CENTER
            text = "Insertar"
            setTextColor(activeTheme.keyTextColor)
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor
            )
            setOnClickListener {
                provideFeedback()
                currentInputConnection?.commitText(" $quickAiPendingOutput", 1)
                quickAiPendingOutput = ""
                renderToolPanel()
            }
        }
        applyRow.addView(btnReplace)
        applyRow.addView(btnInsert)

        val quickActions = listOf(
            "Corregir" to "Corregí ortografía y gramática manteniendo el tono original. Devolvé solo el texto corregido:",
            "Natural" to "Reescribí este texto para que suene más natural y fluido en español. Devolvé solo el texto:",
            "Formal" to "Transformá este texto a un tono formal y profesional. Devolvé solo el texto:",
            "Informal" to "Transformá este texto a un tono informal y cercano. Devolvé solo el texto:",
            "Resumir" to "Resumí brevemente este texto manteniendo lo importante. Devolvé solo el resumen:",
            "Traducir EN/ES" to "Si está en español traducilo al inglés; si está en otro idioma traducilo al español. Devolvé solo la traducción:",
            "Continuar" to "Continuá de forma coherente la siguiente frase. Devolvé solo la continuación:"
        )

        for (chunk in quickActions.chunked(3)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((label, prompt) in chunk) {
                val btn = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dpToPx(34f), 1f).apply {
                        setMargins(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                    }
                    gravity = Gravity.CENTER
                    text = label
                    textSize = 11.5f
                    setTextColor(activeTheme.keyTextColor)
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        if (prefs.strictOfflineMode || cfg == null || !cfg.allowTextSharing || sourceText.isEmpty()) {
                            Toast.makeText(this@ExearInputMethodService, statusLabel.text, Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        statusLabel.text = "Procesando '$label' con ${cfg.provider.displayName}…"
                        aiExecutor.execute {
                            val res = AiProviderClient.sendPrompt(
                                context = this@ExearInputMethodService,
                                config = cfg,
                                systemPrompt = prompt,
                                userPrompt = sourceText
                            )
                            mainHandler.post {
                                if (res.success) {
                                    quickAiPendingOutput = res.text
                                } else {
                                    quickAiPendingOutput = ""
                                    Toast.makeText(
                                        this@ExearInputMethodService,
                                        res.errorMessage ?: "Error de IA",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                if (activePanel == ActiveToolPanel.QUICK_AI) {
                                    renderToolPanel()
                                }
                            }
                        }
                    }
                }
                row.addView(btn)
            }
            toolPanelContainer.addView(row)
        }

        toolPanelContainer.addView(resultBox)
        toolPanelContainer.addView(applyRow)
    }

    private fun toggleVoiceDictation() {
        if (!prefs.voiceDictationEnabled) {
            Toast.makeText(this, "Activá el dictado por voz en ajustes.", Toast.LENGTH_SHORT).show()
            return
        }
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            startActivity(Intent(this, VoicePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            return
        }
        if (isListeningVoice) {
            stopVoiceDictation()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Reconocimiento de voz no disponible en este dispositivo.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            speechRecognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListeningVoice = true
                    btnTopMic.text = "🔴"
                    tvBrand.text = "🎙️ Escuchando…"
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    isListeningVoice = false
                    btnTopMic.text = "🎙️"
                    syncModeWithPrefs()
                }
                override fun onError(error: Int) {
                    isListeningVoice = false
                    btnTopMic.text = "🎙️"
                    syncModeWithPrefs()
                    Toast.makeText(this@ExearInputMethodService, "No se pudo reconocer audio (código $error)", Toast.LENGTH_SHORT).show()
                }
                override fun onResults(results: Bundle?) {
                    isListeningVoice = false
                    btnTopMic.text = "🎙️"
                    syncModeWithPrefs()
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        val ic = currentInputConnection ?: return
                        val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
                        val space = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
                        ic.commitText("$space$spoken ", 1)
                        val profile = personalitiesManager.getActivePersonality()
                        val updated = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                        memoryEngine.learnFromCommittedText(updated, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
                        refreshSuggestions()
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val locale = if (prefs.language == KeyboardPrefs.LANG_EN) "en-US" else "es-AR"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            isListeningVoice = false
            btnTopMic.text = "🎙️"
            Toast.makeText(this, "Error al iniciar micrófono", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopVoiceDictation() {
        if (isListeningVoice) speechRecognizer?.stopListening()
        isListeningVoice = false
        if (::btnTopMic.isInitialized) btnTopMic.text = "🎙️"
    }

    private fun cycleWindowsTheme() {
        val all = WindowsStyle.entries
        val currentIdx = all.indexOfFirst { it.id == activeTheme.styleId }.coerceAtLeast(0)
        val next = all[(currentIdx + 1) % all.size]
        val keepBg = activeTheme.useCustomBgImage
        activeTheme = WindowsThemePresets.getPreset(next).copy(useCustomBgImage = keepBg)
        prefs.themeConfig = activeTheme
        syncModeWithPrefs()
        applyThemeToChrome()
        renderToolPanel()
        renderKeyboard()
        refreshSuggestions()
    }

    private fun applyThemeToChrome() {
        if (!::keyboardFrame.isInitialized) return
        val bgPath = prefs.customBgImagePath
        if (activeTheme.useCustomBgImage && bgPath != null && File(bgPath).exists()) {
            val bmp = BitmapFactory.decodeFile(bgPath)
            ivKeyboardBg.setImageBitmap(bmp)
            ivKeyboardBg.visibility = View.VISIBLE
            keyboardFrame.setBackgroundColor(Color.BLACK)
        } else {
            ivKeyboardBg.visibility = View.GONE
            keyboardFrame.background = ThemeDrawableFactory.buildKeyboardBackground(activeTheme)
        }

        keyboardToolbar.setBackgroundColor(activeTheme.toolbarColor)
        smartSuggestionBanner.setBackgroundColor(activeTheme.toolbarColor)
        tvSmartPhrase.setTextColor(activeTheme.keyTextColor)
        tvBrand.setTextColor(activeTheme.subTextColor)

        btnSmartAccept.background = ThemeDrawableFactory.buildKeyDrawable(
            this, activeTheme, activeTheme.actionKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f)
        )
        btnSmartReject.background = ThemeDrawableFactory.buildKeyDrawable(
            this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
        )
        btnSmartReject.setTextColor(activeTheme.keyTextColor)

        val topButtons = listOf(btnTopPersonality, btnTopMic, btnTopTheme, btnTopLang, btnTopSettings, btnTopHide)
        for (btn in topButtons) {
            btn.background = ThemeDrawableFactory.buildKeyDrawable(
                this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
            )
            btn.setTextColor(activeTheme.keyTextColor)
        }

        val toolButtons = listOf(btnToolEmoji, btnToolClipboard, btnToolCalc, btnToolQuickAi, btnToolHandMode)
        for (btn in toolButtons) {
            btn.background = ThemeDrawableFactory.buildKeyDrawable(
                this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
            )
            btn.setTextColor(activeTheme.keyTextColor)
        }
    }

    private fun refreshSuggestions() {
        if (!::suggestionViews.isInitialized) return
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val profile = personalitiesManager.getActivePersonality()

        if (isSensitiveField) {
            smartSuggestionBanner.visibility = View.GONE
            suggestionViews.forEachIndexed { idx, tv ->
                tv.visibility = if (idx == 1) View.VISIBLE else View.INVISIBLE
                tv.text = if (idx == 1) "🔒 Campo protegido" else ""
                tv.setTextColor(activeTheme.subTextColor)
                tv.background = null
                tv.setOnClickListener(null)
            }
            return
        }

        if (prefs.smartSuggestionsEnabled) {
            val smart = memoryEngine.getSmartPhraseSuggestion(
                textBeforeCursor = before,
                personality = profile,
                contextProfile = personalitiesManager.activeContext,
                isSensitiveField = isSensitiveField,
                sessionRejected = sessionRejectedSuggestions
            )
            if (smart != null) {
                currentSmartSuggestion = smart
                tvSmartPhrase.text = "${profile.icon} $smart"
                smartSuggestionBanner.visibility = View.VISIBLE
            } else {
                currentSmartSuggestion = null
                smartSuggestionBanner.visibility = View.GONE
            }
        } else {
            smartSuggestionBanner.visibility = View.GONE
        }

        if (!prefs.aiMemoryEnabled) {
            suggestionViews.forEachIndexed { idx, tv ->
                if (idx == 1) {
                    tv.visibility = View.VISIBLE
                    tv.text = "Activar EXEAR AI MEMORY"
                    tv.setTextColor(activeTheme.keyTextColor)
                    tv.background = ThemeDrawableFactory.buildKeyDrawable(
                        this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                    )
                    tv.setOnClickListener {
                        provideFeedback()
                        prefs.aiMemoryEnabled = true
                        refreshSuggestions()
                    }
                } else {
                    tv.visibility = View.INVISIBLE
                    tv.text = ""
                    tv.setOnClickListener(null)
                }
            }
            return
        }

        val items = memoryEngine.getSuggestions(before, isSensitiveField, prefs.aiMemoryEnabled, profile.id)
        for (i in suggestionViews.indices) {
            val tv = suggestionViews[i]
            if (i < items.size) {
                val item = items[i]
                tv.visibility = View.VISIBLE
                tv.text = item.displayText
                tv.setTextColor(activeTheme.keyTextColor)
                tv.background = ThemeDrawableFactory.buildKeyDrawable(
                    this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                )
                tv.setOnClickListener { provideFeedback(); applySuggestion(item) }
            } else {
                tv.visibility = View.INVISIBLE
                tv.text = ""
                tv.background = null
                tv.setOnClickListener(null)
            }
        }
    }

    private fun applySuggestion(item: SuggestionItem) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(60, 0)?.toString().orEmpty()
        if (item.replaceCurrentWord) {
            val currentWord = memoryEngine.extractCurrentWord(before)
            if (currentWord.isNotEmpty()) ic.deleteSurroundingText(currentWord.length, 0)
        }
        ic.commitText("${item.insertText} ", 1)
        val profile = personalitiesManager.getActivePersonality()
        val updatedBefore = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        memoryEngine.learnFromCommittedText(updatedBefore, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
        updateAutoCaps(currentInputEditorInfo)
        refreshKeyLabels()
        refreshSuggestions()
    }

    private fun syncModeWithPrefs() {
        val targetLangMode = if (prefs.language == KeyboardPrefs.LANG_EN) KeyboardMode.LETTERS_EN else KeyboardMode.LETTERS_ES
        if (currentMode == KeyboardMode.LETTERS_ES || currentMode == KeyboardMode.LETTERS_EN) currentMode = targetLangMode
        val style = WindowsStyle.fromId(activeTheme.styleId)
        val profile = personalitiesManager.getActivePersonality()
        if (::btnTopPersonality.isInitialized) btnTopPersonality.text = profile.icon
        if (::btnTopMic.isInitialized) btnTopMic.visibility = if (prefs.voiceDictationEnabled) View.VISIBLE else View.GONE
        if (::btnTopTheme.isInitialized) btnTopTheme.text = style.shortTag
        if (::btnTopLang.isInitialized) btnTopLang.text = if (prefs.language == KeyboardPrefs.LANG_EN) "EN-US" else "ES-LA"
        if (::btnToolHandMode.isInitialized) {
            btnToolHandMode.text = when (prefs.layoutHandMode) {
                KeyboardPrefs.HAND_LEFT -> "📐 Izq"
                KeyboardPrefs.HAND_RIGHT -> "📐 Der"
                else -> "📐 Mano"
            }
        }
        if (::tvBrand.isInitialized) {
            tvBrand.text = if (isSensitiveField) "EXEAR11 · PRIVADO" else "${profile.name} · ${style.shortTag}"
        }
    }

    private fun toggleLanguage() {
        prefs.language = if (prefs.language == KeyboardPrefs.LANG_ES) KeyboardPrefs.LANG_EN else KeyboardPrefs.LANG_ES
        currentMode = if (prefs.language == KeyboardPrefs.LANG_EN) KeyboardMode.LETTERS_EN else KeyboardMode.LETTERS_ES
        syncModeWithPrefs()
        renderKeyboard()
    }

    private fun isPasswordInput(info: EditorInfo?): Boolean {
        if (info == null) return false
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun updateAutoCaps(info: EditorInfo?) {
        if (shiftState == ShiftState.CAPS_LOCK) return
        if (!prefs.autoCapsEnabled || isSensitiveField) {
            shiftState = ShiftState.OFF
            return
        }
        val ic = currentInputConnection ?: return
        val capsMode = if (info != null && info.inputType != InputType.TYPE_NULL) ic.getCursorCapsMode(info.inputType) else 0
        shiftState = if (capsMode != 0) ShiftState.ON else ShiftState.OFF
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderKeyboard() {
        if (!::rowsContainer.isInitialized) return
        rowsContainer.removeAllViews()
        keyViews.clear()

        val rows = KeyboardLayoutProvider.getRows(currentMode)
        val keyHeightPx = dpToPx(prefs.keyHeightDp)
        val gapPx = dpToPx(activeTheme.keyGapDp)
        val typeface = ThemeDrawableFactory.resolveTypeface(activeTheme.fontStyleId)

        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for (spec in row) {
                val keyView = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, keyHeightPx, spec.weight).apply {
                        setMargins(gapPx, gapPx, gapPx, gapPx)
                    }
                    gravity = Gravity.CENTER
                    isAllCaps = false
                    includeFontPadding = false
                    this.typeface = typeface
                    setTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        when (spec.type) {
                            KeyType.CHAR -> activeTheme.keyTextSizeSp
                            KeyType.SPACE -> 12f
                            KeyType.ACTION -> 14f
                            else -> (activeTheme.keyTextSizeSp - 2.5f).coerceAtLeast(12f)
                        }
                    )
                    applyKeyAppearance(this, spec)
                }

                when (spec.type) {
                    KeyType.BACKSPACE -> {
                        keyView.setOnTouchListener { _, event ->
                            when (event.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    keyView.isPressed = true
                                    provideFeedback()
                                    performBackspace()
                                    isRepeatingBackspace = true
                                    mainHandler.postDelayed(backspaceRunnable, prefs.longPressMs.toLong())
                                    true
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    keyView.isPressed = false
                                    stopBackspaceRepeat()
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                    KeyType.CHAR -> {
                        keyView.setOnClickListener { provideFeedback(); commitCharacter(spec.label) }
                        if (spec.accents.isNotEmpty()) {
                            keyView.setOnLongClickListener {
                                provideFeedback()
                                showAccentPopup(keyView, spec.accents)
                                true
                            }
                        }
                    }
                    else -> keyView.setOnClickListener { provideFeedback(); handleSpecialKey(spec) }
                }

                keyViews.add(spec to keyView)
                rowLayout.addView(keyView)
            }
            rowsContainer.addView(rowLayout)
        }
    }

    private fun applyKeyAppearance(view: TextView, spec: KeySpec) {
        when (spec.type) {
            KeyType.CHAR -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor)
                view.setTextColor(activeTheme.keyTextColor)
                view.text = if (shiftState != ShiftState.OFF) spec.label.uppercase() else spec.label
            }
            KeyType.SPACE -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor)
                view.setTextColor(activeTheme.subTextColor)
                view.text = spec.label
            }
            KeyType.SHIFT -> {
                if (shiftState == ShiftState.CAPS_LOCK || shiftState == ShiftState.ON) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.actionKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f))
                    view.setTextColor(Color.WHITE)
                    view.text = if (shiftState == ShiftState.CAPS_LOCK) "⇪" else "⇧"
                } else {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f))
                    view.setTextColor(activeTheme.keyTextColor)
                    view.text = "⇧"
                }
            }
            KeyType.ACTION -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.actionKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f))
                view.setTextColor(Color.WHITE)
                view.text = resolveActionLabel()
            }
            else -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f))
                view.setTextColor(activeTheme.keyTextColor)
                view.text = spec.label
            }
        }
    }

    private fun refreshKeyLabels() {
        for ((spec, view) in keyViews) applyKeyAppearance(view, spec)
    }

    private fun resolveActionLabel(): String {
        val info = currentInputEditorInfo ?: return "↵"
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> getString(R.string.ime_action_send)
            EditorInfo.IME_ACTION_SEARCH -> getString(R.string.ime_action_search)
            EditorInfo.IME_ACTION_NEXT -> getString(R.string.ime_action_next)
            EditorInfo.IME_ACTION_GO -> getString(R.string.ime_action_go)
            EditorInfo.IME_ACTION_DONE -> getString(R.string.ime_action_done)
            else -> "↵"
        }
    }

    private fun commitCharacter(raw: String) {
        val ic = currentInputConnection ?: return
        val profile = personalitiesManager.getActivePersonality()
        if (raw in listOf(".", ",", "!", "?", ";", ":")) {
            val beforeWord = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
            memoryEngine.learnFromCommittedText(beforeWord, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
        }
        val textToCommit = if (shiftState != ShiftState.OFF) raw.uppercase() else raw
        ic.commitText(textToCommit, 1)
        if (shiftState == ShiftState.ON) {
            shiftState = ShiftState.OFF
            refreshKeyLabels()
        } else if (raw == "." || raw == "!" || raw == "?") {
            updateAutoCaps(currentInputEditorInfo)
            refreshKeyLabels()
        }
        refreshSuggestions()
    }

    private fun handleSpecialKey(spec: KeySpec) {
        val profile = personalitiesManager.getActivePersonality()
        when (spec.type) {
            KeyType.SHIFT -> {
                val now = System.currentTimeMillis()
                shiftState = when (shiftState) {
                    ShiftState.OFF -> ShiftState.ON
                    ShiftState.ON -> if (now - lastShiftTapTime < 350L) ShiftState.CAPS_LOCK else ShiftState.OFF
                    ShiftState.CAPS_LOCK -> ShiftState.OFF
                }
                lastShiftTapTime = now
                refreshKeyLabels()
            }
            KeyType.MODE_SYMBOLS -> { currentMode = KeyboardMode.SYMBOLS_1; renderKeyboard() }
            KeyType.MODE_SYMBOLS_EXTRA -> { currentMode = KeyboardMode.SYMBOLS_2; renderKeyboard() }
            KeyType.MODE_LETTERS -> {
                currentMode = if (prefs.language == KeyboardPrefs.LANG_EN) KeyboardMode.LETTERS_EN else KeyboardMode.LETTERS_ES
                renderKeyboard()
            }
            KeyType.SPACE -> {
                val ic = currentInputConnection ?: return
                val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                memoryEngine.learnFromCommittedText(before, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
                val now = System.currentTimeMillis()
                if (prefs.doubleSpacePeriodEnabled && !isSensitiveField && (now - lastSpaceTapTime < 320L)) {
                    if (before.endsWith(" ") && before.length >= 2 && before[before.length - 2] != ' ') {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(". ", 1)
                        lastSpaceTapTime = 0L
                        updateAutoCaps(currentInputEditorInfo)
                        refreshKeyLabels()
                        refreshSuggestions()
                        return
                    }
                }
                ic.commitText(" ", 1)
                lastSpaceTapTime = now
                updateAutoCaps(currentInputEditorInfo)
                refreshKeyLabels()
                refreshSuggestions()
            }
            KeyType.ACTION -> {
                val ic = currentInputConnection ?: return
                val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                memoryEngine.learnFromCommittedText(before, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
                val info = currentInputEditorInfo
                val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
                val handled = if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(action)
                } else false
                if (!handled) {
                    ic.commitText("\n", 1)
                    updateAutoCaps(info)
                    refreshKeyLabels()
                    refreshSuggestions()
                }
            }
            else -> Unit
        }
    }

    private fun performBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
        updateAutoCaps(currentInputEditorInfo)
        refreshKeyLabels()
        refreshSuggestions()
    }

    private fun stopBackspaceRepeat() {
        isRepeatingBackspace = false
        mainHandler.removeCallbacks(backspaceRunnable)
    }

    private fun showAccentPopup(anchor: View, accents: List<String>) {
        dismissAccentPopup()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeDrawableFactory.buildKeyDrawable(this@ExearInputMethodService, activeTheme, activeTheme.specialKeyColor, activeTheme.specialKeyColor)
            setPadding(dpToPx(6f), dpToPx(4f), dpToPx(6f), dpToPx(4f))
        }
        for (acc in accents) {
            val btn = TextView(this).apply {
                text = if (shiftState != ShiftState.OFF) acc.uppercase() else acc
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(activeTheme.keyTextColor)
                background = ThemeDrawableFactory.buildKeyDrawable(this@ExearInputMethodService, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor)
                gravity = Gravity.CENTER
                val size = dpToPx(38f)
                layoutParams = LinearLayout.LayoutParams(size, size).apply { setMargins(dpToPx(2f), 0, dpToPx(2f), 0) }
                setOnClickListener { provideFeedback(); commitCharacter(acc); dismissAccentPopup() }
            }
            container.addView(btn)
        }
        val popup = PopupWindow(container, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = 12f
            isOutsideTouchable = true
        }
        accentPopup = popup
        popup.showAsDropDown(anchor, -dpToPx(12f), -anchor.height - dpToPx(52f))
    }

    private fun dismissAccentPopup() {
        accentPopup?.dismiss()
        accentPopup = null
    }

    private fun provideFeedback() {
        if (prefs.vibrationEnabled) {
            val ms = prefs.vibrationMs.toLong()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
        if (prefs.soundEnabled) {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }

    private fun dpToPx(dp: Int): Int = dpToPx(dp.toFloat())
    private fun dpToPx(dp: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()
}
