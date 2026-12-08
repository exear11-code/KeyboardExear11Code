package com.exear11code.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.exear11code.keyboard.backup.BackupOptions
import com.exear11code.keyboard.backup.ExearBackupManager
import com.exear11code.keyboard.databinding.ActivityBackupBinding

class BackupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBackupBinding

    private val pickBackupFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }.orEmpty()
            if (text.isBlank()) {
                Toast.makeText(this, "El archivo seleccionado está vacío.", Toast.LENGTH_SHORT).show()
            } else {
                binding.etRestorePayload.setText(text)
                Toast.makeText(this, "Archivo cargado. Ingresá la contraseña y tocá Restaurar.", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo leer el archivo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBackupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBackupBack.setOnClickListener { finish() }

        binding.btnCreateBackup.setOnClickListener { handleCreateBackup() }
        binding.btnPickBackupFile.setOnClickListener {
            pickBackupFileLauncher.launch(arrayOf("*/*"))
        }
        binding.btnRestoreBackup.setOnClickListener { handleRestoreBackup() }
    }

    private fun handleCreateBackup() {
        val options = BackupOptions(
            includePreferences = binding.cbBackupPrefs.isChecked,
            includeTheme = binding.cbBackupTheme.isChecked,
            includePersonalities = binding.cbBackupPersonalities.isChecked,
            includeAiMemory = binding.cbBackupMemory.isChecked
        )
        if (!options.includePreferences && !options.includeTheme &&
            !options.includePersonalities && !options.includeAiMemory
        ) {
            Toast.makeText(this, "Seleccioná al menos un bloque para respaldar.", Toast.LENGTH_SHORT).show()
            return
        }

        val password = binding.etBackupPassword.text?.toString().orEmpty()
        if (password.length < 4) {
            Toast.makeText(this, "Ingresá una contraseña de al menos 4 caracteres.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val encryptedJson = ExearBackupManager.createEncryptedBackup(this, password, options)
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("EXEAR Backup Cifrado", encryptedJson))

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "KeyboardExear11Code-Backup.exearbak")
                putExtra(Intent.EXTRA_TEXT, encryptedJson)
            }
            startActivity(Intent.createChooser(shareIntent, "Guardar o compartir respaldo cifrado"))
            Toast.makeText(this, "Respaldo cifrado generado y copiado al portapapeles.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error al crear respaldo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleRestoreBackup() {
        val raw = binding.etRestorePayload.text?.toString().orEmpty().trim()
        val password = binding.etRestorePassword.text?.toString().orEmpty()

        if (raw.isEmpty()) {
            Toast.makeText(this, "Pegá el texto del respaldo o abrí un archivo primero.", Toast.LENGTH_SHORT).show()
            return
        }
        if (password.isEmpty()) {
            Toast.makeText(this, "Ingresá la contraseña del respaldo.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val restoredSummary = ExearBackupManager.restoreEncryptedBackup(this, raw, password)
            binding.etRestorePassword.setText("")
            AlertDialog.Builder(this)
                .setTitle("Respaldo restaurado")
                .setMessage("Se restauraron correctamente los siguientes módulos:\n\n• $restoredSummary")
                .setPositiveButton("Aceptar", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "No se pudo descifrar el respaldo. Verificá la contraseña o el contenido.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
