package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.AssetStatus
import com.example.data.model.SceneMediaType
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import com.example.ui.components.StudioBadgePill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepIndigoContainer
import com.example.ui.theme.DeepSkyContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.viewmodel.DirectorActionState
import java.io.File

@Composable
fun DirectorTabContent(
    project: VideoProject,
    scenes: List<VideoScene>,
    directorState: DirectorActionState,
    onRunDirector: () -> Unit,
    onGoToVisuals: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "AI Director",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Topic: ${project.topic}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioBadgePill(text = project.languageEnum.displayLabel)
                        StudioBadgePill(text = project.aspectRatioEnum.displayLabel)
                        StudioBadgePill(text = "${project.targetDurationSec}s")
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    val isPlanning = directorState is DirectorActionState.Planning
                    Button(
                        onClick = onRunDirector,
                        enabled = !isPlanning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonSkyBlue,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("run_ai_director_button")
                    ) {
                        if (isPlanning) {
                            CircularProgressIndicator(
                                color = ObsidianBg,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Researching, Writing Script & Planning...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(
                                imageVector = if (scenes.isEmpty()) Icons.Filled.AutoAwesome else Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (scenes.isEmpty()) "Generate Script & Hybrid Scene Plan" else "Regenerate AI Director Plan",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (directorState is DirectorActionState.Error) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = CoralContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = directorState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoralError,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (project.researchSummary.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Research & Angle",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonSkyBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = project.researchSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (project.scriptText.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Full Narration Script",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonSkyBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = project.scriptText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (scenes.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hybrid Scene Plan (${scenes.size} Scenes)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    OutlinedButton(
                        onClick = onGoToVisuals,
                        border = BorderStroke(1.dp, NeonSkyBlue)
                    ) {
                        Text("Generate Visuals ->", color = NeonSkyBlue)
                    }
                }
            }

            itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                val isClip = scene.mediaTypeEnum == SceneMediaType.VIDEO_CLIP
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
                                text = "Scene ${idx + 1}: ${scene.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            StudioBadgePill(
                                text = if (isClip) "MOVING CLIP" else "AI IMAGE",
                                containerColor = if (isClip) DeepIndigoContainer else DeepSkyContainer,
                                contentColor = if (isClip) IndigoAccent else NeonSkyBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = scene.narrationText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (scene.aiReason.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "AI Choice (${scene.durationSec}s): ${scene.aiReason}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VisualsTabContent(
    project: VideoProject,
    scenes: List<VideoScene>,
    generatingIds: Set<String>,
    isGeneratingAll: Boolean,
    onGenerateAll: () -> Unit,
    onGenerateScene: (VideoScene) -> Unit,
    onPickScenePhoto: (VideoScene, Uri) -> Unit,
    onToggleMediaType: (VideoScene) -> Unit,
    onGoToVoiceStudio: () -> Unit
) {
    var pendingPhotoScene by remember { mutableStateOf<VideoScene?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetScene = pendingPhotoScene
        pendingPhotoScene = null
        if (uri != null && targetScene != null) {
            onPickScenePhoto(targetScene, uri)
        }
    }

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
                        text = "AI Visual Generator",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Generate scene visuals via Gemini Image (requires Firebase Blaze billing) or tap Pick Photo on any scene to use your own images. You can also proceed to Voice Studio & MP4 Export anytime (animated Studio cards render for unattached scenes).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onGenerateAll,
                        enabled = scenes.isNotEmpty() && !isGeneratingAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonSkyBlue,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_all_visuals_button")
                    ) {
                        if (isGeneratingAll) {
                            CircularProgressIndicator(color = ObsidianBg, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Generating Scene Visuals...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate All Pending Visuals", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (scenes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onGoToVoiceStudio,
                            border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("continue_to_voice_studio_button")
                        ) {
                            Text("Continue to Voice Studio & Export ->", color = NeonSkyBlue)
                        }
                    }
                }
            }
        }

        if (scenes.isEmpty()) {
            item {
                Text(
                    text = "Run AI Director first to plan scenes before generating visuals.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            }
        } else {
            itemsIndexed(scenes, key = { _, s -> s.id }) { idx, scene ->
                val isBusy = generatingIds.contains(scene.id)
                val isClip = scene.mediaTypeEnum == SceneMediaType.VIDEO_CLIP
                val previewRatio = if (project.aspectRatioEnum == VideoAspectRatio.SHORTS_9_16) 9f / 12f else 16f / 9f

                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${idx + 1}. ${scene.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            val (statusBg, statusFg) = when (scene.assetStatusEnum) {
                                AssetStatus.READY -> EmeraldContainer to EmeraldSuccess
                                AssetStatus.REQUIRES_EXTERNAL_KEY -> AmberContainer to AmberWarning
                                AssetStatus.FAILED -> CoralContainer to CoralError
                                else -> StudioSurfaceElevated to NeonSkyBlue
                            }
                            StudioBadgePill(
                                text = scene.assetStatusEnum.label,
                                containerColor = statusBg,
                                contentColor = statusFg
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        if (scene.localAssetPath.isNotBlank() && File(scene.localAssetPath).exists()) {
                            AsyncImage(
                                model = File(scene.localAssetPath),
                                contentDescription = scene.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(previewRatio)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Text(
                            text = scene.visualPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { onToggleMediaType(scene) },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isClip) Icons.Filled.Movie else Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = if (isClip) IndigoAccent else NeonSkyBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isClip) "Clip" else "Image")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Filled.SwapHoriz, contentDescription = "Switch mode", modifier = Modifier.size(14.dp))
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingPhotoScene = scene
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_photo_scene_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = "Pick photo for scene ${idx + 1}",
                                    tint = NeonSkyBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Pick Photo", color = NeonSkyBlue)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onGenerateScene(scene) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeepSkyContainer,
                                contentColor = NeonSkyBlue
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_ai_scene_$idx")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = NeonSkyBlue, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (scene.localAssetPath.isBlank()) "Generate with AI" else "Regenerate with AI")
                            }
                        }
                    }
                }
            }
        }
    }
}
