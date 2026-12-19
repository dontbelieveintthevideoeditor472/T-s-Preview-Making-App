package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClipRecipeStep
import com.example.data.ExportStorageHelper
import com.example.data.ExportedPreview
import com.example.data.PreferencesRepository
import com.example.data.PreviewRecipe
import com.example.data.ProcessingState
import com.example.data.SourceVideoInfo
import com.example.data.StudioPreferences
import com.example.data.TvSimMapData
import com.example.data.TvSimMapRepository
import com.example.data.TvSimSourceMode
import com.example.media.PipelineRenderConfig
import com.example.media.VideoPipelineProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PreviewMakerUiState(
    val sourceVideo: SourceVideoInfo? = null,
    val previewThumbnail: Bitmap? = null,
    val trimStartSec: Float = 0f,
    val trimDurationSec: Float = 1.2f,
    val tvSimMode: TvSimSourceMode = TvSimSourceMode.BUNDLED_MAP,
    val tvSimLineSync: Float = 0.75f,
    val tvSimScanlines: Boolean = false,
    val tvSimChromaShift: Boolean = false,
    val includeAudioPitch: Boolean = true,
    val tvSimMap: TvSimMapData? = null,
    val tvSimMapLoadError: String? = null,
    val recipeSteps: List<ClipRecipeStep> = PreviewRecipe.steps,
    val selectedPreviewStepIndex: Int = 2,
    val processingState: ProcessingState = ProcessingState.Idle,
    val exports: List<ExportedPreview> = emptyList(),
    val playingPreview: ExportedPreview? = null,
    val pendingSaveAsPreview: ExportedPreview? = null,
) {
    val selectedStep: ClipRecipeStep
        get() = recipeSteps.getOrElse(selectedPreviewStepIndex) { recipeSteps.first() }

    val totalOutputDurationSec: Float
        get() = trimDurationSec * recipeSteps.sumOf { it.durationScale.toDouble() }.toFloat()

    val eqContrast: Float
        get() = ((1f - tvSimLineSync) * 3f).coerceIn(0f, 3f)
}

class PreviewMakerViewModel(application: Application) : AndroidViewModel(application) {

    private val mapRepo = TvSimMapRepository(application)
    private val prefsRepo = PreferencesRepository(application)
    private val storageHelper = ExportStorageHelper(application)
    private val processor = VideoPipelineProcessor(application)

    private val _uiState = MutableStateFlow(PreviewMakerUiState())
    val uiState: StateFlow<PreviewMakerUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var renderJob: Job? = null

    init {
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _uiState.update { state ->
                    val maxStart = state.sourceVideo?.let { (it.durationSec - 0.25f).coerceAtLeast(0f) }
                    val clampedStart = if (maxStart != null) {
                        prefs.trimStartSec.coerceIn(0f, maxStart)
                    } else {
                        prefs.trimStartSec
                    }
                    state.copy(
                        trimStartSec = clampedStart,
                        trimDurationSec = prefs.trimDurationSec,
                        tvSimMode = prefs.tvSimMode,
                        tvSimLineSync = prefs.tvSimLineSync,
                        tvSimScanlines = prefs.tvSimScanlines,
                        tvSimChromaShift = prefs.tvSimChromaShift,
                        includeAudioPitch = prefs.includeAudioPitch,
                    )
                }
            }
        }

        viewModelScope.launch {
            runCatching { mapRepo.loadDisplacementMap() }
                .onSuccess { map ->
                    _uiState.update { it.copy(tvSimMap = map, tvSimMapLoadError = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(tvSimMapLoadError = err.message ?: "Map load failed") }
                }
        }

        refreshExports()
    }

    fun refreshExports() {
        viewModelScope.launch {
            val saved = storageHelper.listSavedExports()
            _uiState.update { it.copy(exports = saved) }
        }
    }

    fun importVideo(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                readVideoInfoAndThumbnail(uri, _uiState.value.trimStartSec)
            }
            result.onSuccess { (info, thumb) ->
                val safeDuration = info.durationSec.coerceAtLeast(0.25f)
                val nextDuration = _uiState.value.trimDurationSec.coerceIn(0.2f, safeDuration.coerceAtMost(5f))
                val nextStart = _uiState.value.trimStartSec.coerceIn(0f, (safeDuration - nextDuration).coerceAtLeast(0f))
                _uiState.update {
                    it.copy(
                        sourceVideo = info,
                        previewThumbnail = thumb,
                        trimStartSec = nextStart,
                        trimDurationSec = nextDuration,
                        processingState = ProcessingState.Idle,
                    )
                }
                persistPrefs { p -> p.copy(trimStartSec = nextStart, trimDurationSec = nextDuration) }
                _messages.tryEmit("Loaded ${info.displayName}")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Could not read video")
            }
        }
    }

    fun updateTrimStart(startSec: Float) {
        val state = _uiState.value
        val maxStart = state.sourceVideo?.let { (it.durationSec - state.trimDurationSec).coerceAtLeast(0f) } ?: 60f
        val clamped = startSec.coerceIn(0f, maxStart)
        _uiState.update { it.copy(trimStartSec = clamped) }
        persistPrefs { it.copy(trimStartSec = clamped) }
        state.sourceVideo?.let { src ->
            viewModelScope.launch(Dispatchers.IO) {
                val frame = extractFrame(src.uri, (clamped * 1000f).toLong())
                if (frame != null) {
                    _uiState.update { it.copy(previewThumbnail = frame) }
                }
            }
        }
    }

    fun updateTrimDuration(durationSec: Float) {
        val state = _uiState.value
        val maxDur = state.sourceVideo?.durationSec?.coerceAtMost(6f) ?: 6f
        val clamped = durationSec.coerceIn(0.2f, maxDur.coerceAtLeast(0.2f))
        val maxStart = state.sourceVideo?.let { (it.durationSec - clamped).coerceAtLeast(0f) } ?: 60f
        val adjustedStart = state.trimStartSec.coerceIn(0f, maxStart)
        _uiState.update { it.copy(trimDurationSec = clamped, trimStartSec = adjustedStart) }
        persistPrefs { it.copy(trimDurationSec = clamped, trimStartSec = adjustedStart) }
    }

    fun updateTvSimMode(mode: TvSimSourceMode) {
        _uiState.update { it.copy(tvSimMode = mode) }
        persistPrefs { it.copy(tvSimMode = mode) }
    }

    fun updateTvSimLineSync(lineSync: Float) {
        val clamped = lineSync.coerceIn(0f, 1f)
        _uiState.update { it.copy(tvSimLineSync = clamped) }
        persistPrefs { it.copy(tvSimLineSync = clamped) }
    }

    fun updateTvSimScanlines(enabled: Boolean) {
        _uiState.update { it.copy(tvSimScanlines = enabled) }
        persistPrefs { it.copy(tvSimScanlines = enabled) }
    }

    fun updateTvSimChromaShift(enabled: Boolean) {
        _uiState.update { it.copy(tvSimChromaShift = enabled) }
        persistPrefs { it.copy(tvSimChromaShift = enabled) }
    }

    fun updateIncludeAudioPitch(enabled: Boolean) {
        _uiState.update { it.copy(includeAudioPitch = enabled) }
        persistPrefs { it.copy(includeAudioPitch = enabled) }
    }

    fun selectPreviewStep(index: Int) {
        _uiState.update {
            it.copy(selectedPreviewStepIndex = index.coerceIn(0, it.recipeSteps.lastIndex))
        }
    }

    fun toggleStepTvSim(orderIndex: Int) {
        _uiState.update { state ->
            val updated = state.recipeSteps.map { step ->
                if (step.orderIndex == orderIndex) step.copy(applyTvSim = !step.applyTvSim) else step
            }
            state.copy(recipeSteps = updated)
        }
    }

    fun startProcessing() {
        val state = _uiState.value
        val source = state.sourceVideo
        if (source == null) {
            _messages.tryEmit("Import a video first")
            return
        }
        if (renderJob?.isActive == true) return

        val modeLabel = when (state.tvSimMode) {
            TvSimSourceMode.BUNDLED_MAP -> "Uploaded TVSim Map"
            TvSimSourceMode.PROCEDURAL_CRT -> "CRT Synth"
            TvSimSourceMode.OFF -> "No TVSim"
        }

        renderJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    processingState = ProcessingState.Processing(
                        progress = 0f,
                        currentLabel = "Preparing 12-clip sequence",
                        currentClipIndex = 0,
                        totalClips = state.recipeSteps.size,
                    ),
                )
            }
            val tempFile = storageHelper.getTempOutputFile()
            try {
                val renderedFile = processor.render(
                    config = PipelineRenderConfig(
                        source = source,
                        trimStartSec = state.trimStartSec,
                        trimDurationSec = state.trimDurationSec,
                        tvSimMode = state.tvSimMode,
                        lineSync = state.tvSimLineSync,
                        tvSimScanlines = state.tvSimScanlines,
                        tvSimChromaShift = state.tvSimChromaShift,
                        includeAudioPitch = state.includeAudioPitch,
                        mapData = state.tvSimMap,
                        outputFile = tempFile,
                        steps = state.recipeSteps,
                    ),
                    onProgress = { progress, clipIdx, label ->
                        _uiState.update {
                            it.copy(
                                processingState = ProcessingState.Processing(
                                    progress = progress,
                                    currentLabel = label,
                                    currentClipIndex = clipIdx,
                                    totalClips = state.recipeSteps.size,
                                ),
                            )
                        }
                    },
                )
                val preview = storageHelper.promoteTempToExport(renderedFile, modeLabel)
                _uiState.update { it.copy(processingState = ProcessingState.Completed(preview)) }
                refreshExports()
                _messages.tryEmit("Preview rendered successfully")
            } catch (_: CancellationException) {
                if (tempFile.exists()) tempFile.delete()
                _uiState.update { it.copy(processingState = ProcessingState.Idle) }
                _messages.tryEmit("Processing cancelled")
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                val msg = e.localizedMessage ?: "Export failed on this codec"
                _uiState.update { it.copy(processingState = ProcessingState.Error(msg)) }
                _messages.tryEmit(msg)
            }
        }
    }

    fun cancelProcessing() {
        processor.cancel()
        renderJob?.cancel()
        renderJob = null
        _uiState.update { it.copy(processingState = ProcessingState.Idle) }
    }

    fun downloadToPreviews(preview: ExportedPreview) {
        viewModelScope.launch {
            storageHelper.saveToPublicPreviews(preview)
                .onSuccess {
                    _uiState.update { state ->
                        val updatedExports = state.exports.map {
                            if (it.id == preview.id) it.copy(savedToPreviews = true) else it
                        }
                        val updatedProc = when (val p = state.processingState) {
                            is ProcessingState.Completed ->
                                if (p.preview.id == preview.id) {
                                    ProcessingState.Completed(p.preview.copy(savedToPreviews = true))
                                } else p
                            else -> p
                        }
                        state.copy(exports = updatedExports, processingState = updatedProc)
                    }
                    _messages.tryEmit("Saved to Downloads/Previews/${preview.fileName}")
                }
                .onFailure { err ->
                    _messages.tryEmit(err.message ?: "Save failed")
                }
        }
    }

    fun requestSaveAs(preview: ExportedPreview) {
        _uiState.update { it.copy(pendingSaveAsPreview = preview) }
    }

    fun completeSaveAs(destinationUri: Uri?) {
        val preview = _uiState.value.pendingSaveAsPreview ?: return
        _uiState.update { it.copy(pendingSaveAsPreview = null) }
        if (destinationUri == null) return
        viewModelScope.launch {
            storageHelper.copyToUri(preview, destinationUri)
                .onSuccess { _messages.tryEmit("Saved ${preview.fileName}") }
                .onFailure { err -> _messages.tryEmit(err.message ?: "Save failed") }
        }
    }

    fun sharePreview(preview: ExportedPreview) {
        val ok = storageHelper.sharePreview(preview)
        if (!ok) {
            _messages.tryEmit("Unable to share preview file")
        }
    }

    fun openPlayer(preview: ExportedPreview) {
        _uiState.update { it.copy(playingPreview = preview) }
    }

    fun closePlayer() {
        _uiState.update { it.copy(playingPreview = null) }
    }

    fun deleteExport(preview: ExportedPreview) {
        viewModelScope.launch {
            storageHelper.deleteExport(preview)
            _uiState.update { state ->
                val proc = if (state.processingState is ProcessingState.Completed &&
                    state.processingState.preview.id == preview.id
                ) {
                    ProcessingState.Idle
                } else {
                    state.processingState
                }
                state.copy(processingState = proc)
            }
            refreshExports()
            _messages.tryEmit("Deleted ${preview.fileName}")
        }
    }

    private fun persistPrefs(transform: (StudioPreferences) -> StudioPreferences) {
        viewModelScope.launch {
            prefsRepo.update(transform)
        }
    }

    private fun readVideoInfoAndThumbnail(uri: Uri, startSec: Float): Result<Pair<SourceVideoInfo, Bitmap?>> =
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            var displayName = "Imported Video"
            var sizeBytes = 0L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            var width = 0
            var height = 0
            var thumb: Bitmap? = null
            try {
                retriever.setDataSource(getApplication(), uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val frameUs = (startSec * 1_000_000L).toLong().coerceIn(0L, (durationMs * 1000L).coerceAtLeast(0L))
                thumb = retriever.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }

            val info = SourceVideoInfo(
                uri = uri,
                displayName = displayName,
                durationMs = durationMs.coerceAtLeast(500L),
                width = width,
                height = height,
                sizeBytes = sizeBytes,
            )
            info to thumb
        }

    private fun extractFrame(uri: Uri, timeMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(getApplication(), uri)
            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    override fun onCleared() {
        processor.cancel()
        super.onCleared()
    }
}
