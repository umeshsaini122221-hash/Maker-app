package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.ui.components.StudioBadgePill
import com.example.ui.components.StudioTopBrandBar
import com.example.ui.theme.DeepSkyContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.viewmodel.UiState

@Composable
fun DashboardScreen(
    projectsState: UiState<List<VideoProject>>,
    settings: StudioSettings,
    isCreating: Boolean,
    isGuestMode: Boolean = false,
    onOpenSignIn: () -> Unit = {},
    onCreateProject: (topic: String, language: StudioLanguage, aspectRatio: VideoAspectRatio, durationSec: Long) -> Unit,
    onOpenProject: (String) -> Unit,
    onNavigateProjects: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    var topicInput by rememberSaveable { mutableStateOf("") }
    var selectedLanguage by rememberSaveable { mutableStateOf(settings.defaultLanguageEnum) }
    var selectedAspect by rememberSaveable { mutableStateOf(settings.defaultAspectRatioEnum) }
    var selectedDuration by rememberSaveable { mutableLongStateOf(settings.defaultDurationSec) }
    var syncedDefaults by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        if (!syncedDefaults && topicInput.isBlank()) {
            selectedLanguage = settings.defaultLanguageEnum
            selectedAspect = settings.defaultAspectRatioEnum
            selectedDuration = settings.defaultDurationSec
            syncedDefaults = true
        }
    }

    val projectsList = (projectsState as? UiState.Success)?.data.orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                StudioTopBrandBar(
                    subtitle = if (isGuestMode) "LOCAL STUDIO MODE" else "HYBRID AI VIDEO STUDIO",
                    trailingContent = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isGuestMode) {
                                Surface(
                                    onClick = onOpenSignIn,
                                    color = DeepSkyContainer,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.6f)),
                                    modifier = Modifier.testTag("dashboard_sign_in_chip")
                                ) {
                                    Text(
                                        text = "Sign In",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NeonSkyBlue,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            StudioBadgePill(text = "${projectsList.size} Projects")
                        }
                    }
                )
            }

            // Hero Card
            item {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1796210597282),
                        contentDescription = "Maker Video AI Studio Hero",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        ObsidianBg.copy(alpha = 0.92f),
                                        ObsidianBg.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                            .fillMaxWidth(0.84f)
                    ) {
                        StudioBadgePill(
                            text = "AI DIRECTOR + HYBRID ENGINE",
                            containerColor = DeepSkyContainer.copy(alpha = 0.9f),
                            contentColor = NeonSkyBlue
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Topic to YouTube MP4 in Minutes",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Auto-selects AI images & moving clips, Hindi voiceover, subtitles, and SEO pack.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }

            // 4 Quick Navigation Cards
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickStudioTile(
                        title = "My Projects",
                        subtitle = "${projectsList.size} saved",
                        icon = Icons.Filled.FolderOpen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_projects_card"),
                        onClick = onNavigateProjects
                    )
                    QuickStudioTile(
                        title = "Video History",
                        subtitle = "Exports",
                        icon = Icons.Filled.History,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_history_card"),
                        onClick = onNavigateHistory
                    )
                    QuickStudioTile(
                        title = "Settings",
                        subtitle = "APIs & AI",
                        icon = Icons.Filled.Settings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_settings_card"),
                        onClick = onNavigateSettings
                    )
                }
            }

            // Topic to Video Form
            item {
                Spacer(modifier = Modifier.height(18.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AddCircle,
                                contentDescription = "Create New Video",
                                tint = NeonSkyBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Create New Video",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            label = { Text("Enter Video Topic (Hindi or English)") },
                            placeholder = {
                                Text("e.g., चंद्रयान-3 की पूरी कहानी 60 सेकंड में / AI Future 2026")
                            },
                            minLines = 2,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonSkyBlue,
                                unfocusedBorderColor = StudioBorder,
                                focusedLabelColor = NeonSkyBlue,
                                cursorColor = NeonSkyBlue
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topic_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        // Quick topic suggestion pills
                        val sampleTopics = listOf(
                            "भारत का Chandrayaan-3 मिशन",
                            "AI Tools that Save 10 Hours Weekly",
                            "सुबह की 5 हेल्दी आदतें"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sampleTopics) { suggestion ->
                                Surface(
                                    color = StudioSurfaceElevated,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.clickable { topicInput = suggestion }
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Translate,
                                contentDescription = null,
                                tint = NeonSkyBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Language & Format",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StudioLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = selectedLanguage == lang,
                                    onClick = { selectedLanguage = lang },
                                    label = { Text(lang.displayLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    ),
                                    modifier = Modifier.testTag("lang_chip_${lang.code.lowercase()}")
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            VideoAspectRatio.entries.forEach { ratio ->
                                FilterChip(
                                    selected = selectedAspect == ratio,
                                    onClick = { selectedAspect = ratio },
                                    label = { Text(ratio.displayLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    ),
                                    modifier = Modifier.testTag("aspect_chip_${ratio.code.lowercase()}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Target Duration",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(30L, 60L, 90L, 120L).forEach { sec ->
                                FilterChip(
                                    selected = selectedDuration == sec,
                                    onClick = { selectedDuration = sec },
                                    label = { Text("${sec}s") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    ),
                                    modifier = Modifier.testTag("duration_chip_$sec")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onCreateProject(
                                    topicInput,
                                    selectedLanguage,
                                    selectedAspect,
                                    selectedDuration
                                )
                            },
                            enabled = !isCreating && topicInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonSkyBlue,
                                contentColor = ObsidianBg,
                                disabledContainerColor = StudioSurfaceElevated,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("create_video_button")
                        ) {
                            if (isCreating) {
                                CircularProgressIndicator(
                                    color = ObsidianBg,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Creating Project...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Create & Open AI Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Recent / Unfinished Projects Section
            item {
                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Continue Unfinished Work",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (projectsList.isNotEmpty()) {
                        Text(
                            text = "View All",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonSkyBlue,
                            modifier = Modifier
                                .clickable(onClick = onNavigateProjects)
                                .padding(8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            when (projectsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = NeonSkyBlue)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = projectsState.message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    val recent = projectsState.data.take(4)
                    if (recent.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                                border = BorderStroke(1.dp, StudioBorder),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayCircle,
                                        contentDescription = null,
                                        tint = NeonSkyBlue,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "No projects yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Enter any Hindi or English topic above to start your first AI video.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(recent, key = { it.id }) { project ->
                            ProjectSummaryCard(
                                project = project,
                                onClick = { onOpenProject(project.id) },
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStudioTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier.height(92.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = NeonSkyBlue,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ProjectSummaryCard(
    project: VideoProject,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (project.statusEnum) {
        ProjectStatus.EXPORTED -> EmeraldSuccess
        ProjectStatus.READY -> ElectricCyan
        ProjectStatus.PLANNED -> NeonSkyBlue
        ProjectStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusBg = if (project.statusEnum == ProjectStatus.EXPORTED) EmeraldContainer else StudioSurfaceElevated

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, StudioBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = project.topic,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioBadgePill(
                        text = project.statusEnum.label,
                        containerColor = statusBg,
                        contentColor = statusColor
                    )
                    StudioBadgePill(text = project.aspectRatioEnum.displayLabel)
                    StudioBadgePill(text = "${project.targetDurationSec}s • ${project.language}")
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Continue Project",
                tint = NeonSkyBlue
            )
        }
    }
}
