package com.ab.editor.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ab.editor.R
import com.ab.editor.model.EnhanceMode
import com.ab.editor.model.ExportState
import com.ab.editor.ui.components.CyanPrimaryButton
import com.ab.editor.ui.components.StudioCard
import com.ab.editor.ui.components.formatFileSize
import com.ab.editor.ui.theme.AbBackground
import com.ab.editor.ui.theme.AbBorder
import com.ab.editor.ui.theme.AbCyan
import com.ab.editor.ui.theme.AbCyanBright
import com.ab.editor.ui.theme.AbError
import com.ab.editor.ui.theme.AbSuccess
import com.ab.editor.ui.theme.AbSurfaceElevated
import com.ab.editor.ui.theme.AbTextSecondary

@Composable
fun ExportScreen(
    exportState: ExportState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onBackToEditor: () -> Unit,
    onPickAnotherVideo: () -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBackToEditor)

    // Keep the screen awake while encoding video / running AI Ultra
    val isProcessing = exportState is ExportState.Processing
    DisposableEffect(isProcessing) {
        val window = (context as? Activity)?.window
        if (isProcessing) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AbBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToEditor) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when (exportState) {
                    is ExportState.Processing -> "Exporting Video"
                    is ExportState.Success -> "Export Complete"
                    is ExportState.Error -> exportState.title
                    ExportState.Idle -> "Export"
                },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            when (exportState) {
                is ExportState.Processing -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = (exportState.progressPercent / 100f).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 220),
                        label = "export_progress"
                    )

                    Box(
                        modifier = Modifier.size(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 12.dp.toPx()
                            drawArc(
                                color = AbSurfaceElevated,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(listOf(AbCyan, AbCyanBright, AbCyan)),
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${exportState.progressPercent}%",
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                            if (exportState.frameCurrent != null && exportState.frameTotal != null) {
                                Text(
                                    text = "${exportState.frameCurrent} / ${exportState.frameTotal}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AbCyan
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))
                    Text(
                        text = exportState.stageTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = exportState.stageDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AbTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = AbCyan,
                        trackColor = AbSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Keep this screen open until export finishes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AbTextSecondary.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(34.dp))
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("export_cancel_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = AbError,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            color = AbError
                        )
                    }
                }

                is ExportState.Success -> {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(AbSuccess.copy(alpha = 0.14f))
                            .border(2.dp, AbSuccess.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = AbSuccess,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Saved to Gallery!",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = exportState.outputDisplayPath,
                        style = MaterialTheme.typography.labelLarge,
                        color = AbCyan
                    )

                    Spacer(modifier = Modifier.height(22.dp))
                    StudioCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryMetricRow(
                                label = "Enhancement",
                                value = if (exportState.modeUsed == EnhanceMode.AI_ULTRA) "AI Ultra 4x + HDR" else "Fast HDR"
                            )
                            SummaryMetricRow(
                                label = "Resolution",
                                value = "${exportState.width} × ${exportState.height}"
                            )
                            SummaryMetricRow(
                                label = "File Size",
                                value = formatFileSize(exportState.fileSizeBytes)
                            )
                            SummaryMetricRow(
                                label = "Format",
                                value = "MP4 (H.264 / AAC)"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openVideoInViewer(context, exportState.outputUri) },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("export_play_saved_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View", color = Color.White)
                        }

                        CyanPrimaryButton(
                            text = stringResource(R.string.btn_share),
                            icon = Icons.Rounded.Share,
                            onClick = { shareVideo(context, exportState.outputUri) },
                            modifier = Modifier.weight(1f),
                            testTag = "export_share_button"
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onPickAnotherVideo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_edit_another_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.btn_edit_another),
                            color = AbTextSecondary
                        )
                    }
                }

                is ExportState.Error -> {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(AbError.copy(alpha = 0.14f))
                            .border(2.dp, AbError.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = AbError,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = exportState.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    StudioCard(modifier = Modifier.fillMaxWidth(), borderColor = AbError.copy(alpha = 0.35f)) {
                        Text(
                            text = exportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbTextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    CyanPrimaryButton(
                        text = stringResource(R.string.btn_retry),
                        icon = Icons.Rounded.Refresh,
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_retry_button"
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onBackToEditor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(stringResource(R.string.btn_back_editor), color = Color.White)
                    }
                }

                ExportState.Idle -> {
                    Text(
                        text = "Ready to export.",
                        color = AbTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AbTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

private fun shareVideo(context: android.content.Context, uri: Uri) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share AB Editor Video"))
}

private fun openVideoInViewer(context: android.content.Context, uri: Uri) {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(viewIntent)
    }
}
