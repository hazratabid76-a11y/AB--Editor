package com.ab.editor.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.ab.editor.model.ExportResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Exports MP4 (H.264) videos using Media3 Transformer with the exact same
 * FastHdrEffect GLSL shader and composite BitmapOverlay used in preview.
 * Saves videos to Movies/AB Editor and test frames to Pictures/AB Editor
 * via MediaStore with zero broad storage permissions.
 */
@OptIn(UnstableApi::class)
class VideoExportManager(private val context: Context) {

    @Volatile
    private var activeTransformer: Transformer? = null

    fun cancelExport() {
        val transformer = activeTransformer
        activeTransformer = null
        transformer?.cancel()
    }

    suspend fun exportVideo(
        inputUri: Uri,
        resolution: ExportResolution,
        outputWidth: Int,
        outputHeight: Int,
        hdrStrength: Float,
        overlayBitmap: Bitmap?,
        preserveAudio: Boolean,
        onProgress: (percent: Int) -> Unit
    ): Result<ExportedVideoResult> = withContext(Dispatchers.Main) {
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempOutFile = File(cacheDir, "ab_editor_${System.currentTimeMillis()}.mp4")

        try {
            val videoEffects = mutableListOf<Effect>(
                // Always handle portrait, landscape, and rotated videos accurately
                Presentation.createForWidthAndHeight(
                    outputWidth.coerceAtLeast(16),
                    outputHeight.coerceAtLeast(16),
                    Presentation.LAYOUT_SCALE_TO_FIT
                ),
                // Apply the exact same Fast HDR GLSL shader used in preview (full frame)
                FastHdrEffect(
                    params = FastHdrParams(strength = hdrStrength, splitPosition = -1.0f),
                    forceFullFrame = true
                )
            )

            // Composite text/logo bitmap overlay matching preview
            if (overlayBitmap != null && !overlayBitmap.isRecycled) {
                videoEffects.add(OverlayRenderer.createMedia3OverlayEffect(overlayBitmap))
            }

            val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
                .setRemoveAudio(!preserveAudio)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val exportResult = suspendCancellableCoroutine<ExportResult> { cont ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, result: ExportResult) {
                            activeTransformer = null
                            if (cont.isActive) {
                                cont.resume(result)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            result: ExportResult,
                            exception: ExportException
                        ) {
                            activeTransformer = null
                            if (cont.isActive) {
                                cont.resumeWithException(exception)
                            }
                        }
                    })
                    .build()

                activeTransformer = transformer
                cont.invokeOnCancellation {
                    activeTransformer = null
                    transformer.cancel()
                }

                transformer.start(editedMediaItem, tempOutFile.absolutePath)
            }

            if (!tempOutFile.exists() || tempOutFile.length() == 0L) {
                return@withContext Result.failure(
                    IllegalStateException("Export produced an empty file. Please try 720p or another video.")
                )
            }

            onProgress(100)

            val savedUri = withContext(Dispatchers.IO) {
                saveVideoToMediaStore(tempOutFile, resolution)
            }

            val fileSize = tempOutFile.length()
            val outW = if (exportResult.width > 0) exportResult.width else resolution.shortSidePx
            val outH = if (exportResult.height > 0) exportResult.height else resolution.shortSidePx
            tempOutFile.delete()

            Result.success(
                ExportedVideoResult(
                    uri = savedUri,
                    displayPath = "Movies/AB Editor",
                    width = outW,
                    height = outH,
                    fileSizeBytes = fileSize
                )
            )
        } catch (e: Exception) {
            tempOutFile.delete()
            Result.failure(e)
        }
    }

    /**
     * Poll Media3 Transformer progress while export is running on the Main thread.
     */
    suspend fun pollProgressLoop(
        isActiveFlag: () -> Boolean,
        onProgress: (Int) -> Unit
    ) {
        val holder = ProgressHolder()
        while (isActiveFlag()) {
            withContext(Dispatchers.Main) {
                val transformer = activeTransformer
                if (transformer != null) {
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(holder.progress.coerceIn(0, 99))
                    }
                }
            }
            delay(150L)
        }
    }

    suspend fun saveBitmapToPictures(bitmap: Bitmap): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "AB_Editor_AI_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/AB Editor"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore entry in Pictures/AB Editor.")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("Failed to encode PNG image.")
                    }
                } ?: error("Failed to open image output stream.")

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
    }

    private fun saveVideoToMediaStore(sourceFile: File, resolution: ExportResolution): Uri {
        val fileName = "AB_Editor_${resolution.shortSidePx}p_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/AB Editor"
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore entry in Movies/AB Editor.")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("Could not write exported video to gallery.")

            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}

data class ExportedVideoResult(
    val uri: Uri,
    val displayPath: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long
)
