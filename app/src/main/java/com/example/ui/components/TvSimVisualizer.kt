package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ClipRecipeStep
import com.example.data.MirrorMode
import com.example.data.TvSimMapData
import com.example.data.TvSimMapRepository
import com.example.data.TvSimSourceMode
import com.example.ui.theme.ChromaMagenta
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Live 16:9 monitor previewing the exact Preview 1280 clip math:
 *  - mirror right (copies right half onto left half) / flip horizontal
 *  - huehsv hue rotation & saturation multiplier
 *  - exact FFmpeg tvsim eq=contrast='(1-linesync)*3' + displace=edge=2 wrap
 */
@Composable
fun TvSimPreviewMonitor(
    thumbnail: Bitmap?,
    mapData: TvSimMapData?,
    tvSimMode: TvSimSourceMode,
    lineSync: Float,
    scanlines: Boolean,
    chromaShift: Boolean,
    selectedStep: ClipRecipeStep,
    timeSec: Float,
    modifier: Modifier = Modifier,
) {
    val huePaint = remember(selectedStep.hueDegrees, selectedStep.saturation) {
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                buildHueSaturationMatrix(selectedStep.hueDegrees, selectedStep.saturation),
            )
        }
    }

    val preparedBitmap = remember(thumbnail, selectedStep.mirrorMode) {
        if (thumbnail == null) {
            null
        } else {
            applyMirrorBitmap(thumbnail, selectedStep.mirrorMode)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0A0B0E)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bands = 56
            val bandH = h / bands
            val tvSimActive = tvSimMode != TvSimSourceMode.OFF && selectedStep.applyTvSim
            val eqContrast = ((1f - lineSync) * 3f).coerceIn(0f, 3f)

            if (preparedBitmap != null) {
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val srcW = preparedBitmap.width
                    val srcH = preparedBitmap.height
                    for (i in 0 until bands) {
                        val v = (i + 0.5f) / bands
                        val shiftNorm = if (tvSimActive) {
                            computeFfmpegShiftNormalized(tvSimMode, mapData, timeSec, v, eqContrast)
                        } else {
                            0f
                        }
                        val shiftPx = -shiftNorm * w
                        val srcY0 = ((i.toFloat() / bands) * srcH).roundToInt().coerceIn(0, srcH - 1)
                        val srcY1 = (((i + 1).toFloat() / bands) * srcH).roundToInt().coerceIn(srcY0 + 1, srcH)
                        val srcRect = android.graphics.Rect(0, srcY0, srcW, srcY1)
                        val dstY0 = i * bandH
                        val dstY1 = dstY0 + bandH + 1f

                        // Wrap draw (edge=2) so edges loop seamlessly with no black gap
                        var baseOffset = shiftPx % w
                        if (baseOffset > 0f) baseOffset -= w
                        val dstMain = android.graphics.RectF(baseOffset, dstY0, baseOffset + w, dstY1)
                        val dstWrap = android.graphics.RectF(baseOffset + w, dstY0, baseOffset + 2f * w, dstY1)
                        native.drawBitmap(preparedBitmap, srcRect, dstMain, huePaint)
                        if (baseOffset + w < w + 1f) {
                            native.drawBitmap(preparedBitmap, srcRect, dstWrap, huePaint)
                        }

                        if (chromaShift && tvSimActive) {
                            val ca = 0.004f * w + kotlin.math.abs(shiftPx) * 0.12f
                            drawRect(
                                color = ChromaMagenta.copy(alpha = 0.08f),
                                topLeft = Offset(ca, dstY0),
                                size = Size(w, bandH),
                            )
                        }
                    }
                }
            } else {
                // SMPTE test bars demonstrating mirror right, flip horizontal, huehsv, and exact edge=2 tvsim wrap
                val baseBars = listOf(
                    Color(0xFFDDE3EC),
                    Color(0xFFF5C842),
                    Color(0xFF00E5C3),
                    Color(0xFF4CD964),
                    Color(0xFFFF4D8D),
                    Color(0xFFFF5252),
                    Color(0xFF3E8CFF),
                ).map { shiftColorHueSat(it, selectedStep.hueDegrees, selectedStep.saturation) }

                val cols = 28
                val colW = w / cols
                for (i in 0 until bands) {
                    val v = (i + 0.5f) / bands
                    val shiftNorm = if (tvSimActive) {
                        computeFfmpegShiftNormalized(tvSimMode, mapData, timeSec, v, eqContrast)
                    } else {
                        0f
                    }
                    val y = i * bandH
                    for (c in 0 until cols) {
                        var u = (c + 0.5f) / cols
                        // edge=2 horizontal wrap
                        u = ((u + shiftNorm) % 1f + 1f) % 1f
                        // Apply exact mirror / flip mode
                        u = when (selectedStep.mirrorMode) {
                            MirrorMode.NONE -> u
                            MirrorMode.MIRROR_RIGHT -> 0.5f + kotlin.math.abs(u - 0.5f)
                            MirrorMode.FLIP_HORIZONTAL -> 1f - u
                        }
                        val barIdx = (u * baseBars.size).toInt().coerceIn(0, baseBars.lastIndex)
                        drawRect(
                            color = baseBars[barIdx],
                            topLeft = Offset(c * colW, y),
                            size = Size(colW + 1f, bandH + 1f),
                        )
                    }
                    if (chromaShift && tvSimActive) {
                        val edgeAlpha = (kotlin.math.abs(shiftNorm) * 1.4f).coerceIn(0f, 0.22f)
                        drawRect(
                            color = ChromaMagenta.copy(alpha = edgeAlpha),
                            topLeft = Offset(0f, y),
                            size = Size(w, bandH * 0.45f),
                        )
                    }
                }
            }

            if (scanlines && tvSimActive) {
                var sy = 0f
                while (sy < h) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.14f),
                        topLeft = Offset(0f, sy),
                        size = Size(w, 2f),
                    )
                    sy += 6f
                }
            }
        }

        // Top-left live clip badge
        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.8f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                tvSimMode != TvSimSourceMode.OFF && selectedStep.applyTvSim -> ChromaMagenta
                                else -> PhosphorCyan
                            },
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${selectedStep.slotLabel} (${selectedStep.durationTag}) · ${selectedStep.hueLabel} · ${selectedStep.mirrorMode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextPrimary,
                )
            }
        }

        // Bottom-right TVSim / Pitch badge
        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
        ) {
            Text(
                text = if (selectedStep.applyTvSim && tvSimMode != TvSimSourceMode.OFF) {
                    String.format(Locale.US, "TVSIM linesync=%.2f · %s", lineSync, selectedStep.pitchLabel)
                } else {
                    "PITCH ${selectedStep.pitchLabel} · ${String.format(Locale.US, "%.2fs", timeSec % 20f)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (selectedStep.applyTvSim) SignalAmber else PhosphorCyan,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Displays the actual rolling grayscale horizontal bands extracted from the uploaded
 * tv_sim_displacement_map_9dfbe04e.mov WITH FFmpeg eq=contrast='(1-linesync)*3' applied live!
 */
@Composable
fun TvSimMapVisualizerCard(
    mapData: TvSimMapData?,
    tvSimMode: TvSimSourceMode,
    lineSync: Float,
    timeSec: Float,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eqContrast = ((1f - lineSync) * 3f).coerceIn(0f, 3f)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = PhosphorCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = "TVSim displacement map",
                            tint = PhosphorCyan,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = TvSimMapRepository.SOURCE_DISPLAY_NAME,
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = if (mapData != null) {
                                String.format(
                                    Locale.US,
                                    "eq contrast=%.2f · %df · %.2fs · edge=2 wrap",
                                    eqContrast,
                                    mapData.frames,
                                    mapData.durationSec,
                                )
                            } else {
                                "Loading displacement map asset…"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("tvsim_map_play_toggle"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = PhosphorCyan,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1.7f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceElevated),
                ) {
                    val rows = 40
                    val rowH = size.height / rows
                    for (r in 0 until rows) {
                        val v = (r + 0.5f) / rows
                        val raw = when (tvSimMode) {
                            TvSimSourceMode.OFF -> 0.5f
                            TvSimSourceMode.BUNDLED_MAP ->
                                mapData?.sampleNormalized(timeSec, v) ?: 0.5f
                            TvSimSourceMode.PROCEDURAL_CRT -> proceduralMapByte(v, timeSec)
                        }
                        val xEq = ((raw - 0.5f) * eqContrast + 0.5f).coerceIn(0f, 1f)
                        drawRect(
                            color = Color(xEq, xEq, xEq, 1f),
                            topLeft = Offset(0f, r * rowH),
                            size = Size(size.width, rowH + 0.8f),
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0A0B0E)),
                ) {
                    val midX = size.width * 0.5f
                    drawLine(
                        color = StudioBorder,
                        start = Offset(midX, 0f),
                        end = Offset(midX, size.height),
                        strokeWidth = 1.5f,
                    )
                    val path = Path()
                    val samples = 48
                    for (i in 0..samples) {
                        val v = i.toFloat() / samples
                        val shiftNorm = computeFfmpegShiftNormalized(tvSimMode, mapData, timeSec, v, eqContrast)
                        val x = midX + (shiftNorm / 0.12f).coerceIn(-1f, 1f) * (size.width * 0.44f)
                        val y = v * size.height
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = if (tvSimMode == TvSimSourceMode.OFF) StudioTextSecondary else ChromaMagenta,
                        style = Stroke(width = 3f),
                    )
                }
            }
        }
    }
}

@Composable
fun rememberTvSimClock(isPlaying: Boolean, durationSec: Float = 19.983333f): Float {
    var timeSec by remember { mutableFloatStateOf(1.2f) }
    LaunchedEffect(isPlaying, durationSec) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    timeSec = (timeSec + dt) % durationSec.coerceAtLeast(1f)
                }
                lastNanos = frameNanos
            }
        }
    }
    return timeSec
}

private fun proceduralMapByte(v: Float, timeSec: Float): Float {
    val w1 = sin(v * 18.0 + timeSec * 5.2) * 0.22
    val w2 = sin(v * 42.0 - timeSec * 9.7) * 0.14
    val w3 = sin(v * 7.5 + timeSec * 1.9) * 0.12
    return (0.5 + w1 + w2 + w3).toFloat().coerceIn(0f, 1f)
}

private fun computeFfmpegShiftNormalized(
    mode: TvSimSourceMode,
    mapData: TvSimMapData?,
    timeSec: Float,
    v: Float,
    eqContrast: Float,
): Float {
    val raw = when (mode) {
        TvSimSourceMode.OFF -> return 0f
        TvSimSourceMode.BUNDLED_MAP -> mapData?.sampleNormalized(timeSec, v) ?: 0.5f
        TvSimSourceMode.PROCEDURAL_CRT -> proceduralMapByte(v, timeSec)
    }
    val xEq = ((raw - 0.5f) * eqContrast + 0.5f).coerceIn(0f, 1f)
    return (xEq - 0.5019608f) * (255f / 1280f)
}

private fun applyMirrorBitmap(src: Bitmap, mode: MirrorMode): Bitmap {
    if (mode == MirrorMode.NONE) return src
    val w = src.width
    val h = src.height
    return when (mode) {
        MirrorMode.NONE -> src
        MirrorMode.FLIP_HORIZONTAL -> {
            val matrix = android.graphics.Matrix().apply { postScale(-1f, 1f, w / 2f, h / 2f) }
            Bitmap.createBitmap(src, 0, 0, w, h, matrix, true)
        }
        MirrorMode.MIRROR_RIGHT -> {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val halfW = w / 2
            val rightSrc = android.graphics.Rect(halfW, 0, w, h)
            val rightDst = android.graphics.Rect(halfW, 0, w, h)
            canvas.drawBitmap(src, rightSrc, rightDst, null)
            canvas.save()
            canvas.scale(-1f, 1f, halfW.toFloat(), 0f)
            val leftMirrorDst = android.graphics.Rect(halfW, 0, w, h)
            canvas.drawBitmap(src, rightSrc, leftMirrorDst, null)
            canvas.restore()
            out
        }
    }
}

private fun buildHueSaturationMatrix(hueDegrees: Float, saturation: Float): ColorMatrix {
    val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
    val rad = hueDegrees * (PI / 180.0)
    val cosVal = cos(rad).toFloat()
    val sinVal = sin(rad).toFloat()
    val lumR = 0.213f
    val lumG = 0.715f
    val lumB = 0.072f
    val hueMatrix = ColorMatrix(
        floatArrayOf(
            lumR + cosVal * (1 - lumR) + sinVal * (-lumR),
            lumG + cosVal * (-lumG) + sinVal * (-lumG),
            lumB + cosVal * (-lumB) + sinVal * (1 - lumB),
            0f, 0f,
            lumR + cosVal * (-lumR) + sinVal * 0.143f,
            lumG + cosVal * (1 - lumG) + sinVal * 0.140f,
            lumB + cosVal * (-lumB) + sinVal * (-0.283f),
            0f, 0f,
            lumR + cosVal * (-lumR) + sinVal * (-(1 - lumR)),
            lumG + cosVal * (-lumG) + sinVal * lumG,
            lumB + cosVal * (1 - lumB) + sinVal * lumB,
            0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    satMatrix.postConcat(hueMatrix)
    return satMatrix
}

private fun shiftColorHueSat(color: Color, degrees: Float, saturation: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.rgb(
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt(),
        ),
        hsv,
    )
    hsv[0] = ((hsv[0] + degrees) % 360f + 360f) % 360f
    hsv[1] = (hsv[1] * saturation).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}
