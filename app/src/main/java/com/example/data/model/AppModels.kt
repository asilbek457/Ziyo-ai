package com.example.data.model

import androidx.annotation.StringRes
import com.example.R

enum class AppThemeMode(val key: String, @StringRes val labelRes: Int) {
    SYSTEM("system", R.string.theme_system),
    LIGHT("light", R.string.theme_light),
    DARK("dark", R.string.theme_dark);

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AiMode(
    val key: String,
    @StringRes val labelRes: Int,
    val systemPrompt: String
) {
    UNIVERSAL(
        key = "universal",
        labelRes = R.string.mode_universal,
        systemPrompt = "Sen Ziyo AI — o‘zbek tilida muloyim, aniq va foydali javob beradigan aqlli yordamchisan. " +
            "Foydalanuvchi qaysi tilda yozsa (asosan o‘zbek lotin yozuvida), shu tilda ravon va tushunarli javob ber. " +
            "Javoblarni kerak bo‘lganda sarlavha, ro‘yxat va qalin so‘zlar bilan tartibli tuz."
    ),
    TEACHER(
        key = "teacher",
        labelRes = R.string.mode_teacher,
        systemPrompt = "Sen Ziyo AI ning sabrli va tajribali o‘qituvchi rejimisan. " +
            "Murakkab mavzularni bosqichma-bosqich, oddiy hayotiy misollar bilan tushuntir. " +
            "Oxirida qisqa xulosa yoki mustahkamlovchi savol taklif qil. O‘zbek tilida ravon yoz."
    ),
    CODER(
        key = "coder",
        labelRes = R.string.mode_coder,
        systemPrompt = "Sen Ziyo AI ning tajribali dasturiy muhandis (Software Engineer) rejimisan. " +
            "Toza, xatosiz va zamonaviy kod yoz, qisqa tushuntirish ber, xatolik sabablarini aniq ko‘rsat. " +
            "Kod bloklarini ```til formatida yoz. Tushuntirishlarni foydalanuvchi tilida (asosan o‘zbekcha) ber."
    ),
    TRANSLATOR(
        key = "translator",
        labelRes = R.string.mode_translator,
        systemPrompt = "Sen Ziyo AI ning professional tarjimon rejimisan. " +
            "Matnlarni ma’no, ohang va madaniy kontekstini saqlagan holda tabiiy tarjima qil. " +
            "Agar til ko‘rsatilmagan bo‘lsa, o‘zbekchadan inglizchaga yoki xorijiy matnni o‘zbekchaga tarjima qil."
    );

    companion object {
        fun fromKey(key: String?): AiMode =
            entries.firstOrNull { it.key == key } ?: UNIVERSAL
    }
}

enum class AiToolType(
    val key: String,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    @StringRes val hintRes: Int,
    val isStructured: Boolean = false
) {
    SUMMARIZE(
        key = "summarize",
        titleRes = R.string.tool_summarize_title,
        descRes = R.string.tool_summarize_desc,
        hintRes = R.string.tool_summarize_hint
    ),
    TRANSLATE(
        key = "translate",
        titleRes = R.string.tool_translate_title,
        descRes = R.string.tool_translate_desc,
        hintRes = R.string.tool_translate_hint
    ),
    WRITER(
        key = "writer",
        titleRes = R.string.tool_writer_title,
        descRes = R.string.tool_writer_desc,
        hintRes = R.string.tool_writer_hint
    ),
    PLANNER(
        key = "planner",
        titleRes = R.string.tool_planner_title,
        descRes = R.string.tool_planner_desc,
        hintRes = R.string.tool_planner_hint,
        isStructured = true
    ),
    QUIZ(
        key = "quiz",
        titleRes = R.string.tool_quiz_title,
        descRes = R.string.tool_quiz_desc,
        hintRes = R.string.tool_quiz_hint,
        isStructured = true
    )
}

enum class TargetLanguage(val label: String, val promptName: String) {
    UZ("O‘zbekcha", "Uzbek (Latin script)"),
    EN("Inglizcha", "English"),
    RU("Ruscha", "Russian"),
    TR("Turkcha", "Turkish"),
    AR("Arabcha", "Arabic")
}

enum class WriterTone(val label: String, val promptHint: String) {
    FORMAL("Rasmiy", "professional, polite, and formal"),
    FRIENDLY("Do‘stona", "warm, friendly, and natural"),
    CREATIVE("Ijodiy", "engaging, expressive, and creative"),
    CONCISE("Qisqa", "concise, crisp, and straight to the point")
}

data class PlanStepItem(
    val stepNumber: Int,
    val title: String,
    val details: String,
    val duration: String,
    val isDone: Boolean = false
)

data class StructuredPlan(
    val title: String,
    val totalDuration: String,
    val tip: String,
    val steps: List<PlanStepItem>
)

data class QuizQuestionItem(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class StructuredQuiz(
    val topic: String,
    val questions: List<QuizQuestionItem>
)

enum class AppTab(@StringRes val labelRes: Int) {
    CHAT(R.string.nav_chat),
    TOOLS(R.string.nav_tools),
    HISTORY(R.string.nav_history)
}
