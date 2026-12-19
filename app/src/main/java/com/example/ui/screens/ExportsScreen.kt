package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExportedPreview
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExportsScreen(
    exports: List<ExportedPreview>,
    onPlay: (ExportedPreview) -> Unit,
    onDownloadToPreviews: (ExportedPreview) -> Unit,
    onSaveAs: (ExportedPreview) -> Unit,
    onShare: (ExportedPreview) -> Unit,
    onDelete: (ExportedPreview) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (exports.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.img_studio_empty_1797693174091),
                contentDescription = "No saved previews yet",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.exports_title),
                style = MaterialTheme.typography.titleLarge,
                color = StudioTextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.exports_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextSecondary,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "${exports.size} saved preview${if (exports.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary,
            )
        }

        items(exports, key = { it.id }) { preview ->
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_card_${preview.id}"),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preview.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = formatExportMeta(preview),
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                        if (preview.savedToPreviews) {
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = PhosphorCyan,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { onPlay(preview) }) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play ${preview.fileName}",
                                tint = PhosphorCyan,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(onClick = { onDownloadToPreviews(preview) }) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download to Previews",
                                tint = SignalAmber,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = { onSaveAs(preview) }) {
                            Icon(
                                imageVector = Icons.Filled.SaveAs,
                                contentDescription = "Save As",
                                tint = StudioTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = { onShare(preview) }) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share ${preview.fileName}",
                                tint = StudioTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = { onDelete(preview) }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete ${preview.fileName}",
                                tint = ErrorCoral,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatExportMeta(preview: ExportedPreview): String {
    val sizeMb = preview.sizeBytes / (1024f * 1024f)
    val durSec = preview.durationMs / 1000f
    val dateStr = SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(preview.createdAtMs))
    val res = if (preview.width > 0 && preview.height > 0) "${preview.width}×${preview.height} · " else ""
    return String.format(Locale.US, "%s%.1fs · %.1f MB · %s", res, durSec, sizeMb, dateStr)
}
