package com.example.media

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
import com.example.data.MirrorMode

/**
 * Media3 GLSL effect matching ImageMagick & FFmpeg operations in Preview 1280:
 *  - `huehsv`: magick hald:4 -modulate 100,(sat*100),(hue/1.8+100) (exact HSL hue rotation + sat scale)
 *  - `mirror right`: mirrors the right half of the frame onto the left half
 *  - `flip horizontal`: full horizontal flip
 */
@OptIn(UnstableApi::class)
class ColorTransformGlEffect(
    private val hueDegrees: Float,
    private val saturation: Float = 1.0f,
    private val mirrorMode: MirrorMode = MirrorMode.NONE,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ColorTransformShaderProgram(
            useHdr = useHdr,
            hueCycles = ((hueDegrees / 360f) % 1f + 1f) % 1f,
            saturation = saturation,
            mirrorModeCode = mirrorMode.code.toFloat(),
        )
    }
}

@OptIn(UnstableApi::class)
private class ColorTransformShaderProgram(
    useHdr: Boolean,
    private val hueCycles: Float,
    private val saturation: Float,
    private val mirrorModeCode: Float,
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uHueCycles", hueCycles)
            glProgram.setFloatUniform("uSaturation", saturation)
            glProgram.setFloatUniform("uMirrorMode", mirrorModeCode)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uHueCycles;
            uniform float uSaturation;
            uniform float uMirrorMode;
            varying vec2 vTexSamplingCoord;

            vec3 rgbToHsl(vec3 c) {
                float maxC = max(c.r, max(c.g, c.b));
                float minC = min(c.r, min(c.g, c.b));
                float l = 0.5 * (maxC + minC);
                float d = maxC - minC;
                float s = 0.0;
                float h = 0.0;
                if (d > 1e-5) {
                    s = (l > 0.5) ? (d / (2.0 - maxC - minC)) : (d / (maxC + minC));
                    if (maxC == c.r) {
                        h = (c.g - c.b) / d + (c.g < c.b ? 6.0 : 0.0);
                    } else if (maxC == c.g) {
                        h = (c.b - c.r) / d + 2.0;
                    } else {
                        h = (c.r - c.g) / d + 4.0;
                    }
                    h /= 6.0;
                }
                return vec3(h, s, l);
            }

            float hue2rgb(float p, float q, float t) {
                float tt = t;
                if (tt < 0.0) tt += 1.0;
                if (tt > 1.0) tt -= 1.0;
                if (tt < 1.0 / 6.0) return p + (q - p) * 6.0 * tt;
                if (tt < 0.5) return q;
                if (tt < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - tt) * 6.0;
                return p;
            }

            vec3 hslToRgb(vec3 hsl) {
                float h = hsl.x;
                float s = hsl.y;
                float l = hsl.z;
                if (s < 1e-5) {
                    return vec3(l);
                }
                float q = (l < 0.5) ? (l * (1.0 + s)) : (l + s - l * s);
                float p = 2.0 * l - q;
                float r = hue2rgb(p, q, h + 1.0 / 3.0);
                float g = hue2rgb(p, q, h);
                float b = hue2rgb(p, q, h - 1.0 / 3.0);
                return vec3(r, g, b);
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                if (uMirrorMode > 0.5 && uMirrorMode < 1.5) {
                    // mirror right: copy right half symmetrically onto left half
                    uv.x = 0.5 + abs(uv.x - 0.5);
                } else if (uMirrorMode >= 1.5) {
                    // flip horizontal
                    uv.x = 1.0 - uv.x;
                }

                vec4 src = texture2D(uTexSampler, uv);
                vec3 hsl = rgbToHsl(src.rgb);
                hsl.x = fract(hsl.x + uHueCycles);
                hsl.y = clamp(hsl.y * uSaturation, 0.0, 1.0);
                vec3 rgb = hslToRgb(hsl);
                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), src.a);
            }
        """
    }
}
