package com.ab.editor.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import com.ab.editor.model.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * AB Editor — Mode 2: AI Ultra on-device Real-ESRGAN pipeline.
 *
 * Single frame:
 *   extract frame -> downscale (~480px long side) -> Real-ESRGAN 4x -> Bitmap
 *
 * Full video (<= 10 seconds, 12 fps):
 *   MediaMetadataRetriever -> downscale ~480px long side -> Real-ESRGAN 4x per frame
 *   -> MediaCodec H.264 input Surface via EGL14 -> exact PTS (frame_index / fps)
 *   -> mux ORIGINAL audio track with MediaMuxer
 *   -> feed result into Media3 Transformer (Fast HDR + overlays -> 1080p MP4).
 */
class AiUltraPipeline(
    private val context: Context,
    private val engine: EsrganEngine
) {

    suspend fun enhanceSingleFrame(
        videoUri: Uri,
        timestampMs: Long,
        onTileProgress: (done: Int, total: Int) -> Unit
    ): Result<Pair<Bitmap, Bitmap>> = withContext(Dispatchers.IO) {
        var rawFrame: Bitmap? = null
        var scaledInput: Bitmap? = null
        try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, videoUri)
                rawFrame = retriever.getFrameAtTime(
                    timestampMs.coerceAtLeast(0L) * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                retriever.release()
            }

            val source = rawFrame ?: return@withContext Result.failure(
                IllegalStateException("Could not decode the current video frame.")
            )

            scaledInput = downscaleToLongSide(source, AI_INPUT_LONG_SIDE_PX)
            if (scaledInput !== source) {
                rawFrame = null
                source.recycle()
            }

            val upscaleResult = engine.upscale4x(scaledInput) { done, total ->
                onTileProgress(done, total)
            }

            upscaleResult.map { enhanced ->
                val origForCompare = Bitmap.createScaledBitmap(
                    scaledInput,
                    enhanced.width,
                    enhanced.height,
                    true
                )
                scaledInput.recycle()
                origForCompare to enhanced
            }.onFailure {
                scaledInput.recycle()
            }
        } catch (e: CancellationException) {
            rawFrame?.recycle()
            scaledInput?.recycle()
            throw e
        } catch (e: Exception) {
            rawFrame?.recycle()
            scaledInput?.recycle()
            Result.failure(e)
        }
    }

    /**
     * Generates an AI-upscaled H.264 intermediate MP4 with original audio muxed in.
     * Caller then passes the returned [File] to [VideoExportManager] for Fast HDR + overlays.
     */
    suspend fun buildUpscaledIntermediateVideo(
        videoInfo: VideoInfo,
        onFrameProgress: (current: Int, total: Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!videoInfo.isEligibleForAiVideo) {
            return@withContext Result.failure(
                IllegalArgumentException("AI Ultra video supports clips up to 10 seconds (this video is ${videoInfo.durationMs / 1000}s).")
            )
        }

        val tempDir = File(context.cacheDir, "ai_ultra").apply { mkdirs() }
        val videoOnlyFile = File(tempDir, "ai_video_only_${System.currentTimeMillis()}.mp4")
        val muxedOutputFile = File(tempDir, "ai_muxed_${System.currentTimeMillis()}.mp4")

        val durationMs = videoInfo.durationMs.coerceIn(100L, 10_000L)
        val totalFrames = ((durationMs / 1000.0) * AI_FPS).roundToInt().coerceAtLeast(1)

        val retriever = MediaMetadataRetriever()
        var encoder: MediaCodec? = null
        var inputSurface: Surface? = null
        var eglHelper: EglBitmapRenderer? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            retriever.setDataSource(context, videoInfo.uri)

            // Probe first frame to establish exact even encoder output size
            val firstRaw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext Result.failure(IllegalStateException("Could not decode first frame from video."))

            val firstScaled = downscaleToLongSide(firstRaw, AI_INPUT_LONG_SIDE_PX)
            if (firstScaled !== firstRaw) firstRaw.recycle()

            val outW = even(firstScaled.width * EsrganEngine.SCALE)
            val outH = even(firstScaled.height * EsrganEngine.SCALE)
            firstScaled.recycle()

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 14_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, AI_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            eglHelper = EglBitmapRenderer(inputSurface, outW, outH)
            muxer = MediaMuxer(videoOnlyFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            for (frameIndex in 0 until totalFrames) {
                coroutineContext.ensureActive()
                onFrameProgress(frameIndex + 1, totalFrames)

                val timeUs = (frameIndex.toLong() * 1_000_000L) / AI_FPS.toLong()
                var rawFrame: Bitmap? = null
                var downscaled: Bitmap? = null
                var upscaled: Bitmap? = null

                try {
                    rawFrame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: continue

                    downscaled = downscaleToLongSide(rawFrame, AI_INPUT_LONG_SIDE_PX)
                    if (downscaled !== rawFrame) {
                        rawFrame.recycle()
                        rawFrame = null
                    }

                    val upscaleRes = engine.upscale4x(downscaled)
                    downscaled.recycle()
                    downscaled = null

                    if (upscaleRes.isFailure) {
                        throw upscaleRes.exceptionOrNull()
                            ?: IllegalStateException("Real-ESRGAN upscale failed at frame ${frameIndex + 1}")
                    }

                    upscaled = upscaleRes.getOrThrow()
                    val frameForEncoder = if (upscaled.width != outW || upscaled.height != outH) {
                        val resized = Bitmap.createScaledBitmap(upscaled, outW, outH, true)
                        upscaled.recycle()
                        upscaled = resized
                        resized
                    } else {
                        upscaled
                    }

                    // Render upscaled frame onto MediaCodec Surface with exact PTS = frame_index / fps
                    val ptsNanos = (frameIndex.toLong() * 1_000_000_000L) / AI_FPS.toLong()
                    eglHelper.drawBitmap(frameForEncoder, ptsNanos)

                    // Drain available encoded packets immediately
                    val result = drainEncoder(
                        encoder = encoder,
                        muxer = muxer,
                        bufferInfo = bufferInfo,
                        trackIndex = videoTrackIndex,
                        muxerStarted = muxerStarted,
                        endOfStream = false
                    )
                    videoTrackIndex = result.first
                    muxerStarted = result.second
                } finally {
                    rawFrame?.recycle()
                    downscaled?.recycle()
                    upscaled?.recycle()
                }
            }

            // Signal EOS and flush remaining encoded H.264 packets
            encoder.signalEndOfInputStream()
            val finalDrain = drainEncoder(
                encoder = encoder,
                muxer = muxer,
                bufferInfo = bufferInfo,
                trackIndex = videoTrackIndex,
                muxerStarted = muxerStarted,
                endOfStream = true
            )
            videoTrackIndex = finalDrain.first
            muxerStarted = finalDrain.second

            eglHelper.release()
            eglHelper = null
            encoder.stop()
            encoder.release()
            encoder = null
            inputSurface.release()
            inputSurface = null

            if (muxerStarted) {
                muxer.stop()
                muxerStarted = false
            }
            muxer.release()
            muxer = null

            // Mux original audio track (if present) into final intermediate MP4
            if (videoInfo.hasAudio) {
                muxWithOriginalAudio(videoOnlyFile, videoInfo.uri, muxedOutputFile)
                videoOnlyFile.delete()
                Result.success(muxedOutputFile)
            } else {
                videoOnlyFile.renameTo(muxedOutputFile)
                Result.success(muxedOutputFile)
            }
        } catch (e: CancellationException) {
            engine.requestCancel()
            videoOnlyFile.delete()
            muxedOutputFile.delete()
            throw e
        } catch (e: Exception) {
            videoOnlyFile.delete()
            muxedOutputFile.delete()
            Result.failure(e)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try { eglHelper?.release() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        trackIndex: Int,
        muxerStarted: Boolean,
        endOfStream: Boolean
    ): Pair<Int, Boolean> {
        var currentTrack = trackIndex
        var started = muxerStarted
        while (true) {
            val outIndex = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (started) error("Encoder output format changed twice")
                    currentTrack = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    started = true
                }
                outIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outIndex)
                    if (encodedData != null && bufferInfo.size > 0 && started &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(currentTrack, encodedData, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
        return currentTrack to started
    }

    private fun muxWithOriginalAudio(videoOnlyFile: File, originalUri: Uri, outputFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var started = false
        try {
            videoExtractor.setDataSource(videoOnlyFile.absolutePath)
            audioExtractor.setDataSource(context, originalUri, null)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val srcVideoTrack = findTrackByPrefix(videoExtractor, "video/")
            val srcAudioTrack = findTrackByPrefix(audioExtractor, "audio/")

            if (srcVideoTrack < 0) error("Encoded AI video track missing.")

            videoExtractor.selectTrack(srcVideoTrack)
            val dstVideoTrack = muxer.addTrack(videoExtractor.getTrackFormat(srcVideoTrack))

            val dstAudioTrack = if (srcAudioTrack >= 0) {
                audioExtractor.selectTrack(srcAudioTrack)
                muxer.addTrack(audioExtractor.getTrackFormat(srcAudioTrack))
            } else {
                -1
            }

            muxer.start()
            started = true

            val buffer = ByteBuffer.allocateDirect(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var maxVideoPtsUs = 0L

            while (true) {
                info.offset = 0
                info.size = videoExtractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                maxVideoPtsUs = max(maxVideoPtsUs, info.presentationTimeUs)
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(dstVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            if (dstAudioTrack >= 0) {
                while (true) {
                    info.offset = 0
                    info.size = audioExtractor.readSampleData(buffer, 0)
                    if (info.size < 0) break
                    val pts = audioExtractor.sampleTime
                    if (pts > maxVideoPtsUs + 200_000L) break
                    info.presentationTimeUs = pts.coerceAtLeast(0L)
                    info.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(dstAudioTrack, buffer, info)
                    audioExtractor.advance()
                }
            }
        } finally {
            try { videoExtractor.release() } catch (_: Exception) {}
            try { audioExtractor.release() } catch (_: Exception) {}
            try { if (started) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun findTrackByPrefix(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun downscaleToLongSide(src: Bitmap, longSideMax: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longSide = max(w, h)
        if (longSide <= longSideMax) {
            val evenW = even(w)
            val evenH = even(h)
            if (evenW == w && evenH == h) return src
            return Bitmap.createScaledBitmap(src, evenW, evenH, true)
        }
        val scale = longSideMax.toFloat() / longSide.toFloat()
        val newW = even((w * scale).roundToInt().coerceAtLeast(16))
        val newH = even((h * scale).roundToInt().coerceAtLeast(16))
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }

    private fun even(value: Int): Int = ((value + 1) / 2) * 2

    companion object {
        const val AI_FPS = 12
        const val AI_INPUT_LONG_SIDE_PX = 480
    }
}

/**
 * Minimal EGL14 + GLES20 renderer that draws an ARGB_8888 Bitmap onto a
 * MediaCodec input Surface with exact nanosecond presentation timestamps.
 */
private class EglBitmapRenderer(
    surface: Surface,
    private val width: Int,
    private val height: Int
) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var textureId = 0
    private val vertexBuffer: FloatBuffer
    private val texCoordBuffer: FloatBuffer

    init {
        val vertices = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )
        val texCoords = floatArrayOf(
            0f, 1f,
            1f, 1f,
            0f, 0f,
            1f, 0f
        )
        vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(vertices)
                position(0)
            }
        texCoordBuffer = ByteBuffer.allocateDirect(texCoords.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(texCoords)
                position(0)
            }

        initEgl(surface)
        initGl()
    }

    private fun initEgl(surface: Surface) {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "Unable to initialize EGL14" }

        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGLExt.EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, numConfigs, 0)
        val config = configs[0] ?: error("No suitable EGL config for MediaCodec surface")

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            "eglMakeCurrent failed"
        }
    }

    private fun initGl() {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, """
            attribute vec2 aPos;
            attribute vec2 aTex;
            varying vec2 vTex;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vTex = aTex;
            }
        """)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, """
            precision mediump float;
            uniform sampler2D uTex;
            varying vec2 vTex;
            void main() {
                gl_FragColor = texture2D(uTex, vTex);
            }
        """)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        textureId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    fun drawBitmap(bitmap: Bitmap, ptsNanos: Long) {
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)

        val posLoc = GLES20.glGetAttribLocation(program, "aPos")
        val texLoc = GLES20.glGetAttribLocation(program, "aTex")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        GLES20.glEnableVertexAttribArray(texLoc)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, ptsNanos)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            if (program != 0) GLES20.glDeleteProgram(program)
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }
}
