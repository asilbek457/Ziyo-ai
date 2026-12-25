package com.example.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AiToolType
import com.example.data.model.StructuredPlan
import com.example.data.model.StructuredQuiz
import com.example.data.model.TargetLanguage
import com.example.data.model.ToolResult
import com.example.data.model.WriterTone
import com.example.ui.components.MarkdownText
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.BrandGoldGlow
import com.example.ui.theme.BrandNavyDeep
import com.example.ui.theme.BrandTealGlow
import com.example.ui.theme.SuccessGreenLight

@Composable
fun ToolsScreen(
    uiState: ToolsUiState,
    onSelectTool: (AiToolType) -> Unit,
    onCloseTool: () -> Unit,
    onInputChanged: (String) -> Unit,
    onTargetLanguageChanged: (TargetLanguage) -> Unit,
    onWriterToneChanged: (WriterTone) -> Unit,
    onRunTool: () -> Unit,
    onTogglePlanStep: (Int) -> Unit,
    onSelectQuizAnswer: (Int, Int) -> Unit,
    onRestartQuiz: () -> Unit,
    onLoadRecentResult: (ToolResult) -> Unit,
    onClearRecentResults: () -> Unit,
    onContinueInChat: (prompt: String, answer: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTool = uiState.activeTool
    if (activeTool != null) {
        BackHandler { onCloseTool() }
        ToolWorkspaceScreen(
            tool = activeTool,
            uiState = uiState,
            onBack = onCloseTool,
            onInputChanged = onInputChanged,
            onTargetLanguageChanged = onTargetLanguageChanged,
            onWriterToneChanged = onWriterToneChanged,
            onRunTool = onRunTool,
            onTogglePlanStep = onTogglePlanStep,
            onSelectQuizAnswer = onSelectQuizAnswer,
            onRestartQuiz = onRestartQuiz,
            onLoadRecentResult = onLoadRecentResult,
            onClearRecentResults = onClearRecentResults,
            onContinueInChat = onContinueInChat,
            modifier = modifier
        )
    } else {
        ToolsHubScreen(
            onSelectTool = onSelectTool,
            modifier = modifier
        )
    }
}

@Composable
private fun ToolsHubScreen(
    onSelectTool: (AiToolType) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewBanner = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_tools_banner)
    } else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = stringResource(R.string.tools_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.tools_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.5f)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_tools_banner,
                        contentDescription = "AI asboblar bezagi",
                        placeholder = previewBanner,
                        error = previewBanner,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        BrandNavyDeep.copy(alpha = 0.82f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tools_banner_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.tools_banner_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            items(AiToolType.entries) { tool ->
                val accent = toolAccentColor(tool)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelectTool(tool) }
                        .testTag("tool_card_${tool.key}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = toolIcon(tool),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(tool.titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(tool.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolWorkspaceScreen(
    tool: AiToolType,
    uiState: ToolsUiState,
    onBack: () -> Unit,
    onInputChanged: (String) -> Unit,
    onTargetLanguageChanged: (TargetLanguage) -> Unit,
    onWriterToneChanged: (WriterTone) -> Unit,
    onRunTool: () -> Unit,
    onTogglePlanStep: (Int) -> Unit,
    onSelectQuizAnswer: (Int, Int) -> Unit,
    onRestartQuiz: () -> Unit,
    onLoadRecentResult: (ToolResult) -> Unit,
    onClearRecentResults: () -> Unit,
    onContinueInChat: (prompt: String, answer: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isBusy = uiState.runState is ToolRunState.Loading || uiState.runState is ToolRunState.StreamingText

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("tool_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.tools_back)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = stringResource(tool.titleRes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(tool.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (tool == AiToolType.TRANSLATE) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TargetLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.targetLanguage == lang,
                                onClick = { onTargetLanguageChanged(lang) },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                }
            }

            if (tool == AiToolType.WRITER) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WriterTone.entries.forEach { tone ->
                            FilterChip(
                                selected = uiState.writerTone == tone,
                                onClick = { onWriterToneChanged(tone) },
                                label = { Text(tone.label) }
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onInputChanged,
                    placeholder = { Text(stringResource(tool.hintRes)) },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_input_field")
                )
            }

            item {
                Button(
                    onClick = onRunTool,
                    enabled = uiState.inputText.isNotBlank() && !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("tool_run_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Tayyorlanmoqda…")
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.tools_run))
                    }
                }
            }

            when (val runState = uiState.runState) {
                is ToolRunState.Idle -> Unit

                is ToolRunState.Loading -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = stringResource(R.string.chat_thinking),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is ToolRunState.StreamingText -> {
                    item {
                        TextResultCard(
                            text = runState.text,
                            isStreaming = true,
                            onCopy = {},
                            onContinueInChat = {}
                        )
                    }
                }

                is ToolRunState.SuccessText -> {
                    item {
                        TextResultCard(
                            text = runState.text,
                            isStreaming = false,
                            onCopy = { copyTextToClipboard(context, runState.text) },
                            onContinueInChat = { onContinueInChat(uiState.inputText.trim(), runState.text) }
                        )
                    }
                }

                is ToolRunState.SuccessPlan -> {
                    item {
                        PlanResultCard(
                            plan = runState.plan,
                            onToggleStep = onTogglePlanStep
                        )
                    }
                }

                is ToolRunState.SuccessQuiz -> {
                    item {
                        QuizResultCard(
                            quiz = runState.quiz,
                            selectedAnswers = runState.selectedAnswers,
                            onSelectAnswer = onSelectQuizAnswer,
                            onRestart = onRestartQuiz
                        )
                    }
                }

                is ToolRunState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = runState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(onClick = onRunTool) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.chat_retry))
                                }
                            }
                        }
                    }
                }
            }

            if (!tool.isStructured && uiState.recentResults.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.tools_recent),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onClearRecentResults) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tools_clear))
                        }
                    }
                }

                items(uiState.recentResults, key = { it.id }) { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onLoadRecentResult(item) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.inputPreview,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.outputText.replace("\n", " "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextResultCard(
    text: String,
    isStreaming: Boolean,
    onCopy: () -> Unit,
    onContinueInChat: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tools_result),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (!isStreaming) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.chat_copy),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            MarkdownText(markdown = text)
            if (!isStreaming) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onContinueInChat,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Forum,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.tools_open_in_chat))
                }
            }
        }
    }
}

@Composable
private fun PlanResultCard(
    plan: StructuredPlan,
    onToggleStep: (Int) -> Unit
) {
    val doneCount = plan.steps.count { it.isDone }
    val totalCount = plan.steps.size.coerceAtLeast(1)
    val progress = doneCount.toFloat() / totalCount.toFloat()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = plan.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (plan.totalDuration.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.planner_duration, plan.totalDuration),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.planner_progress, doneCount, plan.steps.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Spacer(modifier = Modifier.height(14.dp))

            plan.steps.forEachIndexed { idx, step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleStep(idx) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = step.isDone,
                        onCheckedChange = { onToggleStep(idx) }
                    )
                    Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                        Text(
                            text = "${step.stepNumber}. ${step.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (step.isDone) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = step.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (step.duration.isNotBlank()) {
                            Text(
                                text = step.duration,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
                if (idx < plan.steps.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }

            if (plan.tip.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = plan.tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuizResultCard(
    quiz: StructuredQuiz,
    selectedAnswers: Map<Int, Int>,
    onSelectAnswer: (Int, Int) -> Unit,
    onRestart: () -> Unit
) {
    val answeredAll = selectedAnswers.size == quiz.questions.size && quiz.questions.isNotEmpty()
    val score = quiz.questions.indices.count { qIdx ->
        selectedAnswers[qIdx] == quiz.questions[qIdx].correctIndex
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = quiz.topic,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.quiz_score, score, quiz.questions.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                if (answeredAll) {
                    TextButton(onClick = onRestart) {
                        Text(stringResource(R.string.quiz_restart))
                    }
                }
            }
        }

        quiz.questions.forEachIndexed { qIdx, q ->
            val picked = selectedAnswers[qIdx]
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${qIdx + 1}. ${q.question}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    q.options.forEachIndexed { optIdx, option ->
                        val isCorrectOption = optIdx == q.correctIndex
                        val isPicked = picked == optIdx
                        val bg = when {
                            picked == null -> MaterialTheme.colorScheme.surfaceContainerLow
                            isCorrectOption -> SuccessGreenLight.copy(alpha = 0.14f)
                            isPicked && !isCorrectOption -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        val tint = when {
                            picked == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            isCorrectOption -> SuccessGreenLight
                            isPicked && !isCorrectOption -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = picked == null) {
                                    onSelectAnswer(qIdx, optIdx)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isPicked || (picked != null && isCorrectOption)) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (picked != null && q.explanation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val prefix = if (picked == q.correctIndex) {
                            stringResource(R.string.quiz_correct)
                        } else {
                            "${stringResource(R.string.quiz_wrong)} ${q.options.getOrNull(q.correctIndex).orEmpty()}."
                        }
                        Text(
                            text = "$prefix ${q.explanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun toolIcon(tool: AiToolType): ImageVector = when (tool) {
    AiToolType.SUMMARIZE -> Icons.Outlined.Summarize
    AiToolType.TRANSLATE -> Icons.Outlined.Translate
    AiToolType.WRITER -> Icons.Outlined.EditNote
    AiToolType.PLANNER -> Icons.Outlined.Checklist
    AiToolType.QUIZ -> Icons.Outlined.Quiz
}

@Composable
private fun toolAccentColor(tool: AiToolType): Color = when (tool) {
    AiToolType.SUMMARIZE -> BrandTealGlow
    AiToolType.TRANSLATE -> MaterialTheme.colorScheme.primary
    AiToolType.WRITER -> BrandGoldGlow
    AiToolType.PLANNER -> SuccessGreenLight
    AiToolType.QUIZ -> MaterialTheme.colorScheme.secondary
}
