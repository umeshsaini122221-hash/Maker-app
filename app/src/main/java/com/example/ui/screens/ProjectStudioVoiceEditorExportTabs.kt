package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.MusicPreset
import com.example.data.model.StudioSettings
import com.example.data.model.SubtitleStyle
import com.example.data.model.TransitionStyle
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import com.example.services.MediaExportHelper
import com.example.services.VoiceEngineStatus
import com.example.services.VoiceOption
import com.example.ui.components.Mp4PlayerDialog
import com.example.ui.components.StudioBadgePill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSkyContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.viewmodel.RenderActionState
import java.io.File

@Composable
fun VoiceStudioTabContent(
    project: VideoProject,
    scenes: List<VideoScene>,
    voiceStatus: VoiceEngineStatus,
    voiceOptions: List<VoiceOption>,
    onUpdateVoiceConfig: (voiceId: String, speed: Double, volume: Double) -> Unit,
    onPreviewVoice: (String) -> Unit,
    onStopPreview: () -> Unit
) {
    var selectedVoiceId by remember(project.voiceId, voiceOptions) {
        mutableStateOf(project.voiceId.ifBlank { voiceOptions.firstOrNull()?.id.orEmpty() })
    }
    var speed by remember(project.voiceSpeed) { mutableFloatStateOf(project.voiceSpeed.toFloat()) }
    var volume by remember(project.voiceVolume) { mutableFloatStateOf(project.voiceVolume.toFloat()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                border = BorderStroke(1.dp, StudioBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "AI Voice Studio (${project.languageEnum.displayLabel})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    when (voiceStatus) {
                        is VoiceEngineStatus.Initializing -> {
                            StudioBadgePill(text = "Initializing Voice Engine...")
                        }
                        is VoiceEngineStatus.Ready -> {
                            val langOk = if (project.languageEnum.code == "HI") voiceStatus.hindiSupported else voiceStatus.englishSupported
                            StudioBadgePill(
                                text = if (langOk) "${project.languageEnum.displayLabel} TTS Ready" else "Device ${project.languageEnum.displayLabel} TTS pack missing — install in Android Speech Settings",
                                containerColor = if (langOk) EmeraldContainer else AmberContainer,
                                contentColor = if (langOk) EmeraldSuccess else AmberWarning
                            )
                        }
                        is VoiceEngineStatus.Error -> {
                            StudioBadgePill(
                                text = voiceStatus.message,
                                containerColor = CoralContainer,
                                contentColor = CoralError
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Available Voices", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    voiceOptions.forEach { option ->
                        FilterChip(
                            selected = selectedVoiceId == option.id,
                            onClick = {
                                selectedVoiceId = option.id
                                onUpdateVoiceConfig(option.id, speed.toDouble(), volume.toDouble())
                            },
                            label = {
                                Text(if (option.isNetworkRequired) "${option.label} (Network)" else option.label)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepSkyContainer,
                                selectedLabelColor = NeonSkyBlue
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Narration Speed: ${String.format("%.2fx", speed)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = speed,
                        onValueChange = { speed = it },
                        onValueChangeFinished = {
                            onUpdateVoiceConfig(selectedVoiceId, speed.toDouble(), volume.toDouble())
                        },
                        valueRange = 0.7f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = NeonSkyBlue, activeTrackColor = NeonSkyBlue)
                    )

                    Text(
                        text = "Voice Volume: ${(volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = volume,
                        onValueChange = { volume = it },
                        onValueChangeFinished = {
                            onUpdateVoiceConfig(selectedVoiceId, speed.toDouble(), volume.toDouble())
                        },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = NeonSkyBlue, activeTrackColor = NeonSkyBlue)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    val sampleText = scenes.firstOrNull()?.narrationText?.ifBlank { project.scriptText }
                        ?: project.scriptText
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onUpdateVoiceConfig(selectedVoiceId, speed.toDouble(), volume.toDouble())
                                onPreviewVoice(sampleText)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonSkyBlue,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_preview_button")
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Preview Voice", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onStopPreview,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop voice preview")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineEditorTabContent(
    project: VideoProject,
    scenes: List<VideoScene>,
    onMoveScene: (index: Int, delta: Int) -> Unit,
    onUpdateScene: (scene: VideoScene, narration: String, prompt: String, durationSec: Long) -> Unit,
    onUpdateEditorSettings: (
        subtitlesEnabled: Boolean,
        subtitleStyle: SubtitleStyle,
        transitionStyle: TransitionStyle,
        musicPreset: MusicPreset,
        musicVolume: Double
    ) -> Unit
) {
    var subtitlesEnabled by remember(project.subtitlesEnabled) { mutableStateOf(project.subtitlesEnabled) }
    var subtitleStyle by remember(project.subtitleStyle) { mutableStateOf(project.subtitleStyleEnum) }
    var transitionStyle by remember(project.transitionStyle) { mutableStateOf(project.transitionStyleEnum) }
    var musicPreset by remember(project.musicPreset) { mutableStateOf(project.musicPresetEnum) }
    var musicVol by remember(project.musicVolume) { mutableFloatStateOf(project.musicVolume.toFloat()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                border = BorderStroke(1.dp, StudioBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Timeline, Subtitles & Audio Mix",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Burned-in Subtitles", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = subtitlesEnabled,
                            onCheckedChange = {
                                subtitlesEnabled = it
                                onUpdateEditorSettings(subtitlesEnabled, subtitleStyle, transitionStyle, musicPreset, musicVol.toDouble())
                            }
                        )
                    }
                    if (subtitlesEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SubtitleStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = subtitleStyle == st,
                                    onClick = {
                                        subtitleStyle = st
                                        onUpdateEditorSettings(subtitlesEnabled, st, transitionStyle, musicPreset, musicVol.toDouble())
                                    },
                                    label = { Text(st.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Scene Transitions", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransitionStyle.entries.forEach { tr ->
                            FilterChip(
                                selected = transitionStyle == tr,
                                onClick = {
                                    transitionStyle = tr
                                    onUpdateEditorSettings(subtitlesEnabled, subtitleStyle, tr, musicPreset, musicVol.toDouble())
                                },
                                label = { Text(tr.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepSkyContainer,
                                    selectedLabelColor = NeonSkyBlue
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Background Music", style = MaterialTheme.typography.labelLarge)
                    FlowRowChipsMusic(
                        selected = musicPreset,
                        onSelect = { preset ->
                            musicPreset = preset
                            onUpdateEditorSettings(subtitlesEnabled, subtitleStyle, transitionStyle, preset, musicVol.toDouble())
                        }
                    )
                    if (musicPreset != MusicPreset.NONE) {
                        Text("Music Level: ${(musicVol * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                        Slider(
                            value = musicVol,
                            onValueChange = { musicVol = it },
                            onValueChangeFinished = {
                                onUpdateEditorSettings(subtitlesEnabled, subtitleStyle, transitionStyle, musicPreset, musicVol.toDouble())
                            },
                            valueRange = 0.0f..0.4f,
                            colors = SliderDefaults.colors(thumbColor = NeonSkyBlue, activeTrackColor = NeonSkyBlue)
                        )
                    }
                }
            }
        }

        itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
            EditableSceneCard(
                index = idx,
                totalCount = scenes.size,
                scene = scene,
                onMoveUp = { onMoveScene(idx, -1) },
                onMoveDown = { onMoveScene(idx, +1) },
                onSave = { narration, prompt, dur -> onUpdateScene(scene, narration, prompt, dur) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChipsMusic(
    selected: MusicPreset,
    onSelect: (MusicPreset) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MusicPreset.entries.forEach { preset ->
            FilterChip(
                selected = selected == preset,
                onClick = { onSelect(preset) },
                label = { Text(preset.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = DeepSkyContainer,
                    selectedLabelColor = NeonSkyBlue
                )
            )
        }
    }
}

@Composable
private fun EditableSceneCard(
    index: Int,
    totalCount: Int,
    scene: VideoScene,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var narration by remember(scene.id, scene.narrationText) { mutableStateOf(scene.narrationText) }
    var prompt by remember(scene.id, scene.visualPrompt) { mutableStateOf(scene.visualPrompt) }
    var duration by remember(scene.id, scene.durationSec) { mutableLongStateOf(scene.durationSec) }

    Card(
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Scene ${index + 1}: ${scene.title} (${duration}s)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onMoveUp, enabled = index > 0) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move scene up")
                }
                IconButton(onClick = onMoveDown, enabled = index < totalCount - 1) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move scene down")
                }
            }
            OutlinedTextField(
                value = narration,
                onValueChange = { narration = it },
                label = { Text("Narration & Subtitle") },
                minLines = 2,
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonSkyBlue, unfocusedBorderColor = StudioBorder),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Visual Prompt") },
                minLines = 1,
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonSkyBlue, unfocusedBorderColor = StudioBorder),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4L, 6L, 8L, 12L).forEach { sec ->
                        FilterChip(
                            selected = duration == sec,
                            onClick = { duration = sec },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Button(
                    onClick = { onSave(narration, prompt, duration) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepSkyContainer, contentColor = NeonSkyBlue)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportAndYouTubeTabContent(
    project: VideoProject,
    scenes: List<VideoScene>,
    settings: StudioSettings,
    renderState: RenderActionState,
    isGeneratingThumbnail: Boolean,
    onRenderMp4: (useCloud: Boolean) -> Unit,
    onSaveMp4ToGallery: (path: String, title: String) -> Unit,
    onGenerateThumbnail: () -> Unit,
    onPickThumbnail: (Uri) -> Unit,
    onSaveThumbnailToGallery: (path: String, title: String) -> Unit,
    onRefreshYouTubePackage: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var useCloudRender by remember { mutableStateOf(false) }
    var showPlayer by remember { mutableStateOf(false) }
    val thumbPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickThumbnail(uri)
        }
    }

    val exportedPath = when (renderState) {
        is RenderActionState.Completed -> renderState.result.filePath
        else -> project.exportedVideoPath
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Export & Render Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "MP4 Video Export",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useCloudRender,
                            onClick = { useCloudRender = false },
                            label = { Text("On-Device H.264 MP4") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepSkyContainer,
                                selectedLabelColor = NeonSkyBlue
                            )
                        )
                        FilterChip(
                            selected = useCloudRender,
                            onClick = { useCloudRender = true },
                            label = { Text("Cloud Render Server") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepSkyContainer,
                                selectedLabelColor = NeonSkyBlue
                            )
                        )
                    }

                    if (useCloudRender && settings.cloudRenderEndpoint.isBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            color = AmberContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Cloud rendering requires configuring an HTTPS server backend URL in Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberWarning,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    val isRendering = renderState is RenderActionState.Rendering
                    Button(
                        onClick = { onRenderMp4(useCloudRender) },
                        enabled = scenes.isNotEmpty() && !isRendering,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonSkyBlue,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("render_mp4_button")
                    ) {
                        if (isRendering) {
                            CircularProgressIndicator(color = ObsidianBg, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Rendering MP4...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Render & Export MP4", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (renderState is RenderActionState.Rendering) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { renderState.progress.progress },
                            color = NeonSkyBlue,
                            trackColor = StudioBorder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = renderState.progress.stageLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeonSkyBlue
                        )
                    }

                    if (renderState is RenderActionState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = CoralContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = renderState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoralError,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (renderState is RenderActionState.Completed && renderState.result.warnings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = AmberContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = renderState.result.warnings.joinToString("\n"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberWarning,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (exportedPath.isNotBlank() && File(exportedPath).exists()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        StudioBadgePill(
                            text = "MP4 Ready • ${File(exportedPath).length() / 1024} KB",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldSuccess
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showPlayer = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DeepSkyContainer, contentColor = NeonSkyBlue),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play")
                            }
                            OutlinedButton(
                                onClick = { onSaveMp4ToGallery(exportedPath, project.title) },
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Download")
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = MediaExportHelper.shareFileIntent(context, exportedPath, "video/mp4", project.title)
                                    if (intent != null) {
                                        context.startActivity(Intent.createChooser(intent, "Share Video MP4"))
                                    }
                                },
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Share MP4", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // YouTube Package Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                border = BorderStroke(1.dp, StudioBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "YouTube Upload Package",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = onRefreshYouTubePackage) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh YouTube SEO", tint = NeonSkyBlue)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (project.thumbnailLocalPath.isNotBlank() && File(project.thumbnailLocalPath).exists()) {
                        AsyncImage(
                            model = File(project.thumbnailLocalPath),
                            contentDescription = "YouTube Thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onGenerateThumbnail,
                            enabled = !isGeneratingThumbnail,
                            colors = ButtonDefaults.buttonColors(containerColor = DeepSkyContainer, contentColor = NeonSkyBlue),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isGeneratingThumbnail) {
                                CircularProgressIndicator(color = NeonSkyBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generating...")
                            } else {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (project.thumbnailLocalPath.isBlank()) "AI Thumbnail" else "Regenerate")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                thumbPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isGeneratingThumbnail,
                            border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("pick_thumbnail_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = "Pick Thumbnail Photo", tint = NeonSkyBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick", color = NeonSkyBlue)
                        }
                        if (project.thumbnailLocalPath.isNotBlank() && File(project.thumbnailLocalPath).exists()) {
                            OutlinedButton(
                                onClick = { onSaveThumbnailToGallery(project.thumbnailLocalPath, project.title) },
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = "Save Thumbnail", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    CopyableMetaField("YouTube Title", project.youtubeTitle.ifBlank { project.title }, context, onShowMessage)
                    Spacer(modifier = Modifier.height(10.dp))
                    CopyableMetaField("Description", project.youtubeDescription, context, onShowMessage)
                    Spacer(modifier = Modifier.height(10.dp))
                    CopyableMetaField("Chapters", project.youtubeChapters, context, onShowMessage)

                    if (project.youtubeTags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        CopyableMetaField("Tags", project.youtubeTags.joinToString(", "), context, onShowMessage)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            project.youtubeTags.forEach { tag -> StudioBadgePill(text = tag) }
                        }
                    }

                    if (project.youtubeHashtags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        CopyableMetaField("Hashtags", project.youtubeHashtags.joinToString(" "), context, onShowMessage)
                    }
                }
            }
        }
    }

    if (showPlayer && exportedPath.isNotBlank()) {
        Mp4PlayerDialog(
            filePath = exportedPath,
            title = project.title,
            aspectRatio = project.aspectRatioEnum,
            onDismiss = { showPlayer = false }
        )
    }
}

@Composable
private fun CopyableMetaField(
    label: String,
    value: String,
    context: Context,
    onCopied: (String) -> Unit
) {
    if (value.isBlank()) return
    Surface(
        color = ObsidianBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = NeonSkyBlue)
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(label, value))
                        onCopied("$label copied to clipboard")
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy $label", tint = NeonSkyBlue, modifier = Modifier.size(16.dp))
                }
            }
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
