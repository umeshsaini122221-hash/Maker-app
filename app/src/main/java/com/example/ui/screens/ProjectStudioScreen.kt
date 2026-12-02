package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.StudioBadgePill
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioSurface
import com.example.ui.viewmodel.ProjectStudioViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectStudioScreen(
    viewModel: ProjectStudioViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val projectState by viewModel.projectState.collectAsStateWithLifecycle()
    val scenesState by viewModel.scenesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val directorState by viewModel.directorState.collectAsStateWithLifecycle()
    val generatingIds by viewModel.generatingSceneIds.collectAsStateWithLifecycle()
    val isGeneratingAll by viewModel.isGeneratingAll.collectAsStateWithLifecycle()
    val isGeneratingThumb by viewModel.isGeneratingThumbnail.collectAsStateWithLifecycle()
    val renderState by viewModel.renderState.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("AI Director", "Visuals", "Voice Studio", "Editor", "Export & YT")

    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanners()
        }
    }

    val project = (projectState as? UiState.Success)?.data
    val scenes = (scenesState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioSurface),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = project?.title ?: "Maker Video AI Studio",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (project != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            StudioBadgePill(text = project.statusEnum.label)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(ObsidianBg)
        ) {
            if (errorBanner != null) {
                Surface(
                    color = CoralContainer,
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
                    ) {
                        Text(
                            text = errorBanner ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoralError,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp)
                        )
                        IconButton(
                            onClick = { viewModel.dismissBanners() },
                            modifier = Modifier.testTag("dismiss_error_banner_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss error",
                                tint = CoralError
                            )
                        }
                    }
                }
            }

            when (val pState = projectState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NeonSkyBlue)
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(text = pState.message, color = CoralError)
                    }
                }
                is UiState.Success -> {
                    if (project == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Project not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        ScrollableTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = StudioSurface,
                            contentColor = NeonSkyBlue,
                            edgePadding = 12.dp,
                            indicator = { tabPositions ->
                                if (selectedTab < tabPositions.size) {
                                    TabRowDefaults.SecondaryIndicator(
                                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                        color = NeonSkyBlue
                                    )
                                }
                            }
                        ) {
                            tabs.forEachIndexed { index, label ->
                                Tab(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    text = { Text(label) },
                                    selectedContentColor = NeonSkyBlue,
                                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("studio_tab_$index")
                                )
                            }
                        }

                        when (selectedTab) {
                            0 -> DirectorTabContent(
                                project = project,
                                scenes = scenes,
                                directorState = directorState,
                                onRunDirector = { viewModel.runAiDirector(project) },
                                onGoToVisuals = { selectedTab = 1 }
                            )
                            1 -> VisualsTabContent(
                                project = project,
                                scenes = scenes,
                                generatingIds = generatingIds,
                                isGeneratingAll = isGeneratingAll,
                                onGenerateAll = { viewModel.generateAllVisuals(context, project, scenes) },
                                onGenerateScene = { scene -> viewModel.generateVisualForScene(context, project, scene) },
                                onPickScenePhoto = { scene, uri -> viewModel.attachPickedPhotoForScene(context, project, scene, uri) },
                                onToggleMediaType = { scene -> viewModel.toggleSceneMediaType(scene) },
                                onGoToVoiceStudio = { selectedTab = 2 }
                            )
                            2 -> VoiceStudioTabContent(
                                project = project,
                                scenes = scenes,
                                voiceStatus = voiceStatus,
                                voiceOptions = viewModel.getVoiceOptions(project),
                                onUpdateVoiceConfig = { vId, spd, vol -> viewModel.updateVoiceConfig(vId, spd, vol) },
                                onPreviewVoice = { text -> viewModel.previewVoice(project, text) },
                                onStopPreview = { viewModel.stopVoicePreview() }
                            )
                            3 -> TimelineEditorTabContent(
                                project = project,
                                scenes = scenes,
                                onMoveScene = { idx, delta -> viewModel.moveScene(scenes, idx, delta) },
                                onUpdateScene = { scene, narr, prm, dur -> viewModel.updateSceneContent(scene, narr, prm, dur) },
                                onUpdateEditorSettings = { sub, subStyle, trStyle, mus, musVol ->
                                    viewModel.updateEditorSettings(sub, subStyle, trStyle, mus, musVol)
                                }
                            )
                            4 -> ExportAndYouTubeTabContent(
                                project = project,
                                scenes = scenes,
                                settings = settings,
                                renderState = renderState,
                                isGeneratingThumbnail = isGeneratingThumb,
                                onRenderMp4 = { useCloud -> viewModel.startMp4Render(context, project, scenes, useCloud) },
                                onSaveMp4ToGallery = { path, title -> viewModel.saveMp4ToGallery(context, path, title) },
                                onGenerateThumbnail = { viewModel.generateThumbnail(context, project) },
                                onPickThumbnail = { uri -> viewModel.attachPickedThumbnail(context, project, uri) },
                                onSaveThumbnailToGallery = { path, title -> viewModel.saveThumbnailToGallery(context, path, title) },
                                onRefreshYouTubePackage = { viewModel.refreshYouTubePackage(project, scenes) },
                                onShowMessage = { msg ->
                                    // Display copy confirmation in snackbar
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
