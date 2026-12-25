package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiMode
import com.example.data.model.PlanStepItem
import com.example.data.model.QuizQuestionItem
import com.example.data.model.StructuredPlan
import com.example.data.model.StructuredQuiz
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiAiService {

    private val chatModelsPrimary = mutableMapOf<AiMode, GenerativeModel>()
    private val chatModelsFallback = mutableMapOf<AiMode, GenerativeModel>()

    private fun buildTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun getPrimaryChatModel(mode: AiMode): GenerativeModel =
        chatModelsPrimary.getOrPut(mode) {
            buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, mode.systemPrompt)
        }

    private fun getFallbackChatModel(mode: AiMode): GenerativeModel =
        chatModelsFallback.getOrPut(mode) {
            buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, mode.systemPrompt)
        }

    private val planSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short Uzbek title for the action plan"),
            "totalDuration" to Schema.string(description = "Estimated total timeframe in Uzbek, e.g. '7 kun'"),
            "tip" to Schema.string(description = "One practical motivating tip in Uzbek"),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "stepNumber" to Schema.integer(description = "Sequential step number starting at 1"),
                        "title" to Schema.string(description = "Concise step title in Uzbek"),
                        "details" to Schema.string(description = "Actionable explanation in Uzbek (1-2 sentences)"),
                        "duration" to Schema.string(description = "Suggested duration in Uzbek, e.g. '45 daqiqa'")
                    )
                ),
                description = "5 to 8 ordered actionable steps"
            )
        )
    )

    private val primaryPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackPlanModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val quizSchema = Schema.obj(
        properties = mapOf(
            "topic" to Schema.string(description = "Quiz topic title in Uzbek"),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Clear multiple-choice question in Uzbek"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 concise answer options in Uzbek"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index of the correct option (0..3)"),
                        "explanation" to Schema.string(description = "Short helpful explanation in Uzbek")
                    )
                ),
                description = "Exactly 5 multiple-choice questions"
            )
        )
    )

    private val primaryQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quizSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val fallbackQuizModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quizSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatReply(
        mode: AiMode,
        history: List<Content>,
        userText: String,
        imageBitmap: Bitmap?,
        onDelta: (accumulatedText: String) -> Unit
    ): String {
        val primary = getPrimaryChatModel(mode)
        val fallback = getFallbackChatModel(mode)

        val userContent = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(userText)
        }

        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            val chat = model.startChat(history = history)
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun streamToolPrompt(
        prompt: String,
        mode: AiMode = AiMode.UNIVERSAL,
        onDelta: (accumulatedText: String) -> Unit
    ): String {
        val primary = getPrimaryChatModel(mode)
        val fallback = getFallbackChatModel(mode)
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateStructuredPlan(goal: String): StructuredPlan {
        val prompt = """
            Quyidagi maqsad uchun aniq, amaliy va bosqichma-bosqich reja tuzing (o'zbek lotin yozuvida):
            Maqsad: $goal
        """.trimIndent()

        val jsonString = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonString)
        val stepsArray = json.getJSONArray("steps")
        val steps = (0 until stepsArray.length()).map { idx ->
            val item = stepsArray.getJSONObject(idx)
            PlanStepItem(
                stepNumber = item.optInt("stepNumber", idx + 1),
                title = item.getString("title"),
                details = item.getString("details"),
                duration = item.optString("duration", "")
            )
        }
        return StructuredPlan(
            title = json.getString("title"),
            totalDuration = json.optString("totalDuration", ""),
            tip = json.optString("tip", ""),
            steps = steps
        )
    }

    suspend fun generateStructuredQuiz(topic: String): StructuredQuiz {
        val prompt = """
            Quyidagi mavzuda qiziqarli, aniq va tushunarli 5 ta test savolidan iborat viktorina tuzing (o'zbek lotin yozuvida).
            Har bir savolda aynan 4 ta javob varianti bo'lsin.
            Mavzu: $topic
        """.trimIndent()

        val jsonString = runWithFallback(primaryQuizModel, fallbackQuizModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonString)
        val questionsArray = json.getJSONArray("questions")
        val questions = (0 until questionsArray.length()).map { idx ->
            val item = questionsArray.getJSONObject(idx)
            val optsArr = item.getJSONArray("options")
            val options = (0 until optsArr.length()).map { optsArr.getString(it) }
            val safeCorrect = item.optInt("correctIndex", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0))
            QuizQuestionItem(
                question = item.getString("question"),
                options = options,
                correctIndex = safeCorrect,
                explanation = item.optString("explanation", "")
            )
        }
        return StructuredQuiz(
            topic = json.getString("topic"),
            questions = questions
        )
    }
}
