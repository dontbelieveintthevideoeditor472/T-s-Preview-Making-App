package com.example.data

import android.net.Uri
import kotlin.math.pow

enum class TvSimSourceMode {
    BUNDLED_MAP,
    PROCEDURAL_CRT,
    OFF,
}

/**
 * Matches exact ffmpeg / editor operations in Preview 1280:
 *  - NONE: untouched
 *  - MIRROR_RIGHT: `mirror right` (mirrors the right half onto the left half)
 *  - FLIP_HORIZONTAL: `flip horizontal` (full left-right horizontal flip)
 */
enum class MirrorMode(val label: String, val code: Int) {
    NONE("Normal", 0),
    MIRROR_RIGHT("Mirror Right", 1),
    FLIP_HORIZONTAL("Flip Horizontal", 2),
}

enum class AccentRole {
    CYAN,
    AMBER,
    MAGENTA,
    VIOLET,
    BLUE,
}

data class ClipRecipeStep(
    val orderIndex: Int,
    val slotLabel: String,
    val displayName: String,
    /** Relative length of source snippet `0v` (1.0f = e, 0.5f = e/2). */
    val durationScale: Float,
    /** Exact hue rotation in degrees matching ImageMagick `-modulate 100,sat*100,hue/1.8+100`. */
    val hueDegrees: Float,
    /** Saturation multiplier matching ImageMagick `satarg1 / 100`. */
    val saturation: Float = 1.0f,
    val mirrorMode: MirrorMode = MirrorMode.NONE,
    val pitchSemitones: Float = 0f,
    val applyTvSim: Boolean = false,
    /** Default FFmpeg tvsim linesync value for this clip (`eq=contrast='(1-linesync)*3'`). */
    val defaultLineSync: Float = 0.75f,
    val accentRole: AccentRole = AccentRole.CYAN,
) {
    val pitchFactor: Float
        get() = 2.0.pow((pitchSemitones / 12.0)).toFloat().coerceIn(0.5f, 2.0f)

    val pitchLabel: String
        get() = when {
            pitchSemitones > 0f -> "+${pitchSemitones.toInt()} st"
            pitchSemitones < 0f -> "${pitchSemitones.toInt()} st"
            else -> "0 st"
        }

    val hueLabel: String
        get() = if (hueDegrees % 1f == 0f) "${hueDegrees.toInt()}°" else "${hueDegrees}°"

    val durationTag: String
        get() = if (durationScale < 0.75f) "e/2" else "e"
}

/**
 * Exact Preview 1280 pipeline recipe:
 *   snip 0v s s+e
 *   1v: copy 0v (e)
 *   2v: huehsv 45, pitch +1 (e)
 *   3v: mirror right, huehsv 180, tvsim linesync=0.75, pitch -2 (e)
 *   5v: snip 0 e/2 (e/2)
 *   6v: flip horizontal, huehsv 22.5, pitch +2 (e/2)
 *   7v: huehsv 45, pitch +1 (e/2)
 *   8v: flip horizontal, huehsv hue=108.30 sat=1.3, pitch +3 (e/2)
 *   9v: huehsv 180, pitch -2 (e/2)
 *   10v: flip horizontal (e/2)
 *   concatmultiple 1v 2v 3v 2v 5v 6v 7v 8v 9v 10v 7v 8v
 *
 * Total duration = 4*e + 8*(e/2) = 8*e
 */
object PreviewRecipe {
    val steps: List<ClipRecipeStep> = listOf(
        ClipRecipeStep(0, "1v", "Original (0v)", 1.0f, 0f, 1.0f, MirrorMode.NONE, 0f, false, 0.75f, AccentRole.CYAN),
        ClipRecipeStep(1, "2v", "Hue 45° · Pitch +1", 1.0f, 45f, 1.0f, MirrorMode.NONE, 1f, false, 0.75f, AccentRole.AMBER),
        ClipRecipeStep(2, "3v", "Mirror Right · TVSim", 1.0f, 180f, 1.0f, MirrorMode.MIRROR_RIGHT, -2f, true, 0.75f, AccentRole.MAGENTA),
        ClipRecipeStep(3, "2v", "Hue 45° · Pitch +1", 1.0f, 45f, 1.0f, MirrorMode.NONE, 1f, false, 0.75f, AccentRole.AMBER),
        ClipRecipeStep(4, "5v", "Half-Clip Reset", 0.5f, 0f, 1.0f, MirrorMode.NONE, 0f, false, 0.75f, AccentRole.BLUE),
        ClipRecipeStep(5, "6v", "Flip H · Hue 22.5°", 0.5f, 22.5f, 1.0f, MirrorMode.FLIP_HORIZONTAL, 2f, false, 0.75f, AccentRole.CYAN),
        ClipRecipeStep(6, "7v", "Hue 45° · Pitch +1", 0.5f, 45f, 1.0f, MirrorMode.NONE, 1f, false, 0.75f, AccentRole.AMBER),
        ClipRecipeStep(7, "8v", "Flip H · 108.3° Sat 1.3", 0.5f, 108.30f, 1.3f, MirrorMode.FLIP_HORIZONTAL, 3f, false, 0.75f, AccentRole.VIOLET),
        ClipRecipeStep(8, "9v", "Hue 180° · Pitch -2", 0.5f, 180f, 1.0f, MirrorMode.NONE, -2f, false, 0.75f, AccentRole.MAGENTA),
        ClipRecipeStep(9, "10v", "Flip H · Clean", 0.5f, 0f, 1.0f, MirrorMode.FLIP_HORIZONTAL, 0f, false, 0.75f, AccentRole.BLUE),
        ClipRecipeStep(10, "7v", "Hue 45° · Pitch +1", 0.5f, 45f, 1.0f, MirrorMode.NONE, 1f, false, 0.75f, AccentRole.AMBER),
        ClipRecipeStep(11, "8v", "Flip H · 108.3° Sat 1.3", 0.5f, 108.30f, 1.3f, MirrorMode.FLIP_HORIZONTAL, 3f, false, 0.75f, AccentRole.VIOLET),
    )

    val sequenceString: String = steps.joinToString(" · ") { it.slotLabel }
}

data class SourceVideoInfo(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
) {
    val durationSec: Float
        get() = (durationMs / 1000f).coerceAtLeast(0.1f)

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "Unknown"
}

data class ExportedPreview(
    val id: String,
    val fileName: String,
    val localPath: String?,
    val contentUri: Uri?,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val createdAtMs: Long,
    val savedToPreviews: Boolean,
    val tvSimModeLabel: String,
)

data class TvSimMapData(
    val frames: Int,
    val rows: Int,
    val durationSec: Float,
    val pixels: ByteArray,
    val meanNormalized: Float,
) {
    fun sampleNormalized(timeSec: Float, v: Float): Float {
        if (frames <= 0 || rows <= 0 || pixels.isEmpty()) return 0.5f
        val wrappedTime = ((timeSec % durationSec) + durationSec) % durationSec
        val u = (wrappedTime / durationSec) * frames
        val x0 = u.toInt().coerceIn(0, frames - 1)
        val x1 = (x0 + 1) % frames
        val tx = u - x0

        val vf = v.coerceIn(0f, 1f) * (rows - 1)
        val y0 = vf.toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val ty = vf - y0

        val p00 = (pixels[y0 * frames + x0].toInt() and 0xFF) / 255f
        val p10 = (pixels[y0 * frames + x1].toInt() and 0xFF) / 255f
        val p01 = (pixels[y1 * frames + x0].toInt() and 0xFF) / 255f
        val p11 = (pixels[y1 * frames + x1].toInt() and 0xFF) / 255f

        val top = p00 + (p10 - p00) * tx
        val bottom = p01 + (p11 - p01) * tx
        return top + (bottom - top) * ty
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TvSimMapData) return false
        return frames == other.frames &&
            rows == other.rows &&
            durationSec == other.durationSec &&
            meanNormalized == other.meanNormalized &&
            pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = frames
        result = 31 * result + rows
        result = 31 * result + durationSec.hashCode()
        result = 31 * result + meanNormalized.hashCode()
        result = 31 * result + pixels.contentHashCode()
        return result
    }
}

sealed interface ProcessingState {
    data object Idle : ProcessingState
    data class Processing(
        val progress: Float,
        val currentLabel: String,
        val currentClipIndex: Int,
        val totalClips: Int,
    ) : ProcessingState
    data class Completed(val preview: ExportedPreview) : ProcessingState
    data class Error(val message: String) : ProcessingState
}
