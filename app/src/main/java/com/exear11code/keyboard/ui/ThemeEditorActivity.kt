package com.exear11code.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.exear11code.keyboard.databinding.ActivityThemeEditorBinding
import com.exear11code.keyboard.prefs.KeyboardPrefs
import com.exear11code.keyboard.theme.KeyFontStyle
import com.exear11code.keyboard.theme.ThemeConfig
import com.exear11code.keyboard.theme.ThemeDrawableFactory
import com.exear11code.keyboard.theme.WindowsStyle
import com.exear11code.keyboard.theme.WindowsThemePresets
import java.io.File

class ThemeEditorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityThemeEditorBinding
    private lateinit var prefs: KeyboardPrefs
    private lateinit var editingConfig: ThemeConfig
    private var suppressSpinnerCallback = false

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                saveCustomBackground(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityThemeEditorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        editingConfig = prefs.themeConfig

        setupSpinners()
        setupControls()
        syncUiFromConfig()
        renderLivePreview()
    }

    private fun setupSpinners() {
        val windowsStyles = WindowsStyle.entries
        val styleNames = windowsStyles.map { it.displayName }
        binding.spinnerWindowsTheme.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, styleNames)

        binding.spinnerWindowsTheme.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (suppressSpinnerCallback) return
                    val selected = windowsStyles[position]
                    val keepCustomBg = editingConfig.useCustomBgImage
                    editingConfig = WindowsThemePresets.getPreset(selected).copy(
                        useCustomBgImage = keepCustomBg
                    )
                    syncUiFromConfig()
                    renderLivePreview()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }

        val fontStyles = KeyFontStyle.entries
        val fontNames = fontStyles.map { it.displayName }
        binding.spinnerFontStyle.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, fontNames)

        binding.spinnerFontStyle.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (suppressSpinnerCallback) return
                    editingConfig = editingConfig.copy(fontStyleId = fontStyles[position].id)
                    renderLivePreview()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
    }

    private fun setupControls() {
        binding.btnEditorBack.setOnClickListener { finish() }

        binding.btnEditorSave.setOnClickListener {
            prefs.themeConfig = editingConfig
            Toast.makeText(
                this,
                "Tema aplicado. Probá el teclado para verlo al instante.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }

        binding.btnColorBg.setOnClickListener {
            showColorPickerDialog("Color de fondo", editingConfig.bgColor) { color ->
                editingConfig = editingConfig.copy(
                    bgColor = color,
                    toolbarColor = ThemeDrawableFactory.lightenOrDarken(color, 0.85f),
                    bgGradientEndColor = ThemeDrawableFactory.lightenOrDarken(color, 0.65f)
                )
                renderLivePreview()
            }
        }

        binding.btnColorKeys.setOnClickListener {
            showColorPickerDialog("Color de teclas", editingConfig.keyColor) { color ->
                editingConfig = editingConfig.copy(
                    keyColor = color,
                    keyPressedColor = ThemeDrawableFactory.lightenOrDarken(color, 1.25f)
                )
                renderLivePreview()
            }
        }

        binding.btnColorSpecial.setOnClickListener {
            showColorPickerDialog("Teclas especiales", editingConfig.specialKeyColor) { color ->
                editingConfig = editingConfig.copy(specialKeyColor = color)
                renderLivePreview()
            }
        }

        binding.btnColorAction.setOnClickListener {
            showColorPickerDialog("Color de acento / Enter", editingConfig.actionKeyColor) { color ->
                editingConfig = editingConfig.copy(actionKeyColor = color)
                renderLivePreview()
            }
        }

        binding.btnColorText.setOnClickListener {
            showColorPickerDialog("Color de letras y símbolos", editingConfig.keyTextColor) { color ->
                editingConfig = editingConfig.copy(keyTextColor = color)
                renderLivePreview()
            }
        }

        binding.btnColorNeon.setOnClickListener {
            showColorPickerDialog("Color Neón / RGB", editingConfig.neonColor) { color ->
                editingConfig = editingConfig.copy(neonColor = color, neonEnabled = true)
                binding.swNeon.isChecked = true
                renderLivePreview()
            }
        }

        binding.swGradient.setOnCheckedChangeListener { _, isChecked ->
            editingConfig = editingConfig.copy(useGradient = isChecked)
            renderLivePreview()
        }

        binding.swNeon.setOnCheckedChangeListener { _, isChecked ->
            editingConfig = editingConfig.copy(neonEnabled = isChecked)
            renderLivePreview()
        }

        binding.sw3dShadow.setOnCheckedChangeListener { _, isChecked ->
            editingConfig = editingConfig.copy(shadow3dEnabled = isChecked)
            renderLivePreview()
        }

        binding.btnPickPhoto.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnClearPhoto.setOnClickListener {
            prefs.customBgImagePath?.let { path -> File(path).delete() }
            prefs.customBgImagePath = null
            editingConfig = editingConfig.copy(useCustomBgImage = false)
            renderLivePreview()
            Toast.makeText(this, "Foto de fondo quitada", Toast.LENGTH_SHORT).show()
        }

        binding.sliderRadius.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            editingConfig = editingConfig.copy(cornerRadiusDp = value)
            binding.tvRadiusLabel.text = "Bordes redondeados: ${value.toInt()} dp"
            renderLivePreview()
        }

        binding.sliderGap.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            editingConfig = editingConfig.copy(keyGapDp = value)
            binding.tvGapLabel.text = "Separación entre teclas: $value dp"
            renderLivePreview()
        }

        binding.sliderTextSize.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            editingConfig = editingConfig.copy(keyTextSizeSp = value)
            binding.tvTextSizeLabel.text = "Tamaño de letras: ${value.toInt()} sp"
            renderLivePreview()
        }

        binding.sliderOpacity.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            editingConfig = editingConfig.copy(keyOpacityPercent = value.toInt())
            binding.tvOpacityLabel.text = "Opacidad de teclas: ${value.toInt()}%"
            renderLivePreview()
        }

        binding.sliderLongPress.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            prefs.longPressMs = value.toInt()
            binding.tvLongPressLabel.text = "Duración pulsación prolongada: ${value.toInt()} ms"
        }

        binding.btnExportTheme.setOnClickListener {
            val json = editingConfig.toJson()
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("EXEAR11 Theme", json))
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Tema Keyboard exear11-code")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            Toast.makeText(this, "Tema copiado al portapapeles", Toast.LENGTH_SHORT).show()
            startActivity(Intent.createChooser(shareIntent, "Compartir tema JSON"))
        }

        binding.btnImportTheme.setOnClickListener {
            val input = EditText(this).apply {
                hint = "Pegá acá el código JSON del tema…"
                minLines = 4
            }
            AlertDialog.Builder(this)
                .setTitle("Importar tema JSON")
                .setView(input)
                .setPositiveButton("Importar") { _, _ ->
                    val parsed = ThemeConfig.fromJson(input.text.toString().trim())
                    if (parsed != null) {
                        editingConfig = parsed
                        syncUiFromConfig()
                        renderLivePreview()
                        Toast.makeText(this, "Tema importado en vista previa", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "JSON inválido", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        binding.btnResetTheme.setOnClickListener {
            editingConfig = WindowsThemePresets.getPreset(WindowsStyle.WIN11)
            syncUiFromConfig()
            renderLivePreview()
            Toast.makeText(this, "Restaurado a Windows 11 original", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncUiFromConfig() {
        suppressSpinnerCallback = true
        val styleIdx = WindowsStyle.entries.indexOfFirst { it.id == editingConfig.styleId }.coerceAtLeast(0)
        binding.spinnerWindowsTheme.setSelection(styleIdx, false)

        val fontIdx = KeyFontStyle.entries.indexOfFirst { it.id == editingConfig.fontStyleId }.coerceAtLeast(0)
        binding.spinnerFontStyle.setSelection(fontIdx, false)

        binding.swGradient.isChecked = editingConfig.useGradient
        binding.swNeon.isChecked = editingConfig.neonEnabled
        binding.sw3dShadow.isChecked = editingConfig.shadow3dEnabled

        binding.sliderRadius.value = editingConfig.cornerRadiusDp.coerceIn(0f, 18f)
        binding.tvRadiusLabel.text = "Bordes redondeados: ${editingConfig.cornerRadiusDp.toInt()} dp"

        binding.sliderGap.value = editingConfig.keyGapDp.coerceIn(1f, 6f)
        binding.tvGapLabel.text = "Separación entre teclas: ${editingConfig.keyGapDp} dp"

        binding.sliderTextSize.value = editingConfig.keyTextSizeSp.coerceIn(13f, 22f)
        binding.tvTextSizeLabel.text = "Tamaño de letras: ${editingConfig.keyTextSizeSp.toInt()} sp"

        binding.sliderOpacity.value = editingConfig.keyOpacityPercent.toFloat().coerceIn(35f, 100f)
        binding.tvOpacityLabel.text = "Opacidad de teclas: ${editingConfig.keyOpacityPercent}%"

        binding.sliderLongPress.value = prefs.longPressMs.toFloat().coerceIn(260f, 700f)
        binding.tvLongPressLabel.text = "Duración pulsación prolongada: ${prefs.longPressMs} ms"
        suppressSpinnerCallback = false
    }

    private fun saveCustomBackground(uri: Uri) {
        try {
            val outFile = File(filesDir, "custom_kb_bg.jpg")
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            prefs.customBgImagePath = outFile.absolutePath
            editingConfig = editingConfig.copy(
                useCustomBgImage = true,
                keyOpacityPercent = editingConfig.keyOpacityPercent.coerceAtMost(85)
            )
            syncUiFromConfig()
            renderLivePreview()
            Toast.makeText(this, "Foto cargada como fondo", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo cargar la imagen", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showColorPickerDialog(
        title: String,
        currentColor: Int,
        onColorSelected: (Int) -> Unit
    ) {
        val presets = listOf(
            "Fluent Azul" to 0xFF0078D4.toInt(),
            "Mica Oscuro" to 0xFF1C1E22.toInt(),
            "Grafito" to 0xFF2D3138.toInt(),
            "Blanco Puro" to 0xFFFFFFFF.toInt(),
            "Gris Win98" to 0xFFC0C0C0.toInt(),
            "Azul Marino" to 0xFF000080.toInt(),
            "Teal 96" to 0xFF008080.toInt(),
            "Verde XP" to 0xFF3C9E3C.toInt(),
            "Neón Cian" to 0xFF00E5FF.toInt(),
            "Neón Magenta" to 0xFFFF007F.toInt(),
            "Neón Lima" to 0xFF39FF14.toInt(),
            "Negro Puro" to 0xFF0A0A0A.toInt()
        )
        val names = presets.map { it.first }.toTypedArray()

        val hexInput = EditText(this).apply {
            hint = "O código HEX (ej. #0078D4)"
            setText(String.format("#%06X", 0xFFFFFF and currentColor))
        }

        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(names) { _, which ->
                onColorSelected(presets[which].second)
            }
            .setView(hexInput)
            .setPositiveButton("Usar HEX") { _, _ ->
                try {
                    val parsed = Color.parseColor(hexInput.text.toString().trim())
                    onColorSelected(parsed)
                } catch (_: Exception) {
                    Toast.makeText(this, "HEX inválido (usá #RRGGBB)", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun renderLivePreview() {
        val style = WindowsStyle.fromId(editingConfig.styleId)
        binding.tvPreviewBrand.text = "VISTA PREVIA EN VIVO · ${style.shortTag}"
        binding.tvPreviewBrand.setTextColor(editingConfig.subTextColor)
        binding.previewToolbar.setBackgroundColor(editingConfig.toolbarColor)

        val bgPath = prefs.customBgImagePath
        if (editingConfig.useCustomBgImage && bgPath != null && File(bgPath).exists()) {
            val bmp = BitmapFactory.decodeFile(bgPath)
            binding.ivPreviewBg.setImageBitmap(bmp)
            binding.ivPreviewBg.visibility = View.VISIBLE
        } else {
            binding.ivPreviewBg.visibility = View.GONE
            binding.previewFrame.background = ThemeDrawableFactory.buildKeyboardBackground(editingConfig)
        }

        val container = binding.previewRowsContainer
        container.removeAllViews()

        val previewRows = listOf(
            listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
            listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "Ñ"),
            listOf("⇧", "Z", "X", "C", "V", "B", "N", "M", "⌫"),
            listOf("?123", ",", "exear11-code", ".", "↵")
        )

        val keyH = ThemeDrawableFactory.dpToPx(this, 36f).toInt()
        val gapPx = ThemeDrawableFactory.dpToPx(this, editingConfig.keyGapDp).toInt()
        val typeface = ThemeDrawableFactory.resolveTypeface(editingConfig.fontStyleId)

        for (row in previewRows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            for (label in row) {
                val weight = when (label) {
                    "exear11-code" -> 4.2f
                    "⇧", "⌫", "?123", "↵" -> 1.45f
                    else -> 1f
                }
                val isAction = label == "↵"
                val isSpecial = label in listOf("⇧", "⌫", "?123")
                val tv = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, keyH, weight).apply {
                        setMargins(gapPx, gapPx, gapPx, gapPx)
                    }
                    gravity = Gravity.CENTER
                    text = label
                    this.typeface = typeface
                    setTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        if (label == "exear11-code") 11f else (editingConfig.keyTextSizeSp - 2f).coerceAtLeast(11f)
                    )
                    when {
                        isAction -> {
                            background = ThemeDrawableFactory.buildKeyDrawable(
                                this@ThemeEditorActivity,
                                editingConfig,
                                editingConfig.actionKeyColor,
                                ThemeDrawableFactory.lightenOrDarken(editingConfig.actionKeyColor, 0.8f)
                            )
                            setTextColor(Color.WHITE)
                        }
                        isSpecial -> {
                            background = ThemeDrawableFactory.buildKeyDrawable(
                                this@ThemeEditorActivity,
                                editingConfig,
                                editingConfig.specialKeyColor,
                                ThemeDrawableFactory.lightenOrDarken(editingConfig.specialKeyColor, 1.2f)
                            )
                            setTextColor(editingConfig.keyTextColor)
                        }
                        else -> {
                            background = ThemeDrawableFactory.buildKeyDrawable(
                                this@ThemeEditorActivity,
                                editingConfig,
                                editingConfig.keyColor,
                                editingConfig.keyPressedColor
                            )
                            setTextColor(editingConfig.keyTextColor)
                        }
                    }
                }
                rowLayout.addView(tv)
            }
            container.addView(rowLayout)
        }
    }
}
