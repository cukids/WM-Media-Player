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

@OptIn(UnstableApi::class)
internal class VideoDetailEffect(private val onFirstProcessedFrame: () -> Unit) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        try {
            DetailShader(useHdr, onFirstProcessedFrame)
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException(error)
        }
}

@OptIn(UnstableApi::class)
private class DetailShader(
    useHdr: Boolean,
    private val onFirstProcessedFrame: () -> Unit
) : BaseGlShaderProgram(useHdr, 1) {
    private val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    private var texelSize = floatArrayOf(0f, 0f)
    private var processed = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelSize = floatArrayOf(1f / inputWidth, 1f / inputHeight)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), 4)
            program.setSamplerTexIdUniform("uFrame", inputTexId, 0)
            program.setFloatsUniform("uTexel", texelSize)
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

private const val VERTEX_SHADER = """
    attribute vec4 aPosition;
    varying vec2 vTexCoord;
    void main() {
        gl_Position = aPosition;
        vTexCoord = aPosition.xy * 0.5 + 0.5;
    }
"""

private const val FRAGMENT_SHADER = """
    precision highp float;
    uniform sampler2D uFrame;
    uniform vec2 uTexel;
    varying vec2 vTexCoord;
    const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

    void main() {
        vec4 center = texture2D(uFrame, vTexCoord);
        vec2 dx = vec2(uTexel.x, 0.0);
        vec2 dy = vec2(0.0, uTexel.y);
        vec3 neighbors = (texture2D(uFrame, vTexCoord - dx).rgb
                       + texture2D(uFrame, vTexCoord + dx).rgb
                       + texture2D(uFrame, vTexCoord - dy).rgb
                       + texture2D(uFrame, vTexCoord + dy).rgb) * 0.25;
        float detail = dot(center.rgb - neighbors, LUMA);
        float gain = smoothstep(0.004, 0.018, abs(detail)) * 0.40;
        float correction = clamp(detail * gain, -0.055, 0.055);
        gl_FragColor = vec4(clamp(center.rgb + vec3(correction), 0.0, 1.0), center.a);
    }
"""
