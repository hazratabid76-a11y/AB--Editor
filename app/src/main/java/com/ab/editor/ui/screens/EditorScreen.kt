package com.ab.editor.ui.screens

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ab.editor.R
import com.ab.editor.media.FastHdrEffect
import com.ab.editor.media.FastHdrParams
import com.ab.editor.model.EditorTab
import com.ab.editor.model.EnhanceMode
import com.ab.editor.model.EsrganAvailability
import com.ab.editor.model.ExportResolution
import com.ab.editor.model.LogoLayer
import com.ab.editor.model.PresetOutlineColors
import com.ab.editor.model.PresetTextColors
import com.ab.editor.model.TextFontOption
import com.ab.editor.model.TextLayer
import com.ab.editor.model.VideoInfo
import com.ab.editor.ui.components.CyanPrimaryButton
import com.ab.editor.ui.components.StudioCard
import com.ab.editor.ui.components.formatTimecode
import com.ab.editor.ui.theme.AbBackground
import com.ab.editor.ui.theme.AbBorder
import com.ab.editor.ui.theme.AbCyan
import com.ab.editor.ui.theme.AbCyanContainer
import com.ab.editor.ui.theme.AbError
import com.ab.editor.ui.theme.AbSuccess
import com.ab.editor.ui.theme.AbSurface
import com.ab.editor.ui.theme.AbSurfaceElevated
import com.ab.editor.ui.theme.AbTeal
import com.ab.editor.ui.theme.AbTextSecondary
import com.ab.editor.ui.theme.AbTextTertiary
import com.ab.editor.ui.theme.AbWarning
import com.ab.editor.viewmodel.EditorUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    previewHdrParams: FastHdrParams,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onModeSelected: (EnhanceMode) -> Unit,
    onTabSelected: (EditorTab) -> Unit,
    onHdrStrengthChange: (Float) -> Unit,
    onSplitPositionChange: (Float) -> Unit,
    onToggleSplit: () -> Unit,
    onExportResolutionSelected: (ExportResolution) -> Unit,
    onPreviewPositionUpdate: (Long) -> Unit,
    onAddTextLayer: () -> Unit,
    onAddLogoUri: (Uri) -> Unit,
    onSelectLayer: (String?) -> Unit,
    onUpdateTextLayer: ((TextLayer) -> TextLayer) -> Unit,
    onUpdateLogoLayer: ((LogoLayer) -> LogoLayer) -> Unit,
    onTransformSelectedLayer: (Float, Float, Float, Float) -> Unit,
    onResetSelectedLayerTransform: () -> Unit,
    onDeleteSelectedLayer: () -> Unit,
    onRunAiTestFrame: () -> Unit,
    onStartFastHdrExport: () -> Unit,
    onStartAiUltraVideoExport: () -> Unit,
    onDismissStatusMessage: () -> Unit
) {
    BackHandler(onBack = onBack)

    val videoInfo = state.videoInfo ?: return
    val context = LocalContext.current

    // Zero-permission Photo Picker for PNG/image logos
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAddLogoUri(uri)
    }

    // Build ExoPlayer with the EXACT same FastHdrEffect GLSL shader used in Transformer export
    val exoPlayer = remember(videoInfo.uri) {
        ExoPlayer.Builder(context).build().apply {
            setVideoEffects(listOf(FastHdrEffect(previewHdrParams, forceFullFrame = false)))
            setMediaItem(MediaItem.fromUri(videoInfo.uri))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember(videoInfo.uri) { mutableLongStateOf(videoInfo.durationMs.coerceAtLeast(1L)) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && exoPlayer.duration > 0) {
                    durationMs = exoPlayer.duration
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            positionMs = pos
            onPreviewPositionUpdate(pos)
            delay(if (isPlaying) 120L else 450L)
        }
    }

    val isOverlayEditMode = state.activeTab == EditorTab.TEXT || state.activeTab == EditorTab.LOGO

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AbBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // ---------------------------------------------------------------------
        // Top Studio Header Bar
        // ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = videoInfo.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = "${videoInfo.displayWidth}×${videoInfo.displayHeight} • ${formatTimecode(videoInfo.durationMs)} • ${videoInfo.frameRate.roundToInt()} fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = AbTextSecondary
                )
            }

            IconButton(
                onClick = onOpenAbout,
                modifier = Modifier.testTag("editor_about_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = stringResource(R.string.cd_about),
                    tint = AbTextSecondary
                )
            }

            Button(
                onClick = {
                    if (state.enhanceMode == EnhanceMode.AI_ULTRA &&
                        state.esrganAvailability !is EsrganAvailability.Unavailable
                    ) {
                        onStartAiUltraVideoExport()
                    } else {
                        onStartFastHdrExport()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AbCyan,
                    contentColor = AbBackground
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .height(48.dp)
                    .testTag("editor_top_export_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.btn_export),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // ---------------------------------------------------------------------
        // Video Preview Viewport (ExoPlayer + Shared GLSL + Overlay Bitmap + Gestures)
        // ---------------------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.46f)
                .background(Color.Black)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val videoAspect = videoInfo.aspectRatio.coerceIn(0.45f, 2.2f)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(videoAspect, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, AbBorder, RoundedCornerShape(14.dp))
            ) {
                // Real-time GPU ExoPlayer preview using FastHdrEffect shader
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Exact composite transparent overlay bitmap (identical to Media3 BitmapOverlay export)
                val overlayBmp = state.compositeOverlayBitmap
                if (overlayBmp != null && !overlayBmp.isRecycled) {
                    val img = remember(overlayBmp) { overlayBmp.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = "Text and logo overlay preview",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Gesture layer: drag/pinch/rotate selected overlay OR drag before/after split line
                if (isOverlayEditMode && state.selectedLayerId != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(state.selectedLayerId) {
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    val dx = pan.x / size.width.coerceAtLeast(1)
                                    val dy = pan.y / size.height.coerceAtLeast(1)
                                    onTransformSelectedLayer(dx, dy, zoom, rotation)
                                }
                            }
                    ) {
                        Text(
                            text = "Drag • Pinch • Rotate",
                            style = MaterialTheme.typography.labelSmall,
                            color = AbCyan,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else if (state.isSplitEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val pos = change.position.x / size.width.coerceAtLeast(1)
                                    onSplitPositionChange(pos)
                                }
                            }
                    ) {
                        // Crisp visual handle riding on the exact GLSL split line
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x = size.width * state.splitPosition
                            drawLine(
                                color = AbCyan,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawCircle(
                                color = AbBackground.copy(alpha = 0.85f),
                                radius = 14.dp.toPx(),
                                center = Offset(x, size.height / 2f)
                            )
                            drawCircle(
                                color = AbCyan,
                                radius = 14.dp.toPx(),
                                center = Offset(x, size.height / 2f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.before_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.after_label)} ${(state.hdrStrength * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = AbCyan,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------------
        // Transport Controls (Play/Pause, Seekbar, Timecode, Split Toggle)
        // ---------------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AbSurface)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                modifier = Modifier.testTag("editor_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = Color.White
                )
            }

            Text(
                text = formatTimecode(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = AbCyan
            )

            Slider(
                value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac ->
                    val target = (frac * durationMs).toLong()
                    positionMs = target
                    exoPlayer.seekTo(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = AbCyan,
                    activeTrackColor = AbCyan,
                    inactiveTrackColor = AbSurfaceElevated
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )

            Text(
                text = formatTimecode(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = AbTextSecondary
            )

            IconButton(
                onClick = onToggleSplit,
                modifier = Modifier.testTag("editor_toggle_split_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Compare,
                    contentDescription = stringResource(R.string.cd_split_handle),
                    tint = if (state.isSplitEnabled) AbCyan else AbTextTertiary
                )
            }
        }

        // Optional inline status toast
        if (state.statusMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AbCyanContainer)
                    .clickable { onDismissStatusMessage() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "OK",
                    style = MaterialTheme.typography.labelSmall,
                    color = AbCyan
                )
            }
        }

        // ---------------------------------------------------------------------
        // Tool Deck (Tab Strip + Scrollable Controls)
        // ---------------------------------------------------------------------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.54f)
                .background(AbBackground)
        ) {
            // Compact Studio Tab Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorTabButton(
                    label = "Enhance",
                    icon = Icons.Rounded.Tune,
                    selected = state.activeTab == EditorTab.ENHANCE,
                    onClick = { onTabSelected(EditorTab.ENHANCE) },
                    modifier = Modifier.weight(1f),
                    testTag = "tab_enhance"
                )
                EditorTabButton(
                    label = "Text",
                    icon = Icons.Rounded.TextFields,
                    selected = state.activeTab == EditorTab.TEXT,
                    onClick = { onTabSelected(EditorTab.TEXT) },
                    modifier = Modifier.weight(1f),
                    testTag = "tab_text"
                )
                EditorTabButton(
                    label = "Logo",
                    icon = Icons.Rounded.Image,
                    selected = state.activeTab == EditorTab.LOGO,
                    onClick = { onTabSelected(EditorTab.LOGO) },
                    modifier = Modifier.weight(1f),
                    testTag = "tab_logo"
                )
                EditorTabButton(
                    label = "Export",
                    icon = Icons.Rounded.FileDownload,
                    selected = state.activeTab == EditorTab.EXPORT,
                    onClick = { onTabSelected(EditorTab.EXPORT) },
                    modifier = Modifier.weight(1f),
                    testTag = "tab_export"
                )
            }

            // Tab Body
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (state.activeTab) {
                    EditorTab.ENHANCE -> EnhanceTabContent(
                        mode = state.enhanceMode,
                        hdrStrength = state.hdrStrength,
                        esrganAvailability = state.esrganAvailability,
                        videoInfo = videoInfo,
                        onModeSelected = onModeSelected,
                        onStrengthChange = onHdrStrengthChange,
                        onRunAiTestFrame = onRunAiTestFrame,
                        onStartAiUltraVideo = onStartAiUltraVideoExport
                    )

                    EditorTab.TEXT -> TextTabContent(
                        layers = state.overlayLayers.filterIsInstance<TextLayer>(),
                        selectedId = state.selectedLayerId,
                        onAddText = onAddTextLayer,
                        onSelectLayer = onSelectLayer,
                        onUpdateText = onUpdateTextLayer,
                        onResetTransform = onResetSelectedLayerTransform,
                        onDelete = onDeleteSelectedLayer
                    )

                    EditorTab.LOGO -> LogoTabContent(
                        layers = state.overlayLayers.filterIsInstance<LogoLayer>(),
                        selectedId = state.selectedLayerId,
                        onPickLogo = {
                            logoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onSelectLayer = onSelectLayer,
                        onUpdateLogo = onUpdateLogoLayer,
                        onResetTransform = onResetSelectedLayerTransform,
                        onDelete = onDeleteSelectedLayer
                    )

                    EditorTab.EXPORT -> ExportTabContent(
                        videoInfo = videoInfo,
                        mode = state.enhanceMode,
                        hdrStrength = state.hdrStrength,
                        overlayCount = state.overlayLayers.size,
                        selectedResolution = state.exportResolution,
                        esrganAvailability = state.esrganAvailability,
                        onResolutionSelected = onExportResolutionSelected,
                        onExportClick = {
                            if (state.enhanceMode == EnhanceMode.AI_ULTRA &&
                                state.esrganAvailability !is EsrganAvailability.Unavailable
                            ) {
                                onStartAiUltraVideoExport()
                            } else {
                                onStartFastHdrExport()
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun EditorTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val bg = if (selected) AbCyanContainer else AbSurface
    val border = if (selected) AbCyan.copy(alpha = 0.7f) else AbBorder
    val tint = if (selected) AbCyan else AbTextSecondary

    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) Color.White else AbTextSecondary
        )
    }
}

@Composable
private fun EnhanceTabContent(
    mode: EnhanceMode,
    hdrStrength: Float,
    esrganAvailability: EsrganAvailability,
    videoInfo: VideoInfo,
    onModeSelected: (EnhanceMode) -> Unit,
    onStrengthChange: (Float) -> Unit,
    onRunAiTestFrame: () -> Unit,
    onStartAiUltraVideo: () -> Unit
) {
    // Mode Selector
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AbSurface)
            .border(1.dp, AbBorder, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ModeSegmentChip(
            title = stringResource(R.string.mode_fast_hdr),
            icon = Icons.Rounded.Bolt,
            selected = mode == EnhanceMode.FAST_HDR,
            accent = AbCyan,
            onClick = { onModeSelected(EnhanceMode.FAST_HDR) },
            modifier = Modifier.weight(1f),
            testTag = "mode_fast_hdr_chip"
        )
        ModeSegmentChip(
            title = stringResource(R.string.mode_ai_ultra),
            icon = Icons.Rounded.AutoAwesome,
            selected = mode == EnhanceMode.AI_ULTRA,
            accent = AbTeal,
            onClick = { onModeSelected(EnhanceMode.AI_ULTRA) },
            modifier = Modifier.weight(1f),
            testTag = "mode_ai_ultra_chip"
        )
    }

    // HDR Strength Slider (0% - 150%, default 100%)
    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HDR Strength",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = "${(hdrStrength * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = AbCyan
                )
            }
            Slider(
                value = hdrStrength,
                onValueChange = onStrengthChange,
                valueRange = 0f..1.5f,
                colors = SliderDefaults.colors(
                    thumbColor = AbCyan,
                    activeTrackColor = AbCyan,
                    inactiveTrackColor = AbSurfaceElevated
                ),
                modifier = Modifier.testTag("hdr_strength_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Subtle" to 0.6f, "HDR 100%" to 1.0f, "Punch" to 1.35f).forEach { (label, value) ->
                    val active = kotlin.math.abs(hdrStrength - value) < 0.05f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) AbCyanContainer else AbSurfaceElevated)
                            .border(
                                1.dp,
                                if (active) AbCyan else AbBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onStrengthChange(value) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) AbCyan else AbTextSecondary
                        )
                    }
                }
            }
        }
    }

    if (mode == EnhanceMode.FAST_HDR) {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Includes bilateral denoise, halo-free fine sharpening, mid & wide local contrast, shadow lift, highlight recovery, warm golds, subtle teal shadows, and skin-tone protection.",
                style = MaterialTheme.typography.bodyMedium,
                color = AbTextSecondary,
                modifier = Modifier.padding(14.dp)
            )
        }
    } else {
        // AI Ultra (Real-ESRGAN x4) Engine Card
        val isReady = esrganAvailability !is EsrganAvailability.Unavailable
        val statusColor = when (esrganAvailability) {
            is EsrganAvailability.AvailableVulkan -> AbSuccess
            is EsrganAvailability.AvailableCpuSlow -> AbWarning
            is EsrganAvailability.Unavailable -> AbWarning
        }
        StudioCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = statusColor.copy(alpha = 0.4f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = if (esrganAvailability is EsrganAvailability.AvailableVulkan) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.WarningAmber
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = when (esrganAvailability) {
                                is EsrganAvailability.AvailableVulkan ->
                                    "Vulkan GPU Ready (${esrganAvailability.deviceName})"
                                is EsrganAvailability.AvailableCpuSlow ->
                                    "CPU Mode Only (Slow)"
                                is EsrganAvailability.Unavailable ->
                                    esrganAvailability.reason
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when (esrganAvailability) {
                                is EsrganAvailability.AvailableVulkan ->
                                    "Real-ESRGAN x4 runs in 128px tiles with 12px padding directly on GPU."
                                is EsrganAvailability.AvailableCpuSlow ->
                                    "No Vulkan GPU detected. Processing runs on CPU and will be slow."
                                is EsrganAvailability.Unavailable ->
                                    esrganAvailability.detail
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbTextSecondary
                        )
                    }
                }

                CyanPrimaryButton(
                    text = stringResource(R.string.btn_ai_test_frame),
                    icon = Icons.Rounded.AutoAwesome,
                    enabled = isReady,
                    onClick = onRunAiTestFrame,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "ai_test_frame_button"
                )

                val videoEligible = isReady && videoInfo.isEligibleForAiVideo
                OutlinedButton(
                    onClick = onStartAiUltraVideo,
                    enabled = videoEligible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("make_hq_video_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = if (!videoInfo.isEligibleForAiVideo) {
                            "Make HQ Video (clip > 10s limit)"
                        } else {
                            "Make HQ Video (12 fps • 1080p)"
                        },
                        color = if (videoEligible) AbCyan else AbTextTertiary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeSegmentChip(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.7f) else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else AbTextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) Color.White else AbTextSecondary
        )
    }
}

@Composable
private fun TextTabContent(
    layers: List<TextLayer>,
    selectedId: String?,
    onAddText: () -> Unit,
    onSelectLayer: (String?) -> Unit,
    onUpdateText: ((TextLayer) -> TextLayer) -> Unit,
    onResetTransform: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CyanPrimaryButton(
            text = "Add Text",
            icon = Icons.Rounded.TextFields,
            onClick = onAddText,
            modifier = Modifier.weight(1f),
            testTag = "add_text_layer_button"
        )
        val activeText = layers.find { it.id == selectedId }
        if (activeText != null) {
            IconButton(
                onClick = onResetTransform,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(AbSurface)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset position", tint = Color.White)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(AbError.copy(alpha = 0.14f))
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_delete_layer), tint = AbError)
            }
        }
    }

    if (layers.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            layers.forEach { layer ->
                val selected = layer.id == selectedId
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AbCyanContainer else AbSurface)
                        .border(1.dp, if (selected) AbCyan else AbBorder, RoundedCornerShape(12.dp))
                        .clickable { onSelectLayer(layer.id) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = layer.text.take(14).ifBlank { "Text" },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }

    val selected = layers.find { it.id == selectedId }
    if (selected != null) {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = selected.text,
                    onValueChange = { txt -> onUpdateText { it.copy(text = txt) } },
                    label = { Text("Text") },
                    singleLine = false,
                    maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AbCyan,
                        unfocusedBorderColor = AbBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_layer_input")
                )

                Text("Font", style = MaterialTheme.typography.labelMedium, color = AbTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextFontOption.entries.forEach { option ->
                        val active = selected.fontOption == option
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) AbCyanContainer else AbSurfaceElevated)
                                .border(1.dp, if (active) AbCyan else AbBorder, RoundedCornerShape(10.dp))
                                .clickable { onUpdateText { it.copy(fontOption = option) } }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.displayName,
                                fontFamily = option.composeFontFamily,
                                color = if (active) AbCyan else Color.White,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                Text("Color", style = MaterialTheme.typography.labelMedium, color = AbTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PresetTextColors.forEach { color ->
                        ColorDot(
                            color = color,
                            selected = selected.colorArgb == color.toArgb(),
                            onClick = { onUpdateText { it.copy(colorArgb = color.toArgb()) } }
                        )
                    }
                }

                Text("Outline Color", style = MaterialTheme.typography.labelMedium, color = AbTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PresetOutlineColors.forEach { color ->
                        ColorDot(
                            color = color,
                            selected = selected.outlineColorArgb == color.toArgb(),
                            onClick = { onUpdateText { it.copy(outlineColorArgb = color.toArgb()) } }
                        )
                    }
                }

                CompactSliderRow(
                    label = "Size",
                    valueText = "${selected.textSizeSp.roundToInt()}",
                    value = selected.textSizeSp,
                    range = 16f..96f,
                    onValueChange = { v -> onUpdateText { it.copy(textSizeSp = v) } }
                )
                CompactSliderRow(
                    label = "Outline",
                    valueText = "${selected.outlineWidth.roundToInt()}px",
                    value = selected.outlineWidth,
                    range = 0f..14f,
                    onValueChange = { v -> onUpdateText { it.copy(outlineWidth = v) } }
                )
                CompactSliderRow(
                    label = "Opacity",
                    valueText = "${(selected.opacity * 100).roundToInt()}%",
                    value = selected.opacity,
                    range = 0.1f..1f,
                    onValueChange = { v -> onUpdateText { it.copy(opacity = v) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Drop Shadow", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Switch(
                        checked = selected.hasShadow,
                        onCheckedChange = { checked -> onUpdateText { it.copy(hasShadow = checked) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = AbBackground,
                            checkedTrackColor = AbCyan
                        )
                    )
                }
            }
        }
    } else {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Tap \"Add Text\" to place custom titles anywhere on your video. Drag, pinch, and rotate directly on the preview.",
                style = MaterialTheme.typography.bodyMedium,
                color = AbTextSecondary,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
private fun LogoTabContent(
    layers: List<LogoLayer>,
    selectedId: String?,
    onPickLogo: () -> Unit,
    onSelectLayer: (String?) -> Unit,
    onUpdateLogo: ((LogoLayer) -> LogoLayer) -> Unit,
    onResetTransform: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CyanPrimaryButton(
            text = "Add Logo / PNG",
            icon = Icons.Rounded.AddPhotoAlternate,
            onClick = onPickLogo,
            modifier = Modifier.weight(1f),
            testTag = "add_logo_layer_button"
        )
        val activeLogo = layers.find { it.id == selectedId }
        if (activeLogo != null) {
            IconButton(
                onClick = onResetTransform,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(AbSurface)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset position", tint = Color.White)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(AbError.copy(alpha = 0.14f))
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_delete_layer), tint = AbError)
            }
        }
    }

    if (layers.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            layers.forEach { layer ->
                val selected = layer.id == selectedId
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AbCyanContainer else AbSurface)
                        .border(1.dp, if (selected) AbCyan else AbBorder, RoundedCornerShape(12.dp))
                        .clickable { onSelectLayer(layer.id) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = layer.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }

    val selected = layers.find { it.id == selectedId }
    if (selected != null) {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactSliderRow(
                    label = "Base Size",
                    valueText = "${(selected.sizeFraction * 100).roundToInt()}%",
                    value = selected.sizeFraction,
                    range = 0.08f..0.55f,
                    onValueChange = { v -> onUpdateLogo { it.copy(sizeFraction = v) } }
                )
                CompactSliderRow(
                    label = "Opacity",
                    valueText = "${(selected.opacity * 100).roundToInt()}%",
                    value = selected.opacity,
                    range = 0.1f..1f,
                    onValueChange = { v -> onUpdateLogo { it.copy(opacity = v) } }
                )
                Text(
                    text = "Tip: Drag, pinch, and rotate directly on the video frame.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AbCyan
                )
            }
        }
    } else {
        StudioCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Import a transparent PNG logo or watermark. All text & logos are composited into a single overlay bitmap so export matches preview exactly.",
                style = MaterialTheme.typography.bodyMedium,
                color = AbTextSecondary,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
private fun ExportTabContent(
    videoInfo: VideoInfo,
    mode: EnhanceMode,
    hdrStrength: Float,
    overlayCount: Int,
    selectedResolution: ExportResolution,
    esrganAvailability: EsrganAvailability,
    onResolutionSelected: (ExportResolution) -> Unit,
    onExportClick: () -> Unit
) {
    Text(
        text = "Output Resolution",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = Color.White
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExportResolution.entries.forEach { res ->
            val selected = selectedResolution == res
            val (outW, outH) = videoInfo.outputDimensions(res)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) AbCyanContainer else AbSurface)
                    .border(1.dp, if (selected) AbCyan else AbBorder, RoundedCornerShape(16.dp))
                    .clickable { onResolutionSelected(res) }
                    .padding(14.dp)
                    .testTag("export_res_${res.shortSidePx}")
            ) {
                Text(
                    text = res.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) AbCyan else Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${outW}×${outH} MP4",
                    style = MaterialTheme.typography.labelSmall,
                    color = AbTextSecondary
                )
            }
        }
    }

    StudioCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExportRow(
                "Pipeline",
                if (mode == EnhanceMode.AI_ULTRA && esrganAvailability !is EsrganAvailability.Unavailable) {
                    "AI Ultra 4x → Fast HDR"
                } else {
                    "Fast HDR (GLSL GPU)"
                }
            )
            ExportRow("HDR Strength", "${(hdrStrength * 100).roundToInt()}%")
            ExportRow("Overlays", if (overlayCount == 0) "None" else "$overlayCount layer(s)")
            ExportRow("Audio", if (videoInfo.hasAudio) "Original preserved" else "No audio track")
            ExportRow("Destination", "Movies/AB Editor")
        }
    }

    CyanPrimaryButton(
        text = stringResource(R.string.btn_export_video),
        icon = Icons.Rounded.FileDownload,
        onClick = onExportClick,
        modifier = Modifier.fillMaxWidth(),
        testTag = "export_tab_start_button"
    )
}

@Composable
private fun ExportRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AbTextSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun ColorDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) AbCyan else AbBorder,
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = AbTextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = AbCyan)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AbCyan,
                activeTrackColor = AbCyan,
                inactiveTrackColor = AbSurfaceElevated
            )
        )
    }
}
