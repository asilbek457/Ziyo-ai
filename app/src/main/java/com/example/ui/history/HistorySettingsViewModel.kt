package com.example.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AiMode
import com.example.data.model.AppThemeMode
import com.example.data.model.ChatSession
import com.example.data.repository.ZiyoRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HistoryUiState {
    data object Loading : HistoryUiState
    data class Success(val sessions: List<ChatSession>) : HistoryUiState
    data class Error(val message: String) : HistoryUiState
}

class HistorySettingsViewModel(
    private val userId: String,
    private val repository: ZiyoRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val historyState: StateFlow<HistoryUiState> = combine(
        repository.observeSessions(userId)
            .map<List<ChatSession>, HistoryUiState> { HistoryUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(HistoryUiState.Error(root.message ?: "Tarixni yuklashda xatolik yuz berdi."))
            },
        _searchQuery
    ) { state, query ->
        if (state is HistoryUiState.Success && query.isNotBlank()) {
            val q = query.trim().lowercase()
            HistoryUiState.Success(
                state.sessions.filter {
                    it.title.lowercase().contains(q) ||
                        it.lastMessagePreview.lowercase().contains(q)
                }
            )
        } else {
            state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState.Loading
    )

    val themeMode: StateFlow<AppThemeMode> = repository.themeMode
    val defaultAiMode: StateFlow<AiMode> = repository.defaultAiMode

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun setThemeMode(mode: AppThemeMode) {
        repository.setThemeMode(mode)
    }

    fun setDefaultAiMode(mode: AiMode) {
        repository.setDefaultAiMode(mode)
    }

    fun dismissActionError() {
        _actionError.value = null
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId).onFailure { err ->
                _actionError.value = err.localizedMessage ?: "Suhbatni o‘chirib bo‘lmadi."
            }
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch {
            repository.clearAllSessions().onFailure { err ->
                _actionError.value = err.localizedMessage ?: "Tarixni tozalab bo‘lmadi."
            }
        }
    }

    class Factory(
        private val userId: String,
        private val repository: ZiyoRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HistorySettingsViewModel(userId, repository) as T
    }
}
