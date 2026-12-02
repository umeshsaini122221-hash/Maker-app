package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudioLanguage(val code: String, val displayLabel: String, val bcp47: String) {
    HI("HI", "Hindi (हिन्दी)", "hi-IN"),
    EN("EN", "English", "en-US");

    companion object {
        fun fromRaw(raw: String?): StudioLanguage =
            entries.firstOrNull { it.code == raw } ?: HI
    }
}

enum class VideoAspectRatio(
    val code: String,
    val displayLabel: String,
    val widthPx: Int,
    val heightPx: Int
) {
    LANDSCAPE_16_9("LANDSCAPE_16_9", "YouTube 16:9", 1280, 720),
    SHORTS_9_16("SHORTS_9_16", "Shorts 9:16", 720, 1280);

    companion object {
        fun fromRaw(raw: String?): VideoAspectRatio =
            entries.firstOrNull { it.code == raw } ?: LANDSCAPE_16_9
    }
}

enum class ProjectStatus(val code: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    PLANNED("PLANNED", "AI Planned"),
    READY("READY", "Visuals Ready"),
    EXPORTED("EXPORTED", "Exported MP4");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus =
            entries.firstOrNull { it.code == raw } ?: DRAFT
    }
}

enum class SceneMediaType(val code: String, val label: String) {
    IMAGE("IMAGE", "AI Image"),
    VIDEO_CLIP("VIDEO_CLIP", "Moving Clip");

    companion object {
        fun fromRaw(raw: String?): SceneMediaType =
            entries.firstOrNull { it.code == raw } ?: IMAGE
    }
}

enum class AssetStatus(val code: String, val label: String) {
    PENDING("PENDING", "Pending"),
    GENERATING("GENERATING", "Generating"),
    READY("READY", "Ready"),
    REQUIRES_EXTERNAL_KEY("REQUIRES_EXTERNAL_KEY", "API Key Required"),
    FAILED("FAILED", "Failed");

    companion object {
        fun fromRaw(raw: String?): AssetStatus =
            entries.firstOrNull { it.code == raw } ?: PENDING
    }
}

enum class SubtitleStyle(val code: String, val label: String) {
    CLASSIC("CLASSIC", "Classic Bar"),
    BOLD_NEON("BOLD_NEON", "Neon Studio"),
    MINIMAL("MINIMAL", "Minimal Clean");

    companion object {
        fun fromRaw(raw: String?): SubtitleStyle =
            entries.firstOrNull { it.code == raw } ?: BOLD_NEON
    }
}

enum class TransitionStyle(val code: String, val label: String) {
    FADE("FADE", "Crossfade"),
    SLIDE("SLIDE", "Slide"),
    ZOOM_CUT("ZOOM_CUT", "Zoom Cut"),
    NONE("NONE", "Hard Cut");

    companion object {
        fun fromRaw(raw: String?): TransitionStyle =
            entries.firstOrNull { it.code == raw } ?: FADE
    }
}

enum class MusicPreset(val code: String, val label: String) {
    NONE("NONE", "No Music"),
    CINEMATIC_PULSE("CINEMATIC_PULSE", "Cinematic Pulse"),
    LOFI_AMBIENT("LOFI_AMBIENT", "Lo-Fi Ambient"),
    TECH_SYNTH("TECH_SYNTH", "Tech Synth");

    companion object {
        fun fromRaw(raw: String?): MusicPreset =
            entries.firstOrNull { it.code == raw } ?: CINEMATIC_PULSE
    }
}

enum class RenderMode(val code: String, val label: String) {
    ON_DEVICE_MP4("ON_DEVICE_MP4", "On-Device H.264 MP4"),
    CLOUD_SERVER("CLOUD_SERVER", "Cloud Render Server");

    companion object {
        fun fromRaw(raw: String?): RenderMode =
            entries.firstOrNull { it.code == raw } ?: ON_DEVICE_MP4
    }
}

enum class VoiceMode(val code: String, val label: String) {
    ON_DEVICE_TTS("ON_DEVICE_TTS", "On-Device Voice Engine"),
    EXTERNAL_CLOUD_TTS("EXTERNAL_CLOUD_TTS", "External Cloud Voice API");

    companion object {
        fun fromRaw(raw: String?): VoiceMode =
            entries.firstOrNull { it.code == raw } ?: ON_DEVICE_TTS
    }
}

enum class VideoMode(val code: String, val label: String) {
    HYBRID_MOTION_ENGINE("HYBRID_MOTION_ENGINE", "AI Keyframe + Motion Clip"),
    EXTERNAL_VIDEO_API("EXTERNAL_VIDEO_API", "External Cloud Video API");

    companion object {
        fun fromRaw(raw: String?): VideoMode =
            entries.firstOrNull { it.code == raw } ?: HYBRID_MOTION_ENGINE
    }
}

@Keep
@IgnoreExtraProperties
data class VideoProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val language: String = StudioLanguage.HI.code,
    val aspectRatio: String = VideoAspectRatio.LANDSCAPE_16_9.code,
    val targetDurationSec: Long = 60L,
    val status: String = ProjectStatus.DRAFT.code,
    val researchSummary: String = "",
    val scriptText: String = "",
    val voiceId: String = "",
    val voiceSpeed: Double = 1.0,
    val voiceVolume: Double = 0.95,
    val subtitlesEnabled: Boolean = true,
    val subtitleStyle: String = SubtitleStyle.BOLD_NEON.code,
    val transitionStyle: String = TransitionStyle.FADE.code,
    val musicPreset: String = MusicPreset.CINEMATIC_PULSE.code,
    val musicVolume: Double = 0.18,
    val youtubeTitle: String = "",
    val youtubeDescription: String = "",
    val youtubeTags: List<String> = emptyList(),
    val youtubeHashtags: List<String> = emptyList(),
    val youtubeChapters: String = "",
    val thumbnailLocalPath: String = "",
    val exportedVideoPath: String = "",
    val exportedDurationSec: Long = 0L,
    val exportedFileSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val languageEnum: StudioLanguage get() = StudioLanguage.fromRaw(language)
    val aspectRatioEnum: VideoAspectRatio get() = VideoAspectRatio.fromRaw(aspectRatio)
    val statusEnum: ProjectStatus get() = ProjectStatus.fromRaw(status)
    val subtitleStyleEnum: SubtitleStyle get() = SubtitleStyle.fromRaw(subtitleStyle)
    val transitionStyleEnum: TransitionStyle get() = TransitionStyle.fromRaw(transitionStyle)
    val musicPresetEnum: MusicPreset get() = MusicPreset.fromRaw(musicPreset)
}

@Keep
@IgnoreExtraProperties
data class VideoScene(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val orderIndex: Long = 0L,
    val title: String = "",
    val narrationText: String = "",
    val visualPrompt: String = "",
    val mediaType: String = SceneMediaType.IMAGE.code,
    val aiReason: String = "",
    val durationSec: Long = 6L,
    val assetStatus: String = AssetStatus.PENDING.code,
    val localAssetPath: String = "",
    val localAudioPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val mediaTypeEnum: SceneMediaType get() = SceneMediaType.fromRaw(mediaType)
    val assetStatusEnum: AssetStatus get() = AssetStatus.fromRaw(assetStatus)
}

@Keep
@IgnoreExtraProperties
data class ExportHistoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val language: String = StudioLanguage.HI.code,
    val aspectRatio: String = VideoAspectRatio.LANDSCAPE_16_9.code,
    val durationSec: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val localFilePath: String = "",
    val renderMode: String = RenderMode.ON_DEVICE_MP4.code,
    val sceneCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val languageEnum: StudioLanguage get() = StudioLanguage.fromRaw(language)
    val aspectRatioEnum: VideoAspectRatio get() = VideoAspectRatio.fromRaw(aspectRatio)
    val renderModeEnum: RenderMode get() = RenderMode.fromRaw(renderMode)
}

@Keep
@IgnoreExtraProperties
data class StudioSettings(
    val userId: String = "",
    val defaultLanguage: String = StudioLanguage.HI.code,
    val defaultAspectRatio: String = VideoAspectRatio.LANDSCAPE_16_9.code,
    val defaultDurationSec: Long = 60L,
    val externalVideoEndpoint: String = "",
    val externalVoiceEndpoint: String = "",
    val cloudRenderEndpoint: String = "",
    val preferredVoiceMode: String = VoiceMode.ON_DEVICE_TTS.code,
    val preferredVideoMode: String = VideoMode.HYBRID_MOTION_ENGINE.code,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val defaultLanguageEnum: StudioLanguage get() = StudioLanguage.fromRaw(defaultLanguage)
    val defaultAspectRatioEnum: VideoAspectRatio get() = VideoAspectRatio.fromRaw(defaultAspectRatio)
    val preferredVoiceModeEnum: VoiceMode get() = VoiceMode.fromRaw(preferredVoiceMode)
    val preferredVideoModeEnum: VideoMode get() = VideoMode.fromRaw(preferredVideoMode)
}

data class YouTubePackagePlan(
    val title: String,
    val description: String,
    val tags: List<String>,
    val hashtags: List<String>,
    val chapters: String
)

data class DirectorPlanResult(
    val projectTitle: String,
    val researchSummary: String,
    val fullScript: String,
    val plannedScenes: List<PlannedSceneSpec>,
    val youtubePackage: YouTubePackagePlan
)

data class PlannedSceneSpec(
    val title: String,
    val narrationText: String,
    val visualPrompt: String,
    val mediaType: SceneMediaType,
    val aiReason: String,
    val durationSec: Long
)
