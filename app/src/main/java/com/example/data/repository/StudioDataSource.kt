package com.example.data.repository

import com.example.data.model.DirectorPlanResult
import com.example.data.model.ExportHistoryItem
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import kotlinx.coroutines.flow.Flow

interface StudioDataSource {
    fun observeProjects(userId: String): Flow<List<VideoProject>>
    fun observeProject(userId: String, projectId: String): Flow<VideoProject?>
    fun observeScenes(userId: String, projectId: String): Flow<List<VideoScene>>
    fun observeHistory(userId: String): Flow<List<ExportHistoryItem>>
    fun observeSettings(userId: String): Flow<StudioSettings>

    suspend fun createProjectFromTopic(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Long
    ): Result<String>

    suspend fun saveDirectorPlan(
        projectId: String,
        plan: DirectorPlanResult
    ): Result<Unit>

    suspend fun updateProjectFields(
        projectId: String,
        fields: Map<String, Any?>
    ): Result<Unit>

    suspend fun updateSceneFields(
        projectId: String,
        sceneId: String,
        fields: Map<String, Any?>
    ): Result<Unit>

    suspend fun reorderScenes(
        projectId: String,
        orderedScenes: List<VideoScene>
    ): Result<Unit>

    suspend fun deleteProject(projectId: String): Result<Unit>
    suspend fun recordExportHistory(item: ExportHistoryItem): Result<Unit>
    suspend fun deleteHistoryItem(historyId: String): Result<Unit>
    suspend fun saveSettings(settings: StudioSettings): Result<Unit>
}
