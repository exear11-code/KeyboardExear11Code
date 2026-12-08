package com.exear11code.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.exear11code.keyboard.R
import com.exear11code.keyboard.databinding.ActivityMemoryControlBinding
import com.exear11code.keyboard.memory.ExearMemoryDbHelper
import com.exear11code.keyboard.prefs.KeyboardPrefs

class MemoryControlActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMemoryControlBinding
    private lateinit var prefs: KeyboardPrefs
    private lateinit var db: ExearMemoryDbHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMemoryControlBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        db = ExearMemoryDbHelper(this)

        binding.btnMemBack.setOnClickListener { finish() }

        binding.swEnableAiMemory.isChecked = prefs.aiMemoryEnabled
        binding.swEnableAiMemory.setOnCheckedChangeListener { _, isChecked ->
            prefs.aiMemoryEnabled = isChecked
        }

        binding.btnAddAbbr.setOnClickListener {
            val s = binding.etAbbrShortcut.text.toString().trim()
            val e = binding.etAbbrExpansion.text.toString().trim()
            if (s.isEmpty() || e.isEmpty()) {
                Toast.makeText(this, "Completá atajo y frase", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            db.saveAbbreviation(s, e)
            binding.etAbbrShortcut.setText("")
            binding.etAbbrExpansion.setText("")
            refreshAll()
        }

        binding.etSearchWord.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshWords(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.btnExportMem.setOnClickListener {
            val json = db.exportToJson()
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("EXEAR AI Memory", json))
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "EXEAR AI MEMORY Backup")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            Toast.makeText(this, "Memoria copiada al portapapeles", Toast.LENGTH_SHORT).show()
            startActivity(Intent.createChooser(share, "Exportar memoria JSON"))
        }

        binding.btnImportMem.setOnClickListener {
            val input = EditText(this).apply {
                hint = "Pegá acá el JSON de memoria…"
                minLines = 4
            }
            AlertDialog.Builder(this)
                .setTitle("Importar memoria JSON")
                .setView(input)
                .setPositiveButton("Importar") { _, _ ->
                    if (db.importFromJson(input.text.toString().trim())) {
                        refreshAll()
                        Toast.makeText(this, "Memoria importada", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "JSON inválido", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        binding.btnClearMem.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("¿Borrar toda la memoria?")
                .setMessage("Se eliminarán todas las palabras, patrones y abreviaciones aprendidas.")
                .setPositiveButton("Borrar todo") { _, _ ->
                    db.clearAllMemory()
                    refreshAll()
                    Toast.makeText(this, "Memoria borrada", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }

        refreshAll()
    }

    private fun refreshAll() {
        val (w, p, a) = db.getStats()
        binding.tvMemStats.text = "Palabras: $w · Patrones: $p · Abreviaciones: $a"
        refreshAbbreviations()
        refreshWords(binding.etSearchWord.text.toString())
    }

    private fun refreshAbbreviations() {
        val container = binding.abbrListContainer
        container.removeAllViews()
        val list = db.listAbbreviations()
        if (list.isEmpty()) {
            container.addView(makeEmptyLabel("Todavía no agregaste abreviaciones."))
            return
        }
        for (item in list) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 8, 0, 8)
            }
            val tv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "${item.shortcut}  →  ${item.expansion}"
                setTextColor(ContextCompat.getColor(this@MemoryControlActivity, R.color.text_primary))
                textSize = 13f
            }
            val btnDel = TextView(this).apply {
                text = "✕"
                setPadding(20, 6, 10, 6)
                setTextColor(ContextCompat.getColor(this@MemoryControlActivity, R.color.fluent_accent))
                setOnClickListener {
                    db.deleteAbbreviation(item.shortcut)
                    refreshAll()
                }
            }
            row.addView(tv)
            row.addView(btnDel)
            container.addView(row)
        }
    }

    private fun refreshWords(query: String) {
        val container = binding.wordsListContainer
        container.removeAllViews()
        val words = db.searchWords(query, 60)
        if (words.isEmpty()) {
            container.addView(makeEmptyLabel("Sin palabras guardadas aún."))
            return
        }
        for (w in words) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 8, 0, 8)
            }
            val tv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "${w.word}  (×${w.frequency})"
                setTextColor(ContextCompat.getColor(this@MemoryControlActivity, R.color.text_primary))
                textSize = 13f
                setOnClickListener {
                    val edit = EditText(this@MemoryControlActivity).apply { setText(w.word) }
                    AlertDialog.Builder(this@MemoryControlActivity)
                        .setTitle("Editar palabra")
                        .setView(edit)
                        .setPositiveButton("Guardar") { _, _ ->
                            db.updateWord(w.word, edit.text.toString())
                            refreshAll()
                        }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }
            }
            val btnDel = TextView(this).apply {
                text = "✕"
                setPadding(20, 6, 10, 6)
                setTextColor(ContextCompat.getColor(this@MemoryControlActivity, R.color.fluent_accent))
                setOnClickListener {
                    db.deleteWord(w.word)
                    refreshAll()
                }
            }
            row.addView(tv)
            row.addView(btnDel)
            container.addView(row)
        }
    }

    private fun makeEmptyLabel(msg: String): TextView {
        return TextView(this).apply {
            text = msg
            setPadding(0, 8, 0, 4)
            setTextColor(ContextCompat.getColor(this@MemoryControlActivity, R.color.text_secondary))
            textSize = 12.5f
        }
    }
}
