package com.ab.editor.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.io.IOException

/**
 * Shared real-time uniform state so ExoPlayer preview updates at 60fps
 * without tearing down or rebuilding the GL pipeline.
 */
class FastHdrParams(
    @Volatile var strength: Float = 1.0f,       // 0.0f .. 1.5f (default 1.0f = 100%)
    @Volatile var splitPosition: Float = -1.0f  // -1.0f = full enhanced frame; 0..1 = split line X
)

/**
 * AB Editor — Mode 1: Fast HDR custom GLSL shader as a Media3 GlEffect.
 * The exact same GlEffect & fragment shader power both ExoPlayer preview
 * and Media3 Transformer MP4 export.
 */
@OptIn(UnstableApi::class)
class FastHdrEffect(
    private val params: FastHdrParams,
    private val forceFullFrame: Boolean = false
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return FastHdrShaderProgram(useHdr = useHdr, params = params, forceFullFrame = forceFullFrame)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return forceFullFrame && params.strength <= 0.001f
    }
}

@OptIn(UnstableApi::class)
private class FastHdrShaderProgram(
    useHdr: Boolean,
    private val params: FastHdrParams,
    private val forceFullFrame: Boolean
) : BaseGlShaderProgram(
    /* useHighPrecisionColorComponents = */ useHdr,
    /* texturePoolCapacity = */ 1
) {
    private val glProgram: GlProgram
    private var inputWidth: Int = 1
    private var inputHeight: Int = 1

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (e: IOException) {
            throw RuntimeException("Failed to create Fast HDR GLSL program", e)
        } catch (e: GlUtil.GlException) {
            throw RuntimeException("Failed to compile Fast HDR GLSL shader", e)
        }

        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        return Size(this.inputWidth, this.inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val activeStrength = params.strength.coerceIn(0f, 1.5f)
            val activeSplit = if (forceFullFrame) -1.0f else params.splitPosition.coerceIn(0f, 1f)

            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1f / inputWidth.toFloat(), 1f / inputHeight.toFloat())
            )
            glProgram.setFloatUniform("uStrength", activeStrength)
            glProgram.setFloatUniform("uSplitX", activeSplit)
            glProgram.bindAttributesAndUniforms()

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw RuntimeException("Error drawing Fast HDR frame", e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            // Safe cleanup during teardown
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        /**
         * Production Fast HDR GLSL pipeline:
         *  1. Edge-preserving bilateral denoise (3x3 spatial + luma range weights)
         *  2. Fine sharpening (small-radius unsharp mask, clamped to prevent halos)
         *  3. Mid-radius local contrast (clarity)
         *  4. Large-radius local contrast (HDR macro punch)
         *  5. Shadow lift & highlight recovery (soft knee shoulder)
         *  6. Skin-tone protection mask (YCbCr chroma envelope)
         *  7. Vibrance & saturation boost
         *  8. Warm yellows/oranges enhancement
         *  9. Subtle teal tint in shadows
         * 10. Mild filmic S-curve contrast
         * 11. Interactive before/after split line (disabled during export via uSplitX < 0)
         */
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uStrength;
            uniform float uSplitX;
            varying vec2 vTexSamplingCoord;

            const vec3 LUMA_W = vec3(0.2126, 0.7152, 0.0722);

            float luma(vec3 c) {
                return dot(c, LUMA_W);
            }

            // Smooth skin-tone likelihood in approximate YCbCr space (0.0 = non-skin, 1.0 = skin)
            float skinMask(vec3 c) {
                float y  = dot(c, vec3(0.299, 0.587, 0.114));
                float cb = 0.5 - 0.168736 * c.r - 0.331264 * c.g + 0.5 * c.b;
                float cr = 0.5 + 0.5 * c.r - 0.418688 * c.g - 0.081312 * c.b;
                float cbDist = (cb - 0.41) / 0.11;
                float crDist = (cr - 0.60) / 0.11;
                float chroma = exp(-(cbDist * cbDist + crDist * crDist));
                float lumGate = smoothstep(0.08, 0.22, y) * (1.0 - smoothstep(0.82, 0.96, y));
                return clamp(chroma * lumGate, 0.0, 1.0);
            }

            vec3 sampleClamped(vec2 uv) {
                return texture2D(uTexSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 originalSample = texture2D(uTexSampler, uv);
                vec3 orig = originalSample.rgb;

                // Before/After preview split: left side untouched original
                if (uSplitX >= 0.0 && uv.x < uSplitX) {
                    gl_FragColor = vec4(orig, originalSample.a);
                    return;
                }

                if (uStrength <= 0.001) {
                    gl_FragColor = vec4(orig, originalSample.a);
                    return;
                }

                float s = clamp(uStrength, 0.0, 1.5);
                float origY = luma(orig);
                float skin = skinMask(orig);

                // -----------------------------------------------------------------
                // 1. Edge-preserving bilateral denoise (3x3)
                // -----------------------------------------------------------------
                vec3 dnSum = orig * 2.0;
                float dnWeight = 2.0;
                float rangeFactor = 1.0 / (0.0045 + 0.002 * origY);

                vec2 oN  = vec2(0.0, -uTexelSize.y);
                vec2 oS  = vec2(0.0,  uTexelSize.y);
                vec2 oW  = vec2(-uTexelSize.x, 0.0);
                vec2 oE  = vec2( uTexelSize.x, 0.0);
                vec2 oNW = vec2(-uTexelSize.x, -uTexelSize.y);
                vec2 oNE = vec2( uTexelSize.x, -uTexelSize.y);
                vec2 oSW = vec2(-uTexelSize.x,  uTexelSize.y);
                vec2 oSE = vec2( uTexelSize.x,  uTexelSize.y);

                vec3 cN  = sampleClamped(uv + oN);
                vec3 cS  = sampleClamped(uv + oS);
                vec3 cW  = sampleClamped(uv + oW);
                vec3 cE  = sampleClamped(uv + oE);
                vec3 cNW = sampleClamped(uv + oNW);
                vec3 cNE = sampleClamped(uv + oNE);
                vec3 cSW = sampleClamped(uv + oSW);
                vec3 cSE = sampleClamped(uv + oSE);

                float wN  = exp(-(luma(cN)  - origY) * (luma(cN)  - origY) * rangeFactor);
                float wS  = exp(-(luma(cS)  - origY) * (luma(cS)  - origY) * rangeFactor);
                float wW  = exp(-(luma(cW)  - origY) * (luma(cW)  - origY) * rangeFactor);
                float wE  = exp(-(luma(cE)  - origY) * (luma(cE)  - origY) * rangeFactor);
                float wNW = 0.7 * exp(-(luma(cNW) - origY) * (luma(cNW) - origY) * rangeFactor);
                float wNE = 0.7 * exp(-(luma(cNE) - origY) * (luma(cNE) - origY) * rangeFactor);
                float wSW = 0.7 * exp(-(luma(cSW) - origY) * (luma(cSW) - origY) * rangeFactor);
                float wSE = 0.7 * exp(-(luma(cSE) - origY) * (luma(cSE) - origY) * rangeFactor);

                dnSum += cN * wN + cS * wS + cW * wW + cE * wE
                       + cNW * wNW + cNE * wNE + cSW * wSW + cSE * wSE;
                dnWeight += wN + wS + wW + wE + wNW + wNE + wSW + wSE;
                vec3 denoised = dnSum / dnWeight;

                // Blend gently toward denoised base so flat regions stay clean
                vec3 base = mix(orig, denoised, clamp(0.45 * s, 0.0, 0.65));
                float baseY = luma(base);

                // -----------------------------------------------------------------
                // 2. Fine sharpening (halo-free soft-clamped unsharp mask)
                // -----------------------------------------------------------------
                vec3 blurSmall = (cN + cS + cW + cE) * 0.175 + (cNW + cNE + cSW + cSE) * 0.075;
                float fineDetail = baseY - luma(blurSmall);
                // Soft limiter suppresses ringing/halos around high-contrast edges
                float minN = min(min(luma(cN), luma(cS)), min(luma(cW), luma(cE)));
                float maxN = max(max(luma(cN), luma(cS)), max(luma(cW), luma(cE)));
                float localSpan = max(maxN - minN, 0.0);
                float haloGuard = 1.0 - smoothstep(0.18, 0.45, localSpan);
                float skinSharpAtten = mix(1.0, 0.42, skin);
                float sharpAmt = clamp(fineDetail, -0.075, 0.075) * (0.68 * s) * haloGuard * skinSharpAtten;

                // -----------------------------------------------------------------
                // 3. Mid-radius local contrast (clarity, ~3.5px)
                // -----------------------------------------------------------------
                vec2 midR = uTexelSize * 3.5;
                vec3 midBlur = (
                    sampleClamped(uv + vec2( midR.x,  0.0)) +
                    sampleClamped(uv + vec2(-midR.x,  0.0)) +
                    sampleClamped(uv + vec2( 0.0,  midR.y)) +
                    sampleClamped(uv + vec2( 0.0, -midR.y))
                ) * 0.25;
                float midDiff = clamp(baseY - luma(midBlur), -0.14, 0.14);
                float midMask = 1.0 - smoothstep(0.75, 1.0, baseY);
                float clarityAmt = midDiff * (0.34 * s) * midMask * mix(1.0, 0.55, skin);

                // -----------------------------------------------------------------
                // 4. Large-radius local contrast (HDR macro depth, ~11px)
                // -----------------------------------------------------------------
                vec2 lgR = uTexelSize * 11.0;
                vec2 lgD = lgR * 0.707;
                vec3 lgBlur = (
                    sampleClamped(uv + vec2( lgR.x, 0.0)) +
                    sampleClamped(uv + vec2(-lgR.x, 0.0)) +
                    sampleClamped(uv + vec2(0.0,  lgR.y)) +
                    sampleClamped(uv + vec2(0.0, -lgR.y)) +
                    sampleClamped(uv + vec2( lgD.x,  lgD.y)) +
                    sampleClamped(uv + vec2(-lgD.x,  lgD.y)) +
                    sampleClamped(uv + vec2( lgD.x, -lgD.y)) +
                    sampleClamped(uv + vec2(-lgD.x, -lgD.y))
                ) * 0.125;
                float lgDiff = clamp(baseY - luma(lgBlur), -0.18, 0.18);
                float macroAmt = lgDiff * (0.20 * s) * mix(1.0, 0.65, skin);

                // Apply luminance detail while preserving chromatic balance
                float detailDelta = sharpAmt + clarityAmt + macroAmt;
                vec3 color = clamp(base + vec3(detailDelta), 0.0, 1.0);

                // -----------------------------------------------------------------
                // 5. Shadow lift & highlight recovery
                // -----------------------------------------------------------------
                float curY = luma(color);
                float shadowMask = pow(1.0 - clamp(curY, 0.0, 1.0), 2.3);
                float highlightMask = pow(clamp(curY, 0.0, 1.0), 2.6);

                // Lift crushed blacks cleanly without washing out deep shadows
                float lift = shadowMask * 0.075 * s * smoothstep(0.01, 0.08, curY);
                color = clamp(color + vec3(lift), 0.0, 1.0);

                // Soft knee highlight recovery
                vec3 compressed = color / (1.0 + max(color - vec3(0.68), vec3(0.0)) * (0.55 * s));
                color = mix(color, compressed, highlightMask * clamp(s * 0.75, 0.0, 0.85));

                // -----------------------------------------------------------------
                // 6. Vibrance & saturation boost (skin-safe)
                // -----------------------------------------------------------------
                float yNow = luma(color);
                float maxC = max(color.r, max(color.g, color.b));
                float minC = min(color.r, min(color.g, color.b));
                float sat = maxC - minC;
                float vibBoost = (1.0 - sat) * (0.28 * s) * mix(1.0, 0.35, skin);
                float satBoost = 0.12 * s * mix(1.0, 0.32, skin);
                color = mix(vec3(yNow), color, 1.0 + vibBoost + satBoost);

                // -----------------------------------------------------------------
                // 7. Warm yellows / oranges enhancement (cinematic golden punch)
                // -----------------------------------------------------------------
                float warmthGate = clamp((color.r - color.b) * 2.2, 0.0, 1.0)
                                 * smoothstep(0.18, 0.55, yNow)
                                 * mix(1.0, 0.30, skin);
                color.r += warmthGate * 0.045 * s;
                color.g += warmthGate * 0.022 * s;
                color.b -= warmthGate * 0.024 * s;

                // -----------------------------------------------------------------
                // 8. Slight teal cast in shadows (skin-protected)
                // -----------------------------------------------------------------
                float tealMask = (1.0 - smoothstep(0.08, 0.44, yNow))
                               * smoothstep(0.02, 0.12, yNow)
                               * (1.0 - skin * 0.85);
                color.r -= tealMask * 0.024 * s;
                color.g += tealMask * 0.010 * s;
                color.b += tealMask * 0.028 * s;

                // -----------------------------------------------------------------
                // 9. Mild filmic S-curve contrast
                // -----------------------------------------------------------------
                color = clamp(color, 0.0, 1.0);
                vec3 sCurve = color * color * (3.0 - 2.0 * color);
                color = mix(color, sCurve, clamp(0.24 * s, 0.0, 0.34));

                // Final safety clamp
                color = clamp(color, 0.0, 1.0);

                // Draw crisp 1px cyan-white glow line on preview split edge
                if (uSplitX >= 0.0 && abs(uv.x - uSplitX) < uTexelSize.x * 1.5) {
                    color = mix(color, vec3(0.18, 0.77, 0.96), 0.9);
                }

                gl_FragColor = vec4(color, originalSample.a);
            }
        """
    }
}
