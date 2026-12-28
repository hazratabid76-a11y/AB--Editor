package com.ab.editor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ab.editor.R
import com.ab.editor.ui.theme.AbBackground
import com.ab.editor.ui.theme.AbBorder
import com.ab.editor.ui.theme.AbCyan
import com.ab.editor.ui.theme.AbCyanBright
import com.ab.editor.ui.theme.AbCyanDeep
import com.ab.editor.ui.theme.AbSurface
import com.ab.editor.ui.theme.AbTextSecondary
import com.ab.editor.ui.theme.AbTextTertiary
import com.ab.editor.ui.theme.SpaceGroteskFontFamily

/**
 * Custom vector AB Editor logo badge drawn cleanly in Compose Canvas
 * matching the adaptive launcher icon (bold cyan "AB" + film frame + play accent).
 */
@Composable
fun AbEditorLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp
) {
    val bgGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF151926), AbBackground, Color(0xFF07161F))
    )
    val frameBrush = Brush.linearGradient(
        colors = listOf(AbCyanBright, AbCyan, AbCyanDeep)
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f))
            .background(bgGradient)
            .border(
                width = 1.5.dp,
                brush = frameBrush,
                shape = RoundedCornerShape(size * 0.26f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val w = this.size.width
            val h = this.size.height

            // Subtle film frame inner border
            drawRoundRect(
                brush = frameBrush,
                topLeft = Offset(w * 0.04f, h * 0.06f),
                size = Size(w * 0.92f, h * 0.88f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = Stroke(width = w * 0.032f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                alpha = 0.45f
            )

            // Sprocket dashes top & bottom
            val sprocketW = w * 0.09f
            val sprocketH = h * 0.05f
            for (i in 0 until 4) {
                val x = w * (0.16f + i * 0.19f)
                drawRoundRect(
                    color = AbCyan.copy(alpha = 0.55f),
                    topLeft = Offset(x, h * 0.12f),
                    size = Size(sprocketW, sprocketH),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRoundRect(
                    color = AbCyan.copy(alpha = 0.55f),
                    topLeft = Offset(x, h * 0.83f),
                    size = Size(sprocketW, sprocketH),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            // Sharp play triangle accent top-right
            val playPath = Path().apply {
                moveTo(w * 0.74f, h * 0.24f)
                lineTo(w * 0.86f, h * 0.31f)
                lineTo(w * 0.74f, h * 0.38f)
                close()
            }
            drawPath(playPath, color = Color.White)
        }

        // Crisp geometric AB monogram centered
        Text(
            text = "AB",
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.33f).sp,
            letterSpacing = (-1.2).sp,
            style = MaterialTheme.typography.displayLarge.copy(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, AbCyanBright, AbCyan)
                )
            )
        )
    }
}

/**
 * Big cyan primary action button used across Home, Editor, and Export screens.
 */
@Composable
fun CyanPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String = "cyan_primary_button"
) {
    val activeBrush = Brush.horizontalGradient(
        colors = if (enabled) listOf(AbCyanBright, AbCyan) else listOf(Color(0xFF2B2B38), Color(0xFF252531))
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(activeBrush)
            .testTag(testTag),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = AbBackground,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = AbTextTertiary
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            )
        }
    }
}

/**
 * Subtle studio card container matching #17171F surface with crisp border.
 */
@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    borderColor: Color = AbBorder,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(AbSurface)
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
    ) {
        content()
    }
}

/**
 * Mandatory brand footer shown on Home and About screens.
 */
@Composable
fun HazratBrandFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.brand_footer),
            style = MaterialTheme.typography.labelMedium,
            color = AbTextTertiary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Format milliseconds into compact studio timecode MM:SS.
 */
fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> "%.1f MB".format(mb)
        else -> "%.0f KB".format(kb)
    }
}
