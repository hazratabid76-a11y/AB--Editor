package com.ab.editor.media

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.graphics.Bitmap
import com.ab.editor.model.EsrganAvailability

/**
 * Callback invoked from native C++ JNI on every completed 128px Real-ESRGAN tile.
 */
fun interface EsrganTileProgressListener {
    fun onTileProgress(done: Int, total: Int)
}

/**
 * Kotlin JNI bridge to libabesrgan.so (ncnn Vulkan + Real-ESRGAN x4).
 * Always fails gracefully without crashing when the native library,
 * model files, or Vulkan hardware are unavailable.
 */
class EsrganEngine(private val context: Context) {

    @Volatile
    private var nativeLoaded: Boolean = false

    @Volatile
    private var initialized: Boolean = false

    init {
        nativeLoaded = try {
            System.loadLibrary("abesrgan")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun checkAvailability(): EsrganAvailability {
        val hasParam = assetExists(MODEL_PARAM_PATH)
        val hasBin = assetExists(MODEL_BIN_PATH)

        if (!nativeLoaded) {
            val detail = buildString {
                append("This build does not include the native arm64-v8a ncnn library (libabesrgan.so).")
                if (!hasParam || !hasBin) {
                    append(" Real-ESRGAN model files (x4.param / x4.bin) are also not bundled in this build.")
                }
                append(" Build via the included GitHub Actions workflow to enable on-device AI Ultra.")
            }
            return EsrganAvailability.Unavailable(
                reason = "AI Ultra native engine not bundled",
                detail = detail
            )
        }

        if (!hasParam || !hasBin) {
            return EsrganAvailability.Unavailable(
                reason = "Real-ESRGAN model files missing",
                detail = "Expected assets/models-Real-ESRGAN/x4.param and x4.bin. Fast HDR mode remains fully available."
            )
        }

        val initCode = ensureInitialized()
        if (initCode != ERR_OK) {
            return EsrganAvailability.Unavailable(
                reason = errorCodeToMessage(initCode),
                detail = "Error code: $initCode. Fast HDR mode remains fully available."
            )
        }

        return if (nativeIsUsingVulkan()) {
            EsrganAvailability.AvailableVulkan(nativeGetDeviceName())
        } else {
            EsrganAvailability.AvailableCpuSlow
        }
    }

    fun hasVulkanFeature(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
    }

    fun ensureInitialized(): Int {
        if (!nativeLoaded) return ERR_LIB_MISSING
        if (initialized) return ERR_OK
        val code = nativeInit(context.assets)
        if (code == ERR_OK) {
            initialized = true
        }
        return code
    }

    fun isUsingVulkan(): Boolean {
        return nativeLoaded && initialized && nativeIsUsingVulkan()
    }

    fun requestCancel() {
        if (nativeLoaded) {
            nativeRequestCancel()
        }
    }

    /**
     * Upscales [srcBitmap] by 4x into a new ARGB_8888 [Bitmap] using 128px tiles with 12px padding.
     */
    fun upscale4x(
        srcBitmap: Bitmap,
        progressListener: EsrganTileProgressListener? = null
    ): Result<Bitmap> {
        if (!nativeLoaded) {
            return Result.failure(IllegalStateException("Native AI Ultra library (libabesrgan.so) is not available in this build."))
        }

        val initCode = ensureInitialized()
        if (initCode != ERR_OK) {
            return Result.failure(IllegalStateException(errorCodeToMessage(initCode)))
        }

        val argbSrc = if (srcBitmap.config == Bitmap.Config.ARGB_8888) {
            srcBitmap
        } else {
            srcBitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

        val outW = argbSrc.width * SCALE
        val outH = argbSrc.height * SCALE
        val dstBitmap = try {
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        } catch (oom: OutOfMemoryError) {
            if (argbSrc !== srcBitmap) argbSrc.recycle()
            return Result.failure(RuntimeException("Not enough memory to allocate ${outW}x${outH} frame.", oom))
        }

        val code = nativeUpscaleBitmap(argbSrc, dstBitmap, progressListener)
        if (argbSrc !== srcBitmap) {
            argbSrc.recycle()
        }

        return if (code == ERR_OK) {
            Result.success(dstBitmap)
        } else {
            dstBitmap.recycle()
            Result.failure(RuntimeException(errorCodeToMessage(code)))
        }
    }

    fun release() {
        if (nativeLoaded && initialized) {
            nativeRelease()
            initialized = false
        }
    }

    private fun assetExists(path: String): Boolean {
        return try {
            context.assets.open(path).use { true }
        } catch (_: Exception) {
            false
        }
    }

    private external fun nativeInit(assetManager: AssetManager): Int
    private external fun nativeIsUsingVulkan(): Boolean
    private external fun nativeGetDeviceName(): String
    private external fun nativeRequestCancel()
    private external fun nativeUpscaleBitmap(
        srcBitmap: Bitmap,
        dstBitmap: Bitmap,
        progressCallback: EsrganTileProgressListener?
    ): Int
    private external fun nativeRelease()

    companion object {
        const val SCALE = 4
        const val MODEL_PARAM_PATH = "models-Real-ESRGAN/x4.param"
        const val MODEL_BIN_PATH = "models-Real-ESRGAN/x4.bin"

        const val ERR_OK = 0
        const val ERR_NOT_INITIALIZED = -1
        const val ERR_MODEL_MISSING = -2
        const val ERR_MODEL_LOAD_FAILED = -3
        const val ERR_BITMAP_LOCK_FAILED = -4
        const val ERR_INVALID_FORMAT = -5
        const val ERR_OUT_OF_MEMORY = -6
        const val ERR_INFERENCE_FAILED = -7
        const val ERR_CANCELLED = -8
        const val ERR_INVALID_DIMENSIONS = -9
        const val ERR_LIB_MISSING = -100

        fun errorCodeToMessage(code: Int): String = when (code) {
            ERR_OK -> "Success"
            ERR_NOT_INITIALIZED -> "AI Ultra engine is not initialized."
            ERR_MODEL_MISSING -> "Real-ESRGAN model files (x4.param / x4.bin) are missing from assets."
            ERR_MODEL_LOAD_FAILED -> "Failed to load Real-ESRGAN x4 model weights."
            ERR_BITMAP_LOCK_FAILED -> "Could not access video frame pixels."
            ERR_INVALID_FORMAT -> "Unsupported bitmap format (expected RGBA_8888)."
            ERR_OUT_OF_MEMORY -> "Ran out of memory while upscaling frame."
            ERR_INFERENCE_FAILED -> "Real-ESRGAN inference failed on device."
            ERR_CANCELLED -> "AI Ultra processing was cancelled."
            ERR_INVALID_DIMENSIONS -> "Output bitmap dimensions must be exactly 4x input dimensions."
            ERR_LIB_MISSING -> "Native library libabesrgan.so is not present in this build."
            else -> "Unknown AI Ultra error (code $code)."
        }
    }
}
