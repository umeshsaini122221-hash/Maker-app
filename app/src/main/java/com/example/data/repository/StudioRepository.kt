package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.DirectorPlanResult
import com.example.data.model.ExportHistoryItem
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import com.example.data.model.YouTubePackagePlan
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : StudioDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    override fun observeProjects(userId: String): Flow<List<VideoProject>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeProject(userId: String, projectId: String): Flow<VideoProject?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/projects/$projectId"
        emitAll(
            db.collection("users").document(uid).collection("projects").document(projectId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        VideoProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override fun observeScenes(userId: String, projectId: String): Flow<List<VideoScene>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/projects/$projectId/scenes"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .document(projectId).collection("scenes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VideoScene::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeHistory(userId: String): Flow<List<ExportHistoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/history"
        emitAll(
            db.collection("users").document(uid).collection("history")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExportHistoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeSettings(userId: String): Flow<StudioSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/settings/preferences"
        emitAll(
            db.collection("users").document(uid).collection("settings").document("preferences")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StudioSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: StudioSettings(userId = uid)
                    } else {
                        StudioSettings(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun createProjectFromTopic(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Long
    ): Result<String> {
        var path = "users/unknown/projects"
        return try {
            val uid = requireUserId()
            val trimmedTopic = topic.trim().take(500)
            require(trimmedTopic.isNotEmpty()) { "Topic cannot be empty." }
            val clampedDuration = targetDurationSec.coerceIn(15L, 300L)
            val initialTitle = trimmedTopic.take(80)

            val docRef = db.collection("users").document(uid).collection("projects").document()
            path = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to initialTitle,
                "topic" to trimmedTopic,
                "language" to language.code,
                "aspectRatio" to aspectRatio.code,
                "targetDurationSec" to clampedDuration,
                "status" to ProjectStatus.DRAFT.code,
                "voiceSpeed" to 1.0,
                "voiceVolume" to 0.95,
                "subtitlesEnabled" to true,
                "subtitleStyle" to "BOLD_NEON",
                "transitionStyle" to "FADE",
                "musicPreset" to "CINEMATIC_PULSE",
                "musicVolume" to 0.18,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveDirectorPlan(
        projectId: String,
        plan: DirectorPlanResult
    ): Result<Unit> {
        var path = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = projectRef.path

            // Fetch existing scenes to remove old ones atomically in the batch
            val existingScenes = projectRef.collection("scenes").get().await()
            val batch = db.batch()
            for (doc in existingScenes.documents) {
                batch.delete(doc.reference)
            }

            val chapters = buildChaptersString(plan.plannedScenes.map { it.title to it.durationSec })
            val projectUpdates = mapOf(
                "title" to plan.projectTitle.trim().take(140).ifBlank { "Untitled Video" },
                "status" to ProjectStatus.PLANNED.code,
                "researchSummary" to plan.researchSummary.trim().take(2000),
                "scriptText" to plan.fullScript.trim().take(8000),
                "youtubeTitle" to plan.youtubePackage.title.trim().take(120),
                "youtubeDescription" to plan.youtubePackage.description.trim().take(5000),
                "youtubeTags" to plan.youtubePackage.tags.take(20).map { it.take(40) },
                "youtubeHashtags" to plan.youtubePackage.hashtags.take(10).map { it.take(40) },
                "youtubeChapters" to chapters.take(2000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(projectRef, projectUpdates)

            plan.plannedScenes.take(50).forEachIndexed { index, spec ->
                val sceneRef = projectRef.collection("scenes").document()
                val scenePayload = mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "orderIndex" to index.toLong(),
                    "title" to spec.title.trim().take(140).ifBlank { "Scene ${index + 1}" },
                    "narrationText" to spec.narrationText.trim().take(1500),
                    "visualPrompt" to spec.visualPrompt.trim().take(1500),
                    "mediaType" to spec.mediaType.code,
                    "aiReason" to spec.aiReason.trim().take(400),
                    "durationSec" to spec.durationSec.coerceIn(2L, 30L),
                    "assetStatus" to "PENDING",
                    "localAssetPath" to "",
                    "localAudioPath" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(sceneRef, scenePayload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateProjectFields(
        projectId: String,
        fields: Map<String, Any?>
    ): Result<Unit> {
        var path = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = projectRef.path
            val sanitized = fields.filterValues { it != null }.toMutableMap()
            sanitized["updatedAt"] = FieldValue.serverTimestamp()
            projectRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun updateSceneFields(
        projectId: String,
        sceneId: String,
        fields: Map<String, Any?>
    ): Result<Unit> {
        var path = "users/unknown/projects/$projectId/scenes/$sceneId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank() && sceneId.isNotBlank())
            val sceneRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("scenes").document(sceneId)
            path = sceneRef.path
            val sanitized = fields.filterValues { it != null }.toMutableMap()
            sanitized["updatedAt"] = FieldValue.serverTimestamp()
            sceneRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun reorderScenes(
        projectId: String,
        orderedScenes: List<VideoScene>
    ): Result<Unit> {
        var path = "users/unknown/projects/$projectId/scenes"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = "${projectRef.path}/scenes"
            val batch = db.batch()
            orderedScenes.forEachIndexed { index, scene ->
                val sceneRef = projectRef.collection("scenes").document(scene.id)
                batch.update(
                    sceneRef,
                    mapOf(
                        "orderIndex" to index.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val chapters = buildChaptersString(orderedScenes.map { it.title to it.durationSec })
            batch.update(
                projectRef,
                mapOf(
                    "youtubeChapters" to chapters.take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            val projectRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = projectRef.path
            val scenes = projectRef.collection("scenes").get().await()
            val batch = db.batch()
            scenes.documents.forEach { batch.delete(it.reference) }
            batch.delete(projectRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordExportHistory(item: ExportHistoryItem): Result<Unit> {
        var path = "users/unknown/history"
        return try {
            val uid = requireUserId()
            val histRef = db.collection("users").document(uid).collection("history").document()
            path = histRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to item.projectId,
                "title" to item.title.trim().take(140).ifBlank { "Exported Video" },
                "language" to item.language,
                "aspectRatio" to item.aspectRatio,
                "durationSec" to item.durationSec.coerceIn(1L, 600L),
                "fileSizeBytes" to item.fileSizeBytes.coerceIn(0L, 500_000_000L),
                "localFilePath" to item.localFilePath.take(500),
                "renderMode" to item.renderMode,
                "sceneCount" to item.sceneCount.coerceIn(1L, 50L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            histRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteHistoryItem(historyId: String): Result<Unit> {
        var path = "users/unknown/history/$historyId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("history").document(historyId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun saveSettings(settings: StudioSettings): Result<Unit> {
        var path = "users/unknown/settings/preferences"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("settings").document("preferences")
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "defaultLanguage" to settings.defaultLanguage,
                    "defaultAspectRatio" to settings.defaultAspectRatio,
                    "defaultDurationSec" to settings.defaultDurationSec.coerceIn(15L, 300L),
                    "externalVideoEndpoint" to settings.externalVideoEndpoint.trim().take(300),
                    "externalVoiceEndpoint" to settings.externalVoiceEndpoint.trim().take(300),
                    "cloudRenderEndpoint" to settings.cloudRenderEndpoint.trim().take(300),
                    "preferredVoiceMode" to settings.preferredVoiceMode,
                    "preferredVideoMode" to settings.preferredVideoMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "defaultLanguage" to settings.defaultLanguage,
                    "defaultAspectRatio" to settings.defaultAspectRatio,
                    "defaultDurationSec" to settings.defaultDurationSec.coerceIn(15L, 300L),
                    "externalVideoEndpoint" to settings.externalVideoEndpoint.trim().take(300),
                    "externalVoiceEndpoint" to settings.externalVoiceEndpoint.trim().take(300),
                    "cloudRenderEndpoint" to settings.cloudRenderEndpoint.trim().take(300),
                    "preferredVoiceMode" to settings.preferredVoiceMode,
                    "preferredVideoMode" to settings.preferredVideoMode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun buildChaptersString(scenes: List<Pair<String, Long>>): String {
        var elapsedSec = 0L
        return scenes.joinToString("\n") { (title, duration) ->
            val mins = elapsedSec / 60
            val secs = elapsedSec % 60
            val line = String.format("%02d:%02d %s", mins, secs, title)
            elapsedSec += duration.coerceAtLeast(1L)
            line
        }
    }
}
