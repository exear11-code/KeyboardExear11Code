package com.exear11code.keyboard.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.min

enum class SoundOption {
    NONE,
    ORIGINAL_VIDEO_AUDIO,
    CUSTOM_LOCAL_AUDIO
}

data class StickerResult(
    val file: File,
    val mimeType: String,
    val description: String
)

object StickerCreatorEngine {

    private const val STICKER_SIZE = 512

    fun createFromPhoto(
        context: Context,
        photoUri: Uri,
        soundOption: SoundOption,
        audioUri: Uri?
    ): StickerResult {
        val outDir = File(context.cacheDir, "stickers").apply { mkdirs() }
        val bmp = loadSquareBitmap(context, photoUri, STICKER_SIZE)
            ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada.")

        if (soundOption != SoundOption.CUSTOM_LOCAL_AUDIO || audioUri == null) {
            val outFile = File(outDir, "exear_sticker_${System.currentTimeMillis()}.webp")
            FileOutputStream(outFile).use { fos ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bmp.compress(format, 88, fos)
            }
            bmp.recycle()
            return StickerResult(
                file = outFile,
                mimeType = "image/webp",
                description = "Sticker WebP 512×512 listo para WhatsApp"
            )
        }

        // Foto + audio local -> MP4 512x512 con sonido
        val outFile = File(outDir, "exear_sound_sticker_${System.currentTimeMillis()}.mp4")
        val videoOnly = File(outDir, "tmp_photo_vid_${System.currentTimeMillis()}.mp4")
        try {
            val audioDurationUs = getMediaDurationUs(context, audioUri).coerceIn(1_500_000L, 12_000_000L)
            encodeBitmapToMp4(bmp, videoOnly, audioDurationUs)
            bmp.recycle()
            muxVideoAndAudio(context, Uri.fromFile(videoOnly), audioUri, outFile, maxDurationUs = 12_000_000L)
        } finally {
            videoOnly.delete()
        }
        return StickerResult(
            file = outFile,
            mimeType = "video/mp4",
            description = "Sticker-clip MP4 512×512 con tu audio local"
        )
    }

    fun createFromVideo(
        context: Context,
        videoUri: Uri,
        soundOption: SoundOption,
        customAudioUri: Uri?
    ): StickerResult {
        val outDir = File(context.cacheDir, "stickers").apply { mkdirs() }
        val outFile = File(outDir, "exear_video_sticker_${System.currentTimeMillis()}.mp4")

        when (soundOption) {
            SoundOption.ORIGINAL_VIDEO_AUDIO -> {
                copyVideoWithOriginalAudio(context, videoUri, outFile, includeAudio = true)
                return StickerResult(
                    file = outFile,
                    mimeType = "video/mp4",
                    description = "Video-sticker con sonido original"
                )
            }
            SoundOption.CUSTOM_LOCAL_AUDIO -> {
                if (customAudioUri == null) {
                    throw IllegalArgumentException("Elegí un archivo de audio local para reemplazar el sonido.")
                }
                muxVideoAndAudio(context, videoUri, customAudioUri, outFile, maxDurationUs = 15_000_000L)
                return StickerResult(
                    file = outFile,
                    mimeType = "video/mp4",
                    description = "Video-sticker con audio local reemplazado"
                )
            }
            SoundOption.NONE -> {
                copyVideoWithOriginalAudio(context, videoUri, outFile, includeAudio = false)
                return StickerResult(
                    file = outFile,
                    mimeType = "video/mp4",
                    description = "Video-sticker sin sonido"
                )
            }
        }
    }

    private fun loadSquareBitmap(context: Context, uri: Uri, size: Int): Bitmap? {
        val original = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return null

        val minDim = min(original.width, original.height)
        val x = (original.width - minDim) / 2
        val y = (original.height - minDim) / 2
        val cropped = Bitmap.createBitmap(original, x, y, minDim, minDim)
        if (cropped !== original) original.recycle()
        val scaled = Bitmap.createScaledBitmap(cropped, size, size, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun getMediaDurationUs(context: Context, uri: Uri): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val ms = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 4000L
            ms * 1000L
        } catch (_: Exception) {
            4_000_000L
        } finally {
            mmr.release()
        }
    }

    private fun copyVideoWithOriginalAudio(
        context: Context,
        videoUri: Uri,
        outFile: File,
        includeAudio: Boolean
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, videoUri, null)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackMap = HashMap<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("video/") || (includeAudio && mime.startsWith("audio/"))) {
                extractor.selectTrack(i)
                trackMap[i] = muxer.addTrack(fmt)
            }
        }
        if (trackMap.isEmpty()) {
            extractor.release()
            muxer.release()
            throw IllegalStateException("El video no contiene pistas compatibles.")
        }
        muxer.start()
        val buffer = ByteBuffer.allocate(512 * 1024)
        val info = MediaCodec.BufferInfo()
        val maxUs = 15_000_000L
        while (true) {
            val trackIdx = extractor.sampleTrackIndex
            if (trackIdx < 0) break
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            val pts = extractor.sampleTime
            if (pts > maxUs) break
            val muxTrack = trackMap[trackIdx]
            if (muxTrack != null) {
                info.offset = 0
                info.size = size
                info.presentationTimeUs = pts
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(muxTrack, buffer, info)
            }
            extractor.advance()
        }
        muxer.stop()
        muxer.release()
        extractor.release()
    }

    private fun muxVideoAndAudio(
        context: Context,
        videoUri: Uri,
        audioUri: Uri,
        outFile: File,
        maxDurationUs: Long
    ) {
        val vExt = MediaExtractor()
        vExt.setDataSource(context, videoUri, null)
        var vTrack = -1
        var vFmt: MediaFormat? = null
        for (i in 0 until vExt.trackCount) {
            val fmt = vExt.getTrackFormat(i)
            if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                vTrack = i
                vFmt = fmt
                break
            }
        }
        if (vTrack < 0 || vFmt == null) {
            vExt.release()
            throw IllegalStateException("No se encontró pista de video.")
        }

        val aExt = MediaExtractor()
        aExt.setDataSource(context, audioUri, null)
        var aTrack = -1
        var aFmt: MediaFormat? = null
        for (i in 0 until aExt.trackCount) {
            val fmt = aExt.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/mp4a") || mime == "audio/aac") {
                aTrack = i
                aFmt = fmt
                break
            }
        }
        if (aTrack < 0) {
            for (i in 0 until aExt.trackCount) {
                val fmt = aExt.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    aTrack = i
                    aFmt = fmt
                    break
                }
            }
        }
        if (aTrack < 0 || aFmt == null) {
            vExt.release()
            aExt.release()
            throw IllegalStateException("No se encontró pista de audio compatible (probá con .m4a o .aac).")
        }

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        vExt.selectTrack(vTrack)
        aExt.selectTrack(aTrack)
        val outV = muxer.addTrack(vFmt)
        val outA = try {
            muxer.addTrack(aFmt)
        } catch (e: Exception) {
            vExt.release()
            aExt.release()
            muxer.release()
            throw IllegalStateException("El formato de audio no es compatible con MP4 (usá .m4a / .aac): ${e.message}")
        }

        muxer.start()
        val buf = ByteBuffer.allocate(512 * 1024)
        val info = MediaCodec.BufferInfo()
        var videoEndUs = 0L

        while (true) {
            val sz = vExt.readSampleData(buf, 0)
            if (sz < 0) break
            val pts = vExt.sampleTime
            if (pts > maxDurationUs) break
            info.offset = 0
            info.size = sz
            info.presentationTimeUs = pts
            info.flags = vExt.sampleFlags
            muxer.writeSampleData(outV, buf, info)
            videoEndUs = pts
            vExt.advance()
        }

        val audioLimitUs = if (videoEndUs > 500_000L) videoEndUs else maxDurationUs
        while (true) {
            val sz = aExt.readSampleData(buf, 0)
            if (sz < 0) break
            val pts = aExt.sampleTime
            if (pts > audioLimitUs) break
            info.offset = 0
            info.size = sz
            info.presentationTimeUs = pts
            info.flags = aExt.sampleFlags
            muxer.writeSampleData(outA, buf, info)
            aExt.advance()
        }

        muxer.stop()
        muxer.release()
        vExt.release()
        aExt.release()
    }

    private fun encodeBitmapToMp4(bmp: Bitmap, outFile: File, durationUs: Long) {
        val fps = 10
        val totalFrames = ((durationUs / 1_000_000.0) * fps).toInt().coerceIn(15, 120)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, STICKER_SIZE, STICKER_SIZE).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 900_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = codec.createInputSurface()
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackIndexRef = intArrayOf(-1)
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        for (frameIdx in 0 until totalFrames) {
            val canvas: Canvas = inputSurface.lockCanvas(null)
            try {
                canvas.drawBitmap(bmp, 0f, 0f, null)
            } finally {
                inputSurface.unlockCanvasAndPost(canvas)
            }
            drainEncoder(codec, muxer, bufferInfo, endOfStream = false, trackIndexRef = trackIndexRef) {
                muxerStarted = true
            }
        }
        codec.signalEndOfInputStream()
        drainEncoder(codec, muxer, bufferInfo, endOfStream = true, trackIndexRef = trackIndexRef) {
            muxerStarted = true
        }

        codec.stop()
        codec.release()
        inputSurface.release()
        if (muxerStarted) muxer.stop()
        muxer.release()
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexRef: IntArray,
        onStarted: () -> Unit
    ) {
        while (true) {
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (trackIndexRef[0] < 0) {
                    trackIndexRef[0] = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    onStarted()
                }
            } else if (outIdx >= 0) {
                val encodedData = codec.getOutputBuffer(outIdx) ?: continue
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                    bufferInfo.size = 0
                }
                if (bufferInfo.size > 0 && trackIndexRef[0] >= 0) {
                    encodedData.position(bufferInfo.offset)
                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                    muxer.writeSampleData(trackIndexRef[0], encodedData, bufferInfo)
                }
                codec.releaseOutputBuffer(outIdx, false)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
    }
}
