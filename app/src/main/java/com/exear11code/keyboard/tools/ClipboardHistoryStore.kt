package com.exear11code.keyboard.tools

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

class ClipboardHistoryStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun addClip(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || clean.length > 1000) return
        val list = getClips().toMutableList()
        list.remove(clean)
        list.add(0, clean)
        val arr = JSONArray(list.take(MAX_ITEMS))
        prefs.edit().putString(KEY_CLIPS, arr.toString()).apply()
    }

    fun getClips(): List<String> {
        val raw = prefs.getString(KEY_CLIPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveImageFromUri(uri: Uri): String? {
        return try {
            val dir = File(context.cacheDir, "clipboard_images").apply { mkdirs() }
            val outFile = File(dir, "clip_${System.currentTimeMillis()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (outFile.length() == 0L) {
                outFile.delete()
                return null
            }
            addImageClip(outFile.absolutePath)
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun addImageClip(path: String) {
        val list = getImageClips().toMutableList()
        list.remove(path)
        list.add(0, path)
        val kept = list.take(MAX_IMAGES)
        val arr = JSONArray(kept)
        prefs.edit().putString(KEY_IMAGE_CLIPS, arr.toString()).apply()
    }

    fun getImageClips(): List<String> {
        val raw = prefs.getString(KEY_IMAGE_CLIPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length())
                .map { arr.getString(it) }
                .filter { File(it).exists() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_CLIPS).remove(KEY_IMAGE_CLIPS).apply()
    }

    companion object {
        private const val PREFS_NAME = "exear_clipboard_history"
        private const val KEY_CLIPS = "clips_json"
        private const val KEY_IMAGE_CLIPS = "image_clips_json"
        private const val MAX_ITEMS = 15
        private const val MAX_IMAGES = 10
    }
}
