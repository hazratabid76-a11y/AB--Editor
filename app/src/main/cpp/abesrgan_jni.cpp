#include <jni.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "net.h"
#include "gpu.h"
#include "mat.h"
#include "cpu.h"

#define LOG_TAG "ABEsrganJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Error codes returned to Kotlin layer
constexpr jint ERR_OK = 0;
constexpr jint ERR_NOT_INITIALIZED = -1;
constexpr jint ERR_MODEL_MISSING = -2;
constexpr jint ERR_MODEL_LOAD_FAILED = -3;
constexpr jint ERR_BITMAP_LOCK_FAILED = -4;
constexpr jint ERR_INVALID_FORMAT = -5;
constexpr jint ERR_OUT_OF_MEMORY = -6;
constexpr jint ERR_INFERENCE_FAILED = -7;
constexpr jint ERR_CANCELLED = -8;
constexpr jint ERR_INVALID_DIMENSIONS = -9;

constexpr int SCALE = 4;
constexpr int TILE_SIZE = 128;
constexpr int TILE_PAD = 12;

std::mutex g_mutex;
ncnn::Net g_net;
bool g_initialized = false;
bool g_use_vulkan = false;
int g_gpu_count = 0;
std::atomic<bool> g_cancel_requested{false};
std::string g_gpu_name;

static bool assetExists(AAssetManager* mgr, const char* path) {
    AAsset* asset = AAssetManager_open(mgr, path, AASSET_MODE_UNKNOWN);
    if (!asset) {
        return false;
    }
    AAsset_close(asset);
    return true;
}

static inline uint8_t clampByte(float v) {
    if (v <= 0.0f) return 0;
    if (v >= 255.0f) return 255;
    return static_cast<uint8_t>(std::lround(v));
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeInit(
    JNIEnv* env,
    jobject /* thiz */,
    jobject assetManager
) {
    std::lock_guard<std::mutex> lock(g_mutex);

    if (g_initialized) {
        return ERR_OK;
    }

    AAssetManager* mgr = AAssetManager_fromJava(env, assetManager);
    if (!mgr) {
        LOGE("AAssetManager_fromJava returned null");
        return ERR_MODEL_MISSING;
    }

    const char* paramPath = "models-Real-ESRGAN/x4.param";
    const char* binPath = "models-Real-ESRGAN/x4.bin";

    if (!assetExists(mgr, paramPath) || !assetExists(mgr, binPath)) {
        LOGE("Real-ESRGAN model files missing in assets/models-Real-ESRGAN/");
        return ERR_MODEL_MISSING;
    }

    // Probe Vulkan GPU availability safely
    g_gpu_count = ncnn::get_gpu_count();
    g_use_vulkan = false;
    g_gpu_name.clear();

    if (g_gpu_count > 0) {
        int deviceIndex = ncnn::get_default_gpu_index();
        if (deviceIndex >= 0 && deviceIndex < g_gpu_count) {
            const ncnn::GpuInfo& info = ncnn::get_gpu_info(deviceIndex);
            g_gpu_name = info.device_name();
            g_use_vulkan = true;
            LOGI("Vulkan GPU detected: %s (index %d of %d)", g_gpu_name.c_str(), deviceIndex, g_gpu_count);
        }
    } else {
        LOGW("No Vulkan GPU available; falling back to CPU multi-threaded inference (slow).");
    }

    g_net.clear();
    g_net.opt.use_vulkan_compute = g_use_vulkan;
    g_net.opt.use_fp16_packed = g_use_vulkan;
    g_net.opt.use_fp16_storage = g_use_vulkan;
    g_net.opt.use_fp16_arithmetic = false; // safer quality across mobile GPUs
    g_net.opt.use_packing_layout = true;
    g_net.opt.num_threads = std::max(1, ncnn::get_big_cpu_count());

    int retParam = g_net.load_param(mgr, paramPath);
    if (retParam != 0) {
        LOGE("Failed to load param %s (code %d)", paramPath, retParam);
        g_net.clear();
        return ERR_MODEL_LOAD_FAILED;
    }

    int retBin = g_net.load_model(mgr, binPath);
    if (retBin != 0) {
        LOGE("Failed to load bin %s (code %d)", binPath, retBin);
        g_net.clear();
        return ERR_MODEL_LOAD_FAILED;
    }

    g_initialized = true;
    g_cancel_requested.store(false);
    LOGI("ABEsrgan initialized successfully (useVulkan=%d, threads=%d)", g_use_vulkan ? 1 : 0, g_net.opt.num_threads);
    return ERR_OK;
}

JNIEXPORT jboolean JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeIsUsingVulkan(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return g_use_vulkan ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeGetDeviceName(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_use_vulkan && !g_gpu_name.empty()) {
        return env->NewStringUTF(g_gpu_name.c_str());
    }
    return env->NewStringUTF("CPU");
}

JNIEXPORT void JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeRequestCancel(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    g_cancel_requested.store(true);
}

JNIEXPORT jint JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeUpscaleBitmap(
    JNIEnv* env,
    jobject /* thiz */,
    jobject srcBitmap,
    jobject dstBitmap,
    jobject progressCallback
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_initialized) {
        return ERR_NOT_INITIALIZED;
    }

    g_cancel_requested.store(false);

    AndroidBitmapInfo srcInfo{};
    AndroidBitmapInfo dstInfo{};
    if (AndroidBitmap_getInfo(env, srcBitmap, &srcInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, dstBitmap, &dstInfo) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return ERR_BITMAP_LOCK_FAILED;
    }

    if (srcInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        dstInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return ERR_INVALID_FORMAT;
    }

    const int srcW = static_cast<int>(srcInfo.width);
    const int srcH = static_cast<int>(srcInfo.height);
    const int dstW = static_cast<int>(dstInfo.width);
    const int dstH = static_cast<int>(dstInfo.height);

    if (srcW <= 0 || srcH <= 0 || dstW != srcW * SCALE || dstH != srcH * SCALE) {
        return ERR_INVALID_DIMENSIONS;
    }

    void* srcPixelsRaw = nullptr;
    void* dstPixelsRaw = nullptr;
    if (AndroidBitmap_lockPixels(env, srcBitmap, &srcPixelsRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return ERR_BITMAP_LOCK_FAILED;
    }
    if (AndroidBitmap_lockPixels(env, dstBitmap, &dstPixelsRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, srcBitmap);
        return ERR_BITMAP_LOCK_FAILED;
    }

    const auto* srcBytes = static_cast<const uint8_t*>(srcPixelsRaw);
    auto* dstBytes = static_cast<uint8_t*>(dstPixelsRaw);
    const size_t srcStride = srcInfo.stride;
    const size_t dstStride = dstInfo.stride;

    // Optional progress callback: void onTileProgress(int done, int total)
    jmethodID onTileProgress = nullptr;
    if (progressCallback != nullptr) {
        jclass cls = env->GetObjectClass(progressCallback);
        if (cls != nullptr) {
            onTileProgress = env->GetMethodID(cls, "onTileProgress", "(II)V");
            env->DeleteLocalRef(cls);
        }
    }

    const int tilesX = (srcW + TILE_SIZE - 1) / TILE_SIZE;
    const int tilesY = (srcH + TILE_SIZE - 1) / TILE_SIZE;
    const int totalTiles = tilesX * tilesY;
    int doneTiles = 0;

    jint resultCode = ERR_OK;

    try {
        for (int ty = 0; ty < tilesY; ++ty) {
            for (int tx = 0; tx < tilesX; ++tx) {
                if (g_cancel_requested.load()) {
                    resultCode = ERR_CANCELLED;
                    goto cleanup;
                }

                // Core tile region in source coordinates
                const int coreX0 = tx * TILE_SIZE;
                const int coreY0 = ty * TILE_SIZE;
                const int coreX1 = std::min(coreX0 + TILE_SIZE, srcW);
                const int coreY1 = std::min(coreY0 + TILE_SIZE, srcH);

                // Padded tile region (clamped at image borders)
                const int padX0 = std::max(0, coreX0 - TILE_PAD);
                const int padY0 = std::max(0, coreY0 - TILE_PAD);
                const int padX1 = std::min(srcW, coreX1 + TILE_PAD);
                const int padY1 = std::min(srcH, coreY1 + TILE_PAD);

                const int tileW = padX1 - padX0;
                const int tileH = padY1 - padY0;

                // Convert padded RGBA tile to planar RGB float [0, 1]
                ncnn::Mat in(tileW, tileH, 3);
                if (in.empty()) {
                    resultCode = ERR_OUT_OF_MEMORY;
                    goto cleanup;
                }

                float* rPtr = in.channel(0);
                float* gPtr = in.channel(1);
                float* bPtr = in.channel(2);

                const float inv255 = 1.0f / 255.0f;
                for (int y = 0; y < tileH; ++y) {
                    const uint8_t* row = srcBytes + static_cast<size_t>(padY0 + y) * srcStride + static_cast<size_t>(padX0) * 4;
                    const int rowOffset = y * tileW;
                    for (int x = 0; x < tileW; ++x) {
                        rPtr[rowOffset + x] = row[x * 4 + 0] * inv255;
                        gPtr[rowOffset + x] = row[x * 4 + 1] * inv255;
                        bPtr[rowOffset + x] = row[x * 4 + 2] * inv255;
                    }
                }

                ncnn::Mat out;
                {
                    ncnn::Extractor ex = g_net.create_extractor();
                    ex.set_light_mode(true);
                    if (ex.input("data", in) != 0) {
                        LOGE("Extractor input('data') failed on tile (%d, %d)", tx, ty);
                        resultCode = ERR_INFERENCE_FAILED;
                        goto cleanup;
                    }
                    if (ex.extract("output", out) != 0) {
                        LOGE("Extractor extract('output') failed on tile (%d, %d)", tx, ty);
                        resultCode = ERR_INFERENCE_FAILED;
                        goto cleanup;
                    }
                }

                if (out.empty() || out.c < 3 || out.w != tileW * SCALE || out.h != tileH * SCALE) {
                    LOGE("Unexpected output shape: %dx%dx%d (expected %dx%dx3)", out.w, out.h, out.c, tileW * SCALE, tileH * SCALE);
                    resultCode = ERR_INFERENCE_FAILED;
                    goto cleanup;
                }

                // Crop padded border out of upscaled tile and write directly to dstBitmap
                const int cropX = (coreX0 - padX0) * SCALE;
                const int cropY = (coreY0 - padY0) * SCALE;
                const int copyW = (coreX1 - coreX0) * SCALE;
                const int copyH = (coreY1 - coreY0) * SCALE;
                const int dstBaseX = coreX0 * SCALE;
                const int dstBaseY = coreY0 * SCALE;

                const float* outR = out.channel(0);
                const float* outG = out.channel(1);
                const float* outB = out.channel(2);

                for (int y = 0; y < copyH; ++y) {
                    const int srcRowIdx = (cropY + y) * out.w + cropX;
                    uint8_t* dstRow = dstBytes + static_cast<size_t>(dstBaseY + y) * dstStride + static_cast<size_t>(dstBaseX) * 4;
                    for (int x = 0; x < copyW; ++x) {
                        const int idx = srcRowIdx + x;
                        dstRow[x * 4 + 0] = clampByte(outR[idx] * 255.0f);
                        dstRow[x * 4 + 1] = clampByte(outG[idx] * 255.0f);
                        dstRow[x * 4 + 2] = clampByte(outB[idx] * 255.0f);
                        dstRow[x * 4 + 3] = 255;
                    }
                }

                // Explicitly release tile mats before next iteration to keep memory tight
                in.release();
                out.release();

                ++doneTiles;
                if (onTileProgress != nullptr) {
                    env->CallVoidMethod(progressCallback, onTileProgress, doneTiles, totalTiles);
                    if (env->ExceptionCheck()) {
                        env->ExceptionClear();
                    }
                }
            }
        }
    } catch (const std::bad_alloc&) {
        LOGE("Out of memory during tiled Real-ESRGAN inference");
        resultCode = ERR_OUT_OF_MEMORY;
    } catch (...) {
        LOGE("Unexpected native exception during Real-ESRGAN inference");
        resultCode = ERR_INFERENCE_FAILED;
    }

cleanup:
    AndroidBitmap_unlockPixels(env, dstBitmap);
    AndroidBitmap_unlockPixels(env, srcBitmap);
    return resultCode;
}

JNIEXPORT void JNICALL
Java_com_ab_editor_media_EsrganEngine_nativeRelease(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_net.clear();
    g_initialized = false;
    g_use_vulkan = false;
    g_gpu_name.clear();
    LOGI("ABEsrgan released");
}

} // extern "C"
