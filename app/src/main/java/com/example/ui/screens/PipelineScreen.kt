package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccentRole
import com.example.data.ClipRecipeStep
import com.example.data.PreviewRecipe
import com.example.ui.theme.ChromaMagenta
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalBlue
import com.example.ui.theme.SignalViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun PipelineScreen(
    steps: List<ClipRecipeStep>,
    selectedIndex: Int,
    onToggleStepTvSim: (Int) -> Unit,
    onPreviewStepInStudio: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.pipeline_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioTextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = PreviewRecipe.sequenceString,
                        style = MaterialTheme.typography.labelMedium,
                        color = PhosphorCyan,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Preview 1280 · Total 8×e. 1v–3v use full e; 5v–10v use e/2. Only 3v enables tvsim linesync=0.75 by default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                    )
                }
            }
        }

        itemsIndexed(steps, key = { _, step -> step.orderIndex }) { idx, step ->
            val accent = step.accentRole.toColor()
            val isSelected = idx == selectedIndex
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (isSelected) accent else StudioBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pipeline_step_card_$idx"),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = step.slotLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = step.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StudioTextPrimary,
                                )
                                Text(
                                    text = "#${idx + 1} · length ${step.durationTag}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary,
                                )
                            }
                        }
                        TextButton(
                            onClick = { onPreviewStepInStudio(idx) },
                            modifier = Modifier.testTag("preview_step_button_$idx"),
                        ) {
                            Text("Preview", color = PhosphorCyan)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val hueText = if (step.saturation != 1.0f) {
                            "HUE ${step.hueLabel} · SAT ${step.saturation}"
                        } else {
                            "HUE ${step.hueLabel}"
                        }
                        MetadataBadge(hueText, accent)
                        MetadataBadge(step.mirrorMode.label, StudioTextSecondary)
                        MetadataBadge("PITCH ${step.pitchLabel}", SignalAmber)
                    }

                    Spacer(Modifier.height(6.dp))

                    FilterChip(
                        selected = step.applyTvSim,
                        onClick = { onToggleStepTvSim(step.orderIndex) },
                        label = {
                            Text(
                                text = if (step.applyTvSim) {
                                    "TVSim linesync=${step.defaultLineSync} ON"
                                } else {
                                    "TVSim Off"
                                },
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ChromaMagenta.copy(alpha = 0.16f),
                            selectedLabelColor = ChromaMagenta,
                            containerColor = StudioSurfaceElevated,
                            labelColor = StudioTextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = step.applyTvSim,
                            borderColor = StudioBorder,
                            selectedBorderColor = ChromaMagenta.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.testTag("pipeline_tvsim_toggle_$idx"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(StudioSurfaceElevated)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

private fun AccentRole.toColor(): Color = when (this) {
    AccentRole.CYAN -> PhosphorCyan
    AccentRole.AMBER -> SignalAmber
    AccentRole.MAGENTA -> ChromaMagenta
    AccentRole.VIOLET -> SignalViolet
    AccentRole.BLUE -> SignalBlue
}
