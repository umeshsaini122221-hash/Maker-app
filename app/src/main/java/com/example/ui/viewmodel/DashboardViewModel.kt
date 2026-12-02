package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ExportHistoryItem
import com.example.data.model.StudioLanguage
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoProject
import com.example.data.repository.StudioDataSource
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class DashboardViewModel(
    private val repository: StudioDataSource,
    private val currentUserId: String
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<VideoProject>>> =
        repository.observeProjects(currentUserId)
            .map<List<VideoProject>, UiState<List<VideoProject>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing projects", root)
                emit(UiState.Error(root.message ?: "Failed to load projects"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val historyState: StateFlow<UiState<List<ExportHistoryItem>>> =
        repository.observeHistory(currentUserId)
            .map<List<ExportHistoryItem>, UiState<List<ExportHistoryItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing history", root)
                emit(UiState.Error(root.message ?: "Failed to load video history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val settingsState: StateFlow<StudioSettings> =
        repository.observeSettings(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing settings", firestoreError ?: error)
                emit(StudioSettings(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = StudioSettings(userId = currentUserId)
            )

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun createNewProject(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        durationSec: Long,
        onCreated: (String) -> Unit
    ) {
        if (_isCreating.value) return
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) {
            _actionMessage.value = "Please enter a video topic to start."
            return
        }
        viewModelScope.launch {
            _isCreating.value = true
            val result = repository.createProjectFromTopic(
                topic = cleanTopic,
                language = language,
                aspectRatio = aspectRatio,
                targetDurationSec = durationSec
            )
            _isCreating.value = false
            result.onSuccess { newProjectId ->
                onCreated(newProjectId)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save new project."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onSuccess { _actionMessage.value = "Project deleted." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to delete project." }
        }
    }

    fun deleteHistoryItem(historyId: String) {
        viewModelScope.launch {
            repository.deleteHistoryItem(historyId)
                .onSuccess { _actionMessage.value = "History item removed." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to remove history item." }
        }
    }

    fun saveSettings(settings: StudioSettings) {
        viewModelScope.launch {
            repository.saveSettings(settings.copy(userId = currentUserId))
                .onSuccess { _actionMessage.value = "Studio settings saved." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Failed to save settings." }
        }
    }

    private companion object {
        const val TAG = "DashboardVM"
    }
}
