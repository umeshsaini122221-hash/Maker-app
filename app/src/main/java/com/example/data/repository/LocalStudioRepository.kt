package com.example.data.repository

import android.content.Context
import com.example.data.model.DirectorPlanResult
import com.example.data.model.ExportHistoryItem
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * Local-only studio repository used when running without Google Sign-In.
 * Keeps Firestore strictly gated behind Google Sign-In while letting users test
 * AI Director, Voice Studio, Editor, and MP4 Export immediately.
 */
class LocalStudioRepository(
    storageDir: File? = null
) : StudioDataSource {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "local_studio"))

    private val mutex = Mutex()
    private val storeFile: File? = storageDir?.apply { mkdirs() }?.let { File(it, "studio_local_state.json") }

    private val _projects = MutableStateFlow<List<VideoProject>>(emptyList())
    private val _scenesByProject = MutableStateFlow<Map<String, List<VideoScene>>>(emptyMap())
    private val _history = MutableStateFlow<List<ExportHistoryItem>>(emptyList())
    private val _settings = MutableStateFlow(StudioSettings(userId = LOCAL_GUEST_UID))

    init {
        loadFromDisk()
    }

    override fun observeProjects(userId: String): Flow<List<VideoProject>> =
        _projects.map { list ->
            list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }

    override fun observeProject(userId: String, projectId: String): Flow<VideoProject?> =
        _projects.map { list -> list.firstOrNull { it.id == projectId } }

    override fun observeScenes(userId: String, projectId: String): Flow<List<VideoScene>> =
        _scenesByProject.map { map ->
            map[projectId].orEmpty().sortedBy { it.orderIndex }
        }

    override fun observeHistory(userId: String): Flow<List<ExportHistoryItem>> =
        _history.map { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    override fun observeSettings(userId: String): Flow<StudioSettings> = _settings

    override suspend fun createProjectFromTopic(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Long
    ): Result<String> = mutex.withLock {
        val trimmedTopic = topic.trim().take(500)
        if (trimmedTopic.isEmpty()) {
            return Result.failure(IllegalArgumentException("Topic cannot be empty."))
        }
        val now = Timestamp(Date())
        val id = "local_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val project = VideoProject(
            id = id,
            userId = LOCAL_GUEST_UID,
            title = trimmedTopic.take(80),
            topic = trimmedTopic,
            language = language.code,
            aspectRatio = aspectRatio.code,
            targetDurationSec = targetDurationSec.coerceIn(15L, 300L),
            status = ProjectStatus.DRAFT.code,
            createdAt = now,
            updatedAt = now
        )
        _projects.value = listOf(project) + _projects.value
        persistToDisk()
        Result.success(id)
    }

    override suspend fun saveDirectorPlan(
        projectId: String,
        plan: DirectorPlanResult
    ): Result<Unit> = mutex.withLock {
        val existing = _projects.value.firstOrNull { it.id == projectId }
            ?: return Result.failure(IllegalStateException("Project not found."))
        val now = Timestamp(Date())
        val chapters = buildChaptersString(plan.plannedScenes.map { it.title to it.durationSec })
        val updatedProject = existing.copy(
            title = plan.projectTitle.trim().take(140).ifBlank { "Untitled Video" },
            status = ProjectStatus.PLANNED.code,
            researchSummary = plan.researchSummary.trim().take(2000),
            scriptText = plan.fullScript.trim().take(8000),
            youtubeTitle = plan.youtubePackage.title.trim().take(120),
            youtubeDescription = plan.youtubePackage.description.trim().take(5000),
            youtubeTags = plan.youtubePackage.tags.take(20).map { it.take(40) },
            youtubeHashtags = plan.youtubePackage.hashtags.take(10).map { it.take(40) },
            youtubeChapters = chapters.take(2000),
            updatedAt = now
        )
        val newScenes = plan.plannedScenes.take(50).mapIndexed { index, spec ->
            VideoScene(
                id = "scene_${index}_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                userId = LOCAL_GUEST_UID,
                projectId = projectId,
                orderIndex = index.toLong(),
                title = spec.title.trim().take(140).ifBlank { "Scene ${index + 1}" },
                narrationText = spec.narrationText.trim().take(1500),
                visualPrompt = spec.visualPrompt.trim().take(1500),
                mediaType = spec.mediaType.code,
                aiReason = spec.aiReason.trim().take(400),
                durationSec = spec.durationSec.coerceIn(2L, 30L),
                assetStatus = "PENDING",
                createdAt = now,
                updatedAt = now
            )
        }
        _projects.value = _projects.value.map { if (it.id == projectId) updatedProject else it }
        _scenesByProject.value = _scenesByProject.value.toMutableMap().apply {
            put(projectId, newScenes)
        }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun updateProjectFields(
        projectId: String,
        fields: Map<String, Any?>
    ): Result<Unit> = mutex.withLock {
        val current = _projects.value.firstOrNull { it.id == projectId }
            ?: return Result.failure(IllegalStateException("Project not found."))
        val now = Timestamp(Date())
        @Suppress("UNCHECKED_CAST")
        val updated = current.copy(
            title = (fields["title"] as? String) ?: current.title,
            topic = (fields["topic"] as? String) ?: current.topic,
            language = (fields["language"] as? String) ?: current.language,
            aspectRatio = (fields["aspectRatio"] as? String) ?: current.aspectRatio,
            targetDurationSec = (fields["targetDurationSec"] as? Number)?.toLong() ?: current.targetDurationSec,
            status = (fields["status"] as? String) ?: current.status,
            researchSummary = (fields["researchSummary"] as? String) ?: current.researchSummary,
            scriptText = (fields["scriptText"] as? String) ?: current.scriptText,
            voiceId = (fields["voiceId"] as? String) ?: current.voiceId,
            voiceSpeed = (fields["voiceSpeed"] as? Number)?.toDouble() ?: current.voiceSpeed,
            voiceVolume = (fields["voiceVolume"] as? Number)?.toDouble() ?: current.voiceVolume,
            subtitlesEnabled = (fields["subtitlesEnabled"] as? Boolean) ?: current.subtitlesEnabled,
            subtitleStyle = (fields["subtitleStyle"] as? String) ?: current.subtitleStyle,
            transitionStyle = (fields["transitionStyle"] as? String) ?: current.transitionStyle,
            musicPreset = (fields["musicPreset"] as? String) ?: current.musicPreset,
            musicVolume = (fields["musicVolume"] as? Number)?.toDouble() ?: current.musicVolume,
            youtubeTitle = (fields["youtubeTitle"] as? String) ?: current.youtubeTitle,
            youtubeDescription = (fields["youtubeDescription"] as? String) ?: current.youtubeDescription,
            youtubeTags = (fields["youtubeTags"] as? List<String>) ?: current.youtubeTags,
            youtubeHashtags = (fields["youtubeHashtags"] as? List<String>) ?: current.youtubeHashtags,
            youtubeChapters = (fields["youtubeChapters"] as? String) ?: current.youtubeChapters,
            thumbnailLocalPath = (fields["thumbnailLocalPath"] as? String) ?: current.thumbnailLocalPath,
            exportedVideoPath = (fields["exportedVideoPath"] as? String) ?: current.exportedVideoPath,
            exportedDurationSec = (fields["exportedDurationSec"] as? Number)?.toLong() ?: current.exportedDurationSec,
            exportedFileSizeBytes = (fields["exportedFileSizeBytes"] as? Number)?.toLong() ?: current.exportedFileSizeBytes,
            updatedAt = now
        )
        _projects.value = _projects.value.map { if (it.id == projectId) updated else it }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun updateSceneFields(
        projectId: String,
        sceneId: String,
        fields: Map<String, Any?>
    ): Result<Unit> = mutex.withLock {
        val currentList = _scenesByProject.value[projectId].orEmpty()
        val now = Timestamp(Date())
        val updatedList = currentList.map { scene ->
            if (scene.id != sceneId) scene
            else scene.copy(
                orderIndex = (fields["orderIndex"] as? Number)?.toLong() ?: scene.orderIndex,
                title = (fields["title"] as? String) ?: scene.title,
                narrationText = (fields["narrationText"] as? String) ?: scene.narrationText,
                visualPrompt = (fields["visualPrompt"] as? String) ?: scene.visualPrompt,
                mediaType = (fields["mediaType"] as? String) ?: scene.mediaType,
                aiReason = (fields["aiReason"] as? String) ?: scene.aiReason,
                durationSec = (fields["durationSec"] as? Number)?.toLong() ?: scene.durationSec,
                assetStatus = (fields["assetStatus"] as? String) ?: scene.assetStatus,
                localAssetPath = (fields["localAssetPath"] as? String) ?: scene.localAssetPath,
                localAudioPath = (fields["localAudioPath"] as? String) ?: scene.localAudioPath,
                updatedAt = now
            )
        }
        _scenesByProject.value = _scenesByProject.value.toMutableMap().apply {
            put(projectId, updatedList)
        }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun reorderScenes(
        projectId: String,
        orderedScenes: List<VideoScene>
    ): Result<Unit> = mutex.withLock {
        val now = Timestamp(Date())
        val reindexed = orderedScenes.mapIndexed { index, scene ->
            scene.copy(orderIndex = index.toLong(), updatedAt = now)
        }
        val chapters = buildChaptersString(reindexed.map { it.title to it.durationSec }).take(2000)
        _scenesByProject.value = _scenesByProject.value.toMutableMap().apply {
            put(projectId, reindexed)
        }
        _projects.value = _projects.value.map { proj ->
            if (proj.id == projectId) proj.copy(youtubeChapters = chapters, updatedAt = now) else proj
        }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun deleteProject(projectId: String): Result<Unit> = mutex.withLock {
        _projects.value = _projects.value.filterNot { it.id == projectId }
        _scenesByProject.value = _scenesByProject.value.toMutableMap().apply {
            remove(projectId)
        }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun recordExportHistory(item: ExportHistoryItem): Result<Unit> = mutex.withLock {
        val now = Timestamp(Date())
        val entry = item.copy(
            id = "hist_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = LOCAL_GUEST_UID,
            createdAt = now
        )
        _history.value = listOf(entry) + _history.value
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun deleteHistoryItem(historyId: String): Result<Unit> = mutex.withLock {
        _history.value = _history.value.filterNot { it.id == historyId }
        persistToDisk()
        Result.success(Unit)
    }

    override suspend fun saveSettings(settings: StudioSettings): Result<Unit> = mutex.withLock {
        val now = Timestamp(Date())
        _settings.value = settings.copy(
            userId = LOCAL_GUEST_UID,
            defaultDurationSec = settings.defaultDurationSec.coerceIn(15L, 300L),
            createdAt = _settings.value.createdAt ?: now,
            updatedAt = now
        )
        persistToDisk()
        Result.success(Unit)
    }

    private fun buildChaptersString(scenes: List<Pair<String, Long>>): String {
        var elapsedSec = 0L
        return scenes.joinToString("\n") { (title, duration) ->
            val mins = elapsedSec / 60
            val secs = elapsedSec % 60
            val line = String.format("%02d:%02d %s", mins, secs, title)
            elapsedSec += duration.coerceAtLeast(1L)
            line
        }
    }

    private fun persistToDisk() {
        val target = storeFile ?: return
        runCatching {
            val root = JSONObject().apply {
                put("projects", JSONArray().apply {
                    _projects.value.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("title", p.title)
                            put("topic", p.topic)
                            put("language", p.language)
                            put("aspectRatio", p.aspectRatio)
                            put("targetDurationSec", p.targetDurationSec)
                            put("status", p.status)
                            put("researchSummary", p.researchSummary)
                            put("scriptText", p.scriptText)
                            put("voiceId", p.voiceId)
                            put("voiceSpeed", p.voiceSpeed)
                            put("voiceVolume", p.voiceVolume)
                            put("subtitlesEnabled", p.subtitlesEnabled)
                            put("subtitleStyle", p.subtitleStyle)
                            put("transitionStyle", p.transitionStyle)
                            put("musicPreset", p.musicPreset)
                            put("musicVolume", p.musicVolume)
                            put("youtubeTitle", p.youtubeTitle)
                            put("youtubeDescription", p.youtubeDescription)
                            put("youtubeTags", JSONArray(p.youtubeTags))
                            put("youtubeHashtags", JSONArray(p.youtubeHashtags))
                            put("youtubeChapters", p.youtubeChapters)
                            put("thumbnailLocalPath", p.thumbnailLocalPath)
                            put("exportedVideoPath", p.exportedVideoPath)
                            put("exportedDurationSec", p.exportedDurationSec)
                            put("exportedFileSizeBytes", p.exportedFileSizeBytes)
                            put("updatedAtMs", p.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                        })
                    }
                })
                put("scenesByProject", JSONObject().apply {
                    _scenesByProject.value.forEach { (projId, scenes) ->
                        put(projId, JSONArray().apply {
                            scenes.forEach { s ->
                                put(JSONObject().apply {
                                    put("id", s.id)
                                    put("projectId", s.projectId)
                                    put("orderIndex", s.orderIndex)
                                    put("title", s.title)
                                    put("narrationText", s.narrationText)
                                    put("visualPrompt", s.visualPrompt)
                                    put("mediaType", s.mediaType)
                                    put("aiReason", s.aiReason)
                                    put("durationSec", s.durationSec)
                                    put("assetStatus", s.assetStatus)
                                    put("localAssetPath", s.localAssetPath)
                                    put("localAudioPath", s.localAudioPath)
                                })
                            }
                        })
                    }
                })
                put("history", JSONArray().apply {
                    _history.value.forEach { h ->
                        put(JSONObject().apply {
                            put("id", h.id)
                            put("projectId", h.projectId)
                            put("title", h.title)
                            put("language", h.language)
                            put("aspectRatio", h.aspectRatio)
                            put("durationSec", h.durationSec)
                            put("fileSizeBytes", h.fileSizeBytes)
                            put("localFilePath", h.localFilePath)
                            put("renderMode", h.renderMode)
                            put("sceneCount", h.sceneCount)
                            put("createdAtMs", h.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                        })
                    }
                })
                put("settings", JSONObject().apply {
                    val s = _settings.value
                    put("defaultLanguage", s.defaultLanguage)
                    put("defaultAspectRatio", s.defaultAspectRatio)
                    put("defaultDurationSec", s.defaultDurationSec)
                    put("externalVideoEndpoint", s.externalVideoEndpoint)
                    put("externalVoiceEndpoint", s.externalVoiceEndpoint)
                    put("cloudRenderEndpoint", s.cloudRenderEndpoint)
                    put("preferredVoiceMode", s.preferredVoiceMode)
                    put("preferredVideoMode", s.preferredVideoMode)
                })
            }
            target.writeText(root.toString())
        }
    }

    private fun loadFromDisk() {
        val target = storeFile ?: return
        if (!target.exists()) return
        runCatching {
            val root = JSONObject(target.readText())
            val projectsArr = root.optJSONArray("projects") ?: JSONArray()
            val loadedProjects = (0 until projectsArr.length()).map { i ->
                val o = projectsArr.getJSONObject(i)
                val ts = Timestamp(Date(o.optLong("updatedAtMs", System.currentTimeMillis())))
                val tagsArr = o.optJSONArray("youtubeTags") ?: JSONArray()
                val hashArr = o.optJSONArray("youtubeHashtags") ?: JSONArray()
                VideoProject(
                    id = o.optString("id"),
                    userId = LOCAL_GUEST_UID,
                    title = o.optString("title"),
                    topic = o.optString("topic"),
                    language = o.optString("language", StudioLanguage.HI.code),
                    aspectRatio = o.optString("aspectRatio", VideoAspectRatio.LANDSCAPE_16_9.code),
                    targetDurationSec = o.optLong("targetDurationSec", 60L),
                    status = o.optString("status", ProjectStatus.DRAFT.code),
                    researchSummary = o.optString("researchSummary"),
                    scriptText = o.optString("scriptText"),
                    voiceId = o.optString("voiceId"),
                    voiceSpeed = o.optDouble("voiceSpeed", 1.0),
                    voiceVolume = o.optDouble("voiceVolume", 0.95),
                    subtitlesEnabled = o.optBoolean("subtitlesEnabled", true),
                    subtitleStyle = o.optString("subtitleStyle", "BOLD_NEON"),
                    transitionStyle = o.optString("transitionStyle", "FADE"),
                    musicPreset = o.optString("musicPreset", "CINEMATIC_PULSE"),
                    musicVolume = o.optDouble("musicVolume", 0.18),
                    youtubeTitle = o.optString("youtubeTitle"),
                    youtubeDescription = o.optString("youtubeDescription"),
                    youtubeTags = (0 until tagsArr.length()).map { tagsArr.getString(it) },
                    youtubeHashtags = (0 until hashArr.length()).map { hashArr.getString(it) },
                    youtubeChapters = o.optString("youtubeChapters"),
                    thumbnailLocalPath = o.optString("thumbnailLocalPath"),
                    exportedVideoPath = o.optString("exportedVideoPath"),
                    exportedDurationSec = o.optLong("exportedDurationSec", 0L),
                    exportedFileSizeBytes = o.optLong("exportedFileSizeBytes", 0L),
                    createdAt = ts,
                    updatedAt = ts
                )
            }
            val scenesObj = root.optJSONObject("scenesByProject") ?: JSONObject()
            val loadedScenes = mutableMapOf<String, List<VideoScene>>()
            val keys = scenesObj.keys()
            while (keys.hasNext()) {
                val projId = keys.next()
                val arr = scenesObj.optJSONArray(projId) ?: JSONArray()
                loadedScenes[projId] = (0 until arr.length()).map { idx ->
                    val s = arr.getJSONObject(idx)
                    VideoScene(
                        id = s.optString("id"),
                        userId = LOCAL_GUEST_UID,
                        projectId = projId,
                        orderIndex = s.optLong("orderIndex", idx.toLong()),
                        title = s.optString("title"),
                        narrationText = s.optString("narrationText"),
                        visualPrompt = s.optString("visualPrompt"),
                        mediaType = s.optString("mediaType", "IMAGE"),
                        aiReason = s.optString("aiReason"),
                        durationSec = s.optLong("durationSec", 6L),
                        assetStatus = s.optString("assetStatus", "PENDING"),
                        localAssetPath = s.optString("localAssetPath"),
                        localAudioPath = s.optString("localAudioPath")
                    )
                }
            }
            val histArr = root.optJSONArray("history") ?: JSONArray()
            val loadedHistory = (0 until histArr.length()).map { i ->
                val h = histArr.getJSONObject(i)
                ExportHistoryItem(
                    id = h.optString("id"),
                    userId = LOCAL_GUEST_UID,
                    projectId = h.optString("projectId"),
                    title = h.optString("title"),
                    language = h.optString("language", StudioLanguage.HI.code),
                    aspectRatio = h.optString("aspectRatio", VideoAspectRatio.LANDSCAPE_16_9.code),
                    durationSec = h.optLong("durationSec", 0L),
                    fileSizeBytes = h.optLong("fileSizeBytes", 0L),
                    localFilePath = h.optString("localFilePath"),
                    renderMode = h.optString("renderMode", "ON_DEVICE_MP4"),
                    sceneCount = h.optLong("sceneCount", 1L),
                    createdAt = Timestamp(Date(h.optLong("createdAtMs", System.currentTimeMillis())))
                )
            }
            val sObj = root.optJSONObject("settings")
            if (sObj != null) {
                _settings.value = StudioSettings(
                    userId = LOCAL_GUEST_UID,
                    defaultLanguage = sObj.optString("defaultLanguage", StudioLanguage.HI.code),
                    defaultAspectRatio = sObj.optString("defaultAspectRatio", VideoAspectRatio.LANDSCAPE_16_9.code),
                    defaultDurationSec = sObj.optLong("defaultDurationSec", 60L),
                    externalVideoEndpoint = sObj.optString("externalVideoEndpoint"),
                    externalVoiceEndpoint = sObj.optString("externalVoiceEndpoint"),
                    cloudRenderEndpoint = sObj.optString("cloudRenderEndpoint"),
                    preferredVoiceMode = sObj.optString("preferredVoiceMode", "ON_DEVICE_TTS"),
                    preferredVideoMode = sObj.optString("preferredVideoMode", "HYBRID_MOTION_ENGINE")
                )
            }
            _projects.value = loadedProjects
            _scenesByProject.value = loadedScenes
            _history.value = loadedHistory
        }
    }

    companion object {
        const val LOCAL_GUEST_UID = "local_guest_studio"
    }
}
