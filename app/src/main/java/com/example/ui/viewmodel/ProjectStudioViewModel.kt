package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AssetStatus
import com.example.data.model.ExportHistoryItem
import com.example.data.model.MusicPreset
import com.example.data.model.ProjectStatus
import com.example.data.model.SceneMediaType
import com.example.data.model.StudioSettings
import com.example.data.model.SubtitleStyle
import com.example.data.model.TransitionStyle
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import com.example.data.repository.StudioDataSource
import com.example.services.ImageService
import com.example.services.MediaExportHelper
import com.example.services.RenderProgress
import com.example.services.RenderResult
import com.example.services.RenderService
import com.example.services.ScriptService
import com.example.services.VideoClipGenerationResult
import com.example.services.VideoService
import com.example.services.VoiceEngineStatus
import com.example.services.VoiceOption
import com.example.services.VoiceService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

sealed interface DirectorActionState {
    data object Idle : DirectorActionState
    data object Planning : DirectorActionState
    data class Error(val message: String) : DirectorActionState
}

sealed interface RenderActionState {
    data object Idle : RenderActionState
    data class Rendering(val progress: RenderProgress) : RenderActionState
    data class Completed(val result: RenderResult) : RenderActionState
    data class Error(val message: String) : RenderActionState
}

class ProjectStudioViewModel(
    private val repository: StudioDataSource,
    private val scriptService: ScriptService,
    private val imageService: ImageService,
    private val videoService: VideoService,
    val voiceService: VoiceService,
    private val renderService: RenderService,
    private val currentUserId: String,
    private val projectId: String
) : ViewModel() {

    val projectState: StateFlow<UiState<VideoProject?>> =
        repository.observeProject(currentUserId, projectId)
            .map<VideoProject?, UiState<VideoProject?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing project", root)
                emit(UiState.Error(root.message ?: "Failed to load project"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val scenesState: StateFlow<UiState<List<VideoScene>>> =
        repository.observeScenes(currentUserId, projectId)
            .map<List<VideoScene>, UiState<List<VideoScene>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing scenes", root)
                emit(UiState.Error(root.message ?: "Failed to load scenes"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val settingsState: StateFlow<StudioSettings> =
        repository.observeSettings(currentUserId)
            .catch { error ->
                if (error is CancellationException) throw error
                emit(StudioSettings(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = StudioSettings(userId = currentUserId)
            )

    val voiceStatus: StateFlow<VoiceEngineStatus> = voiceService.status

    private val _directorState = MutableStateFlow<DirectorActionState>(DirectorActionState.Idle)
    val directorState: StateFlow<DirectorActionState> = _directorState.asStateFlow()

    private val _generatingSceneIds = MutableStateFlow<Set<String>>(emptySet())
    val generatingSceneIds: StateFlow<Set<String>> = _generatingSceneIds.asStateFlow()

    private val _isGeneratingAll = MutableStateFlow(false)
    val isGeneratingAll: StateFlow<Boolean> = _isGeneratingAll.asStateFlow()

    private val _isGeneratingThumbnail = MutableStateFlow(false)
    val isGeneratingThumbnail: StateFlow<Boolean> = _isGeneratingThumbnail.asStateFlow()

    private val _renderState = MutableStateFlow<RenderActionState>(RenderActionState.Idle)
    val renderState: StateFlow<RenderActionState> = _renderState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    fun dismissBanners() {
        _statusBanner.value = null
        _errorBanner.value = null
    }

    fun runAiDirector(project: VideoProject) {
        if (_directorState.value is DirectorActionState.Planning) return
        viewModelScope.launch {
            _directorState.value = DirectorActionState.Planning
            _errorBanner.value = null
            try {
                val plan = scriptService.generateDirectorPlan(
                    topic = project.topic,
                    language = project.languageEnum,
                    aspectRatio = project.aspectRatioEnum,
                    targetDurationSec = project.targetDurationSec
                )
                repository.saveDirectorPlan(project.id, plan)
                    .onSuccess {
                        _directorState.value = DirectorActionState.Idle
                        _statusBanner.value = "Script & ${plan.plannedScenes.size} hybrid scenes generated and saved!"
                    }
                    .onFailure { err ->
                        _directorState.value = DirectorActionState.Error(
                            err.localizedMessage ?: "Script generated, but saving plan to Firestore failed."
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Director failed", e)
                _directorState.value = DirectorActionState.Error(
                    e.localizedMessage ?: "AI Director failed to generate plan."
                )
            }
        }
    }

    fun generateVisualForScene(context: Context, project: VideoProject, scene: VideoScene) {
        if (_generatingSceneIds.value.contains(scene.id)) return
        viewModelScope.launch {
            generateSceneInternal(context, project, scene)
        }
    }

    fun generateAllVisuals(context: Context, project: VideoProject, scenes: List<VideoScene>) {
        if (_isGeneratingAll.value || scenes.isEmpty()) return
        viewModelScope.launch {
            _isGeneratingAll.value = true
            _errorBanner.value = null
            var successCount = 0
            var attemptedAiCalls = 0
            for (scene in scenes) {
                if (scene.assetStatusEnum == AssetStatus.READY && scene.localAssetPath.isNotBlank()) {
                    successCount++
                    continue
                }
                if (attemptedAiCalls > 0) {
                    delay(1_200L)
                }
                attemptedAiCalls++
                val ok = generateSceneInternal(context, project, scene)
                if (ok) {
                    successCount++
                } else {
                    val err = _errorBanner.value.orEmpty()
                    if (err.contains("quota", ignoreCase = true) || err.contains("blaze", ignoreCase = true)) {
                        break
                    }
                }
            }
            _isGeneratingAll.value = false
            if (successCount == scenes.size) {
                repository.updateProjectFields(project.id, mapOf("status" to ProjectStatus.READY.code))
                _statusBanner.value = "All $successCount scene visuals generated."
            }
        }
    }

    fun attachPickedPhotoForScene(context: Context, project: VideoProject, scene: VideoScene, uri: Uri) {
        viewModelScope.launch {
            _errorBanner.value = null
            _generatingSceneIds.value = _generatingSceneIds.value + scene.id
            try {
                val savedPath = copyPickedImageToProjectDir(
                    context = context,
                    projectId = project.id,
                    fileName = "scene_${scene.id}_${System.currentTimeMillis()}.jpg",
                    uri = uri
                )
                repository.updateSceneFields(
                    project.id,
                    scene.id,
                    mapOf(
                        "assetStatus" to AssetStatus.READY.code,
                        "localAssetPath" to savedPath
                    )
                ).onSuccess {
                    _statusBanner.value = "Photo attached to ${scene.title}!"
                }.onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "Failed to save scene photo."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed attaching photo for scene ${scene.id}", e)
                _errorBanner.value = e.localizedMessage ?: "Unable to read selected photo."
            } finally {
                _generatingSceneIds.value = _generatingSceneIds.value - scene.id
            }
        }
    }

    fun attachPickedThumbnail(context: Context, project: VideoProject, uri: Uri) {
        viewModelScope.launch {
            _errorBanner.value = null
            _isGeneratingThumbnail.value = true
            try {
                val savedPath = copyPickedImageToProjectDir(
                    context = context,
                    projectId = project.id,
                    fileName = "thumbnail_${project.id}_${System.currentTimeMillis()}.jpg",
                    uri = uri
                )
                repository.updateProjectFields(
                    project.id,
                    mapOf("thumbnailLocalPath" to savedPath)
                ).onSuccess {
                    _statusBanner.value = "Thumbnail photo attached!"
                }.onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "Failed to save thumbnail."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed attaching thumbnail", e)
                _errorBanner.value = e.localizedMessage ?: "Unable to read selected thumbnail photo."
            } finally {
                _isGeneratingThumbnail.value = false
            }
        }
    }

    private suspend fun copyPickedImageToProjectDir(
        context: Context,
        projectId: String,
        fileName: String,
        uri: Uri
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "studio_projects/$projectId").apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(dir, fileName)
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: throw IllegalStateException("Could not decode the selected image.")
        val maxDim = max(decoded.width, decoded.height)
        val finalBitmap = if (maxDim > 1920) {
            val scale = 1920f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }
        try {
            FileOutputStream(outFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        } finally {
            if (finalBitmap !== decoded) finalBitmap.recycle()
            decoded.recycle()
        }
        outFile.absolutePath
    }

    private suspend fun generateSceneInternal(
        context: Context,
        project: VideoProject,
        scene: VideoScene
    ): Boolean {
        _generatingSceneIds.value = _generatingSceneIds.value + scene.id
        repository.updateSceneFields(project.id, scene.id, mapOf("assetStatus" to AssetStatus.GENERATING.code))
        return try {
            if (scene.mediaTypeEnum == SceneMediaType.IMAGE) {
                val path = imageService.generateSceneImage(
                    context = context,
                    projectId = project.id,
                    sceneId = scene.id,
                    visualPrompt = scene.visualPrompt.ifBlank { scene.title },
                    aspectRatio = project.aspectRatioEnum
                )
                repository.updateSceneFields(
                    project.id,
                    scene.id,
                    mapOf(
                        "assetStatus" to AssetStatus.READY.code,
                        "localAssetPath" to path
                    )
                )
                true
            } else {
                when (
                    val res = videoService.generateMovingClipAsset(
                        context = context,
                        projectId = project.id,
                        sceneId = scene.id,
                        visualPrompt = scene.visualPrompt.ifBlank { scene.title },
                        aspectRatio = project.aspectRatioEnum,
                        durationSec = scene.durationSec,
                        settings = settingsState.value
                    )
                ) {
                    is VideoClipGenerationResult.Ready -> {
                        repository.updateSceneFields(
                            project.id,
                            scene.id,
                            mapOf(
                                "assetStatus" to AssetStatus.READY.code,
                                "localAssetPath" to res.localAssetPath
                            )
                        )
                        true
                    }
                    is VideoClipGenerationResult.RequiresExternalConfig -> {
                        repository.updateSceneFields(
                            project.id,
                            scene.id,
                            mapOf("assetStatus" to AssetStatus.REQUIRES_EXTERNAL_KEY.code)
                        )
                        _errorBanner.value = res.message
                        false
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scene visual generation failed", e)
            repository.updateSceneFields(
                project.id,
                scene.id,
                mapOf("assetStatus" to AssetStatus.FAILED.code)
            )
            _errorBanner.value = e.localizedMessage ?: "Visual generation failed."
            false
        } finally {
            _generatingSceneIds.value = _generatingSceneIds.value - scene.id
        }
    }

    fun toggleSceneMediaType(scene: VideoScene) {
        val nextType = if (scene.mediaTypeEnum == SceneMediaType.IMAGE) {
            SceneMediaType.VIDEO_CLIP
        } else {
            SceneMediaType.IMAGE
        }
        viewModelScope.launch {
            repository.updateSceneFields(
                projectId,
                scene.id,
                mapOf("mediaType" to nextType.code)
            )
        }
    }

    fun updateSceneContent(
        scene: VideoScene,
        narration: String,
        visualPrompt: String,
        durationSec: Long
    ) {
        viewModelScope.launch {
            repository.updateSceneFields(
                projectId,
                scene.id,
                mapOf(
                    "narrationText" to narration.trim().take(1500),
                    "visualPrompt" to visualPrompt.trim().take(1500),
                    "durationSec" to durationSec.coerceIn(2L, 30L)
                )
            ).onSuccess {
                _statusBanner.value = "Scene updated and saved."
            }.onFailure {
                _errorBanner.value = it.localizedMessage ?: "Failed to update scene."
            }
        }
    }

    fun moveScene(scenes: List<VideoScene>, index: Int, delta: Int) {
        val target = index + delta
        if (index !in scenes.indices || target !in scenes.indices) return
        val mutable = scenes.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        viewModelScope.launch {
            repository.reorderScenes(projectId, mutable)
        }
    }

    fun getVoiceOptions(project: VideoProject): List<VoiceOption> =
        voiceService.getVoicesForLanguage(project.languageEnum)

    fun previewVoice(project: VideoProject, sampleText: String) {
        voiceService.previewSpeech(
            text = sampleText,
            language = project.languageEnum,
            voiceId = project.voiceId,
            speed = project.voiceSpeed.toFloat(),
            volume = project.voiceVolume.toFloat()
        )
    }

    fun stopVoicePreview() {
        voiceService.stopPreview()
    }

    fun updateVoiceConfig(voiceId: String, speed: Double, volume: Double) {
        viewModelScope.launch {
            repository.updateProjectFields(
                projectId,
                mapOf(
                    "voiceId" to voiceId.take(120),
                    "voiceSpeed" to speed.coerceIn(0.5, 2.0),
                    "voiceVolume" to volume.coerceIn(0.0, 1.0)
                )
            )
        }
    }

    fun updateEditorSettings(
        subtitlesEnabled: Boolean,
        subtitleStyle: SubtitleStyle,
        transitionStyle: TransitionStyle,
        musicPreset: MusicPreset,
        musicVolume: Double
    ) {
        viewModelScope.launch {
            repository.updateProjectFields(
                projectId,
                mapOf(
                    "subtitlesEnabled" to subtitlesEnabled,
                    "subtitleStyle" to subtitleStyle.code,
                    "transitionStyle" to transitionStyle.code,
                    "musicPreset" to musicPreset.code,
                    "musicVolume" to musicVolume.coerceIn(0.0, 0.5)
                )
            )
        }
    }

    fun generateThumbnail(context: Context, project: VideoProject) {
        if (_isGeneratingThumbnail.value) return
        viewModelScope.launch {
            _isGeneratingThumbnail.value = true
            _errorBanner.value = null
            try {
                val path = imageService.generateThumbnail(
                    context = context,
                    projectId = project.id,
                    title = project.youtubeTitle.ifBlank { project.title },
                    topic = project.topic
                )
                repository.updateProjectFields(
                    project.id,
                    mapOf("thumbnailLocalPath" to path)
                )
                _statusBanner.value = "YouTube thumbnail generated!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail generation failed", e)
                _errorBanner.value = e.localizedMessage ?: "Thumbnail generation failed."
            } finally {
                _isGeneratingThumbnail.value = false
            }
        }
    }

    fun refreshYouTubePackage(project: VideoProject, scenes: List<VideoScene>) {
        viewModelScope.launch {
            _errorBanner.value = null
            try {
                val pkg = scriptService.regenerateYouTubePackage(
                    topic = project.topic,
                    scriptText = project.scriptText,
                    language = project.languageEnum,
                    aspectRatio = project.aspectRatioEnum,
                    scenes = scenes
                )
                repository.updateProjectFields(
                    project.id,
                    mapOf(
                        "youtubeTitle" to pkg.title.take(120),
                        "youtubeDescription" to pkg.description.take(5000),
                        "youtubeTags" to pkg.tags.take(20),
                        "youtubeHashtags" to pkg.hashtags.take(10),
                        "youtubeChapters" to pkg.chapters.take(2000)
                    )
                )
                _statusBanner.value = "YouTube SEO package refreshed!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "Failed to refresh YouTube package."
            }
        }
    }

    fun startMp4Render(
        context: Context,
        project: VideoProject,
        scenes: List<VideoScene>,
        useCloudRender: Boolean
    ) {
        if (_renderState.value is RenderActionState.Rendering) return
        viewModelScope.launch {
            _errorBanner.value = null
            _renderState.value = RenderActionState.Rendering(RenderProgress(0.02f, "Preparing render pipeline..."))
            try {
                val result = renderService.renderProjectToMp4(
                    context = context,
                    project = project,
                    scenes = scenes,
                    voiceService = voiceService,
                    settings = settingsState.value,
                    useCloudRender = useCloudRender,
                    onProgress = { progress ->
                        _renderState.value = RenderActionState.Rendering(progress)
                    }
                )
                repository.updateProjectFields(
                    project.id,
                    mapOf(
                        "status" to ProjectStatus.EXPORTED.code,
                        "exportedVideoPath" to result.filePath.take(500),
                        "exportedDurationSec" to result.durationSec,
                        "exportedFileSizeBytes" to result.fileSizeBytes
                    )
                )
                repository.recordExportHistory(
                    ExportHistoryItem(
                        userId = currentUserId,
                        projectId = project.id,
                        title = project.title,
                        language = project.language,
                        aspectRatio = project.aspectRatio,
                        durationSec = result.durationSec,
                        fileSizeBytes = result.fileSizeBytes,
                        localFilePath = result.filePath,
                        renderMode = result.renderMode.code,
                        sceneCount = scenes.size.toLong()
                    )
                )
                _renderState.value = RenderActionState.Completed(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 render failed", e)
                _renderState.value = RenderActionState.Error(
                    e.localizedMessage ?: "Failed to render MP4."
                )
            }
        }
    }

    fun saveMp4ToGallery(context: Context, path: String, title: String) {
        viewModelScope.launch {
            MediaExportHelper.saveVideoToDeviceGallery(context, path, title)
                .onSuccess { location ->
                    _statusBanner.value = "Saved MP4 to $location"
                }
                .onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "Failed to save MP4 to device gallery."
                }
        }
    }

    fun saveThumbnailToGallery(context: Context, path: String, title: String) {
        viewModelScope.launch {
            MediaExportHelper.saveThumbnailToGallery(context, path, title)
                .onSuccess { location ->
                    _statusBanner.value = "Saved thumbnail to $location"
                }
                .onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "Failed to save thumbnail."
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceService.stopPreview()
    }

    private companion object {
        const val TAG = "ProjectStudioVM"
    }
}
