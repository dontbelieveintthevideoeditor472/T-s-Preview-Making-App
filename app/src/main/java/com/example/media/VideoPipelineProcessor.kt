package com.example.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.ClipRecipeStep
import com.example.data.MirrorMode
import com.example.data.PreviewRecipe
import com.example.data.SourceVideoInfo
import com.example.data.TvSimMapData
import com.example.data.TvSimSourceMode
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToLong

data class PipelineRenderConfig(
    val source: SourceVideoInfo,
    val trimStartSec: Float,
    val trimDurationSec: Float,
    val tvSimMode: TvSimSourceMode,
    val lineSync: Float,
    val tvSimScanlines: Boolean,
    val tvSimChromaShift: Boolean,
    val includeAudioPitch: Boolean,
    val mapData: TvSimMapData?,
    val outputFile: File,
    val steps: List<ClipRecipeStep> = PreviewRecipe.steps,
)

@OptIn(UnstableApi::class)
class VideoPipelineProcessor(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun cancel() {
        mainHandler.post {
            activeTransformer?.cancel()
            activeTransformer = null
        }
    }

    suspend fun render(
        config: PipelineRenderConfig,
        onProgress: (progress: Float, clipIndex: Int, label: String) -> Unit,
    ): File = suspendCancellableCoroutine { continuation ->
        val startMs = (config.trimStartSec * 1000f).toLong()
            .coerceIn(0L, (config.source.durationMs - 200L).coerceAtLeast(0L))
        val baseDurationMs = (config.trimDurationSec * 1000f).toLong()
            .coerceIn(200L, (config.source.durationMs - startMs).coerceAtLeast(200L))

        val editedItems = config.steps.map { step ->
            val clipDurationMs = (baseDurationMs * step.durationScale).roundToLong()
                .coerceAtLeast(100L)
            val endMs = (startMs + clipDurationMs)
                .coerceIn(startMs + 100L, config.source.durationMs.coerceAtLeast(startMs + 100L))

            val clippedMediaItem = MediaItem.Builder()
                .setUri(config.source.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build(),
                )
                .build()

            val videoEffects = buildList<Effect> {
                val needsColorOrMirror = step.hueDegrees != 0f ||
                    step.saturation != 1.0f ||
                    step.mirrorMode != MirrorMode.NONE
                if (needsColorOrMirror) {
                    add(
                        ColorTransformGlEffect(
                            hueDegrees = step.hueDegrees,
                            saturation = step.saturation,
                            mirrorMode = step.mirrorMode,
                        ),
                    )
                }
                if (config.tvSimMode != TvSimSourceMode.OFF && step.applyTvSim) {
                    add(
                        TvSimGlEffect(
                            mapData = config.mapData,
                            useBundledMap = config.tvSimMode == TvSimSourceMode.BUNDLED_MAP,
                            lineSync = config.lineSync,
                            timeOffsetSec = 0f,
                            enableScanlines = config.tvSimScanlines,
                            enableChromaShift = config.tvSimChromaShift,
                        ),
                    )
                }
            }

            val audioProcessors = buildList<AudioProcessor> {
                if (config.includeAudioPitch && step.pitchSemitones != 0f) {
                    add(
                        SonicAudioProcessor().apply {
                            setPitch(step.pitchFactor)
                        },
                    )
                }
            }

            EditedMediaItem.Builder(clippedMediaItem)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
        }

        val sequence = EditedMediaItemSequence.Builder(editedItems).build()
        val composition = Composition.Builder(listOf(sequence)).build()

        val progressHolder = ProgressHolder()
        val pollRunnable = object : Runnable {
            override fun run() {
                val transformer = activeTransformer ?: return
                val state = transformer.getProgress(progressHolder)
                val progress = if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    (progressHolder.progress / 100f).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val clipIdx = (progress * config.steps.size).toInt()
                    .coerceIn(0, (config.steps.size - 1).coerceAtLeast(0))
                val step = config.steps[clipIdx]
                onProgress(progress, clipIdx, "${step.slotLabel} · ${step.displayName}")
                mainHandler.postDelayed(this, 180L)
            }
        }

        mainHandler.post {
            if (config.outputFile.exists()) {
                config.outputFile.delete()
            }
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            mainHandler.removeCallbacks(pollRunnable)
                            activeTransformer = null
                            if (continuation.isActive) {
                                continuation.resume(config.outputFile)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            mainHandler.removeCallbacks(pollRunnable)
                            activeTransformer = null
                            if (continuation.isActive) {
                                continuation.resumeWithException(exportException)
                            }
                        }
                    },
                )
                .build()

            activeTransformer = transformer
            onProgress(0f, 0, "${config.steps.first().slotLabel} · Initializing")
            try {
                transformer.start(composition, config.outputFile.absolutePath)
                mainHandler.postDelayed(pollRunnable, 180L)
            } catch (e: Exception) {
                mainHandler.removeCallbacks(pollRunnable)
                activeTransformer = null
                if (continuation.isActive) {
                    continuation.resumeWithException(e)
                }
            }
        }

        continuation.invokeOnCancellation {
            mainHandler.post {
                mainHandler.removeCallbacks(pollRunnable)
                activeTransformer?.cancel()
                activeTransformer = null
            }
        }
    }
}
