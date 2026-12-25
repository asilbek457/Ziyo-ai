package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppTab
import com.example.di.AppContainer
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutGoogle
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.ChatViewModel
import com.example.ui.history.HistorySettingsScreen
import com.example.ui.history.HistorySettingsViewModel
import com.example.ui.theme.ZiyoAiTheme
import com.example.ui.tools.ToolsScreen
import com.example.ui.tools.ToolsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

@Composable
fun ZiyoAiRoot(container: AppContainer) {
    val themeMode by container.repository.themeMode.collectAsStateWithLifecycle()
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    ZiyoAiTheme(themeMode = themeMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            key(user.uid) {
                AuthenticatedZiyoApp(
                    userId = user.uid,
                    userEmail = user.email.orEmpty(),
                    userDisplayName = user.displayName.orEmpty(),
                    container = container,
                    onSignedOut = { currentUser = null }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedZiyoApp(
    userId: String,
    userEmail: String,
    userDisplayName: String,
    container: AppContainer,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val chatViewModel: ChatViewModel = viewModel(
        key = "chat_$userId",
        factory = ChatViewModel.Factory(userId, container.repository, container.aiService)
    )
    val toolsViewModel: ToolsViewModel = viewModel(
        key = "tools_$userId",
        factory = ToolsViewModel.Factory(userId, container.repository, container.aiService)
    )
    val historyViewModel: HistorySettingsViewModel = viewModel(
        key = "history_$userId",
        factory = HistorySettingsViewModel.Factory(userId, container.repository)
    )

    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
    val toolsState by toolsViewModel.uiState.collectAsStateWithLifecycle()
    val historyState by historyViewModel.historyState.collectAsStateWithLifecycle()
    val searchQuery by historyViewModel.searchQuery.collectAsStateWithLifecycle()
    val themeMode by historyViewModel.themeMode.collectAsStateWithLifecycle()
    val defaultAiMode by historyViewModel.defaultAiMode.collectAsStateWithLifecycle()
    val actionError by historyViewModel.actionError.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.CHAT) }

    if (selectedTab != AppTab.CHAT && toolsState.activeTool == null) {
        BackHandler { selectedTab = AppTab.CHAT }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 640.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    AppTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                TabContent(
                    selectedTab = selectedTab,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName,
                    chatState = chatState,
                    toolsState = toolsState,
                    historyState = historyState,
                    searchQuery = searchQuery,
                    themeMode = themeMode,
                    defaultAiMode = defaultAiMode,
                    actionError = actionError,
                    chatViewModel = chatViewModel,
                    toolsViewModel = toolsViewModel,
                    historyViewModel = historyViewModel,
                    onNavigateToChat = { selectedTab = AppTab.CHAT },
                    onSignOut = {
                        signOutGoogle(credentialManager, scope, onSignedOut)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                TabContent(
                    selectedTab = selectedTab,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName,
                    chatState = chatState,
                    toolsState = toolsState,
                    historyState = historyState,
                    searchQuery = searchQuery,
                    themeMode = themeMode,
                    defaultAiMode = defaultAiMode,
                    actionError = actionError,
                    chatViewModel = chatViewModel,
                    toolsViewModel = toolsViewModel,
                    historyViewModel = historyViewModel,
                    onNavigateToChat = { selectedTab = AppTab.CHAT },
                    onSignOut = {
                        signOutGoogle(credentialManager, scope, onSignedOut)
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun TabContent(
    selectedTab: AppTab,
    userEmail: String,
    userDisplayName: String,
    chatState: com.example.ui.chat.ChatUiState,
    toolsState: com.example.ui.tools.ToolsUiState,
    historyState: com.example.ui.history.HistoryUiState,
    searchQuery: String,
    themeMode: com.example.data.model.AppThemeMode,
    defaultAiMode: com.example.data.model.AiMode,
    actionError: String?,
    chatViewModel: ChatViewModel,
    toolsViewModel: ToolsViewModel,
    historyViewModel: HistorySettingsViewModel,
    onNavigateToChat: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Crossfade(
        targetState = selectedTab,
        label = "tab_crossfade",
        modifier = modifier.fillMaxSize()
    ) { tab ->
        when (tab) {
            AppTab.CHAT -> ChatScreen(
                uiState = chatState,
                onInputChanged = chatViewModel::onInputChanged,
                onModeSelected = chatViewModel::onModeSelected,
                onSendClick = { chatViewModel.sendMessage() },
                onStopClick = chatViewModel::stopGeneration,
                onNewChatClick = chatViewModel::startNewChat,
                onAttachImage = chatViewModel::attachImage,
                onRemoveImage = chatViewModel::removeAttachedImage,
                onStarterClick = chatViewModel::sendQuickStarter,
                onRetryMessage = chatViewModel::retryLastUserMessage,
                onDismissError = chatViewModel::dismissError
            )

            AppTab.TOOLS -> ToolsScreen(
                uiState = toolsState,
                onSelectTool = toolsViewModel::selectTool,
                onCloseTool = toolsViewModel::closeTool,
                onInputChanged = toolsViewModel::onInputChanged,
                onTargetLanguageChanged = toolsViewModel::onTargetLanguageChanged,
                onWriterToneChanged = toolsViewModel::onWriterToneChanged,
                onRunTool = toolsViewModel::runActiveTool,
                onTogglePlanStep = toolsViewModel::togglePlanStep,
                onSelectQuizAnswer = toolsViewModel::selectQuizAnswer,
                onRestartQuiz = toolsViewModel::restartQuiz,
                onLoadRecentResult = toolsViewModel::loadRecentResult,
                onClearRecentResults = toolsViewModel::clearRecentResults,
                onContinueInChat = { prompt, answer ->
                    chatViewModel.openPromptInChat(prompt, answer)
                    onNavigateToChat()
                }
            )

            AppTab.HISTORY -> HistorySettingsScreen(
                userEmail = userEmail,
                userDisplayName = userDisplayName,
                historyState = historyState,
                searchQuery = searchQuery,
                themeMode = themeMode,
                defaultAiMode = defaultAiMode,
                actionError = actionError,
                onSearchQueryChanged = historyViewModel::onSearchQueryChanged,
                onOpenSession = { sessionId ->
                    chatViewModel.openSession(sessionId)
                    onNavigateToChat()
                },
                onDeleteSession = historyViewModel::deleteSession,
                onClearAllSessions = historyViewModel::clearAllSessions,
                onThemeModeChanged = historyViewModel::setThemeMode,
                onDefaultAiModeChanged = historyViewModel::setDefaultAiMode,
                onDismissActionError = historyViewModel::dismissActionError,
                onSignOutClick = onSignOut
            )
        }
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.CHAT -> if (selected) Icons.Rounded.Forum else Icons.Outlined.Forum
    AppTab.TOOLS -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    AppTab.HISTORY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
}
