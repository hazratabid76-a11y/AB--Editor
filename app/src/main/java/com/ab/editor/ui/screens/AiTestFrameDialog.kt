package com.ab.editor.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ab.editor.model.AiTestFrameState
import com.ab.editor.ui.components.CyanPrimaryButton
import com.ab.editor.ui.components.StudioCard
import com.ab.editor.ui.theme.AbBorder
import com.ab.editor.ui.theme.AbCyan
import com.ab.editor.ui.theme.AbError
import com.ab.editor.ui.theme.AbSuccess
import com.ab.editor.ui.theme.AbSurfaceElevated
import com.ab.editor.ui.theme.AbTextSecondary
import com.ab.editor.ui.theme.AbWarning

@Composable
fun AiTestFrameDialog(
    state: AiTestFrameState,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is AiTestFrameState.Idle) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        StudioCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            borderColor = AbBorder
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Test Frame (4x)",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = AbTextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                when (state) {
                    is AiTestFrameState.Running -> {
                        val frac = (state.tileDone.toFloat() / state.tileTotal.coerceAtLeast(1)).coerceIn(0f, 1f)
                        Spacer(modifier = Modifier.height(20.dp))
                        CircularProgressIndicator(color = AbCyan, strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Upscaling with Real-ESRGAN x4…",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tile ${state.tileDone} of ${state.tileTotal} (128px + 12px pad)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AbTextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { frac },
                            color = AbCyan,
                            trackColor = AbSurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel", color = Color.White)
                        }
                    }

                    is AiTestFrameState.Failed -> {
                        Spacer(modifier = Modifier.height(12.dp))
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = AbError,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AbTextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        CyanPrimaryButton(
                            text = "Close",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_frame_close_button"
                        )
                    }

                    is AiTestFrameState.Ready -> {
                        val origBmp = remember(state.originalBitmap) { state.originalBitmap.asImageBitmap() }
                        val enhBmp = remember(state.enhancedBitmap) { state.enhancedBitmap.asImageBitmap() }
                        val aspect = (state.enhancedBitmap.width.toFloat() / state.enhancedBitmap.height.coerceAtLeast(1))
                            .coerceIn(0.56f, 1.85f)
                        var split by remember { mutableFloatStateOf(0.5f) }

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, AbBorder, RoundedCornerShape(14.dp))
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        split = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                    }
                                }
                        ) {
                            // Enhanced full background (right side visible past split)
                            Image(
                                bitmap = enhBmp,
                                contentDescription = "AI Enhanced frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            // Original clipped to left side of split line
                            Image(
                                bitmap = origBmp,
                                contentDescription = "Original frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithContent {
                                        clipRect(right = size.width * split) {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                            )
                            // Cyan divider line
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val x = size.width * split
                                drawLine(
                                    color = AbCyan,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 3.dp.toPx()
                                )
                                drawCircle(
                                    color = AbCyan,
                                    radius = 12.dp.toPx(),
                                    center = Offset(x, size.height / 2f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "BEFORE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                                Text(
                                    text = "AFTER 4X",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AbCyan,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (state.usedVulkan) {
                                "${state.enhancedBitmap.width}×${state.enhancedBitmap.height} • Vulkan GPU"
                            } else {
                                "${state.enhancedBitmap.width}×${state.enhancedBitmap.height} • CPU Fallback (Slow)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.usedVulkan) AbCyan else AbWarning
                        )

                        if (state.saveMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = AbSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = state.saveMessage,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = AbSuccess
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        CyanPrimaryButton(
                            text = if (state.savedUri != null) "Saved to Pictures/AB Editor" else "Save to Pictures/AB Editor",
                            icon = Icons.Rounded.SaveAlt,
                            enabled = state.savedUri == null,
                            onClick = onSave,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_save_frame_button"
                        )
                    }

                    AiTestFrameState.Idle -> Unit
                }
            }
        }
    }
}
