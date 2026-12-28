package com.ab.editor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ab.editor.model.AppScreen
import com.ab.editor.model.EnhanceMode
import com.ab.editor.ui.screens.AboutScreen
import com.ab.editor.ui.screens.AiTestFrameDialog
import com.ab.editor.ui.screens.EditorScreen
import com.ab.editor.ui.screens.ExportScreen
import com.ab.editor.ui.screens.HomeScreen
import com.ab.editor.ui.screens.SplashScreen
import com.ab.editor.ui.theme.ABEditorTheme
import com.ab.editor.ui.theme.AbBackground
import com.ab.editor.viewmodel.EditorViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            ABEditorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AbBackground
                ) {
                    val vm: EditorViewModel = viewModel()
                    val state by vm.uiState.collectAsStateWithLifecycle()

                    Crossfade(
                        targetState = state.currentScreen,
                        animationSpec = tween(durationMillis = 260),
                        label = "screen_crossfade"
                    ) { screen ->
                        when (screen) {
                            AppScreen.SPLASH -> SplashScreen(
                                onFinished = vm::onSplashFinished
                            )

                            AppScreen.HOME -> HomeScreen(
                                isLoadingVideo = state.isLoadingVideo,
                                videoError = state.videoError,
                                onVideoPicked = vm::onVideoSelected,
                                onOpenAbout = { vm.navigateTo(AppScreen.ABOUT) },
                                onDismissError = vm::clearVideoError
                            )

                            AppScreen.EDITOR -> EditorScreen(
                                state = state,
                                previewHdrParams = vm.previewHdrParams,
                                onBack = vm::navigateBack,
                                onOpenAbout = { vm.navigateTo(AppScreen.ABOUT) },
                                onModeSelected = vm::setEnhanceMode,
                                onTabSelected = vm::setActiveTab,
                                onHdrStrengthChange = vm::setHdrStrength,
                                onSplitPositionChange = vm::setSplitPosition,
                                onToggleSplit = vm::toggleSplitEnabled,
                                onExportResolutionSelected = vm::setExportResolution,
                                onPreviewPositionUpdate = vm::updatePreviewPosition,
                                onAddTextLayer = { vm.addTextLayer() },
                                onAddLogoUri = vm::addLogoFromUri,
                                onSelectLayer = vm::selectLayer,
                                onUpdateTextLayer = vm::updateSelectedTextLayer,
                                onUpdateLogoLayer = vm::updateSelectedLogoLayer,
                                onTransformSelectedLayer = vm::applyGestureToSelectedLayer,
                                onResetSelectedLayerTransform = vm::resetSelectedLayerTransform,
                                onDeleteSelectedLayer = vm::deleteSelectedLayer,
                                onRunAiTestFrame = vm::runAiTestFrame,
                                onStartFastHdrExport = vm::startFastHdrExport,
                                onStartAiUltraVideoExport = vm::startAiUltraVideoExport,
                                onDismissStatusMessage = vm::clearStatusMessage
                            )

                            AppScreen.EXPORT -> ExportScreen(
                                exportState = state.exportState,
                                onCancel = vm::cancelActiveExport,
                                onRetry = {
                                    if (state.enhanceMode == EnhanceMode.AI_ULTRA) {
                                        vm.startAiUltraVideoExport()
                                    } else {
                                        vm.startFastHdrExport()
                                    }
                                },
                                onBackToEditor = vm::navigateBack,
                                onPickAnotherVideo = { vm.navigateTo(AppScreen.HOME) }
                            )

                            AppScreen.ABOUT -> AboutScreen(
                                esrganAvailability = state.esrganAvailability,
                                onBack = vm::navigateBack
                            )
                        }
                    }

                    // Modal dialog for AI Test Frame before/after preview & save
                    AiTestFrameDialog(
                        state = state.aiTestFrameState,
                        onSave = vm::saveAiTestFrame,
                        onDismiss = vm::dismissAiTestFrame
                    )
                }
            }
        }
    }
}
