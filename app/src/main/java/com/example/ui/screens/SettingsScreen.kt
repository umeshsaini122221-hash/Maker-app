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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoMode
import com.example.data.model.VoiceMode
import com.example.ui.components.StudioBadgePill
import com.example.ui.components.StudioTopBrandBar
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSkyContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonSkyBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    onSaveSettings: (StudioSettings) -> Unit,
    onSignInRequested: () -> Unit,
    onSignOut: () -> Unit
) {
    val user = Firebase.auth.currentUser

    var defaultLang by remember { mutableStateOf(settings.defaultLanguageEnum) }
    var defaultAspect by remember { mutableStateOf(settings.defaultAspectRatioEnum) }
    var defaultDuration by remember { mutableLongStateOf(settings.defaultDurationSec) }
    var preferredVideoMode by remember { mutableStateOf(settings.preferredVideoModeEnum) }
    var preferredVoiceMode by remember { mutableStateOf(settings.preferredVoiceModeEnum) }
    var externalVideoUrl by remember { mutableStateOf(settings.externalVideoEndpoint) }
    var externalVoiceUrl by remember { mutableStateOf(settings.externalVoiceEndpoint) }
    var cloudRenderUrl by remember { mutableStateOf(settings.cloudRenderEndpoint) }

    LaunchedEffect(settings) {
        defaultLang = settings.defaultLanguageEnum
        defaultAspect = settings.defaultAspectRatioEnum
        defaultDuration = settings.defaultDurationSec
        preferredVideoMode = settings.preferredVideoModeEnum
        preferredVoiceMode = settings.preferredVoiceModeEnum
        externalVideoUrl = settings.externalVideoEndpoint
        externalVoiceUrl = settings.externalVoiceEndpoint
        cloudRenderUrl = settings.cloudRenderEndpoint
    }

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
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                StudioTopBrandBar(subtitle = "STUDIO SETTINGS & PROVIDERS")
            }

            // Account & Branding
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = NeonSkyBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (user != null) {
                            Text(
                                text = "Signed in as ${user.email ?: user.displayName ?: "Creator"} (Cloud Sync Active)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = onSignOut,
                                border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                                modifier = Modifier.testTag("settings_sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = CoralError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign Out", color = CoralError)
                            }
                        } else {
                            Text(
                                text = "Local Studio Mode (Projects saved on this device). Sign in with Google anytime for Cloud Sync.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onSignInRequested,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonSkyBlue,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("settings_sign_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Google", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Provider API Key & Credits Transparency Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, NeonSkyBlue.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = NeonSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "External Services & Credits Status",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        ProviderStatusRow(
                            name = "AI Director & YouTube SEO (Gemini Flash)",
                            status = "Active via Firebase AI Logic",
                            isActive = true
                        )
                        ProviderStatusRow(
                            name = "AI Images & Thumbnails (Gemini Image)",
                            status = "Requires Firebase Blaze Plan",
                            isActive = false
                        )
                        ProviderStatusRow(
                            name = "External Cloud Video Clips (Runway / Kling / Veo)",
                            status = if (externalVideoUrl.isNotBlank()) "Server Endpoint Set" else "Requires Server Key & Paid Credits",
                            isActive = externalVideoUrl.isNotBlank()
                        )
                        ProviderStatusRow(
                            name = "On-Device Hindi TTS & H.264 MP4 Encoder",
                            status = "Built-in • No API Key Needed",
                            isActive = true
                        )
                    }
                }
            }

            // Default Creation Preferences
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Default Studio Preferences",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = defaultLang == lang,
                                    onClick = { defaultLang = lang },
                                    label = { Text(lang.displayLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    )
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoAspectRatio.entries.forEach { ratio ->
                                FilterChip(
                                    selected = defaultAspect == ratio,
                                    onClick = { defaultAspect = ratio },
                                    label = { Text(ratio.displayLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    )
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30L, 60L, 90L, 120L).forEach { sec ->
                                FilterChip(
                                    selected = defaultDuration == sec,
                                    onClick = { defaultDuration = sec },
                                    label = { Text("${sec}s") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Server Backend Endpoints (Keys stay server-side!)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioSurface),
                    border = BorderStroke(1.dp, StudioBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CloudQueue,
                                contentDescription = null,
                                tint = NeonSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Server Backend Endpoints (Keys Kept on Server)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Never store third-party API keys in the mobile app. Point these to your secure HTTPS backend proxy if using paid cloud video/voice/render servers.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text("Moving Clip Engine", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferredVideoMode == mode,
                                    onClick = { preferredVideoMode = mode },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepSkyContainer,
                                        selectedLabelColor = NeonSkyBlue
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = externalVideoUrl,
                            onValueChange = { externalVideoUrl = it },
                            label = { Text("External Video Clip Server URL (HTTPS)") },
                            placeholder = { Text("https://api.yourserver.com/v1/video-clip") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonSkyBlue,
                                unfocusedBorderColor = StudioBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = externalVoiceUrl,
                            onValueChange = { externalVoiceUrl = it },
                            label = { Text("External Voice Server URL (HTTPS)") },
                            placeholder = { Text("https://api.yourserver.com/v1/tts") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonSkyBlue,
                                unfocusedBorderColor = StudioBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = cloudRenderUrl,
                            onValueChange = { cloudRenderUrl = it },
                            label = { Text("Cloud MP4 Render Server URL (HTTPS)") },
                            placeholder = { Text("https://api.yourserver.com/v1/render") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonSkyBlue,
                                unfocusedBorderColor = StudioBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                onSaveSettings(
                                    settings.copy(
                                        defaultLanguage = defaultLang.code,
                                        defaultAspectRatio = defaultAspect.code,
                                        defaultDurationSec = defaultDuration,
                                        preferredVideoMode = preferredVideoMode.code,
                                        preferredVoiceMode = preferredVoiceMode.code,
                                        externalVideoEndpoint = externalVideoUrl.trim(),
                                        externalVoiceEndpoint = externalVoiceUrl.trim(),
                                        cloudRenderEndpoint = cloudRenderUrl.trim()
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonSkyBlue,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_settings_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Studio Settings", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderStatusRow(
    name: String,
    status: String,
    isActive: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        StudioBadgePill(
            text = status,
            containerColor = if (isActive) EmeraldContainer else AmberContainer,
            contentColor = if (isActive) EmeraldSuccess else AmberWarning
        )
    }
}
