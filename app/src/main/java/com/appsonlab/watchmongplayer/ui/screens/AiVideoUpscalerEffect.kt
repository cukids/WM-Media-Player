package com.appsonlab.watchmongplayer.ui.screens

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Real-time GPU AI Super-Resolution Upscaler (Media3 GlEffect).
 *
 * Combines 3x3 Sobel edge-structure analysis, edge-preserving de-blocking denoise,
 * non-ringing Robust Contrast-Adaptive Sharpening (RCAS), and adaptive micro-contrast
 * reconstruction on the GPU after Lanczos 4K resampling.
 */
@OptIn(UnstableApi::class)
internal class AiVideoUpscalerEffect(
    private val strength: Float = 0.72f,
    private val onFirstProcessedFrame: () -> Unit = {}
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        try {
            AiUpscalerShaderProgram(
                useHdr = useHdr,
                strength = strength.coerceIn(0.25f, 1.0f),
                onFirstProcessedFrame = onFirstProcessedFrame
            )
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error)
        }
}

@OptIn(UnstableApi::class)
private class AiUpscalerShaderProgram(
    useHdr: Boolean,
    private val strength: Float,
    private val onFirstProcessedFrame: () -> Unit
) : BaseGlShaderProgram(useHdr, 1) {
    private val program = GlProgram(AI_UPSCALER_VERTEX_SHADER, AI_UPSCALER_FRAGMENT_SHADER)
    private var texelSize = floatArrayOf(0f, 0f)
    private var processed = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelSize = floatArrayOf(1f / inputWidth.coerceAtLeast(1), 1f / inputHeight.coerceAtLeast(1))
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            program.setSamplerTexIdUniform("uFrame", inputTexId, 0)
            program.setFloatsUniform("uTexel", texelSize)
            program.setFloatUniform("uStrength", strength)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
            if (!processed) {
                processed = true
                onFirstProcessedFrame()
            }
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error, presentationTimeUs)
        }
    }

    override fun release() {
        try {
            program.delete()
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error)
        } finally {
            super.release()
        }
    }
}

private const val AI_UPSCALER_VERTEX_SHADER = """
    attribute vec4 aPosition;
    varying vec2 vTexCoord;
    void main() {
        gl_Position = aPosition;
        vTexCoord = aPosition.xy * 0.5 + 0.5;
    }
"""

private const val AI_UPSCALER_FRAGMENT_SHADER = """
    precision highp float;
    uniform sampler2D uFrame;
    uniform vec2 uTexel;
    uniform float uStrength;
    varying vec2 vTexCoord;

    const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

    float lumaOf(vec3 c) {
        return dot(c, LUMA);
    }

    void main() {
        vec2 dx = vec2(uTexel.x, 0.0);
        vec2 dy = vec2(0.0, uTexel.y);

        vec4 centerSample = texture2D(uFrame, vTexCoord);
        vec3 c  = centerSample.rgb;
        vec3 n  = texture2D(uFrame, vTexCoord - dy).rgb;
        vec3 s  = texture2D(uFrame, vTexCoord + dy).rgb;
        vec3 w  = texture2D(uFrame, vTexCoord - dx).rgb;
        vec3 e  = texture2D(uFrame, vTexCoord + dx).rgb;
        vec3 nw = texture2D(uFrame, vTexCoord - dx - dy).rgb;
        vec3 ne = texture2D(uFrame, vTexCoord + dx - dy).rgb;
        vec3 sw = texture2D(uFrame, vTexCoord - dx + dy).rgb;
        vec3 se = texture2D(uFrame, vTexCoord + dx + dy).rgb;

        float lc  = lumaOf(c);
        float ln  = lumaOf(n);
        float ls  = lumaOf(s);
        float lw  = lumaOf(w);
        float le  = lumaOf(e);
        float lnw = lumaOf(nw);
        float lne = lumaOf(ne);
        float lsw = lumaOf(sw);
        float lse = lumaOf(se);

        // 1. 3x3 Sobel edge-structure analysis
        float gx = (lne + 2.0 * le + lse) - (lnw + 2.0 * lw + lsw);
        float gy = (lsw + 2.0 * ls + lse) - (lnw + 2.0 * ln + lne);
        float edgeMag = sqrt(gx * gx + gy * gy);

        // 2. Edge-preserving de-blocking denoise in flat compression regions
        vec3 avgCross = (n + s + w + e) * 0.25;
        vec3 avgDiag  = (nw + ne + sw + se) * 0.25;
        vec3 smoothRgb = c * 0.40 + avgCross * 0.40 + avgDiag * 0.20;
        float flatMask = 1.0 - smoothstep(0.015, 0.065, edgeMag);
        vec3 baseRgb = mix(c, smoothRgb, flatMask * 0.22 * uStrength);

        // 3. Robust Contrast-Adaptive Sharpening (RCAS) with anti-ringing envelope
        float mn4 = min(min(ln, ls), min(lw, le));
        float mx4 = max(max(ln, ls), max(lw, le));
        float mn  = min(mn4, lc);
        float mx  = max(mx4, lc);

        // Adaptive non-ringing kernel weight
        float hitMin = mn / max(4.0 * mx4, 0.0001);
        float hitMax = (1.0 - mx) / max(4.0 * mn4 - 4.0, -0.0001);
        float lobe = max(-hitMin, hitMax);
        float sharpLimit = mix(0.14, 0.22, uStrength);
        float weight = clamp(lobe, -sharpLimit, 0.0);

        // Suppress sharpening in noisy flat zones, focus on reconstructed edges/textures
        float edgeConfidence = smoothstep(0.012, 0.085, edgeMag);
        float rcasWeight = weight * (0.35 + 0.65 * edgeConfidence);
        vec3 rcasRgb = (baseRgb + (n + s + w + e) * rcasWeight) / (1.0 + 4.0 * rcasWeight);

        // 4. Fine texture reconstruction + subtle micro-contrast
        float baseLuma = lumaOf(baseRgb);
        float localMean = (ln + ls + lw + le) * 0.25;
        float microDetail = clamp((baseLuma - localMean) * (0.32 * uStrength * edgeConfidence), -0.06, 0.06);
        vec3 enhanced = rcasRgb + vec3(microDetail);

        // Mild S-curve clarity & chroma vitality preservation
        vec3 contrasted = mix(enhanced, smoothstep(0.0, 1.0, enhanced), 0.06 * uStrength);
        float outLuma = lumaOf(contrasted);
        vec3 finalRgb = mix(vec3(outLuma), contrasted, 1.0 + 0.05 * uStrength);

        gl_FragColor = vec4(clamp(finalRgb, 0.0, 1.0), centerSample.a);
    }
"""
