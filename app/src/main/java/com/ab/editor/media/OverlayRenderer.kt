package com.ab.editor.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import com.ab.editor.model.LogoLayer
import com.ab.editor.model.OverlayLayer
import com.ab.editor.model.TextFontOption
import com.ab.editor.model.TextLayer
import kotlin.math.min

/**
 * Renders ALL text and logo layers into ONE transparent ARGB_8888 Bitmap
 * sized to the target video resolution. The exact same bitmap is drawn over
 * the live ExoPlayer preview and fed to Media3 BitmapOverlay on export so
 * exported positions, sizes, fonts, outlines, shadows, and rotations match
 * the preview precisely.
 */
object OverlayRenderer {

    private val typefaceCache = mutableMapOf<TextFontOption, Typeface>()

    fun renderCompositeBitmap(
        context: Context,
        layers: List<OverlayLayer>,
        width: Int,
        height: Int
    ): Bitmap? {
        if (layers.isEmpty() || width <= 0 || height <= 0) return null

        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(16)
        val shortSide = min(safeW, safeH).toFloat()
        val unitScale = shortSide / 1080f

        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        for (layer in layers) {
            when (layer) {
                is TextLayer -> drawTextLayer(context, canvas, layer, safeW, safeH, unitScale)
                is LogoLayer -> drawLogoLayer(canvas, layer, safeW, safeH, shortSide)
            }
        }
        return bitmap
    }

    private fun drawTextLayer(
        context: Context,
        canvas: Canvas,
        layer: TextLayer,
        canvasW: Int,
        canvasH: Int,
        unitScale: Float
    ) {
        if (layer.text.isBlank()) return

        val typeface = getTypeface(context, layer.fontOption)
        val lines = layer.text.split("\n")
        val textSizePx = (layer.textSizeSp * 2.1f * unitScale).coerceAtLeast(8f)
        val strokePx = (layer.outlineWidth * 2.2f * unitScale).coerceAtLeast(0f)
        val alphaInt = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            this.textSize = textSizePx
            this.textAlign = Paint.Align.CENTER
            this.color = applyAlpha(layer.colorArgb, alphaInt)
            this.style = Paint.Style.FILL
            if (layer.hasShadow) {
                setShadowLayer(
                    10f * unitScale,
                    3f * unitScale,
                    4f * unitScale,
                    applyAlpha(Color.BLACK, (alphaInt * 0.78f).toInt())
                )
            }
        }

        val strokePaint = if (strokePx > 0.2f) {
            TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                this.typeface = typeface
                this.textSize = textSizePx
                this.textAlign = Paint.Align.CENTER
                this.color = applyAlpha(layer.outlineColorArgb, alphaInt)
                this.style = Paint.Style.STROKE
                this.strokeWidth = strokePx
                this.strokeJoin = Paint.Join.ROUND
                this.strokeCap = Paint.Cap.ROUND
            }
        } else null

        val fontMetrics = fillPaint.fontMetrics
        val lineHeight = (fontMetrics.descent - fontMetrics.ascent) * 1.12f
        val totalHeight = lineHeight * lines.size
        val cx = layer.normalizedX.coerceIn(0f, 1f) * canvasW
        val cy = layer.normalizedY.coerceIn(0f, 1f) * canvasH

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        canvas.scale(layer.scale, layer.scale)

        var y = -totalHeight / 2f - fontMetrics.ascent
        for (line in lines) {
            if (strokePaint != null) {
                canvas.drawText(line, 0f, y, strokePaint)
            }
            canvas.drawText(line, 0f, y, fillPaint)
            y += lineHeight
        }

        canvas.restore()
    }

    private fun drawLogoLayer(
        canvas: Canvas,
        layer: LogoLayer,
        canvasW: Int,
        canvasH: Int,
        shortSide: Float
    ) {
        if (layer.bitmap.isRecycled) return
        val bw = layer.bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = layer.bitmap.height.toFloat().coerceAtLeast(1f)
        val targetMaxDim = (shortSide * layer.sizeFraction).coerceAtLeast(24f)
        val ratio = bw / bh
        val drawW: Float
        val drawH: Float
        if (ratio >= 1f) {
            drawW = targetMaxDim
            drawH = targetMaxDim / ratio
        } else {
            drawH = targetMaxDim
            drawW = targetMaxDim * ratio
        }

        val cx = layer.normalizedX.coerceIn(0f, 1f) * canvasW
        val cy = layer.normalizedY.coerceIn(0f, 1f) * canvasH
        val alphaInt = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        canvas.scale(layer.scale, layer.scale)
        val dst = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
        canvas.drawBitmap(layer.bitmap, null, dst, paint)
        canvas.restore()
    }

    @OptIn(UnstableApi::class)
    fun createMedia3OverlayEffect(compositeBitmap: Bitmap): Effect {
        val overlay = BitmapOverlay.createStaticBitmapOverlay(compositeBitmap)
        return OverlayEffect(listOf(overlay))
    }

    private fun getTypeface(context: Context, option: TextFontOption): Typeface {
        return typefaceCache.getOrPut(option) {
            ResourcesCompat.getFont(context, option.fontResId) ?: Typeface.DEFAULT_BOLD
        }
    }

    private fun applyAlpha(colorArgb: Int, alpha: Int): Int {
        val origAlpha = Color.alpha(colorArgb)
        val combined = ((origAlpha * alpha) / 255).coerceIn(0, 255)
        return Color.argb(combined, Color.red(colorArgb), Color.green(colorArgb), Color.blue(colorArgb))
    }
}
