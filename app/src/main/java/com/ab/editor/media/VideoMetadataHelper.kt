package com.ab.editor.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.ab.editor.model.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoMetadataHelper {

    suspend fun inspectVideo(context: Context, uri: Uri): Result<VideoInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                    )?.toIntOrNull() ?: 0
                    val height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                    )?.toIntOrNull() ?: 0
                    val rotation = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
                    )?.toIntOrNull() ?: 0
                    val durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0L
                    val hasAudioStr = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
                    )
                    val hasAudio = hasAudioStr.equals("yes", ignoreCase = true)

                    if (width <= 0 || height <= 0) {
                        error("Unable to read video dimensions. Please choose a valid MP4/MOV video.")
                    }

                    val frameRate = extractFrameRate(context, uri) ?: 30f
                    val (displayName, sizeBytes) = queryFileDetails(context, uri)

                    VideoInfo(
                        uri = uri,
                        displayName = displayName,
                        rawWidth = width,
                        rawHeight = height,
                        rotationDegrees = ((rotation % 360) + 360) % 360,
                        durationMs = durationMs,
                        frameRate = frameRate,
                        hasAudio = hasAudio,
                        fileSizeBytes = sizeBytes
                    )
                } finally {
                    retriever.release()
                }
            }
        }

    private fun extractFrameRate(context: Context, uri: Uri): Float? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        return format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                    }
                    break
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun queryFileDetails(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Selected Video"
        var size = 0L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }
}
