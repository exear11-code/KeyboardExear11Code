package com.exear11code.keyboard.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.exear11code.keyboard.R
import com.exear11code.keyboard.databinding.ActivityStickerStudioBinding
import com.exear11code.keyboard.tools.SoundOption
import com.exear11code.keyboard.tools.StickerCreatorEngine
import java.util.concurrent.Executors

class StickerAudioStudioActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStickerStudioBinding
    private val executor = Executors.newSingleThreadExecutor()

    private var selectedMediaUri: Uri? = null
    private var isVideoMedia: Boolean = false
    private var selectedAudioUri: Uri? = null

    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        selectedMediaUri = uri
        isVideoMedia = false
        binding.tvSelectedMediaStatus.text = "📷 Foto seleccionada"
        showPhotoPreview(uri)
    }

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        selectedMediaUri = uri
        isVideoMedia = true
        binding.tvSelectedMediaStatus.text = "🎬 Video seleccionado"
        showVideoPreview(uri)
    }

    private val pickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        selectedAudioUri = uri
        binding.rbSoundCustom.isChecked = true
        binding.tvSelectedAudioStatus.text = "🎵 Audio local seleccionado"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStickerStudioBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnStickerBack.setOnClickListener { finish() }
        binding.btnPickStickerPhoto.setOnClickListener { pickPhotoLauncher.launch(arrayOf("image/*")) }
        binding.btnPickStickerVideo.setOnClickListener { pickVideoLauncher.launch(arrayOf("video/*")) }
        binding.btnPickStickerAudio.setOnClickListener { pickAudioLauncher.launch(arrayOf("audio/*")) }
        binding.btnGenerateAndSendWhatsApp.setOnClickListener { generateAndShare() }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun showPhotoPreview(uri: Uri) {
        try {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp != null) {
                binding.ivStickerPreview.setImageBitmap(bmp)
                binding.ivStickerPreview.visibility = View.VISIBLE
            }
        } catch (_: Exception) {
            binding.ivStickerPreview.visibility = View.GONE
        }
    }

    private fun showVideoPreview(uri: Uri) {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(this, uri)
            val frame = mmr.getFrameAtTime(0)
            if (frame != null) {
                binding.ivStickerPreview.setImageBitmap(frame)
                binding.ivStickerPreview.visibility = View.VISIBLE
            }
        } catch (_: Exception) {
            binding.ivStickerPreview.visibility = View.GONE
        } finally {
            mmr.release()
        }
    }

    private fun generateAndShare() {
        val media = selectedMediaUri
        if (media == null) {
            Toast.makeText(this, "Primero elegí una foto o un video local.", Toast.LENGTH_SHORT).show()
            return
        }

        val soundOpt = when (binding.rgStickerSound.checkedRadioButtonId) {
            R.id.rbSoundCustom -> SoundOption.CUSTOM_LOCAL_AUDIO
            R.id.rbSoundNone -> SoundOption.NONE
            else -> SoundOption.ORIGINAL_VIDEO_AUDIO
        }

        if (soundOpt == SoundOption.CUSTOM_LOCAL_AUDIO && selectedAudioUri == null) {
            Toast.makeText(this, "Elegí un audio local para agregarlo o reemplazar el sonido.", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnGenerateAndSendWhatsApp.isEnabled = false
        binding.tvStickerProgress.visibility = View.VISIBLE
        binding.tvStickerProgress.text = "Procesando sticker/clip…"

        executor.execute {
            try {
                val res = if (isVideoMedia) {
                    StickerCreatorEngine.createFromVideo(this, media, soundOpt, selectedAudioUri)
                } else {
                    StickerCreatorEngine.createFromPhoto(this, media, soundOpt, selectedAudioUri)
                }
                val shareUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", res.file)
                runOnUiThread {
                    binding.btnGenerateAndSendWhatsApp.isEnabled = true
                    binding.tvStickerProgress.text = "✅ ${res.description}"
                    launchWhatsAppShare(shareUri, res.mimeType)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    binding.btnGenerateAndSendWhatsApp.isEnabled = true
                    binding.tvStickerProgress.text = "❌ Error: ${e.message}"
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun launchWhatsAppShare(uri: Uri, mimeType: String) {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage("com.whatsapp")
        }
        try {
            startActivity(waIntent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(fallback, "Enviar sticker a WhatsApp"))
        }
    }
}
