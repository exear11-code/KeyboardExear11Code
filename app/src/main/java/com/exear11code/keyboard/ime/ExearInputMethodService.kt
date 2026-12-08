package com.exear11code.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.exear11code.keyboard.R
import com.exear11code.keyboard.memory.ExearMemoryEngine
import com.exear11code.keyboard.memory.SuggestionItem
import com.exear11code.keyboard.model.KeySpec
import com.exear11code.keyboard.model.KeyType
import com.exear11code.keyboard.model.KeyboardLayoutProvider
import com.exear11code.keyboard.model.KeyboardMode
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.theme.ThemeConfig
import com.exear11code.keyboard.theme.ThemeDrawableFactory
import com.exear11code.keyboard.theme.WindowsStyle
import com.exear11code.keyboard.theme.WindowsThemePresets
import com.exear11code.keyboard.ui.MainActivity
import java.io.File

class ExearInputMethodService : InputMethodService() {

    private enum class ShiftState {
        OFF,
        ON,
        CAPS_LOCK
    }

    private lateinit var prefs: KeyboardPrefs
    private lateinit var memoryEngine: ExearMemoryEngine
    private lateinit var rootView: View
    private lateinit var keyboardFrame: FrameLayout
    private lateinit var ivKeyboardBg: ImageView
    private lateinit var keyboardToolbar: LinearLayout
    private lateinit var rowsContainer: LinearLayout
    private lateinit var btnTopTheme: TextView
    private lateinit var btnTopLang: TextView
    private lateinit var btnTopSettings: TextView
    private lateinit var btnTopHide: TextView
    private lateinit var tvBrand: TextView
    private lateinit var suggestionViews: List<TextView>

    private var activeTheme: ThemeConfig = ThemeConfig()
    private var currentMode: KeyboardMode = KeyboardMode.LETTERS_ES
    private var shiftState: ShiftState = ShiftState.OFF
    private var lastShiftTapTime: Long = 0L
    private var lastSpaceTapTime: Long = 0L
    private var isSensitiveField: Boolean = false

    private val keyViews = mutableListOf<Pair<KeySpec, TextView>>()
    private var accentPopup: PopupWindow? = null

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var isRepeatingBackspace = false
    private val backspaceRunnable = object : Runnable {
        override fun run() {
            if (!isRepeatingBackspace) return
            performBackspace()
            repeatHandler.postDelayed(this, 55L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = KeyboardPrefs(this)
        memoryEngine = ExearMemoryEngine(this)
        activeTheme = prefs.themeConfig
    }

    @SuppressLint("InflateParams")
    override fun onCreateInputView(): View {
        rootView = layoutInflater.inflate(R.layout.keyboard_view, null)
        keyboardFrame = rootView.findViewById(R.id.keyboardFrame)
        ivKeyboardBg = rootView.findViewById(R.id.ivKeyboardBg)
        keyboardToolbar = rootView.findViewById(R.id.keyboardToolbar)
        rowsContainer = rootView.findViewById(R.id.rowsContainer)
        btnTopTheme = rootView.findViewById(R.id.btnTopTheme)
        btnTopLang = rootView.findViewById(R.id.btnTopLang)
        btnTopSettings = rootView.findViewById(R.id.btnTopSettings)
        btnTopHide = rootView.findViewById(R.id.btnTopHide)
        tvBrand = rootView.findViewById(R.id.tvBrand)
        suggestionViews = listOf(
            rootView.findViewById(R.id.tvSug1),
            rootView.findViewById(R.id.tvSug2),
            rootView.findViewById(R.id.tvSug3)
        )

        btnTopTheme.setOnClickListener {
            provideFeedback()
            cycleWindowsTheme()
        }

        btnTopLang.setOnClickListener {
            provideFeedback()
            toggleLanguage()
        }

        btnTopSettings.setOnClickListener {
            provideFeedback()
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }

        btnTopHide.setOnClickListener {
            provideFeedback()
            requestHideSelf(0)
        }

        syncModeWithPrefs()
        applyThemeToChrome()
        renderKeyboard()
        refreshSuggestions()
        return rootView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        activeTheme = prefs.themeConfig
        isSensitiveField = isPasswordInput(info)
        syncModeWithPrefs()
        updateAutoCaps(info)
        applyThemeToChrome()
        renderKeyboard()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopBackspaceRepeat()
        dismissAccentPopup()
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
        tvBrand.setTextColor(activeTheme.subTextColor)

        val topButtons = listOf(btnTopTheme, btnTopLang, btnTopSettings, btnTopHide)
        for (btn in topButtons) {
            btn.background = ThemeDrawableFactory.buildKeyDrawable(
                this,
                activeTheme,
                activeTheme.specialKeyColor,
                ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
            )
            btn.setTextColor(activeTheme.keyTextColor)
        }
    }

    private fun refreshSuggestions() {
        if (!::suggestionViews.isInitialized) return
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()

        if (isSensitiveField) {
            suggestionViews.forEachIndexed { idx, tv ->
                tv.visibility = if (idx == 1) View.VISIBLE else View.INVISIBLE
                tv.text = if (idx == 1) "🔒 Campo protegido" else ""
                tv.setTextColor(activeTheme.subTextColor)
                tv.background = null
                tv.setOnClickListener(null)
            }
            return
        }

        if (!prefs.aiMemoryEnabled) {
            suggestionViews.forEachIndexed { idx, tv ->
                if (idx == 1) {
                    tv.visibility = View.VISIBLE
                    tv.text = "Activar EXEAR AI MEMORY"
                    tv.setTextColor(activeTheme.keyTextColor)
                    tv.background = ThemeDrawableFactory.buildKeyDrawable(
                        this,
                        activeTheme,
                        activeTheme.specialKeyColor,
                        ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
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

        val items = memoryEngine.getSuggestions(before, isSensitiveField, prefs.aiMemoryEnabled)
        for (i in suggestionViews.indices) {
            val tv = suggestionViews[i]
            if (i < items.size) {
                val item = items[i]
                tv.visibility = View.VISIBLE
                tv.text = item.displayText
                tv.setTextColor(activeTheme.keyTextColor)
                tv.background = ThemeDrawableFactory.buildKeyDrawable(
                    this,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.2f)
                )
                tv.setOnClickListener {
                    provideFeedback()
                    applySuggestion(item)
                }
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
            if (currentWord.isNotEmpty()) {
                ic.deleteSurroundingText(currentWord.length, 0)
            }
        }
        ic.commitText("${item.insertText} ", 1)
        val updatedBefore = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        memoryEngine.learnFromCommittedText(updatedBefore, isSensitiveField, prefs.aiMemoryEnabled)
        updateAutoCaps(currentInputEditorInfo)
        refreshKeyLabels()
        refreshSuggestions()
    }

    private fun syncModeWithPrefs() {
        val targetLangMode = if (prefs.language == KeyboardPrefs.LANG_EN) {
            KeyboardMode.LETTERS_EN
        } else {
            KeyboardMode.LETTERS_ES
        }
        if (currentMode == KeyboardMode.LETTERS_ES || currentMode == KeyboardMode.LETTERS_EN) {
            currentMode = targetLangMode
        }
        val style = WindowsStyle.fromId(activeTheme.styleId)
        if (::btnTopTheme.isInitialized) {
            btnTopTheme.text = style.shortTag
        }
        if (::btnTopLang.isInitialized) {
            btnTopLang.text = if (prefs.language == KeyboardPrefs.LANG_EN) "EN-US" else "ES-LA"
        }
        if (::tvBrand.isInitialized) {
            tvBrand.text = if (isSensitiveField) {
                "EXEAR11-CODE · MODO PRIVADO"
            } else {
                "EXEAR11-CODE · ${style.shortTag}"
            }
        }
    }

    private fun toggleLanguage() {
        prefs.language = if (prefs.language == KeyboardPrefs.LANG_ES) {
            KeyboardPrefs.LANG_EN
        } else {
            KeyboardPrefs.LANG_ES
        }
        currentMode = if (prefs.language == KeyboardPrefs.LANG_EN) {
            KeyboardMode.LETTERS_EN
        } else {
            KeyboardMode.LETTERS_ES
        }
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
        val capsMode = if (info != null && info.inputType != InputType.TYPE_NULL) {
            ic.getCursorCapsMode(info.inputType)
        } else {
            0
        }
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
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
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
                                    repeatHandler.postDelayed(backspaceRunnable, prefs.longPressMs.toLong())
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
                        keyView.setOnClickListener {
                            provideFeedback()
                            commitCharacter(spec.label)
                        }
                        if (spec.accents.isNotEmpty()) {
                            keyView.setOnLongClickListener {
                                provideFeedback()
                                showAccentPopup(keyView, spec.accents)
                                true
                            }
                        }
                    }

                    else -> {
                        keyView.setOnClickListener {
                            provideFeedback()
                            handleSpecialKey(spec)
                        }
                    }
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
                view.background = ThemeDrawableFactory.buildKeyDrawable(
                    this,
                    activeTheme,
                    activeTheme.keyColor,
                    activeTheme.keyPressedColor
                )
                view.setTextColor(activeTheme.keyTextColor)
                view.text = if (shiftState != ShiftState.OFF) spec.label.uppercase() else spec.label
            }

            KeyType.SPACE -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(
                    this,
                    activeTheme,
                    activeTheme.keyColor,
                    activeTheme.keyPressedColor
                )
                view.setTextColor(activeTheme.subTextColor)
                view.text = spec.label
            }

            KeyType.SHIFT -> {
                if (shiftState == ShiftState.CAPS_LOCK || shiftState == ShiftState.ON) {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(
                        this,
                        activeTheme,
                        activeTheme.actionKeyColor,
                        ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f)
                    )
                    view.setTextColor(Color.WHITE)
                    view.text = if (shiftState == ShiftState.CAPS_LOCK) "⇪" else "⇧"
                } else {
                    view.background = ThemeDrawableFactory.buildKeyDrawable(
                        this,
                        activeTheme,
                        activeTheme.specialKeyColor,
                        ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
                    )
                    view.setTextColor(activeTheme.keyTextColor)
                    view.text = "⇧"
                }
            }

            KeyType.ACTION -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(
                    this,
                    activeTheme,
                    activeTheme.actionKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.actionKeyColor, 0.8f)
                )
                view.setTextColor(Color.WHITE)
                view.text = resolveActionLabel()
            }

            else -> {
                view.background = ThemeDrawableFactory.buildKeyDrawable(
                    this,
                    activeTheme,
                    activeTheme.specialKeyColor,
                    ThemeDrawableFactory.lightenOrDarken(activeTheme.specialKeyColor, 1.25f)
                )
                view.setTextColor(activeTheme.keyTextColor)
                view.text = spec.label
            }
        }
    }

    private fun refreshKeyLabels() {
        for ((spec, view) in keyViews) {
            applyKeyAppearance(view, spec)
        }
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
        if (raw in listOf(".", ",", "!", "?", ";", ":")) {
            val beforeWord = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
            memoryEngine.learnFromCommittedText(beforeWord, isSensitiveField, prefs.aiMemoryEnabled)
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

            KeyType.MODE_SYMBOLS -> {
                currentMode = KeyboardMode.SYMBOLS_1
                renderKeyboard()
            }

            KeyType.MODE_SYMBOLS_EXTRA -> {
                currentMode = KeyboardMode.SYMBOLS_2
                renderKeyboard()
            }

            KeyType.MODE_LETTERS -> {
                currentMode = if (prefs.language == KeyboardPrefs.LANG_EN) {
                    KeyboardMode.LETTERS_EN
                } else {
                    KeyboardMode.LETTERS_ES
                }
                renderKeyboard()
            }

            KeyType.SPACE -> {
                val ic = currentInputConnection ?: return
                val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
                memoryEngine.learnFromCommittedText(before, isSensitiveField, prefs.aiMemoryEnabled)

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
                memoryEngine.learnFromCommittedText(before, isSensitiveField, prefs.aiMemoryEnabled)

                val info = currentInputEditorInfo
                val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
                val handled = if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(action)
                } else {
                    false
                }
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
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        updateAutoCaps(currentInputEditorInfo)
        refreshKeyLabels()
        refreshSuggestions()
    }

    private fun stopBackspaceRepeat() {
        isRepeatingBackspace = false
        repeatHandler.removeCallbacks(backspaceRunnable)
    }

    private fun showAccentPopup(anchor: View, accents: List<String>) {
        dismissAccentPopup()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeDrawableFactory.buildKeyDrawable(
                this@ExearInputMethodService,
                activeTheme,
                activeTheme.specialKeyColor,
                activeTheme.specialKeyColor
            )
            setPadding(dpToPx(6f), dpToPx(4f), dpToPx(6f), dpToPx(4f))
        }

        for (acc in accents) {
            val btn = TextView(this).apply {
                text = if (shiftState != ShiftState.OFF) acc.uppercase() else acc
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(activeTheme.keyTextColor)
                background = ThemeDrawableFactory.buildKeyDrawable(
                    this@ExearInputMethodService,
                    activeTheme,
                    activeTheme.keyColor,
                    activeTheme.keyPressedColor
                )
                gravity = Gravity.CENTER
                val size = dpToPx(38f)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    setMargins(dpToPx(2f), 0, dpToPx(2f), 0)
                }
                setOnClickListener {
                    provideFeedback()
                    commitCharacter(acc)
                    dismissAccentPopup()
                }
            }
            container.addView(btn)
        }

        val popup = PopupWindow(
            container,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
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
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            }
        }

        if (prefs.soundEnabled) {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
        }
    }

    private fun dpToPx(dp: Int): Int = dpToPx(dp.toFloat())

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()
}
