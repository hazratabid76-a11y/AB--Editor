package com.ab.editor.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ab.editor.media.AiUltraPipeline
import com.ab.editor.media.EsrganEngine
import com.ab.editor.media.FastHdrParams
import com.ab.editor.media.OverlayRenderer
import com.ab.editor.media.VideoExportManager
import com.ab.editor.media.VideoMetadataHelper
import com.ab.editor.model.AiTestFrameState
import com.ab.editor.model.AppScreen
import com.ab.editor.model.EditorTab
import com.ab.editor.model.EnhanceMode
import com.ab.editor.model.EsrganAvailability
import com.ab.editor.model.ExportResolution
import com.ab.editor.model.ExportState
import com.ab.editor.model.LogoLayer
import com.ab.editor.model.OverlayLayer
import com.ab.editor.model.TextFontOption
import com.ab.editor.model.TextLayer
import com.ab.editor.model.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

data class EditorUiState(
    val currentScreen: AppScreen = AppScreen.SPLASH,
    val previousScreen: AppScreen = AppScreen.HOME,
    val videoInfo: VideoInfo? = null,
    val isLoadingVideo: Boolean = false,
    val videoError: String? = null,
    val enhanceMode: EnhanceMode = EnhanceMode.FAST_HDR,
    val activeTab: EditorTab = EditorTab.ENHANCE,
    val hdrStrength: Float = 1.0f,         // 0.0f .. 1.5f (default 100%)
    val splitPosition: Float = 0.5f,       // 0.0f .. 1.0f interactive before/after divider
    val isSplitEnabled: Boolean = true,
    val exportResolution: ExportResolution = ExportResolution.FULL_HD_1080P,
    val overlayLayers: List<OverlayLayer> = emptyList(),
    val selectedLayerId: String? = null,
    val compositeOverlayBitmap: Bitmap? = null,
    val esrganAvailability: EsrganAvailability = EsrganAvailability.Unavailable(
        "Checking engine…",
        "Inspecting on-device Vulkan and Real-ESRGAN model files."
    ),
    val aiTestFrameState: AiTestFrameState = AiTestFrameState.Idle,
    val exportState: ExportState = ExportState.Idle,
    val currentPreviewPositionMs: Long = 0L,
    val statusMessage: String? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val esrganEngine = EsrganEngine(appContext)
    private val aiUltraPipeline = AiUltraPipeline(appContext, esrganEngine)
    private val exportManager = VideoExportManager(appContext)

    /**
     * Live GLSL shader uniforms shared directly with ExoPlayer's FastHdrEffect.
     */
    val previewHdrParams = FastHdrParams(
        strength = 1.0f,
        splitPosition = 0.5f
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var exportJob: Job? = null
    private var aiFrameJob: Job? = null
    private var progressPollingJob: Job? = null

    init {
        refreshEsrganAvailability()
    }

    fun refreshEsrganAvailability() {
        viewModelScope.launch(Dispatchers.IO) {
            val availability = esrganEngine.checkAvailability()
            _uiState.update { it.copy(esrganAvailability = availability) }
        }
    }

    fun onSplashFinished() {
        _uiState.update {
            if (it.currentScreen == AppScreen.SPLASH) {
                it.copy(currentScreen = AppScreen.HOME)
            } else it
        }
    }

    fun navigateTo(screen: AppScreen) {
        _uiState.update {
            it.copy(
                previousScreen = if (it.currentScreen != AppScreen.SPLASH) it.currentScreen else AppScreen.HOME,
                currentScreen = screen
            )
        }
    }

    fun navigateBack() {
        val current = _uiState.value.currentScreen
        when (current) {
            AppScreen.ABOUT -> _uiState.update { it.copy(currentScreen = it.previousScreen) }
            AppScreen.EXPORT -> {
                if (_uiState.value.exportState is ExportState.Processing) {
                    cancelActiveExport()
                }
                _uiState.update {
                    it.copy(
                        currentScreen = if (it.videoInfo != null) AppScreen.EDITOR else AppScreen.HOME,
                        exportState = ExportState.Idle
                    )
                }
            }
            AppScreen.EDITOR -> _uiState.update {
                it.copy(currentScreen = AppScreen.HOME, videoError = null)
            }
            else -> Unit
        }
    }

    fun onVideoSelected(uri: Uri) {
        _uiState.update { it.copy(isLoadingVideo = true, videoError = null) }
        viewModelScope.launch {
            val result = VideoMetadataHelper.inspectVideo(appContext, uri)
            result.onSuccess { info ->
                previewHdrParams.strength = _uiState.value.hdrStrength
                previewHdrParams.splitPosition = if (_uiState.value.isSplitEnabled) _uiState.value.splitPosition else -1f
                _uiState.update {
                    it.copy(
                        videoInfo = info,
                        isLoadingVideo = false,
                        videoError = null,
                        overlayLayers = emptyList(),
                        selectedLayerId = null,
                        compositeOverlayBitmap = null,
                        currentPreviewPositionMs = 0L,
                        activeTab = EditorTab.ENHANCE,
                        currentScreen = AppScreen.EDITOR
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingVideo = false,
                        videoError = err.message ?: "Could not open the selected video."
                    )
                }
            }
        }
    }

    fun clearVideoError() {
        _uiState.update { it.copy(videoError = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setEnhanceMode(mode: EnhanceMode) {
        _uiState.update { it.copy(enhanceMode = mode) }
    }

    fun setActiveTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setHdrStrength(strength: Float) {
        val clamped = strength.coerceIn(0f, 1.5f)
        previewHdrParams.strength = clamped
        _uiState.update { it.copy(hdrStrength = clamped) }
    }

    fun setSplitPosition(position: Float) {
        val clamped = position.coerceIn(0.04f, 0.96f)
        if (_uiState.value.isSplitEnabled) {
            previewHdrParams.splitPosition = clamped
        }
        _uiState.update { it.copy(splitPosition = clamped) }
    }

    fun toggleSplitEnabled() {
        val next = !_uiState.value.isSplitEnabled
        previewHdrParams.splitPosition = if (next) _uiState.value.splitPosition else -1f
        _uiState.update { it.copy(isSplitEnabled = next) }
    }

    fun setExportResolution(resolution: ExportResolution) {
        _uiState.update { it.copy(exportResolution = resolution) }
        regenerateCompositeOverlay()
    }

    fun updatePreviewPosition(positionMs: Long) {
        _uiState.update { it.copy(currentPreviewPositionMs = positionMs) }
    }

    // -------------------------------------------------------------------------
    // Text & Logo Overlay Layers
    // -------------------------------------------------------------------------

    fun addTextLayer(initialText: String = "AB Editor") {
        val layer = TextLayer(text = initialText)
        _uiState.update {
            it.copy(
                overlayLayers = it.overlayLayers + layer,
                selectedLayerId = layer.id,
                activeTab = EditorTab.TEXT
            )
        }
        regenerateCompositeOverlay()
    }

    fun addLogoFromUri(uri: Uri) {
        viewModelScope.launch {
            val bitmapResult = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                            inSampleSize = 1
                        }
                        val decoded = BitmapFactory.decodeStream(stream, null, opts)
                            ?: error("Could not decode image file.")
                        // Cap logo bitmap dimension at 1024px for crisp yet lightweight rendering
                        val maxDim = maxOf(decoded.width, decoded.height)
                        if (maxDim > 1024) {
                            val scale = 1024f / maxDim
                            val resized = Bitmap.createScaledBitmap(
                                decoded,
                                (decoded.width * scale).toInt().coerceAtLeast(1),
                                (decoded.height * scale).toInt().coerceAtLeast(1),
                                true
                            )
                            if (resized !== decoded) decoded.recycle()
                            resized
                        } else {
                            decoded
                        }
                    } ?: error("Unable to open image stream.")
                }
            }

            bitmapResult.onSuccess { bmp ->
                val count = _uiState.value.overlayLayers.count { it is LogoLayer } + 1
                val layer = LogoLayer(
                    uri = uri,
                    bitmap = bmp,
                    label = "Logo $count"
                )
                _uiState.update {
                    it.copy(
                        overlayLayers = it.overlayLayers + layer,
                        selectedLayerId = layer.id,
                        activeTab = EditorTab.LOGO
                    )
                }
                regenerateCompositeOverlay()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = err.message ?: "Failed to import logo image.")
                }
            }
        }
    }

    fun selectLayer(layerId: String?) {
        _uiState.update { it.copy(selectedLayerId = layerId) }
    }

    fun updateSelectedTextLayer(transform: (TextLayer) -> TextLayer) {
        val selectedId = _uiState.value.selectedLayerId ?: return
        _uiState.update { state ->
            state.copy(
                overlayLayers = state.overlayLayers.map { layer ->
                    if (layer.id == selectedId && layer is TextLayer) transform(layer) else layer
                }
            )
        }
        regenerateCompositeOverlay()
    }

    fun updateSelectedLogoLayer(transform: (LogoLayer) -> LogoLayer) {
        val selectedId = _uiState.value.selectedLayerId ?: return
        _uiState.update { state ->
            state.copy(
                overlayLayers = state.overlayLayers.map { layer ->
                    if (layer.id == selectedId && layer is LogoLayer) transform(layer) else layer
                }
            )
        }
        regenerateCompositeOverlay()
    }

    fun applyGestureToSelectedLayer(
        deltaNormalizedX: Float,
        deltaNormalizedY: Float,
        zoomFactor: Float,
        rotationDeltaDeg: Float
    ) {
        val selectedId = _uiState.value.selectedLayerId ?: return
        _uiState.update { state ->
            state.copy(
                overlayLayers = state.overlayLayers.map { layer ->
                    if (layer.id != selectedId) return@map layer
                    val newX = (layer.normalizedX + deltaNormalizedX).coerceIn(0.05f, 0.95f)
                    val newY = (layer.normalizedY + deltaNormalizedY).coerceIn(0.05f, 0.95f)
                    val newScale = (layer.scale * zoomFactor).coerceIn(0.35f, 4.0f)
                    val newRot = (layer.rotationDeg + rotationDeltaDeg) % 360f
                    when (layer) {
                        is TextLayer -> layer.copy(
                            normalizedX = newX,
                            normalizedY = newY,
                            scale = newScale,
                            rotationDeg = newRot
                        )
                        is LogoLayer -> layer.copy(
                            normalizedX = newX,
                            normalizedY = newY,
                            scale = newScale,
                            rotationDeg = newRot
                        )
                    }
                }
            )
        }
        regenerateCompositeOverlay()
    }

    fun resetSelectedLayerTransform() {
        val selectedId = _uiState.value.selectedLayerId ?: return
        _uiState.update { state ->
            state.copy(
                overlayLayers = state.overlayLayers.map { layer ->
                    if (layer.id != selectedId) return@map layer
                    when (layer) {
                        is TextLayer -> layer.copy(normalizedX = 0.5f, normalizedY = 0.82f, scale = 1f, rotationDeg = 0f)
                        is LogoLayer -> layer.copy(normalizedX = 0.82f, normalizedY = 0.14f, scale = 1f, rotationDeg = 0f)
                    }
                }
            )
        }
        regenerateCompositeOverlay()
    }

    fun deleteSelectedLayer() {
        val selectedId = _uiState.value.selectedLayerId ?: return
        _uiState.update { state ->
            val remaining = state.overlayLayers.filterNot { it.id == selectedId }
            state.copy(
                overlayLayers = remaining,
                selectedLayerId = remaining.lastOrNull()?.id
            )
        }
        regenerateCompositeOverlay()
    }

    private fun regenerateCompositeOverlay() {
        val state = _uiState.value
        val videoInfo = state.videoInfo ?: return
        if (state.overlayLayers.isEmpty()) {
            _uiState.update { it.copy(compositeOverlayBitmap = null) }
            return
        }
        val (outW, outH) = videoInfo.outputDimensions(state.exportResolution)
        val composite = OverlayRenderer.renderCompositeBitmap(
            context = appContext,
            layers = state.overlayLayers,
            width = outW,
            height = outH
        )
        _uiState.update { it.copy(compositeOverlayBitmap = composite) }
    }

    // -------------------------------------------------------------------------
    // Mode 2 — AI Test Frame (Real-ESRGAN x4)
    // -------------------------------------------------------------------------

    fun runAiTestFrame() {
        val videoInfo = _uiState.value.videoInfo ?: return
        val availability = _uiState.value.esrganAvailability
        if (availability is EsrganAvailability.Unavailable) {
            _uiState.update { it.copy(aiTestFrameState = AiTestFrameState.Failed(availability.detail)) }
            return
        }

        aiFrameJob?.cancel()
        _uiState.update { it.copy(aiTestFrameState = AiTestFrameState.Running(0, 1)) }

        aiFrameJob = viewModelScope.launch {
            val timestampMs = _uiState.value.currentPreviewPositionMs
            val result = aiUltraPipeline.enhanceSingleFrame(
                videoUri = videoInfo.uri,
                timestampMs = timestampMs
            ) { done, total ->
                _uiState.update {
                    it.copy(aiTestFrameState = AiTestFrameState.Running(done, total.coerceAtLeast(1)))
                }
            }

            result.onSuccess { (orig, enhanced) ->
                _uiState.update {
                    it.copy(
                        aiTestFrameState = AiTestFrameState.Ready(
                            originalBitmap = orig,
                            enhancedBitmap = enhanced,
                            usedVulkan = esrganEngine.isUsingVulkan()
                        )
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) {
                    _uiState.update { it.copy(aiTestFrameState = AiTestFrameState.Idle) }
                } else {
                    _uiState.update {
                        it.copy(
                            aiTestFrameState = AiTestFrameState.Failed(
                                err.message ?: "Failed to enhance frame with Real-ESRGAN."
                            )
                        )
                    }
                }
            }
        }
    }

    fun saveAiTestFrame() {
        val current = _uiState.value.aiTestFrameState as? AiTestFrameState.Ready ?: return
        viewModelScope.launch {
            val res = exportManager.saveBitmapToPictures(current.enhancedBitmap)
            res.onSuccess { uri ->
                _uiState.update {
                    it.copy(
                        aiTestFrameState = current.copy(
                            savedUri = uri,
                            saveMessage = "Saved to Pictures/AB Editor"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        aiTestFrameState = current.copy(
                            saveMessage = "Save failed: ${err.message}"
                        )
                    )
                }
            }
        }
    }

    fun dismissAiTestFrame() {
        aiFrameJob?.cancel()
        esrganEngine.requestCancel()
        val prev = _uiState.value.aiTestFrameState
        if (prev is AiTestFrameState.Ready) {
            prev.originalBitmap.recycle()
            prev.enhancedBitmap.recycle()
        }
        _uiState.update { it.copy(aiTestFrameState = AiTestFrameState.Idle) }
    }

    // -------------------------------------------------------------------------
    // Export (Fast HDR or AI Ultra -> Media3 Transformer MP4)
    // -------------------------------------------------------------------------

    fun startFastHdrExport() {
        val state = _uiState.value
        val videoInfo = state.videoInfo ?: return
        exportJob?.cancel()
        progressPollingJob?.cancel()

        _uiState.update {
            it.copy(
                currentScreen = AppScreen.EXPORT,
                exportState = ExportState.Processing(
                    stageTitle = "Enhancing with Fast HDR",
                    stageDetail = "Rendering ${state.exportResolution.label} H.264 with GLSL shader…",
                    progressPercent = 0
                )
            )
        }

        exportJob = viewModelScope.launch {
            val (outW, outH) = videoInfo.outputDimensions(state.exportResolution)
            val exportOverlay = withContext(Dispatchers.Default) {
                OverlayRenderer.renderCompositeBitmap(
                    context = appContext,
                    layers = state.overlayLayers,
                    width = outW,
                    height = outH
                )
            }

            var isExportRunning = true
            progressPollingJob = launch {
                exportManager.pollProgressLoop(
                    isActiveFlag = { isExportRunning }
                ) { pct ->
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Processing(
                                stageTitle = "Enhancing with Fast HDR",
                                stageDetail = "Encoding ${state.exportResolution.label} MP4 • Keeping original audio & FPS",
                                progressPercent = pct
                            )
                        )
                    }
                }
            }

            val result = exportManager.exportVideo(
                inputUri = videoInfo.uri,
                resolution = state.exportResolution,
                outputWidth = outW,
                outputHeight = outH,
                hdrStrength = state.hdrStrength,
                overlayBitmap = exportOverlay,
                preserveAudio = videoInfo.hasAudio,
                onProgress = { pct ->
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Processing(
                                stageTitle = "Finalizing Video",
                                stageDetail = "Saving to Movies/AB Editor…",
                                progressPercent = pct
                            )
                        )
                    }
                }
            )

            isExportRunning = false
            progressPollingJob?.cancel()
            exportOverlay?.recycle()

            result.onSuccess { exported ->
                _uiState.update {
                    it.copy(
                        exportState = ExportState.Success(
                            outputUri = exported.uri,
                            outputDisplayPath = exported.displayPath,
                            width = exported.width,
                            height = exported.height,
                            fileSizeBytes = exported.fileSizeBytes,
                            modeUsed = EnhanceMode.FAST_HDR
                        )
                    )
                }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Error(
                                title = "Export Failed",
                                message = err.message ?: "Unable to export video. Please verify format compatibility and try again."
                            )
                        )
                    }
                }
            }
        }
    }

    fun startAiUltraVideoExport() {
        val state = _uiState.value
        val videoInfo = state.videoInfo ?: return
        val availability = state.esrganAvailability

        if (availability is EsrganAvailability.Unavailable) {
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.EXPORT,
                    exportState = ExportState.Error("AI Ultra Unavailable", availability.detail)
                )
            }
            return
        }

        if (!videoInfo.isEligibleForAiVideo) {
            _uiState.update {
                it.copy(
                    statusMessage = "AI Ultra video supports clips up to 10 seconds. Use Fast HDR for longer videos."
                )
            }
            return
        }

        exportJob?.cancel()
        progressPollingJob?.cancel()

        _uiState.update {
            it.copy(
                currentScreen = AppScreen.EXPORT,
                exportState = ExportState.Processing(
                    stageTitle = "Preparing AI Ultra Pipeline",
                    stageDetail = "Initializing Real-ESRGAN x4…",
                    progressPercent = 0,
                    frameCurrent = 0,
                    frameTotal = ((videoInfo.durationMs / 1000.0) * AiUltraPipeline.AI_FPS).toInt().coerceAtLeast(1)
                )
            )
        }

        exportJob = viewModelScope.launch {
            var intermediateFile: File? = null
            var exportOverlay: Bitmap? = null
            try {
                // Stage 1: Real-ESRGAN frame-by-frame 4x upscale + MediaCodec + original audio mux
                val aiResult = aiUltraPipeline.buildUpscaledIntermediateVideo(videoInfo) { current, total ->
                    val aiPct = ((current.toFloat() / total.coerceAtLeast(1)) * 75f).toInt().coerceIn(0, 75)
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Processing(
                                stageTitle = "AI Ultra Upscaling",
                                stageDetail = "Frame $current of $total • 12 fps • Real-ESRGAN x4",
                                progressPercent = aiPct,
                                frameCurrent = current,
                                frameTotal = total
                            )
                        )
                    }
                }

                if (aiResult.isFailure) {
                    val err = aiResult.exceptionOrNull()
                    if (err is CancellationException) return@launch
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Error(
                                title = "AI Ultra Failed",
                                message = err?.message ?: "Frame upscaling failed."
                            )
                        )
                    }
                    return@launch
                }

                intermediateFile = aiResult.getOrThrow()

                // Stage 2: Run Fast HDR + text/logo overlays through Media3 Transformer for final 1080p MP4
                val finalRes = ExportResolution.FULL_HD_1080P
                val (outW, outH) = videoInfo.outputDimensions(finalRes)
                exportOverlay = withContext(Dispatchers.Default) {
                    OverlayRenderer.renderCompositeBitmap(
                        context = appContext,
                        layers = state.overlayLayers,
                        width = outW,
                        height = outH
                    )
                }

                var isExportRunning = true
                progressPollingJob = launch {
                    exportManager.pollProgressLoop(isActiveFlag = { isExportRunning }) { pct ->
                        val totalPct = (75 + (pct * 0.25f).toInt()).coerceIn(75, 99)
                        _uiState.update {
                            it.copy(
                                exportState = ExportState.Processing(
                                    stageTitle = "Finishing 1080p HDR Export",
                                    stageDetail = "Applying Fast HDR shader & overlays…",
                                    progressPercent = totalPct
                                )
                            )
                        }
                    }
                }

                val finalExport = exportManager.exportVideo(
                    inputUri = intermediateFile.toUri(),
                    resolution = finalRes,
                    outputWidth = outW,
                    outputHeight = outH,
                    hdrStrength = state.hdrStrength,
                    overlayBitmap = exportOverlay,
                    preserveAudio = videoInfo.hasAudio,
                    onProgress = {
                        _uiState.update {
                            it.copy(
                                exportState = ExportState.Processing(
                                    stageTitle = "Saving to Gallery",
                                    stageDetail = "Movies/AB Editor",
                                    progressPercent = 100
                                )
                            )
                        }
                    }
                )

                isExportRunning = false
                progressPollingJob?.cancel()

                finalExport.onSuccess { exported ->
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Success(
                                outputUri = exported.uri,
                                outputDisplayPath = exported.displayPath,
                                width = exported.width,
                                height = exported.height,
                                fileSizeBytes = exported.fileSizeBytes,
                                modeUsed = EnhanceMode.AI_ULTRA
                            )
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            exportState = ExportState.Error(
                                title = "Final HDR Export Failed",
                                message = err.message ?: "Failed to finalize AI Ultra video."
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                exportOverlay?.recycle()
                intermediateFile?.delete()
            }
        }
    }

    fun cancelActiveExport() {
        esrganEngine.requestCancel()
        exportManager.cancelExport()
        progressPollingJob?.cancel()
        exportJob?.cancel()
        exportJob = null
        _uiState.update {
            it.copy(
                exportState = ExportState.Error(
                    title = "Cancelled",
                    message = "Processing was cancelled. Your original video was not changed."
                )
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        esrganEngine.requestCancel()
        exportManager.cancelExport()
        esrganEngine.release()
    }
}
