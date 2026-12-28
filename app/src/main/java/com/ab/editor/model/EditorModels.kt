package com.ab.editor.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.ab.editor.R
import com.ab.editor.ui.theme.BebasNeueFontFamily
import com.ab.editor.ui.theme.JetBrainsMonoFontFamily
import com.ab.editor.ui.theme.OswaldFontFamily
import com.ab.editor.ui.theme.PlayfairDisplayFontFamily
import com.ab.editor.ui.theme.PlusJakartaSansFontFamily
import com.ab.editor.ui.theme.SpaceGroteskFontFamily
import java.util.UUID

enum class AppScreen {
    SPLASH,
    HOME,
    EDITOR,
    EXPORT,
    ABOUT
}

enum class EnhanceMode {
    FAST_HDR,
    AI_ULTRA
}

enum class EditorTab {
    ENHANCE,
    TEXT,
    LOGO,
    EXPORT
}

enum class ExportResolution(val shortSidePx: Int, val label: String, val bitrateBps: Int) {
    HD_720P(720, "720p HD", 8_000_000),
    FULL_HD_1080P(1080, "1080p Full HD", 16_000_000)
}

enum class TextFontOption(
    val displayName: String,
    val fontResId: Int,
    val composeFontFamily: FontFamily
) {
    SPACE_GROTESK("Modern", R.font.space_grotesk, SpaceGroteskFontFamily),
    PLUS_JAKARTA("Clean", R.font.plus_jakarta_sans, PlusJakartaSansFontFamily),
    BEBAS_NEUE("Impact", R.font.bebas_neue, BebasNeueFontFamily),
    OSWALD("Cinema", R.font.oswald, OswaldFontFamily),
    PLAYFAIR("Serif", R.font.playfair_display, PlayfairDisplayFontFamily),
    JETBRAINS_MONO("Mono", R.font.jetbrains_mono, JetBrainsMonoFontFamily)
}

sealed interface OverlayLayer {
    val id: String
    val normalizedX: Float // 0..1 center X on video frame
    val normalizedY: Float // 0..1 center Y on video frame
    val scale: Float
    val rotationDeg: Float
    val opacity: Float
}

data class TextLayer(
    override val id: String = UUID.randomUUID().toString(),
    val text: String = "AB Editor",
    val fontOption: TextFontOption = TextFontOption.SPACE_GROTESK,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val outlineColorArgb: Int = 0xFF000000.toInt(),
    val outlineWidth: Float = 4f, // logical units at 1080 short side
    val hasShadow: Boolean = true,
    val textSizeSp: Float = 42f, // logical units at 1080 short side
    override val normalizedX: Float = 0.5f,
    override val normalizedY: Float = 0.82f,
    override val scale: Float = 1f,
    override val rotationDeg: Float = 0f,
    override val opacity: Float = 1f
) : OverlayLayer

data class LogoLayer(
    override val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val bitmap: Bitmap,
    val label: String = "Logo",
    val sizeFraction: Float = 0.22f, // fraction of video short side
    override val normalizedX: Float = 0.82f,
    override val normalizedY: Float = 0.14f,
    override val scale: Float = 1f,
    override val rotationDeg: Float = 0f,
    override val opacity: Float = 0.92f
) : OverlayLayer

data class VideoInfo(
    val uri: Uri,
    val displayName: String,
    val rawWidth: Int,
    val rawHeight: Int,
    val rotationDegrees: Int,
    val durationMs: Long,
    val frameRate: Float,
    val hasAudio: Boolean,
    val fileSizeBytes: Long
) {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) rawHeight else rawWidth

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) rawWidth else rawHeight

    val aspectRatio: Float
        get() = if (displayHeight > 0) displayWidth.toFloat() / displayHeight.toFloat() else 16f / 9f

    val isEligibleForAiVideo: Boolean
        get() = durationMs in 1..10_500L

    fun outputDimensions(resolution: ExportResolution): Pair<Int, Int> {
        val w = displayWidth.coerceAtLeast(16)
        val h = displayHeight.coerceAtLeast(16)
        val shortSide = resolution.shortSidePx
        return if (w <= h) {
            val outW = even(shortSide)
            val outH = even((shortSide.toFloat() * h / w).toInt())
            outW to outH
        } else {
            val outH = even(shortSide)
            val outW = even((shortSide.toFloat() * w / h).toInt())
            outW to outH
        }
    }

    private fun even(v: Int): Int = (v / 2) * 2
}

sealed class EsrganAvailability {
    data class AvailableVulkan(val deviceName: String) : EsrganAvailability()
    data object AvailableCpuSlow : EsrganAvailability()
    data class Unavailable(val reason: String, val detail: String) : EsrganAvailability()
}

sealed class ExportState {
    data object Idle : ExportState()
    data class Processing(
        val stageTitle: String,
        val stageDetail: String,
        val progressPercent: Int,
        val frameCurrent: Int? = null,
        val frameTotal: Int? = null
    ) : ExportState()

    data class Success(
        val outputUri: Uri,
        val outputDisplayPath: String,
        val width: Int,
        val height: Int,
        val fileSizeBytes: Long,
        val modeUsed: EnhanceMode
    ) : ExportState()

    data class Error(
        val title: String,
        val message: String
    ) : ExportState()
}

sealed class AiTestFrameState {
    data object Idle : AiTestFrameState()
    data class Running(val tileDone: Int, val tileTotal: Int) : AiTestFrameState()
    data class Ready(
        val originalBitmap: Bitmap,
        val enhancedBitmap: Bitmap,
        val usedVulkan: Boolean,
        val savedUri: Uri? = null,
        val saveMessage: String? = null
    ) : AiTestFrameState()

    data class Failed(val reason: String) : AiTestFrameState()
}

val PresetTextColors: List<Color> = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF2EC4F5),
    Color(0xFFFFD166),
    Color(0xFFFF6B6B),
    Color(0xFF2BD999),
    Color(0xFFA78BFA),
    Color(0xFF0B0B0F)
)

val PresetOutlineColors: List<Color> = listOf(
    Color(0xFF000000),
    Color(0xFFFFFFFF),
    Color(0xFF0D8AB8),
    Color(0xFFFF5C75)
)
