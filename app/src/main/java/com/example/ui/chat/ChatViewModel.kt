package com.example.ui.chat

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAiService
import com.example.data.model.AiMode
import com.example.data.model.ChatMessage
import com.example.data.repository.ZiyoRepository
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"

data class ChatUiState(
    val activeSessionId: String? = null,
    val sessionTitle: String = "",
    val mode: AiMode = AiMode.UNIVERSAL,
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val pendingImageUri: String? = null,
    val isLoading: Boolean = false,
    val isStreaming: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val isPreparingImage: Boolean = false
)

class ChatViewModel(
    private val userId: String,
    private val repository: ZiyoRepository,
    private val aiService: GeminiAiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChatUiState(mode = repository.defaultAiMode.value)
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var messagesJob: Job? = null
    private var generationJob: Job? = null
    private var pendingBitmapCache: Bitmap? = null

    fun onInputChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun onModeSelected(mode: AiMode) {
        _uiState.update { it.copy(mode = mode) }
        val sessionId = _uiState.value.activeSessionId
        if (!sessionId.isNullOrBlank()) {
            viewModelScope.launch { repository.updateSessionMode(sessionId, mode) }
        }
    }

    fun startNewChat() {
        generationJob?.cancel()
        messagesJob?.cancel()
        pendingBitmapCache = null
        _uiState.value = ChatUiState(mode = repository.defaultAiMode.value)
    }

    fun openSession(sessionId: String) {
        if (sessionId.isBlank() || _uiState.value.activeSessionId == sessionId) return
        generationJob?.cancel()
        messagesJob?.cancel()
        pendingBitmapCache = null

        viewModelScope.launch {
            val session = repository.getSessionById(sessionId).getOrNull() ?: return@launch
            _uiState.update {
                it.copy(
                    activeSessionId = sessionId,
                    sessionTitle = session.title,
                    mode = AiMode.fromKey(session.modeKey),
                    isLoading = false,
                    isStreaming = false,
                    streamingText = "",
                    errorMessage = null,
                    pendingImageUri = null
                )
            }
            observeSessionMessages(sessionId)
        }
    }

    private fun observeSessionMessages(sessionId: String) {
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            repository.observeMessages(userId, sessionId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    _uiState.update {
                        it.copy(errorMessage = root.message ?: "Xabarlarni yuklashda xatolik yuz berdi.")
                    }
                }
                .collect { list ->
                    _uiState.update { it.copy(messages = list) }
                }
        }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingImage = true, errorMessage = null) }
            val result = repository.loadAndCacheImage(uri)
            if (result != null) {
                pendingBitmapCache = result.first
                _uiState.update {
                    it.copy(
                        pendingImageUri = result.second,
                        isPreparingImage = false
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isPreparingImage = false,
                        errorMessage = "Rasmni o‘qib bo‘lmadi. Boshqa rasm tanlang."
                    )
                }
            }
        }
    }

    fun removeAttachedImage() {
        pendingBitmapCache = null
        _uiState.update { it.copy(pendingImageUri = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun stopGeneration() {
        val partial = _uiState.value.streamingText.trim()
        val sessionId = _uiState.value.activeSessionId
        val mode = _uiState.value.mode
        val title = _uiState.value.sessionTitle
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isLoading = false, isStreaming = false, streamingText = "") }

        if (!sessionId.isNullOrBlank() && partial.isNotEmpty()) {
            viewModelScope.launch {
                repository.addMessage(sessionId, "model", partial)
                repository.updateSessionSummary(sessionId, title, mode, partial)
            }
        }
    }

    fun sendQuickStarter(prompt: String) {
        sendMessage(promptOverride = prompt)
    }

    fun openPromptInChat(prompt: String, initialResponse: String? = null) {
        startNewChat()
        if (initialResponse.isNullOrBlank()) {
            sendMessage(promptOverride = prompt)
            return
        }
        viewModelScope.launch {
            val mode = repository.defaultAiMode.value
            val title = buildSessionTitle(prompt)
            val createdResult = repository.createSession(title, mode)
            val sessionId = createdResult.getOrElse { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Suhbat yaratib bo‘lmadi.")
                }
                return@launch
            }
            repository.addMessage(sessionId, "user", prompt)
            repository.addMessage(sessionId, "model", initialResponse)
            repository.updateSessionSummary(sessionId, title, mode, initialResponse)
            _uiState.update {
                it.copy(
                    activeSessionId = sessionId,
                    sessionTitle = title,
                    mode = mode
                )
            }
            observeSessionMessages(sessionId)
        }
    }

    fun sendMessage(promptOverride: String? = null) {
        val state = _uiState.value
        if (state.isLoading || state.isStreaming) return

        val rawInput = (promptOverride ?: state.inputText).trim()
        val attachedUri = if (promptOverride == null) state.pendingImageUri else null
        val attachedBitmap = if (promptOverride == null) pendingBitmapCache else null

        if (rawInput.isEmpty() && attachedUri == null) return

        val effectiveText = rawInput.ifEmpty {
            "Ushbu rasmni batafsil tahlil qilib, o‘zbek tilida tushuntirib bering."
        }

        if (promptOverride == null) {
            pendingBitmapCache = null
            _uiState.update { it.copy(inputText = "", pendingImageUri = null, errorMessage = null) }
        } else {
            _uiState.update { it.copy(errorMessage = null) }
        }

        generationJob = viewModelScope.launch {
            val mode = _uiState.value.mode
            val sessionId = _uiState.value.activeSessionId ?: run {
                val title = buildSessionTitle(effectiveText)
                val created = repository.createSession(title, mode)
                val newId = created.getOrElse { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Suhbatni saqlab bo‘lmadi.")
                    }
                    return@launch
                }
                _uiState.update { it.copy(activeSessionId = newId, sessionTitle = title) }
                observeSessionMessages(newId)
                newId
            }

            val priorMessages = repository.getMessagesOnce(sessionId)
                .getOrDefault(emptyList())
                .filter { !it.hasError && it.text.isNotBlank() }
                .takeLast(20)
                .map { msg -> content(msg.role) { text(msg.text) } }

            val currentTitle = _uiState.value.sessionTitle.ifBlank { buildSessionTitle(effectiveText) }
            repository.addMessage(
                sessionId = sessionId,
                role = "user",
                text = effectiveText,
                localImageUri = attachedUri
            )
            repository.updateSessionSummary(sessionId, currentTitle, mode, effectiveText)

            _uiState.update { it.copy(isLoading = true, isStreaming = false, streamingText = "") }

            try {
                val bitmapToSend = attachedBitmap ?: attachedUri?.let {
                    repository.loadBitmapFromCachedUri(it)
                }

                val fullReply = aiService.streamChatReply(
                    mode = mode,
                    history = priorMessages,
                    userText = effectiveText,
                    imageBitmap = bitmapToSend,
                    onDelta = { accumulated ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isStreaming = true,
                                streamingText = accumulated
                            )
                        }
                    }
                )

                _uiState.update {
                    it.copy(isLoading = false, isStreaming = false, streamingText = "")
                }

                if (fullReply.isNotBlank()) {
                    repository.addMessage(sessionId, "model", fullReply)
                    repository.updateSessionSummary(sessionId, currentTitle, mode, fullReply)
                } else {
                    val emptyMsg = "Javob bo‘sh qaytdi. Iltimos, qayta urinib ko‘ring."
                    repository.addMessage(sessionId, "model", emptyMsg, hasError = true)
                    _uiState.update { it.copy(errorMessage = emptyMsg) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat response timed out", e)
                val timeoutMsg = "Javob kutish vaqti tugadi. Internetni tekshirib qayta urining."
                repository.addMessage(sessionId, "model", timeoutMsg, hasError = true)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = false,
                        streamingText = "",
                        errorMessage = timeoutMsg
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                val errText = e.localizedMessage ?: "Xatolik yuz berdi. Qayta urinib ko‘ring."
                repository.addMessage(sessionId, "model", errText, hasError = true)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isStreaming = false,
                        streamingText = "",
                        errorMessage = errText
                    )
                }
            }
        }
    }

    fun retryLastUserMessage(errorMessageId: String) {
        val state = _uiState.value
        val sessionId = state.activeSessionId ?: return
        val errorIdx = state.messages.indexOfFirst { it.id == errorMessageId }
        val lastUser = state.messages
            .take(if (errorIdx >= 0) errorIdx else state.messages.size)
            .lastOrNull { it.role == "user" }
            ?: return

        viewModelScope.launch {
            repository.deleteMessage(sessionId, errorMessageId)
            sendMessage(promptOverride = lastUser.text)
        }
    }

    private fun buildSessionTitle(text: String): String =
        text.replace("\n", " ").trim().take(42).let {
            if (text.length > 42) "$it…" else it
        }

    class Factory(
        private val userId: String,
        private val repository: ZiyoRepository,
        private val aiService: GeminiAiService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ChatViewModel(userId, repository, aiService) as T
    }
}
