package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.screens.ExportsScreen
import com.example.ui.screens.PipelineScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PhosphorCyan
import com.example.ui.theme.PhosphorCyanDim
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.PreviewMakerViewModel

enum class StudioTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    STUDIO(R.string.tab_studio, Icons.Filled.Tune, Icons.Outlined.Tune),
    PIPELINE(R.string.tab_pipeline, Icons.Filled.AccountTree, Icons.Outlined.AccountTree),
    EXPORTS(R.string.tab_exports, Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewMakerApp(
    viewModel: PreviewMakerViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(StudioTab.STUDIO) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.importVideo(uri)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.importVideo(uri)
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4"),
    ) { uri ->
        viewModel.completeSaveAs(uri)
    }

    LaunchedEffect(uiState.pendingSaveAsPreview) {
        val pending = uiState.pendingSaveAsPreview
        if (pending != null) {
            saveAsLauncher.launch(pending.fileName)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = StudioTextPrimary,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianBg,
                        titleContentColor = StudioTextPrimary,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = StudioSurface) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PhosphorCyan,
                                    selectedTextColor = PhosphorCyan,
                                    indicatorColor = PhosphorCyanDim,
                                    unselectedIconColor = StudioTextSecondary,
                                    unselectedTextColor = StudioTextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = StudioSurface) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                            )
                        }
                    }
                }

                when (currentTab) {
                    StudioTab.STUDIO -> StudioScreen(
                        uiState = uiState,
                        onPickVideo = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                            )
                        },
                        onBrowseFiles = {
                            openDocumentLauncher.launch(arrayOf("video/*"))
                        },
                        onTrimStartChange = viewModel::updateTrimStart,
                        onTrimDurationChange = viewModel::updateTrimDuration,
                        onTvSimModeChange = viewModel::updateTvSimMode,
                        onTvSimLineSyncChange = viewModel::updateTvSimLineSync,
                        onScanlinesChange = viewModel::updateTvSimScanlines,
                        onChromaShiftChange = viewModel::updateTvSimChromaShift,
                        onAudioPitchChange = viewModel::updateIncludeAudioPitch,
                        onSelectPreviewStep = viewModel::selectPreviewStep,
                        onProcessClick = viewModel::startProcessing,
                        onCancelClick = viewModel::cancelProcessing,
                        onDownloadToPreviews = viewModel::downloadToPreviews,
                        onSaveAs = viewModel::requestSaveAs,
                        onShare = viewModel::sharePreview,
                        onPlay = viewModel::openPlayer,
                    )

                    StudioTab.PIPELINE -> PipelineScreen(
                        steps = uiState.recipeSteps,
                        selectedIndex = uiState.selectedPreviewStepIndex,
                        onToggleStepTvSim = viewModel::toggleStepTvSim,
                        onPreviewStepInStudio = { idx ->
                            viewModel.selectPreviewStep(idx)
                            currentTab = StudioTab.STUDIO
                        },
                    )

                    StudioTab.EXPORTS -> ExportsScreen(
                        exports = uiState.exports,
                        onPlay = viewModel::openPlayer,
                        onDownloadToPreviews = viewModel::downloadToPreviews,
                        onSaveAs = viewModel::requestSaveAs,
                        onShare = viewModel::sharePreview,
                        onDelete = viewModel::deleteExport,
                    )
                }
            }
        }
    }

    uiState.playingPreview?.let { preview ->
        VideoPlayerDialog(
            preview = preview,
            onDismiss = viewModel::closePlayer,
        )
    }
}
