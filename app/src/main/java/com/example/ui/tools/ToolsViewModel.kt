package com.example.ui.tools

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiAiService
import com.example.data.model.AiMode
import com.example.data.model.AiToolType
import com.example.data.model.StructuredPlan
import com.example.data.model.StructuredQuiz
import com.example.data.model.TargetLanguage
import com.example.data.model.ToolResult
import com.example.data.model.WriterTone
import com.example.data.repository.ZiyoRepository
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

private const val TAG = "ToolsViewModel"

sealed interface ToolRunState {
    data object Idle : ToolRunState
    data object Loading : ToolRunState
    data class StreamingText(val text: String) : ToolRunState
    data class SuccessText(val text: String) : ToolRunState
    data class SuccessPlan(val plan: StructuredPlan) : ToolRunState
    data class SuccessQuiz(
        val quiz: StructuredQuiz,
        val selectedAnswers: Map<Int, Int> = emptyMap()
    ) : ToolRunState
    data class Error(val message: String) : ToolRunState
}

data class ToolsUiState(
    val activeTool: AiToolType? = null,
    val inputText: String = "",
    val targetLanguage: TargetLanguage = TargetLanguage.EN,
    val writerTone: WriterTone = WriterTone.FORMAL,
    val runState: ToolRunState = ToolRunState.Idle,
    val recentResults: List<ToolResult> = emptyList()
)

class ToolsViewModel(
    private val userId: String,
    private val repository: ZiyoRepository,
    private val aiService: GeminiAiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private var runJob: Job? = null
    private var historyJob: Job? = null

    fun selectTool(tool: AiToolType) {
        runJob?.cancel()
        historyJob?.cancel()
        _uiState.value = ToolsUiState(activeTool = tool)
        historyJob = viewModelScope.launch {
            repository.observeToolResults(userId, tool.key)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { list ->
                    _uiState.update { it.copy(recentResults = list) }
                }
        }
    }

    fun closeTool() {
        runJob?.cancel()
        historyJob?.cancel()
        _uiState.update { it.copy(activeTool = null, runState = ToolRunState.Idle, inputText = "") }
    }

    fun onInputChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun onTargetLanguageChanged(language: TargetLanguage) {
        _uiState.update { it.copy(targetLanguage = language) }
    }

    fun onWriterToneChanged(tone: WriterTone) {
        _uiState.update { it.copy(writerTone = tone) }
    }

    fun togglePlanStep(stepIndex: Int) {
        val current = _uiState.value.runState
        if (current is ToolRunState.SuccessPlan) {
            val updatedSteps = current.plan.steps.mapIndexed { idx, item ->
                if (idx == stepIndex) item.copy(isDone = !item.isDone) else item
            }
            _uiState.update { it.copy(runState = current.copy(plan = current.plan.copy(steps = updatedSteps))) }
        }
    }

    fun selectQuizAnswer(questionIndex: Int, optionIndex: Int) {
        val current = _uiState.value.runState
        if (current is ToolRunState.SuccessQuiz && !current.selectedAnswers.containsKey(questionIndex)) {
            val updated = current.selectedAnswers.toMutableMap().apply {
                put(questionIndex, optionIndex)
            }
            _uiState.update { it.copy(runState = current.copy(selectedAnswers = updated)) }
        }
    }

    fun restartQuiz() {
        val current = _uiState.value.runState
        if (current is ToolRunState.SuccessQuiz) {
            _uiState.update { it.copy(runState = current.copy(selectedAnswers = emptyMap())) }
        }
    }

    fun loadRecentResult(item: ToolResult) {
        _uiState.update {
            it.copy(
                inputText = item.inputPreview,
                runState = ToolRunState.SuccessText(item.outputText)
            )
        }
    }

    fun clearRecentResults() {
        val tool = _uiState.value.activeTool ?: return
        viewModelScope.launch { repository.clearToolResults(tool.key) }
    }

    fun runActiveTool() {
        val state = _uiState.value
        val tool = state.activeTool ?: return
        val input = state.inputText.trim()
        if (input.isEmpty()) return

        runJob?.cancel()
        runJob = viewModelScope.launch {
            _uiState.update { it.copy(runState = ToolRunState.Loading) }
            try {
                when (tool) {
                    AiToolType.SUMMARIZE -> {
                        val prompt = """
                            Quyidagi matnni o'zbek tilida qisqa, tushunarli va tartibli qisqartiring.
                            Avval 1-2 gaplik asosiy xulosa bering, so'ngra 3-5 ta muhim nuqtani ro'yxat qilib yozing.

                            Matn:
                            $input
                        """.trimIndent()
                        executeTextTool(tool, input, prompt, AiMode.UNIVERSAL)
                    }

                    AiToolType.TRANSLATE -> {
                        val prompt = """
                            Quyidagi matnni ${state.targetLanguage.promptName} tiliga tabiiy, ma'no va ohangini saqlagan holda tarjima qiling.
                            Faqat sifatli tarjima natijasini (zarur bo'lsa qisqa izoh bilan) bering.

                            Matn:
                            $input
                        """.trimIndent()
                        executeTextTool(tool, input, prompt, AiMode.TRANSLATOR)
                    }

                    AiToolType.WRITER -> {
                        val prompt = """
                            Quyidagi mavzu asosida o'zbek tilida ${state.writerTone.promptHint} uslubda mukammal matn yozib bering.

                            Talab / mavzu:
                            $input
                        """.trimIndent()
                        executeTextTool(tool, input, prompt, AiMode.UNIVERSAL)
                    }

                    AiToolType.PLANNER -> {
                        val plan = aiService.generateStructuredPlan(input)
                        _uiState.update { it.copy(runState = ToolRunState.SuccessPlan(plan)) }
                    }

                    AiToolType.QUIZ -> {
                        val quiz = aiService.generateStructuredQuiz(input)
                        _uiState.update { it.copy(runState = ToolRunState.SuccessQuiz(quiz)) }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI tool timed out", e)
                _uiState.update {
                    it.copy(runState = ToolRunState.Error("Javob kutish vaqti tugadi. Qayta urining."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI tool failed for ${tool.key}", e)
                _uiState.update {
                    it.copy(
                        runState = ToolRunState.Error(
                            e.localizedMessage ?: "Xatolik yuz berdi. Qayta urinib ko‘ring."
                        )
                    )
                }
            }
        }
    }

    private suspend fun executeTextTool(
        tool: AiToolType,
        input: String,
        prompt: String,
        mode: AiMode
    ) {
        val result = aiService.streamToolPrompt(
            prompt = prompt,
            mode = mode,
            onDelta = { accumulated ->
                _uiState.update { it.copy(runState = ToolRunState.StreamingText(accumulated)) }
            }
        )
        if (result.isNotBlank()) {
            _uiState.update { it.copy(runState = ToolRunState.SuccessText(result)) }
            repository.saveToolResult(tool.key, input, result)
        } else {
            _uiState.update {
                it.copy(runState = ToolRunState.Error("Javob bo‘sh qaytdi. Qayta urinib ko‘ring."))
            }
        }
    }

    class Factory(
        private val userId: String,
        private val repository: ZiyoRepository,
        private val aiService: GeminiAiService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ToolsViewModel(userId, repository, aiService) as T
    }
}
