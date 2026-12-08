package com.exear11code.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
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
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.model.KeySpec
import com.exear11code.keyboard.model.KeyType
import com.exear11code.keyboard.model.KeyboardLayoutProvider
import com.exear11code.keyboard.model.KeyboardMode
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.ui.MainActivity

class ExearInputMethodService : InputMethodService() {

    private enum class ShiftState {
        OFF,
        ON,
        CAPS_LOCK
    }

    private lateinit var prefs: KeyboardPrefs
    private lateinit var rootView: View
    private lateinit var rowsContainer: LinearLayout
    private lateinit var btnTopLang: TextView
    private lateinit var tvBrand: TextView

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
    }

    @SuppressLint("InflateParams")
    override fun onCreateInputView(): View {
        rootView = layoutInflater.inflate(R.layout.keyboard_view, null)
        rowsContainer = rootView.findViewById(R.id.rowsContainer)
        btnTopLang = rootView.findViewById(R.id.btnTopLang)
        tvBrand = rootView.findViewById(R.id.tvBrand)

        val btnTopSettings: TextView = rootView.findViewById(R.id.btnTopSettings)
        val btnTopHide: TextView = rootView.findViewById(R.id.btnTopHide)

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
        renderKeyboard()
        return rootView
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        isSensitiveField = isPasswordInput(info)
        syncModeWithPrefs()
        updateAutoCaps(info)
        renderKeyboard()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopBackspaceRepeat()
        dismissAccentPopup()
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
        if (::btnTopLang.isInitialized) {
            btnTopLang.text = if (prefs.language == KeyboardPrefs.LANG_EN) "EN-US" else "ES-LA"
        }
        if (::tvBrand.isInitialized) {
            tvBrand.text = if (isSensitiveField) {
                "EXEAR11-CODE · MODO PRIVADO"
            } else {
                "EXEAR11-CODE · WIN11"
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
        val marginH = dpToPx(2.5f)
        val marginV = dpToPx(3f)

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
                        setMargins(marginH, marginV, marginH, marginV)
                    }
                    gravity = Gravity.CENTER
                    isAllCaps = false
                    includeFontPadding = false
                    setTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        when (spec.type) {
                            KeyType.CHAR -> 18f
                            KeyType.SPACE -> 12f
                            KeyType.ACTION -> 14f
                            else -> 15f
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
                                    repeatHandler.postDelayed(backspaceRunnable, 380L)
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
                view.setBackgroundResource(R.drawable.bg_key_fluent)
                view.setTextColor(ContextCompat.getColor(this, R.color.kb_key_text))
                view.text = if (shiftState != ShiftState.OFF) spec.label.uppercase() else spec.label
            }

            KeyType.SPACE -> {
                view.setBackgroundResource(R.drawable.bg_key_fluent)
                view.setTextColor(ContextCompat.getColor(this, R.color.kb_key_subtext))
                view.text = spec.label
            }

            KeyType.SHIFT -> {
                if (shiftState == ShiftState.CAPS_LOCK) {
                    view.setBackgroundResource(R.drawable.bg_key_action_fluent)
                    view.setTextColor(Color.WHITE)
                    view.text = "⇪"
                } else if (shiftState == ShiftState.ON) {
                    view.setBackgroundResource(R.drawable.bg_key_action_fluent)
                    view.setTextColor(Color.WHITE)
                    view.text = "⇧"
                } else {
                    view.setBackgroundResource(R.drawable.bg_key_special_fluent)
                    view.setTextColor(ContextCompat.getColor(this, R.color.kb_key_text))
                    view.text = "⇧"
                }
            }

            KeyType.ACTION -> {
                view.setBackgroundResource(R.drawable.bg_key_action_fluent)
                view.setTextColor(Color.WHITE)
                view.text = resolveActionLabel()
            }

            else -> {
                view.setBackgroundResource(R.drawable.bg_key_special_fluent)
                view.setTextColor(ContextCompat.getColor(this, R.color.kb_key_text))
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
        val textToCommit = if (shiftState != ShiftState.OFF) raw.uppercase() else raw
        ic.commitText(textToCommit, 1)

        if (shiftState == ShiftState.ON) {
            shiftState = ShiftState.OFF
            refreshKeyLabels()
        } else if (raw == "." || raw == "!" || raw == "?") {
            updateAutoCaps(currentInputEditorInfo)
            refreshKeyLabels()
        }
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
                val now = System.currentTimeMillis()
                if (prefs.doubleSpacePeriodEnabled && !isSensitiveField && (now - lastSpaceTapTime < 320L)) {
                    val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                    if (before.endsWith(" ") && before.length >= 2 && before[before.length - 2] != ' ') {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(". ", 1)
                        lastSpaceTapTime = 0L
                        updateAutoCaps(currentInputEditorInfo)
                        refreshKeyLabels()
                        return
                    }
                }
                ic.commitText(" ", 1)
                lastSpaceTapTime = now
                updateAutoCaps(currentInputEditorInfo)
                refreshKeyLabels()
            }

            KeyType.ACTION -> {
                val ic = currentInputConnection ?: return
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
    }

    private fun stopBackspaceRepeat() {
        isRepeatingBackspace = false
        repeatHandler.removeCallbacks(backspaceRunnable)
    }

    private fun showAccentPopup(anchor: View, accents: List<String>) {
        dismissAccentPopup()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_key_special_fluent)
            setPadding(dpToPx(6f), dpToPx(4f), dpToPx(6f), dpToPx(4f))
        }

        for (acc in accents) {
            val btn = TextView(this).apply {
                text = if (shiftState != ShiftState.OFF) acc.uppercase() else acc
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(ContextCompat.getColor(this@ExearInputMethodService, R.color.kb_key_text))
                setBackgroundResource(R.drawable.bg_key_fluent)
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
