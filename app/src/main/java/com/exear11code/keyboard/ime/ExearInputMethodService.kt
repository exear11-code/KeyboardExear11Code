package com.exear11code.keyboard.ime

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Region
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
import com.exear11code.keyboard.ai.LocalLlmEngine
import com.exear11code.keyboard.ai.LocalLlmFamily
import com.exear11code.keyboard.dictionary.ExearDictionary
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
import com.exear11code.keyboard.tools.PuteadaGenerator
import com.exear11code.keyboard.tools.PuteadaLang
import com.exear11code.keyboard.ui.StickerAudioStudioActivity
import com.exear11code.keyboard.ui.MainActivity
import com.exear11code.keyboard.ui.VoicePermissionActivity
import android.content.ClipDescription
import android.net.Uri
import android.provider.MediaStore
import android.text.TextUtils
import android.widget.HorizontalScrollView
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File
import java.util.concurrent.Executors

class ExearInputMethodService : InputMethodService() {

    private enum class ShiftState { OFF, ON, CAPS_LOCK }
    private enum class ActiveToolPanel { NONE, MENU, EMOJI, CLIPBOARD_EDIT, CALCULATOR, QUICK_AI, PUTEADA }

    private data class QuickToolDef(val id: String, val icon: String, val label: String)

    private val allQuickTools = listOf(
        QuickToolDef("personality", "💬", "Perfil"),
        QuickToolDef("mic", "🎙️", "Voz"),
        QuickToolDef("emoji", "😀", "Emojis"),
        QuickToolDef("clipboard", "📋", "Editar"),
        QuickToolDef("calc", "🧮", "Calc"),
        QuickToolDef("quick_ai", "✨", "Quick IA"),
        QuickToolDef("hand", "📐", "Mano"),
        QuickToolDef("floating", "🪟", "Flotante"),
        QuickToolDef("resize", "⤢", "Tamaño"),
        QuickToolDef("puteada", "🤬", "PUTEADA"),
        QuickToolDef("stickers", "🎵", "Stickers"),
        QuickToolDef("theme", "🎨", "Tema"),
        QuickToolDef("lang", "🌐", "Idioma"),
        QuickToolDef("settings", "⚙", "Ajustes")
    )

    private lateinit var prefs: KeyboardPrefs
    private lateinit var memoryEngine: ExearMemoryEngine
    private lateinit var personalitiesManager: PersonalitiesManager
    private lateinit var aiStore: AiConnectionsStore
    private lateinit var clipboardStore: ClipboardHistoryStore
    private lateinit var clipboardManager: ClipboardManager
    private var cachedVibrator: Vibrator? = null
    private var cachedAudioManager: AudioManager? = null

    private lateinit var rootView: View
    private lateinit var keyboardFrame: FrameLayout
    private lateinit var keyboardRoot: LinearLayout
    private lateinit var ivKeyboardBg: ImageView
    private lateinit var keyboardToolbar: LinearLayout
    private lateinit var pinnedToolsContainer: LinearLayout
    private lateinit var keyboardAreaFrame: GestureKeyboardContainer
    private lateinit var swipeTrailOverlay: SwipeTrailOverlayView
    private lateinit var rowsContainer: LinearLayout
    private lateinit var suggestionBar: LinearLayout
    private lateinit var floatingBottomBar: LinearLayout
    private lateinit var floatingDragHandle: View
    private lateinit var btnFloatingReset: TextView
    private lateinit var btnFloatingResizeToggle: TextView
    private lateinit var floatingResizeOverlay: FrameLayout
    private lateinit var btnOverlayReset: TextView
    private lateinit var btnOverlayMove: TextView
    private lateinit var btnOverlayDone: TextView
    private var isResizeOverlayVisible = false
    private lateinit var toolPanelContainer: LinearLayout
    private lateinit var smartSuggestionBanner: LinearLayout
    private lateinit var tvSmartPhrase: TextView
    private lateinit var btnSmartAccept: TextView
    private lateinit var btnSmartReject: TextView

    private lateinit var btnTopMenu: TextView
    private lateinit var btnTopHide: TextView
    private lateinit var tvBrand: TextView

    private lateinit var suggestionViews: List<TextView>

    private var activeTheme: ThemeConfig = ThemeConfig()
    private var currentMode: KeyboardMode = KeyboardMode.LETTERS_ES
    private var activePanel: ActiveToolPanel = ActiveToolPanel.NONE
    private var isEditingPinnedBar: Boolean = false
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
    private var undoDialogPopup: PopupWindow? = null
    private var lastAutoCorrectOriginal: String? = null
    private var lastAutoCorrectCorrected: String? = null
    private var lastAutoCorrectSeparator: String = ""
    private val sessionIgnoredAutoCorrects = mutableSetOf<String>()

    // Estado para escritura gestual (Swipe)
    private val swipedChars = mutableListOf<Char>()
    private val lastSwipeAlternatives = mutableListOf<String>()
    private var lastSwipeInsertedWord: String = ""
    private val hitRect = Rect()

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
            val item = clip.getItemAt(0)
            val uri = item.uri
            val mime = uri?.let { contentResolver.getType(it) }.orEmpty()
            if (uri != null && (mime.startsWith("image/") || clip.description.hasMimeType("image/*"))) {
                clipboardStore.saveImageFromUri(uri)
                if (activePanel == ActiveToolPanel.CLIPBOARD_EDIT) {
                    renderToolPanel()
                }
            }
            val txt = item.coerceToText(this)?.toString().orEmpty()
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
        cachedAudioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        activeTheme = prefs.themeConfig
    }

    @SuppressLint("InflateParams")
    override fun onCreateInputView(): View {
        rootView = layoutInflater.inflate(R.layout.keyboard_view, null)
        keyboardFrame = rootView.findViewById(R.id.keyboardFrame)
        keyboardRoot = rootView.findViewById(R.id.keyboardRoot)
        ivKeyboardBg = rootView.findViewById(R.id.ivKeyboardBg)
        keyboardToolbar = rootView.findViewById(R.id.keyboardToolbar)
        pinnedToolsContainer = rootView.findViewById(R.id.pinnedToolsContainer)
        keyboardAreaFrame = rootView.findViewById(R.id.keyboardAreaFrame)
        swipeTrailOverlay = rootView.findViewById(R.id.swipeTrailOverlay)
        rowsContainer = rootView.findViewById(R.id.rowsContainer)
        suggestionBar = rootView.findViewById(R.id.suggestionBar)
        floatingBottomBar = rootView.findViewById(R.id.floatingBottomBar)
        floatingDragHandle = rootView.findViewById(R.id.floatingDragHandle)
        btnFloatingReset = rootView.findViewById(R.id.btnFloatingReset)
        btnFloatingResizeToggle = rootView.findViewById(R.id.btnFloatingResizeToggle)
        floatingResizeOverlay = rootView.findViewById(R.id.floatingResizeOverlay)
        btnOverlayReset = rootView.findViewById(R.id.btnOverlayReset)
        btnOverlayMove = rootView.findViewById(R.id.btnOverlayMove)
        btnOverlayDone = rootView.findViewById(R.id.btnOverlayDone)
        setupFloatingControls()
        toolPanelContainer = rootView.findViewById(R.id.toolPanelContainer)
        smartSuggestionBanner = rootView.findViewById(R.id.smartSuggestionBanner)
        tvSmartPhrase = rootView.findViewById(R.id.tvSmartPhrase)
        btnSmartAccept = rootView.findViewById(R.id.btnSmartAccept)
        btnSmartReject = rootView.findViewById(R.id.btnSmartReject)

        btnTopMenu = rootView.findViewById(R.id.btnTopMenu)
        btnTopHide = rootView.findViewById(R.id.btnTopHide)
        tvBrand = rootView.findViewById(R.id.tvBrand)

        suggestionViews = listOf(
            rootView.findViewById(R.id.tvSug1),
            rootView.findViewById(R.id.tvSug2),
            rootView.findViewById(R.id.tvSug3)
        )

        btnTopMenu.setOnClickListener {
            provideFeedback()
            isEditingPinnedBar = false
            toggleToolPanel(ActiveToolPanel.MENU)
        }
        btnTopHide.setOnClickListener { provideFeedback(); requestHideSelf(0) }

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

        keyboardFrame.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        rowsContainer.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val h = (bottom - top).coerceAtLeast(0)
            val lp = swipeTrailOverlay.layoutParams
            if (lp != null && lp.height != h) {
                lp.height = h
                swipeTrailOverlay.layoutParams = lp
            }
        }
        keyboardRoot.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val h = (bottom - top).coerceAtLeast(0)
            val lp = ivKeyboardBg.layoutParams
            if (lp != null && lp.height != h) {
                lp.height = h
                ivKeyboardBg.layoutParams = lp
            }
        }
        setupGestureTyping()
        syncModeWithPrefs()
        applyHandModeLayout()
        applyFloatingLayout()
        if (::suggestionBar.isInitialized) {
            suggestionBar.visibility = if (prefs.suggestionBarEnabled) View.VISIBLE else View.GONE
        }
        swipeTrailOverlay.visibility = if (prefs.gestureTrailEnabled) View.VISIBLE else View.GONE
        applyThemeToChrome()
        renderPinnedTools()
        renderKeyboard()
        refreshSuggestions()
        return rootView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        activeTheme = prefs.themeConfig
        activePanel = ActiveToolPanel.NONE
        isEditingPinnedBar = false
        isSensitiveField = isPasswordInput(info)
        sessionRejectedSuggestions.clear()
        lastSwipeAlternatives.clear()
        lastSwipeInsertedWord = ""
        syncModeWithPrefs()
        applyHandModeLayout()
        updateAutoCaps(info)
        applyThemeToChrome()
        renderPinnedTools()
        renderToolPanel()
        renderKeyboard()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopBackspaceRepeat()
        stopVoiceDictation()
        dismissAccentPopup()
        swipeTrailOverlay.clearTrail()
    }

    override fun onDestroy() {
        super.onDestroy()
        clipboardManager.removePrimaryClipChangedListener(clipListener)
        aiExecutor.shutdown()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun setupGestureTyping() {
        keyboardAreaFrame.onSwipeStart = { x, y ->
            val canSwipe = prefs.gestureTypingEnabled &&
                (currentMode == KeyboardMode.LETTERS_ES || currentMode == KeyboardMode.LETTERS_EN) &&
                activePanel == ActiveToolPanel.NONE
            if (canSwipe) {
                val ch = findCharAt(x, y)
                if (ch != null) {
                    swipedChars.clear()
                    swipedChars.add(ch)
                    swipeTrailOverlay.startTrail(x, y)
                    for ((_, v) in keyViews) v.isPressed = false
                    true
                } else false
            } else false
        }

        keyboardAreaFrame.onSwipeMove = { x, y ->
            swipeTrailOverlay.addPoint(x, y)
            val ch = findCharAt(x, y)
            if (ch != null && swipedChars.lastOrNull() != ch) {
                swipedChars.add(ch)
            }
        }

        keyboardAreaFrame.onSwipeEnd = {
            swipeTrailOverlay.clearTrail()
            if (swipedChars.size >= 2) {
                commitSwipedWord(swipedChars.toList())
            }
            swipedChars.clear()
        }
    }

    private fun findCharAt(x: Float, y: Float): Char? {
        val ix = x.toInt()
        val iy = y.toInt()
        for ((spec, view) in keyViews) {
            if (spec.type != KeyType.CHAR || spec.label.length != 1) continue
            val rowParent = view.parent as? View ?: continue
            val left = rowParent.left + view.left
            val top = rowsContainer.top + rowParent.top + view.top
            hitRect.set(left, top, left + view.width, top + view.height)
            if (hitRect.contains(ix, iy)) {
                return spec.label[0].lowercaseChar()
            }
        }
        return null
    }

    private fun commitSwipedWord(path: List<Char>) {
        val ic = currentInputConnection ?: return
        val profile = personalitiesManager.getActivePersonality()
        val memoryWords = if (prefs.aiMemoryEnabled && !isSensitiveField) {
            memoryEngine.db.getTopFrequentWords(profile.id, 40)
        } else emptyList()
        val candidates = ExearDictionary.matchSwipePath(path, memoryWords, limit = 3)
        if (candidates.isEmpty()) return

        val rawBest = candidates.first()
        val best = if (shiftState != ShiftState.OFF) {
            if (shiftState == ShiftState.CAPS_LOCK) rawBest.uppercase()
            else rawBest.replaceFirstChar { it.uppercase() }
        } else rawBest

        val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
        val prefixSpace = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText("$prefixSpace$best ", 1)
        provideFeedback()

        lastSwipeInsertedWord = best
        lastSwipeAlternatives.clear()
        lastSwipeAlternatives.addAll(candidates.drop(1))

        val updatedBefore = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        memoryEngine.learnFromCommittedText(updatedBefore, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
        if (shiftState == ShiftState.ON) {
            shiftState = ShiftState.OFF
            refreshKeyLabels()
        } else {
            updateAutoCaps(currentInputEditorInfo)
            refreshKeyLabels()
        }
        refreshSuggestions()
    }

    private fun renderPinnedTools() {
        if (!::pinnedToolsContainer.isInitialized) return
        pinnedToolsContainer.removeAllViews()
        val pinned = prefs.pinnedTools
        for (id in pinned) {
            val def = allQuickTools.firstOrNull { it.id == id } ?: continue
            if (id == "mic" && !prefs.voiceDictationEnabled) continue
            val btn = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dpToPx(24f)
                ).apply { setMargins(dpToPx(2f), 0, dpToPx(2f), 0) }
                gravity = Gravity.CENTER
                setPadding(dpToPx(6f), 0, dpToPx(6f), 0)
                text = when (id) {
                    "personality" -> personalitiesManager.getActivePersonality().icon
                    "lang" -> if (prefs.language == KeyboardPrefs.LANG_EN) "EN" else "ES"
                    "theme" -> WindowsStyle.fromId(activeTheme.styleId).shortTag
                    "mic" -> if (isListeningVoice) "🔴" else "🎙️"
                    else -> def.icon
                }
                textSize = if (id in listOf("lang", "theme")) 10f else 12.5f
                setTextColor(activeTheme.keyTextColor)
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
                )
                setOnClickListener {
                    provideFeedback()
                    executeQuickTool(id)
                }
            }
            pinnedToolsContainer.addView(btn)
        }
    }

    private fun executeQuickTool(id: String) {
        when (id) {
            "personality" -> {
                val next = personalitiesManager.cycleNextPersonality()
                Toast.makeText(this, "${next.icon} Perfil: ${next.name}", Toast.LENGTH_SHORT).show()
                syncModeWithPrefs()
                renderPinnedTools()
                refreshSuggestions()
            }
            "mic" -> toggleVoiceDictation()
            "emoji" -> toggleToolPanel(ActiveToolPanel.EMOJI)
            "clipboard" -> toggleToolPanel(ActiveToolPanel.CLIPBOARD_EDIT)
            "calc" -> toggleToolPanel(ActiveToolPanel.CALCULATOR)
            "quick_ai" -> toggleToolPanel(ActiveToolPanel.QUICK_AI)
            "hand" -> cycleHandMode()
            "floating" -> {
                prefs.floatingModeEnabled = !prefs.floatingModeEnabled
                isResizeOverlayVisible = false
                activePanel = ActiveToolPanel.NONE
                renderToolPanel()
                applyFloatingLayout()
                renderKeyboard()
            }
            "resize" -> {
                if (!prefs.floatingModeEnabled) {
                    prefs.floatingModeEnabled = true
                }
                isResizeOverlayVisible = !isResizeOverlayVisible
                activePanel = ActiveToolPanel.NONE
                renderToolPanel()
                applyFloatingLayout()
            }
            "puteada" -> toggleToolPanel(ActiveToolPanel.PUTEADA)
            "stickers" -> {
                activePanel = ActiveToolPanel.NONE
                renderToolPanel()
                startActivity(Intent(this, StickerAudioStudioActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            "theme" -> cycleWindowsTheme()
            "lang" -> toggleLanguage()
            "settings" -> {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
    }

    private fun insertPuteada(lang: PuteadaLang) {
        val ic = currentInputConnection ?: return
        val frase = PuteadaGenerator.generar(lang)
        val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
        val space = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText("$space$frase ", 1)
        activePanel = ActiveToolPanel.NONE
        renderToolPanel()
        refreshSuggestions()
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
        if (activePanel == ActiveToolPanel.MENU) renderToolPanel()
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
            keyboardAreaFrame.visibility = View.VISIBLE
            return
        }

        keyboardAreaFrame.visibility = View.GONE
        toolPanelContainer.visibility = View.VISIBLE
        toolPanelContainer.removeAllViews()

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(4f), 0, dpToPx(4f), dpToPx(6f))
        }
        val title = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = when (activePanel) {
                ActiveToolPanel.MENU -> if (isEditingPinnedBar) "✎ Tocá para fijar/quitar de la barra" else "☰ Menú rápido EXEAR"
                ActiveToolPanel.EMOJI -> "😀 Biblioteca de Emojis"
                ActiveToolPanel.CLIPBOARD_EDIT -> "📋 Portapapeles y Edición"
                ActiveToolPanel.CALCULATOR -> "🧮 Calculadora Integrada"
                ActiveToolPanel.QUICK_AI -> "✨ EXEAR QUICK AI"
                ActiveToolPanel.PUTEADA -> "🤬 Elegí idioma de Puteada"
                ActiveToolPanel.NONE -> ""
            }
            setTextColor(activeTheme.keyTextColor)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        if (activePanel == ActiveToolPanel.MENU) {
            val btnEditPin = TextView(this).apply {
                text = if (isEditingPinnedBar) "✓ Listo" else "✎ Editar barra"
                setTextColor(activeTheme.keyTextColor)
                setPadding(dpToPx(9f), dpToPx(5f), dpToPx(9f), dpToPx(5f))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dpToPx(6f) }
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                )
                textSize = 11.5f
                setOnClickListener {
                    provideFeedback()
                    isEditingPinnedBar = !isEditingPinnedBar
                    renderToolPanel()
                }
            }
            header.addView(title)
            header.addView(btnEditPin)
        } else {
            header.addView(title)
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
                isEditingPinnedBar = false
                activePanel = ActiveToolPanel.NONE
                renderToolPanel()
            }
        }
        header.addView(btnBack)
        toolPanelContainer.addView(header)

        when (activePanel) {
            ActiveToolPanel.MENU -> buildDropdownMenuPanel()
            ActiveToolPanel.EMOJI -> buildEmojiPanel()
            ActiveToolPanel.CLIPBOARD_EDIT -> buildClipboardEditPanel()
            ActiveToolPanel.CALCULATOR -> buildCalculatorPanel()
            ActiveToolPanel.QUICK_AI -> buildQuickAiPanel()
            ActiveToolPanel.PUTEADA -> buildPuteadaPanel()
            ActiveToolPanel.NONE -> Unit
        }
    }

    private fun buildDropdownMenuPanel() {
        val pinned = prefs.pinnedTools.toSet()
        for (chunk in allQuickTools.chunked(3)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (tool in chunk) {
                val isPinned = pinned.contains(tool.id)
                val bgColor = if (isEditingPinnedBar && isPinned) {
                    activeTheme.actionKeyColor
                } else {
                    activeTheme.keyColor
                }
                val textColor = if (isEditingPinnedBar && isPinned) Color.WHITE else activeTheme.keyTextColor
                val pinMark = if (isEditingPinnedBar) (if (isPinned) " ★" else " ☆") else ""

                val btn = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dpToPx(40f), 1f).apply {
                        setMargins(dpToPx(3f), dpToPx(3f), dpToPx(3f), dpToPx(3f))
                    }
                    gravity = Gravity.CENTER
                    text = "${tool.icon} ${tool.label}$pinMark"
                    textSize = 12f
                    setTextColor(textColor)
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        bgColor,
                        activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        if (isEditingPinnedBar) {
                            prefs.togglePinnedTool(tool.id)
                            renderPinnedTools()
                            renderToolPanel()
                        } else {
                            executeQuickTool(tool.id)
                        }
                    }
                }
                row.addView(btn)
            }
            toolPanelContainer.addView(row)
        }
    }

    private fun buildPuteadaPanel() {
        for (chunk in PuteadaLang.entries.chunked(2)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (lang in chunk) {
                val btn = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dpToPx(46f), 1f).apply {
                        setMargins(dpToPx(3f), dpToPx(3f), dpToPx(3f), dpToPx(3f))
                    }
                    gravity = Gravity.CENTER
                    text = lang.label
                    textSize = 12.5f
                    setTextColor(activeTheme.keyTextColor)
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        activeTheme.keyColor,
                        activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        insertPuteada(lang)
                    }
                }
                row.addView(btn)
            }
            toolPanelContainer.addView(row)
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
                for (em in chunk) {
                    val btn = TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dpToPx(36f), 1f).apply {
                            setMargins(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                        }
                        gravity = Gravity.CENTER
                        text = em
                        textSize = 20f
                        background = ThemeDrawableFactory.buildKeyDrawable(
                            this@ExearInputMethodService,
                            activeTheme,
                            activeTheme.keyColor,
                            activeTheme.keyPressedColor
                        )
                        setOnClickListener {
                            provideFeedback()
                            currentInputConnection?.commitText(em, 1)
                            EmojiCatalog.recordUsed(this@ExearInputMethodService, em)
                        }
                    }
                    row.addView(btn)
                }
                repeat(8 - chunk.size) {
                    row.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dpToPx(36f), 1f)
                    })
                }
                inner.addView(row)
            }
        }
        scroll.addView(inner)
        toolPanelContainer.addView(scroll)
    }

    private fun buildClipboardEditPanel() {
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dpToPx(6f))
        }
        val editActions = listOf(
            "◀" to { sendDpadKey(KeyEvent.KEYCODE_DPAD_LEFT) },
            "▶" to { sendDpadKey(KeyEvent.KEYCODE_DPAD_RIGHT) },
            "▲" to { sendDpadKey(KeyEvent.KEYCODE_DPAD_UP) },
            "▼" to { sendDpadKey(KeyEvent.KEYCODE_DPAD_DOWN) },
            "Selec." to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll); Unit },
            "Copiar" to { currentInputConnection?.performContextMenuAction(android.R.id.copy); Unit },
            "Pegar" to { currentInputConnection?.performContextMenuAction(android.R.id.paste); Unit }
        )
        for ((label, action) in editActions) {
            val btn = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, dpToPx(34f), 1f).apply {
                    setMargins(dpToPx(1.5f), 0, dpToPx(1.5f), 0)
                }
                gravity = Gravity.CENTER
                text = label
                textSize = 11f
                setTextColor(activeTheme.keyTextColor)
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    activeTheme.keyPressedColor
                )
                setOnClickListener { provideFeedback(); action() }
            }
            navRow.addView(btn)
        }
        toolPanelContainer.addView(navRow)

        // Fila de imágenes y capturas recientes del portapapeles
        val imagePaths = LinkedHashSet<String>()
        imagePaths.addAll(clipboardStore.getImageClips())
        if (prefs.clipboardSaveScreenshotsEnabled) {
            imagePaths.addAll(queryRecentScreenshots(6))
        }
        val imgRowScroll = HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dpToPx(6f) }
            isHorizontalScrollBarEnabled = false
        }
        val imgRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (imagePaths.isEmpty()) {
            val btnScan = TextView(this).apply {
                text = "📷 Adjuntar captura / imagen"
                textSize = 11.5f
                setTextColor(activeTheme.keyTextColor)
                setPadding(dpToPx(10f), dpToPx(6f), dpToPx(10f), dpToPx(6f))
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    activeTheme.keyPressedColor
                )
                setOnClickListener {
                    provideFeedback()
                    if (!hasImageReadPermission()) {
                        Toast.makeText(
                            this@ExearInputMethodService,
                            "Habilitá el permiso de Fotos/Imágenes en Ajustes de la app.",
                            Toast.LENGTH_LONG
                        ).show()
                        startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } else {
                        renderToolPanel()
                    }
                }
            }
            imgRow.addView(btnScan)
        } else {
            for (path in imagePaths.take(8)) {
                val f = File(path)
                if (!f.exists()) continue
                val thumb = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dpToPx(56f), dpToPx(56f)).apply {
                        marginEnd = dpToPx(6f)
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        activeTheme.specialKeyColor,
                        activeTheme.keyPressedColor
                    )
                    setPadding(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    setImageBitmap(BitmapFactory.decodeFile(path, opts))
                    setOnClickListener {
                        provideFeedback()
                        commitImageFile(f)
                    }
                }
                imgRow.addView(thumb)
            }
        }
        imgRowScroll.addView(imgRow)
        toolPanelContainer.addView(imgRowScroll)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(155f))
        }
        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val clips = clipboardStore.getClips()
        if (clips.isEmpty()) {
            listLayout.addView(TextView(this).apply {
                text = "El historial del portapapeles está vacío. Copiá cualquier texto para verlo aquí."
                setTextColor(activeTheme.subTextColor)
                textSize = 12f
                setPadding(dpToPx(6f), dpToPx(12f), dpToPx(6f), dpToPx(12f))
            })
        } else {
            for (clip in clips) {
                val item = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, dpToPx(2f), 0, dpToPx(2f)) }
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
                listLayout.addView(item)
            }
            val btnClear = TextView(this).apply {
                text = "🗑️ Vaciar historial"
                gravity = Gravity.CENTER
                setTextColor(activeTheme.subTextColor)
                textSize = 12f
                setPadding(0, dpToPx(8f), 0, dpToPx(4f))
                setOnClickListener {
                    provideFeedback()
                    clipboardStore.clear()
                    renderToolPanel()
                }
            }
            listLayout.addView(btnClear)
        }
        scroll.addView(listLayout)
        toolPanelContainer.addView(scroll)
    }

    private fun sendDpadKey(keyCode: Int) {
        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun buildCalculatorPanel() {
        val display = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpToPx(44f)
            ).apply { setMargins(dpToPx(2f), 0, dpToPx(2f), dpToPx(6f)) }
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            setPadding(dpToPx(12f), 0, dpToPx(12f), 0)
            text = calcExpression.ifEmpty { "0" }
            textSize = 20f
            setTextColor(activeTheme.keyTextColor)
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.keyColor,
                activeTheme.keyColor
            )
        }
        toolPanelContainer.addView(display)

        val rows = listOf(
            listOf("7", "8", "9", "/", "C"),
            listOf("4", "5", "6", "*", "⌫"),
            listOf("1", "2", "3", "-", "="),
            listOf("0", ".", "%", "+", "Insertar")
        )
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (token in row) {
                val isAction = token == "=" || token == "Insertar"
                val btn = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dpToPx(38f), 1f).apply {
                        setMargins(dpToPx(2f), dpToPx(2f), dpToPx(2f), dpToPx(2f))
                    }
                    gravity = Gravity.CENTER
                    text = token
                    textSize = if (token == "Insertar") 12f else 16f
                    setTextColor(if (isAction) Color.WHITE else activeTheme.keyTextColor)
                    background = ThemeDrawableFactory.buildKeyDrawable(
                        this@ExearInputMethodService,
                        activeTheme,
                        if (isAction) activeTheme.actionKeyColor else activeTheme.specialKeyColor,
                        activeTheme.keyPressedColor
                    )
                    setOnClickListener {
                        provideFeedback()
                        when (token) {
                            "C" -> calcExpression = ""
                            "⌫" -> if (calcExpression.isNotEmpty()) calcExpression = calcExpression.dropLast(1)
                            "=" -> {
                                val res = MiniCalculator.evaluate(calcExpression)
                                if (res != null) calcExpression = res
                            }
                            "Insertar" -> {
                                val toInsert = MiniCalculator.evaluate(calcExpression) ?: calcExpression
                                if (toInsert.isNotEmpty()) {
                                    currentInputConnection?.commitText(toInsert, 1)
                                }
                            }
                            else -> calcExpression += token
                        }
                        display.text = calcExpression.ifEmpty { "0" }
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
        val localReady = LocalLlmEngine.isReady(this)
        val useLocalLlm = localReady && (prefs.strictOfflineMode || cfg == null || !cfg.allowTextSharing)
        val engineLabel = if (useLocalLlm) {
            "MediaPipe ${LocalLlmFamily.fromId(prefs.localLlmFamily).displayName} (Offline)"
        } else {
            cfg?.provider?.displayName ?: "IA"
        }
        val statusLabel = TextView(this).apply {
            text = when {
                useLocalLlm && sourceText.isEmpty() -> "🧠 $engineLabel listo. Escribí o seleccioná texto para corregir/procesar offline."
                useLocalLlm -> "🧠 $engineLabel · Texto listo (${sourceText.length} car.):"
                prefs.strictOfflineMode -> "🔒 Modo OFFLINE estricto. Cargá Gemma 2 / Qwen 2.5 en MediaPipe LLM Local o desactivá Offline."
                cfg == null -> "⚠️ Sin proveedor conectado ni modelo MediaPipe local cargado."
                !cfg.allowTextSharing -> "⚠️ Activá 'Autorizar envío de texto' en EXEAR AI CONNECTIONS o usá MediaPipe LLM Local."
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
                        val canCloud = !prefs.strictOfflineMode && cfg != null && cfg.allowTextSharing
                        if ((!useLocalLlm && !canCloud) || sourceText.isEmpty()) {
                            Toast.makeText(this@ExearInputMethodService, statusLabel.text, Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        statusLabel.text = "Procesando '$label' con $engineLabel…"
                        aiExecutor.execute {
                            val (ok, outText, err) = if (useLocalLlm) {
                                val r = if (label == "Corregir") {
                                    LocalLlmEngine.correctSpellingAndGrammar(this@ExearInputMethodService, sourceText)
                                } else {
                                    LocalLlmEngine.runPrompt(this@ExearInputMethodService, prompt, sourceText)
                                }
                                Triple(r.success, r.text, r.errorMessage)
                            } else {
                                val r = AiProviderClient.sendPrompt(
                                    context = this@ExearInputMethodService,
                                    config = cfg!!,
                                    systemPrompt = prompt,
                                    userPrompt = sourceText
                                )
                                Triple(r.success, r.text, r.errorMessage)
                            }
                            mainHandler.post {
                                if (ok) {
                                    quickAiPendingOutput = outText
                                } else {
                                    quickAiPendingOutput = ""
                                    Toast.makeText(
                                        this@ExearInputMethodService,
                                        err ?: "Error de IA",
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
                    renderPinnedTools()
                    tvBrand.text = "🎙️ Escuchando…"
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    isListeningVoice = false
                    renderPinnedTools()
                    syncModeWithPrefs()
                }
                override fun onError(error: Int) {
                    isListeningVoice = false
                    renderPinnedTools()
                    syncModeWithPrefs()
                    Toast.makeText(this@ExearInputMethodService, "No se pudo reconocer audio (código $error)", Toast.LENGTH_SHORT).show()
                }
                override fun onResults(results: Bundle?) {
                    isListeningVoice = false
                    renderPinnedTools()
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
            renderPinnedTools()
            Toast.makeText(this, "Error al iniciar micrófono", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopVoiceDictation() {
        if (isListeningVoice) speechRecognizer?.stopListening()
        isListeningVoice = false
        if (::pinnedToolsContainer.isInitialized) renderPinnedTools()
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
        renderPinnedTools()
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

        swipeTrailOverlay.setTrailColor(activeTheme.actionKeyColor)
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

        for (btn in listOf(btnTopMenu, btnTopHide)) {
            btn.background = ThemeDrawableFactory.buildKeyDrawable(
                this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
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

        // Si acaba de hacer Swipe y no empezó otra palabra, mostrar alternativas de swipe
        if (lastSwipeAlternatives.isNotEmpty() && before.endsWith("$lastSwipeInsertedWord ")) {
            for (i in suggestionViews.indices) {
                val tv = suggestionViews[i]
                if (i < lastSwipeAlternatives.size) {
                    val alt = lastSwipeAlternatives[i]
                    tv.visibility = View.VISIBLE
                    tv.text = "↪ $alt"
                    tv.setTextColor(activeTheme.keyTextColor)
                    if (tv.background == null) {
                        tv.background = ThemeDrawableFactory.buildKeyDrawable(
                            this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                        )
                    }
                    tv.setOnClickListener {
                        provideFeedback()
                        val ic = currentInputConnection ?: return@setOnClickListener
                        ic.deleteSurroundingText(lastSwipeInsertedWord.length + 1, 0)
                        ic.commitText("$alt ", 1)
                        lastSwipeInsertedWord = alt
                        lastSwipeAlternatives.clear()
                        refreshSuggestions()
                    }
                } else {
                    tv.visibility = View.INVISIBLE
                    tv.text = ""
                    tv.background = null
                    tv.setOnClickListener(null)
                }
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

        val items = memoryEngine.getSuggestions(before, isSensitiveField, prefs.aiMemoryEnabled, profile.id)
        for (i in suggestionViews.indices) {
            val tv = suggestionViews[i]
            if (i < items.size) {
                val item = items[i]
                tv.visibility = View.VISIBLE
                tv.text = item.displayText
                tv.setTextColor(activeTheme.keyTextColor)
                if (tv.background == null) {
                    tv.background = ThemeDrawableFactory.buildKeyDrawable(
                        this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                    )
                }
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
        keyboardAreaFrame.gestureEnabled = prefs.gestureTypingEnabled &&
            (currentMode == KeyboardMode.LETTERS_ES || currentMode == KeyboardMode.LETTERS_EN)
        val style = WindowsStyle.fromId(activeTheme.styleId)
        val profile = personalitiesManager.getActivePersonality()
        if (::tvBrand.isInitialized) {
            tvBrand.text = if (isSensitiveField) "EXEAR11 · PRIVADO" else "${profile.name} · ${style.shortTag}"
        }
    }

    private fun toggleLanguage() {
        prefs.language = if (prefs.language == KeyboardPrefs.LANG_ES) KeyboardPrefs.LANG_EN else KeyboardPrefs.LANG_ES
        currentMode = if (prefs.language == KeyboardPrefs.LANG_EN) KeyboardMode.LETTERS_EN else KeyboardMode.LETTERS_ES
        syncModeWithPrefs()
        renderPinnedTools()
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
        keyboardAreaFrame.gestureEnabled = prefs.gestureTypingEnabled &&
            (currentMode == KeyboardMode.LETTERS_ES || currentMode == KeyboardMode.LETTERS_EN)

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
                    minWidth = 0
                    minimumWidth = 0
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    isAllCaps = false
                    includeFontPadding = false
                    this.typeface = typeface
                    setTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        when (spec.type) {
                            KeyType.CHAR -> activeTheme.keyTextSizeSp
                            KeyType.SPACE -> 12f
                            KeyType.ACTION -> 18f
                            else -> (activeTheme.keyTextSizeSp - 2.5f).coerceAtLeast(12f)
                        }
                    )
                    applyKeyAppearance(this, spec, includeBackground = true)
                }

                when (spec.type) {
                    KeyType.BACKSPACE -> {
                        var bsStartX = 0f
                        var bsSwipedWord = false
                        keyView.setOnTouchListener { _, event ->
                            when (event.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    keyView.isPressed = true
                                    bsStartX = event.rawX
                                    bsSwipedWord = false
                                    provideFeedback()
                                    performBackspace()
                                    isRepeatingBackspace = true
                                    mainHandler.postDelayed(backspaceRunnable, prefs.longPressMs.toLong())
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (prefs.swipeDeleteEnabled && !bsSwipedWord && (bsStartX - event.rawX) > dpToPx(28)) {
                                        bsSwipedWord = true
                                        stopBackspaceRepeat()
                                        deletePreviousWord()
                                    }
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
                    KeyType.SPACE -> {
                        var spLastX = 0f
                        var spMoved = false
                        keyView.setOnTouchListener { _, event ->
                            when (event.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    keyView.isPressed = true
                                    spLastX = event.rawX
                                    spMoved = false
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (prefs.swipeCursorControlEnabled) {
                                        val dx = event.rawX - spLastX
                                        val step = dpToPx(14).toFloat()
                                        if (kotlin.math.abs(dx) >= step) {
                                            spMoved = true
                                            val ic = currentInputConnection
                                            if (ic != null) {
                                                val code = if (dx > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                                                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                                                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                                            }
                                            spLastX = event.rawX
                                        }
                                    }
                                    true
                                }
                                MotionEvent.ACTION_UP -> {
                                    keyView.isPressed = false
                                    if (!spMoved) {
                                        provideFeedback()
                                        handleSpecialKey(spec)
                                    }
                                    true
                                }
                                MotionEvent.ACTION_CANCEL -> {
                                    keyView.isPressed = false
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                    KeyType.ACTION -> {
                        keyView.setOnClickListener { provideFeedback(); handleSpecialKey(spec) }
                        keyView.setOnLongClickListener {
                            provideFeedback()
                            currentInputConnection?.commitText("\n", 1)
                            true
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

    private fun applyKeyAppearance(view: TextView, spec: KeySpec, includeBackground: Boolean) {
        when (spec.type) {
            KeyType.CHAR -> {
                if (includeBackground) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor)
                    view.setTextColor(activeTheme.keyTextColor)
                }
                view.text = if (shiftState != ShiftState.OFF) spec.label.uppercase() else spec.label
            }
            KeyType.SPACE -> {
                if (includeBackground) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.keyColor, activeTheme.keyPressedColor)
                    view.setTextColor(activeTheme.subTextColor)
                }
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
                if (includeBackground) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.actionKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f))
                    view.setTextColor(Color.WHITE)
                }
                view.text = resolveActionLabel()
            }
            else -> {
                if (includeBackground) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(this, activeTheme, activeTheme.specialKeyColor, ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f))
                    view.setTextColor(activeTheme.keyTextColor)
                }
                view.text = spec.label
            }
        }
    }

    private fun refreshKeyLabels() {
        for ((spec, view) in keyViews) {
            if (spec.type == KeyType.CHAR || spec.type == KeyType.SHIFT || spec.type == KeyType.ACTION) {
                applyKeyAppearance(view, spec, includeBackground = (spec.type == KeyType.SHIFT))
            }
        }
    }

    private fun resolveActionLabel(): String {
        val info = currentInputEditorInfo ?: return "↵"
        if (prefs.floatingModeEnabled) return "↵"
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> "↵"
            EditorInfo.IME_ACTION_SEARCH -> "🔍"
            EditorInfo.IME_ACTION_NEXT -> "⇥"
            EditorInfo.IME_ACTION_GO -> "Ir ↵"
            EditorInfo.IME_ACTION_DONE -> "✓"
            else -> "↵"
        }
    }

    private fun tryAutoCorrectCurrentWord(): Boolean {
        if (!prefs.autoCorrectEnabled || isSensitiveField) return false
        val ic = currentInputConnection ?: return false
        val before = ic.getTextBeforeCursor(40, 0)?.toString().orEmpty()
        val currentWord = memoryEngine.extractCurrentWord(before)
        if (currentWord.length < 2) return false
        if (sessionIgnoredAutoCorrects.contains(currentWord.lowercase())) return false
        val corrected = ExearDictionary.autoCorrectOnCommit(currentWord) ?: return false
        if (corrected == currentWord) return false
        ic.deleteSurroundingText(currentWord.length, 0)
        ic.commitText(corrected, 1)
        lastAutoCorrectOriginal = currentWord
        lastAutoCorrectCorrected = corrected
        lastAutoCorrectSeparator = ""
        return true
    }

    private fun commitCharacter(raw: String) {
        val ic = currentInputConnection ?: return
        val profile = personalitiesManager.getActivePersonality()
        lastSwipeAlternatives.clear()
        var didAutoCorrect = false
        if (raw in listOf(".", ",", "!", "?", ";", ":")) {
            didAutoCorrect = tryAutoCorrectCurrentWord()
            val beforeWord = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
            memoryEngine.learnFromCommittedText(beforeWord, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
        } else {
            lastAutoCorrectOriginal = null
            lastAutoCorrectCorrected = null
            lastAutoCorrectSeparator = ""
            dismissUndoDialogPopup()
        }
        val textToCommit = if (shiftState != ShiftState.OFF) raw.uppercase() else raw
        ic.commitText(textToCommit, 1)
        if (didAutoCorrect) {
            lastAutoCorrectSeparator = textToCommit
        }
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
        lastSwipeAlternatives.clear()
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
                val didAutoCorrect = tryAutoCorrectCurrentWord()
                val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                memoryEngine.learnFromCommittedText(before, isSensitiveField, prefs.aiMemoryEnabled, profile.id, profile.learningEnabled)
                val now = System.currentTimeMillis()
                if (prefs.doubleSpacePeriodEnabled && !isSensitiveField && (now - lastSpaceTapTime < 320L)) {
                    if (before.endsWith(" ") && before.length >= 2 && before[before.length - 2] != ' ') {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(". ", 1)
                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCorrected = null
                        lastAutoCorrectSeparator = ""
                        lastSpaceTapTime = 0L
                        updateAutoCaps(currentInputEditorInfo)
                        refreshKeyLabels()
                        refreshSuggestions()
                        return
                    }
                }
                ic.commitText(" ", 1)
                if (didAutoCorrect) {
                    lastAutoCorrectSeparator = " "
                } else {
                    lastAutoCorrectOriginal = null
                    lastAutoCorrectCorrected = null
                    lastAutoCorrectSeparator = ""
                    dismissUndoDialogPopup()
                }
                lastSpaceTapTime = now
                updateAutoCaps(currentInputEditorInfo)
                refreshKeyLabels()
                refreshSuggestions()
            }
            KeyType.ACTION -> {
                val ic = currentInputConnection ?: return
                tryAutoCorrectCurrentWord()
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
        lastSwipeAlternatives.clear()
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) {
            val orig = lastAutoCorrectOriginal
            val corr = lastAutoCorrectCorrected
            if (orig != null && corr != null) {
                val before = ic.getTextBeforeCursor(60, 0)?.toString().orEmpty()
                val fullTarget = corr + lastAutoCorrectSeparator
                val matchLen = when {
                    lastAutoCorrectSeparator.isNotEmpty() && before.endsWith(fullTarget) -> fullTarget.length
                    before.endsWith(corr) -> corr.length
                    else -> 0
                }
                if (matchLen > 0) {
                    ic.deleteSurroundingText(matchLen, 0)
                    ic.commitText(orig, 1)
                    lastAutoCorrectOriginal = null
                    lastAutoCorrectCorrected = null
                    lastAutoCorrectSeparator = ""
                    updateAutoCaps(currentInputEditorInfo)
                    refreshKeyLabels()
                    refreshSuggestions()
                    showUndoAutoCorrectDialog(orig, corr)
                    return
                }
            }
            lastAutoCorrectOriginal = null
            lastAutoCorrectCorrected = null
            lastAutoCorrectSeparator = ""
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
        updateAutoCaps(currentInputEditorInfo)
        refreshKeyLabels()
        refreshSuggestions()
    }

    private fun showUndoAutoCorrectDialog(original: String, corrected: String) {
        dismissUndoDialogPopup()
        val anchor = if (::keyboardRoot.isInitialized) keyboardRoot else return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                android.graphics.Color.parseColor("#181A20"),
                activeTheme.specialKeyColor
            )
            setPadding(dpToPx(14f), dpToPx(10f), dpToPx(14f), dpToPx(10f))
        }
        val title = TextView(this).apply {
            text = "¿Mantener texto original?"
            setTextColor(activeTheme.keyTextColor)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val message = TextView(this).apply {
            text = "Se restauró «$original» (corregido antes a «$corrected»)."
            setTextColor(android.graphics.Color.parseColor("#B8C0CC"))
            textSize = 12f
            setPadding(0, dpToPx(3f), 0, dpToPx(8f))
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val btnKeep = TextView(this).apply {
            text = "Mantener «$original»"
            setTextColor(activeTheme.keyTextColor)
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                android.graphics.Color.parseColor("#2563EB"),
                android.graphics.Color.parseColor("#2563EB")
            )
            setPadding(dpToPx(10f), dpToPx(6f), dpToPx(10f), dpToPx(6f))
            setOnClickListener {
                sessionIgnoredAutoCorrects.add(original.lowercase())
                val profile = personalitiesManager.getActivePersonality()
                memoryEngine.learnFromCommittedText(
                    "$original ",
                    isSensitiveField,
                    prefs.aiMemoryEnabled,
                    profile.id,
                    profile.learningEnabled
                )
                dismissUndoDialogPopup()
            }
        }
        val btnRevert = TextView(this).apply {
            text = "Usar «$corrected»"
            setTextColor(activeTheme.keyTextColor)
            textSize = 12f
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.specialKeyColor,
                activeTheme.specialKeyColor
            )
            setPadding(dpToPx(10f), dpToPx(6f), dpToPx(10f), dpToPx(6f))
            setOnClickListener {
                val ic = currentInputConnection
                if (ic != null) {
                    val before = ic.getTextBeforeCursor(60, 0)?.toString().orEmpty()
                    if (before.endsWith(original)) {
                        ic.deleteSurroundingText(original.length, 0)
                        ic.commitText("$corrected ", 1)
                    }
                }
                dismissUndoDialogPopup()
            }
        }
        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpToPx(8f), 1)
        }
        btnRow.addView(btnRevert)
        btnRow.addView(spacer)
        btnRow.addView(btnKeep)
        card.addView(title)
        card.addView(message)
        card.addView(btnRow)

        val popup = PopupWindow(
            card,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            elevation = 14f
        }
        undoDialogPopup = popup
        anchor.post {
            if (anchor.isAttachedToWindow) {
                popup.showAtLocation(anchor, Gravity.CENTER, 0, 0)
            }
        }
    }

    private fun dismissUndoDialogPopup() {
        undoDialogPopup?.dismiss()
        undoDialogPopup = null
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
            cachedVibrator?.vibrate(
                VibrationEffect.createOneShot(prefs.vibrationMs.toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
        if (prefs.soundEnabled) {
            cachedAudioManager?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }

    private fun dpToPx(dp: Int): Int = dpToPx(dp.toFloat())
    private fun dpToPx(dp: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (!prefs.floatingModeEnabled || !::keyboardRoot.isInitialized || keyboardRoot.width == 0) {
            return
        }
        val decorHeight = window?.window?.decorView?.height ?: 0
        if (decorHeight > 0) {
            outInsets.contentTopInsets = decorHeight
            outInsets.visibleTopInsets = decorHeight
        }
        val loc = IntArray(2)
        keyboardRoot.getLocationInWindow(loc)
        val left = loc[0]
        val top = loc[1]
        val right = left + keyboardRoot.width
        val bottom = top + keyboardRoot.height
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(left, top, right, bottom)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingControls() {
        btnFloatingReset.setOnClickListener {
            provideFeedback()
            prefs.resetFloatingLayout()
            applyFloatingLayout()
            renderKeyboard()
        }
        btnFloatingResizeToggle.setOnClickListener {
            provideFeedback()
            isResizeOverlayVisible = !isResizeOverlayVisible
            applyFloatingLayout()
        }
        btnOverlayReset.setOnClickListener {
            provideFeedback()
            prefs.resetFloatingLayout()
            applyFloatingLayout()
            renderKeyboard()
        }
        btnOverlayDone.setOnClickListener {
            provideFeedback()
            isResizeOverlayVisible = false
            applyFloatingLayout()
        }

        val dragListener = object : View.OnTouchListener {
            var startRawX = 0f
            var startRawY = 0f
            var startLeft = 0
            var startBottom = 0
            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                val lp = keyboardRoot.layoutParams as? FrameLayout.LayoutParams ?: return false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startRawX = event.rawX
                        startRawY = event.rawY
                        startLeft = lp.leftMargin
                        startBottom = lp.bottomMargin
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val screenW = resources.displayMetrics.widthPixels
                        val screenH = resources.displayMetrics.heightPixels
                        val maxLeft = (screenW - keyboardRoot.width).coerceAtLeast(0)
                        val maxBottom = (screenH - keyboardRoot.height - dpToPx(40)).coerceAtLeast(0)
                        val newLeft = (startLeft + (event.rawX - startRawX).toInt()).coerceIn(0, maxLeft)
                        val newBottom = (startBottom - (event.rawY - startRawY).toInt()).coerceIn(0, maxBottom)
                        lp.leftMargin = newLeft
                        lp.bottomMargin = newBottom
                        keyboardRoot.layoutParams = lp

                        val olp = floatingResizeOverlay.layoutParams as? FrameLayout.LayoutParams
                        if (olp != null) {
                            olp.leftMargin = newLeft
                            olp.bottomMargin = newBottom
                            floatingResizeOverlay.layoutParams = olp
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        prefs.floatingX = lp.leftMargin
                        prefs.floatingY = lp.bottomMargin
                        return true
                    }
                }
                return false
            }
        }
        floatingDragHandle.setOnTouchListener(dragListener)
        btnOverlayMove.setOnTouchListener(dragListener)

        fun attachCornerResize(viewId: Int, xSign: Int, ySign: Int) {
            val handle = rootView.findViewById<View>(viewId) ?: return
            var startX = 0f
            var startY = 0f
            var baseWidthDp = prefs.floatingWidthDp
            var baseHeightDp = prefs.keyHeightDp
            handle.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY
                        baseWidthDp = prefs.floatingWidthDp
                        baseHeightDp = prefs.keyHeightDp
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val density = resources.displayMetrics.density
                        val dxDp = ((event.rawX - startX) / density).toInt() * xSign
                        val dyDp = ((event.rawY - startY) / density).toInt() * ySign
                        prefs.floatingWidthDp = (baseWidthDp + dxDp).coerceIn(220, 420)
                        prefs.keyHeightDp = (baseHeightDp + (dyDp / 5)).coerceIn(34, 64)
                        applyFloatingLayout()
                        renderKeyboard()
                        true
                    }
                    else -> false
                }
            }
        }
        attachCornerResize(R.id.handleResizeNW, -1, -1)
        attachCornerResize(R.id.handleResizeNE, 1, -1)
        attachCornerResize(R.id.handleResizeSW, -1, 1)
        attachCornerResize(R.id.handleResizeSE, 1, 1)
    }

    private fun applyFloatingLayout() {
        if (!::keyboardRoot.isInitialized || !::keyboardFrame.isInitialized) return
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val frameLp = keyboardFrame.layoutParams
        keyboardFrame.clipChildren = false
        keyboardFrame.clipToPadding = false

        if (prefs.floatingModeEnabled) {
            if (frameLp != null) {
                frameLp.height = (screenH * 0.78f).toInt()
                keyboardFrame.layoutParams = frameLp
            }
            val targetW = dpToPx(prefs.floatingWidthDp).coerceAtMost(screenW - dpToPx(16))
            val leftPos = if (prefs.floatingX < 0) ((screenW - targetW) / 2).coerceAtLeast(0)
            else prefs.floatingX.coerceIn(0, (screenW - targetW).coerceAtLeast(0))
            val bottomPos = prefs.floatingY.coerceIn(0, (screenH / 2).coerceAtLeast(0))

            val rootLp = (keyboardRoot.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(targetW, ViewGroup.LayoutParams.WRAP_CONTENT)
            rootLp.width = targetW
            rootLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            rootLp.gravity = Gravity.BOTTOM or Gravity.START
            rootLp.leftMargin = leftPos
            rootLp.bottomMargin = bottomPos
            keyboardRoot.layoutParams = rootLp
            keyboardRoot.translationX = 0f
            keyboardRoot.translationY = 0f

            val overlayLp = (floatingResizeOverlay.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(targetW, ViewGroup.LayoutParams.WRAP_CONTENT)
            overlayLp.width = targetW
            overlayLp.height = keyboardRoot.height.takeIf { it > 0 } ?: dpToPx(290)
            overlayLp.gravity = Gravity.BOTTOM or Gravity.START
            overlayLp.leftMargin = leftPos
            overlayLp.bottomMargin = bottomPos
            floatingResizeOverlay.layoutParams = overlayLp
            floatingResizeOverlay.translationX = 0f
            floatingResizeOverlay.translationY = 0f

            val shape = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#14171F"))
                cornerRadius = dpToPx(18).toFloat()
                setStroke(dpToPx(1), activeTheme.actionKeyColor)
            }
            keyboardRoot.background = shape
            keyboardFrame.setBackgroundColor(Color.TRANSPARENT)
            floatingBottomBar.visibility = View.VISIBLE
            floatingResizeOverlay.visibility = if (isResizeOverlayVisible) View.VISIBLE else View.GONE
        } else {
            if (frameLp != null) {
                frameLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                keyboardFrame.layoutParams = frameLp
            }
            val rootLp = (keyboardRoot.layoutParams as? FrameLayout.LayoutParams)
                ?: FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            rootLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            rootLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            rootLp.gravity = Gravity.BOTTOM
            rootLp.leftMargin = 0
            rootLp.bottomMargin = 0
            keyboardRoot.layoutParams = rootLp
            keyboardRoot.translationX = 0f
            keyboardRoot.translationY = 0f
            keyboardRoot.setBackgroundColor(Color.TRANSPARENT)
            floatingBottomBar.visibility = View.GONE
            floatingResizeOverlay.visibility = View.GONE
            isResizeOverlayVisible = false
        }
    }

    private fun hasImageReadPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_IMAGES
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun queryRecentScreenshots(limit: Int): List<String> {
        if (!hasImageReadPermission()) return emptyList()
        val result = ArrayList<String>(limit)
        try {
            val projection = arrayOf(MediaStore.Images.Media.DATA)
            val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sort
            )?.use { cursor ->
                val dataIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                while (cursor.moveToNext() && result.size < limit) {
                    val path = cursor.getString(dataIdx) ?: continue
                    if (File(path).exists()) result.add(path)
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun commitImageFile(file: File) {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
        val supportsImage = mimeTypes.any {
            ClipDescription.compareMimeTypes(it, "image/png") ||
                ClipDescription.compareMimeTypes(it, "image/jpeg") ||
                ClipDescription.compareMimeTypes(it, "image/*")
        }
        if (!supportsImage) {
            Toast.makeText(this, "Esta app no admite adjuntar imágenes directo desde el teclado.", Toast.LENGTH_SHORT).show()
            return
        }
        val desc = ClipDescription("Imagen de portapapeles EXEAR11", arrayOf("image/png"))
        val contentInfo = InputContentInfoCompat(uri, desc, null)
        val ok = InputConnectionCompat.commitContent(
            ic,
            info,
            contentInfo,
            InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
            null
        )
        if (!ok) {
            Toast.makeText(this, "No se pudo adjuntar la imagen en este campo.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deletePreviousWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(50, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        var idx = before.length - 1
        while (idx >= 0 && before[idx].isWhitespace()) idx--
        while (idx >= 0 && !before[idx].isWhitespace()) idx--
        val deleteCount = before.length - 1 - idx
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
            updateAutoCaps(currentInputEditorInfo)
            refreshKeyLabels()
            refreshSuggestions()
        }
    }
}