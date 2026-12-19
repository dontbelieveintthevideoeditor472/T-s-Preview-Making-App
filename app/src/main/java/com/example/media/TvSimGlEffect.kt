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
import com.example.data.TvSimMapData
import java.nio.ByteBuffer

/**
 * Exact GLSL port of Preview 1280's FFmpeg tvsim filter:
 *   [d]scale=1280:1280,eq=contrast='(1-linesync)*3':eval=frame,format=bgr32[x];
 *   color=s=1280x1280:c=gray,format=bgr32[y];
 *   [00][x][y]displace=edge=2
 *
 * Uses the bundled displacement texture baked directly from tv_sim_displacement_map_9dfbe04e.mov
 * (600 frames x 240 rows, 19.98s) looped seamlessly across time.
 */
@OptIn(UnstableApi::class)
class TvSimGlEffect(
    private val mapData: TvSimMapData?,
    private val useBundledMap: Boolean,
    private val lineSync: Float = 0.75f,
    private val timeOffsetSec: Float = 0f,
    private val enableScanlines: Boolean = false,
    private val enableChromaShift: Boolean = false,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return TvSimShaderProgram(
            useHdr = useHdr,
            mapData = mapData,
            useBundledMap = useBundledMap && mapData != null,
            lineSync = lineSync.coerceIn(0f, 1f),
            timeOffsetSec = timeOffsetSec,
            enableScanlines = enableScanlines,
            enableChromaShift = enableChromaShift,
        )
    }
}

@OptIn(UnstableApi::class)
private class TvSimShaderProgram(
    useHdr: Boolean,
    private val mapData: TvSimMapData?,
    private val useBundledMap: Boolean,
    private val lineSync: Float,
    private val timeOffsetSec: Float,
    private val enableScanlines: Boolean,
    private val enableChromaShift: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {

    private var dispTexId: Int = 0
    private var outputHeight: Int = 1280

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

    init {
        dispTexId = uploadDisplacementTexture(mapData)
    }

    private fun uploadDisplacementTexture(data: TvSimMapData?): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texId = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)

        if (data != null && data.frames > 0 && data.rows > 0) {
            val buffer = ByteBuffer.allocateDirect(data.pixels.size).apply {
                put(data.pixels)
                position(0)
            }
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_LUMINANCE,
                data.frames,
                data.rows,
                0,
                GLES20.GL_LUMINANCE,
                GLES20.GL_UNSIGNED_BYTE,
                buffer,
            )
        } else {
            val neutral = ByteBuffer.allocateDirect(1).apply {
                put(128.toByte())
                position(0)
            }
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_LUMINANCE,
                1,
                1,
                0,
                GLES20.GL_LUMINANCE,
                GLES20.GL_UNSIGNED_BYTE,
                neutral,
            )
        }
        return texId
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputHeight = inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val timeSec = (presentationTimeUs / 1_000_000.0f) + timeOffsetSec
            val mapDuration = mapData?.durationSec ?: 19.983333f
            val eqContrast = ((1.0f - lineSync) * 3.0f).coerceIn(0f, 3f)

            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setSamplerTexIdUniform("uDispMap", dispTexId, 1)
            glProgram.setFloatUniform("uTimeSec", timeSec)
            glProgram.setFloatUniform("uMapDurationSec", mapDuration)
            glProgram.setFloatUniform("uEqContrast", eqContrast)
            glProgram.setFloatUniform("uUseMap", if (useBundledMap) 1.0f else 0.0f)
            glProgram.setFloatUniform("uScanlines", if (enableScanlines) 1.0f else 0.0f)
            glProgram.setFloatUniform("uChromaShift", if (enableChromaShift) 1.0f else 0.0f)
            glProgram.setFloatUniform("uOutputHeight", outputHeight.toFloat())
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        if (dispTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(dispTexId), 0)
            dispTexId = 0
        }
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
            uniform sampler2D uDispMap;
            uniform float uTimeSec;
            uniform float uMapDurationSec;
            uniform float uEqContrast;
            uniform float uUseMap;
            uniform float uScanlines;
            uniform float uChromaShift;
            uniform float uOutputHeight;
            varying vec2 vTexSamplingCoord;

            float proceduralMapByte(float y, float t) {
                float w1 = sin(y * 18.0 + t * 5.2) * 0.22;
                float w2 = sin(y * 42.0 - t * 9.7) * 0.14;
                float w3 = sin(y * 7.5 + t * 1.9) * 0.12;
                return clamp(0.5 + w1 + w2 + w3, 0.0, 1.0);
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                float raw;
                if (uUseMap > 0.5) {
                    float uTime = fract(uTimeSec / uMapDurationSec);
                    raw = texture2D(uDispMap, vec2(uTime, 1.0 - uv.y)).r;
                } else {
                    raw = proceduralMapByte(uv.y, uTimeSec);
                }

                // FFmpeg eq=contrast='(1-linesync)*3' scales around 0.5
                float xEq = clamp((raw - 0.5) * uEqContrast + 0.5, 0.0, 1.0);

                // FFmpeg displace=edge=2 on 1280x1280: pixel delta = (x*255 - 128), wrapped with edge=2
                float shiftX = (xEq - 0.5019608) * (255.0 / 1280.0);
                vec2 wrappedUv = vec2(fract(uv.x + shiftX), uv.y);

                vec3 rgb;
                if (uChromaShift > 0.5) {
                    float ca = 0.004 + abs(shiftX) * 0.12;
                    float r = texture2D(uTexSampler, vec2(fract(wrappedUv.x + ca), wrappedUv.y)).r;
                    float g = texture2D(uTexSampler, wrappedUv).g;
                    float b = texture2D(uTexSampler, vec2(fract(wrappedUv.x - ca), wrappedUv.y)).b;
                    rgb = vec3(r, g, b);
                } else {
                    rgb = texture2D(uTexSampler, wrappedUv).rgb;
                }

                if (uScanlines > 0.5) {
                    float line = sin(uv.y * uOutputHeight * 1.65) * 0.5 + 0.5;
                    rgb *= 0.86 + 0.14 * line;
                }

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
            }
        """
    }
}
