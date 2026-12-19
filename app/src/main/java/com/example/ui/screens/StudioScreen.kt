package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExportedPreview
import com.example.data.ProcessingState
import com.example.data.TvSimSourceMode
import com.example.ui.components.TvSimMapVisualizerCard
import com.example.ui.components.TvSimPreviewMonitor
import com.example.ui.components.rememberTvSimClock
import com.example.ui.theme.ChromaMagenta
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.PhosphorCyanDim
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.PreviewMakerUiState
import java.util.Locale

@Composable
fun StudioScreen(
    uiState: PreviewMakerUiState,
    onPickVideo: () -> Unit,
    onBrowseFiles: () -> Unit,
    onTrimStartChange: (Float) -> Unit,
    onTrimDurationChange: (Float) -> Unit,
    onTvSimModeChange: (TvSimSourceMode) -> Unit,
    onTvSimLineSyncChange: (Float) -> Unit,
    onScanlinesChange: (Boolean) -> Unit,
    onChromaShiftChange: (Boolean) -> Unit,
    onAudioPitchChange: (Boolean) -> Unit,
    onSelectPreviewStep: (Int) -> Unit,
    onProcessClick: () -> Unit,
    onCancelClick: () -> Unit,
    onDownloadToPreviews: (ExportedPreview) -> Unit,
    onSaveAs: (ExportedPreview) -> Unit,
    onShare: (ExportedPreview) -> Unit,
    onPlay: (ExportedPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    var previewPlaying by remember { mutableStateOf(true) }
    val timeSec = rememberTvSimClock(
        isPlaying = previewPlaying,
        durationSec = uiState.tvSimMap?.durationSec ?: 19.983333f,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Real-time TVSim Preview Monitor
        TvSimPreviewMonitor(
            thumbnail = uiState.previewThumbnail,
            mapData = uiState.tvSimMap,
            tvSimMode = uiState.tvSimMode,
            lineSync = uiState.tvSimLineSync,
            scanlines = uiState.tvSimScanlines,
            chromaShift = uiState.tvSimChromaShift,
            selectedStep = uiState.selectedStep,
            timeSec = timeSec,
        )

        // Quick 12-clip preview slot selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.recipeSteps.forEachIndexed { idx, step ->
                val selected = idx == uiState.selectedPreviewStepIndex
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPreviewStep(idx) },
                    label = {
                        Text(
                            text = step.slotLabel,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PhosphorCyanDim,
                        selectedLabelColor = PhosphorCyan,
                        containerColor = StudioSurface,
                        labelColor = StudioTextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = StudioBorder,
                        selectedBorderColor = PhosphorCyan,
                    ),
                    modifier = Modifier.testTag("clip_slot_chip_$idx"),
                )
            }
        }

        // Bundled TVSim Displacement Map Visualizer
        TvSimMapVisualizerCard(
            mapData = uiState.tvSimMap,
            tvSimMode = uiState.tvSimMode,
            lineSync = uiState.tvSimLineSync,
            timeSec = timeSec,
            isPlaying = previewPlaying,
            onTogglePlay = { previewPlaying = !previewPlaying },
        )

        // Source Video Import Card
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.sourceVideo?.displayName ?: stringResource(R.string.import_video),
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioTextPrimary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = uiState.sourceVideo?.let { src ->
                                String.format(
                                    Locale.US,
                                    "%s · %.1fs source · %.1fs total output",
                                    src.resolutionLabel,
                                    src.durationSec,
                                    uiState.totalOutputDurationSec,
                                )
                            } ?: stringResource(R.string.import_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onPickVideo,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_video_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorCyanDim,
                            contentColor = PhosphorCyan,
                        ),
                        border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.5f)),
                    ) {
                        Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.sourceVideo == null) {
                                stringResource(R.string.pick_video_button)
                            } else {
                                stringResource(R.string.replace_video)
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    OutlinedButton(
                        onClick = onBrowseFiles,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("browse_files_button"),
                        border = BorderStroke(1.dp, StudioBorder),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp), tint = StudioTextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.browse_files_button), color = StudioTextPrimary)
                    }
                }
            }
        }

        // Trim Source (0v) Card
        val maxStart = uiState.sourceVideo?.let { (it.durationSec - uiState.trimDurationSec).coerceAtLeast(0.1f) } ?: 30f
        val maxDur = uiState.sourceVideo?.durationSec?.coerceAtMost(6f)?.coerceAtLeast(0.4f) ?: 6f
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "${stringResource(R.string.trim_section_title)} · Output ${String.format(Locale.US, "%.1fs (8×e)", uiState.totalOutputDurationSec)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary,
                )
                Spacer(Modifier.height(10.dp))

                LabeledStepperSlider(
                    label = stringResource(R.string.start_label),
                    value = uiState.trimStartSec,
                    valueText = String.format(Locale.US, "%.2fs", uiState.trimStartSec),
                    range = 0f..maxStart,
                    onValueChange = onTrimStartChange,
                    onDecrement = { onTrimStartChange(uiState.trimStartSec - 0.1f) },
                    onIncrement = { onTrimStartChange(uiState.trimStartSec + 0.1f) },
                    accentColor = PhosphorCyan,
                    sliderTag = "trim_start_slider",
                )

                Spacer(Modifier.height(8.dp))

                LabeledStepperSlider(
                    label = stringResource(R.string.duration_label),
                    value = uiState.trimDurationSec,
                    valueText = String.format(Locale.US, "%.2fs", uiState.trimDurationSec),
                    range = 0.2f..maxDur,
                    onValueChange = onTrimDurationChange,
                    onDecrement = { onTrimDurationChange(uiState.trimDurationSec - 0.1f) },
                    onIncrement = { onTrimDurationChange(uiState.trimDurationSec + 0.1f) },
                    accentColor = SignalAmber,
                    sliderTag = "trim_duration_slider",
                )
            }
        }

        // TVSim Displacement Map Controls Card
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.tvsim_source_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.tvsim_remote_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary,
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val modes = listOf(
                        TvSimSourceMode.BUNDLED_MAP to R.string.tvsim_mode_bundled,
                        TvSimSourceMode.PROCEDURAL_CRT to R.string.tvsim_mode_procedural,
                        TvSimSourceMode.OFF to R.string.tvsim_mode_off,
                    )
                    modes.forEach { (mode, labelRes) ->
                        val selected = uiState.tvSimMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onTvSimModeChange(mode) },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PhosphorCyanDim,
                                selectedLabelColor = PhosphorCyan,
                                containerColor = StudioSurfaceElevated,
                                labelColor = StudioTextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = PhosphorCyan,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tvsim_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                LabeledStepperSlider(
                    label = String.format(Locale.US, "linesync (eq contrast %.2f×)", uiState.eqContrast),
                    value = uiState.tvSimLineSync,
                    valueText = String.format(Locale.US, "%.2f", uiState.tvSimLineSync),
                    range = 0f..1f,
                    onValueChange = onTvSimLineSyncChange,
                    onDecrement = { onTvSimLineSyncChange(uiState.tvSimLineSync - 0.05f) },
                    onIncrement = { onTvSimLineSyncChange(uiState.tvSimLineSync + 0.05f) },
                    accentColor = ChromaMagenta,
                    sliderTag = "tvsim_linesync_slider",
                )

                Spacer(Modifier.height(8.dp))

                ToggleSettingRow("Optional CRT Scanlines", uiState.tvSimScanlines, onScanlinesChange, "toggle_scanlines")
                ToggleSettingRow("Optional RGB Phosphor Fringe", uiState.tvSimChromaShift, onChromaShiftChange, "toggle_chroma")
                ToggleSettingRow("Sonic Audio Pitch Shift", uiState.includeAudioPitch, onAudioPitchChange, "toggle_pitch")
            }
        }

        // Process / Progress / Export Action Card
        when (val state = uiState.processingState) {
            is ProcessingState.Processing -> {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PhosphorCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.currentLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = PhosphorCyan,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${(state.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioTextPrimary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = PhosphorCyan,
                            trackColor = StudioSurfaceElevated,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onCancelClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_processing_button"),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = ErrorCoral, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cancel_processing), color = ErrorCoral)
                        }
                    }
                }
            }

            is ProcessingState.Completed -> {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PhosphorCyan),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Render Complete · ${state.preview.fileName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = PhosphorCyan,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onDownloadToPreviews(state.preview) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("download_previews_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PhosphorCyan,
                                contentColor = Color(0xFF00201A),
                            ),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.preview.savedToPreviews) {
                                    stringResource(R.string.saved_success)
                                } else {
                                    stringResource(R.string.download_video)
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onPlay(state.preview) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("play_completed_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.open_video))
                            }
                            OutlinedButton(
                                onClick = { onSaveAs(state.preview) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_as_button"),
                            ) {
                                Icon(Icons.Filled.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                            OutlinedButton(
                                onClick = { onShare(state.preview) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_completed_button"),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.share_video))
                            }
                        }
                    }
                }
            }

            is ProcessingState.Error -> {
                AnimatedVisibility(visible = true) {
                    Surface(
                        color = ErrorCoral.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorCoral,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            ProcessingState.Idle -> Unit
        }

        Button(
            onClick = onProcessClick,
            enabled = uiState.processingState !is ProcessingState.Processing,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("process_preview_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PhosphorCyan,
                contentColor = Color(0xFF00201A),
            ),
        ) {
            Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.process_preview),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Text(
            text = "Preview 1280 · Export folder: Downloads/Previews (storage/emulated/0/Previews)",
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun LabeledStepperSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    accentColor: Color,
    sliderTag: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = StudioTextSecondary)
            Box(
                modifier = Modifier
                    .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(valueText, style = MaterialTheme.typography.labelMedium, color = accentColor)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onDecrement) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease $label", tint = StudioTextSecondary)
            }
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onValueChange,
                valueRange = range,
                modifier = Modifier
                    .weight(1f)
                    .testTag(sliderTag),
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = StudioSurfaceElevated,
                ),
            )
            IconButton(onClick = onIncrement) {
                Icon(Icons.Filled.Add, contentDescription = "Increase $label", tint = StudioTextSecondary)
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF00201A),
                checkedTrackColor = PhosphorCyan,
                uncheckedTrackColor = StudioSurfaceElevated,
            ),
        )
    }
}
