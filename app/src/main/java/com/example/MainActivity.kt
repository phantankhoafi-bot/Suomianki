package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.cloud.CloudSyncStatus
import com.example.data.cloud.CloudSyncUiState
import com.example.data.cloud.SignedInUser
import com.example.data.cloud.authStateFlow
import com.example.data.cloud.signOutGoogleAccount
import com.example.data.cloud.toSignedInUser
import com.example.ui.AppTab
import com.example.ui.CloudSyncViewModel
import com.example.ui.MainViewModel
import com.example.ui.screens.AddWordHubScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CardEditorScreen
import com.example.ui.screens.CardsScreen
import com.example.ui.screens.DuplicateResolutionDialog
import com.example.ui.screens.OnboardingDialog
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.StudyScreen
import com.example.ui.theme.SuomiKorttiTheme
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(
            repository = appContainer.vocabRepository,
            settingsStore = appContainer.settingsDataStore,
            ttsManager = appContainer.ttsManager,
            geminiService = appContainer.geminiDictionaryService,
            batchImportManager = appContainer.batchImportManager,
            backupExportManager = appContainer.backupExportManager,
            offlineQueueManager = appContainer.offlineLookupQueueManager,
            cloudSyncManager = appContainer.cloudSyncManager,
            networkMonitor = appContainer.networkMonitor
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        appContainer = AppContainer(applicationContext)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SuomiKorttiTheme(themePreference = settings.themePreference) {
                SuomiKorttiAuthGate(
                    appContainer = appContainer,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            appContainer.ttsManager.shutdown()
            appContainer.networkMonitor.unregister()
        }
    }
}

@Composable
private fun SuomiKorttiAuthGate(
    appContainer: AppContainer,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val isFirebaseInitialized = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    if (!isFirebaseInitialized) {
        SuomiKorttiAppRoot(
            viewModel = viewModel,
            signedInUser = null,
            cloudSyncState = CloudSyncUiState(status = CloudSyncStatus.OFFLINE_LOCAL),
            onSyncNow = {
                viewModel.showMessage("Bản APK này chưa có google-services.json — hãy tải APK từ AI Studio hoặc thêm Secret GOOGLE_SERVICES_JSON trên GitHub để bật đăng nhập Google.")
            },
            onSignOut = {}
        )
        return
    }
    val auth = remember { Firebase.auth }
    val currentFirebaseUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val user = currentFirebaseUser
    if (user == null && !settings.offlineGuestMode) {
        AuthScreen(
            isOnline = isOnline,
            onAuthSuccess = {
                viewModel.setOfflineGuestMode(false)
                viewModel.showMessage("Đăng nhập Google thành công — đang đồng bộ dữ liệu...")
            },
            onContinueOffline = {
                viewModel.setOfflineGuestMode(true)
            }
        )
    } else if (user != null) {
        val signedInUser = remember(user.uid, user.displayName, user.email, user.photoUrl) {
            user.toSignedInUser()
        }
        // Key composition AND CloudSyncViewModel by uid so switching accounts or signing out
        // tears down active Firestore snapshot listeners cleanly with zero leaks.
        key(signedInUser.uid) {
            val syncViewModel: CloudSyncViewModel = viewModel(
                key = "cloud_sync_${signedInUser.uid}",
                factory = viewModelFactory {
                    initializer {
                        CloudSyncViewModel(
                            user = signedInUser,
                            syncManager = appContainer.cloudSyncManager,
                            cloudGateway = appContainer.cloudFirestoreRepository,
                            database = appContainer.database,
                            settingsStore = appContainer.settingsDataStore,
                            networkMonitor = appContainer.networkMonitor
                        )
                    }
                }
            )
            val cloudSyncState by syncViewModel.syncState.collectAsStateWithLifecycle()

            SuomiKorttiAppRoot(
                viewModel = viewModel,
                signedInUser = signedInUser,
                cloudSyncState = cloudSyncState,
                onSyncNow = {
                    syncViewModel.triggerSync(
                        showSuccessOnlyOnChange = false,
                        onCompleteMessage = { msg -> viewModel.showMessage(msg) }
                    )
                },
                onSignOut = {
                    signOutGoogleAccount(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeFirebaseSignOut = { syncViewModel.stopRealtimeListeners() },
                        onSignOutComplete = {
                            viewModel.setOfflineGuestMode(true)
                            viewModel.showMessage("Đã đăng xuất Google. Dữ liệu ngoại tuyến vẫn được giữ trên máy.")
                        }
                    )
                }
            )
        }
    } else {
        // Explicit offline-only guest mode: zero Firestore queries or listeners instantiated
        SuomiKorttiAppRoot(
            viewModel = viewModel,
            signedInUser = null,
            cloudSyncState = CloudSyncUiState(status = CloudSyncStatus.OFFLINE_LOCAL),
            onSyncNow = {
                viewModel.selectTab(AppTab.SETTINGS)
                viewModel.showMessage("Đăng nhập Google trong Cài đặt để bật đồng bộ đám mây.")
            },
            onSignOut = {}
        )
    }
}

@Composable
fun SuomiKorttiAppRoot(
    viewModel: MainViewModel,
    signedInUser: SignedInUser?,
    cloudSyncState: CloudSyncUiState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedStudyMode by viewModel.selectedStudyMode.collectAsStateWithLifecycle()
    val studyOverview by viewModel.studyOverview.collectAsStateWithLifecycle()
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val allCards by viewModel.allCards.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    val reviewSession by viewModel.reviewSession.collectAsStateWithLifecycle()
    val editingCard by viewModel.editingCard.collectAsStateWithLifecycle()
    val duplicatePrompt by viewModel.duplicatePrompt.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val showOnboardingOverride by viewModel.showOnboardingOverride.collectAsStateWithLifecycle()
    val aiLookupState by viewModel.aiLookupState.collectAsStateWithLifecycle()
    val fileImportState by viewModel.fileImportState.collectAsStateWithLifecycle()
    val importJobs by viewModel.importJobs.collectAsStateWithLifecycle()
    val inspectedFailedItems by viewModel.inspectedFailedItems.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val offlineQueueItems by viewModel.offlineQueueItems.collectAsStateWithLifecycle()
    val isSyncingOfflineQueue by viewModel.isSyncingOfflineQueue.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val showWeeklyBackupReminder by viewModel.showWeeklyBackupReminder.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val cycleTtsSpeed: () -> Unit = {
        val nextRate = when {
            settings.ttsSpeechRate < 0.8f -> 0.95f
            settings.ttsSpeechRate < 1.1f -> 1.2f
            else -> 0.7f
        }
        viewModel.setTtsSpeechRate(nextRate)
    }

    val currentEditing = editingCard
    if (currentEditing != null) {
        CardEditorScreen(
            decks = decks,
            editingCard = currentEditing,
            isFullScreenModal = true,
            onCloseModal = { viewModel.closeEditingCard() },
            onCreateDeckQuick = { name -> viewModel.createDeck(name) },
            onSaveCard = { card, onSaved -> viewModel.saveCard(card, onSuccess = onSaved) },
            onSpeakText = { viewModel.speakFinnish(it) }
        )
    } else if (reviewSession.isActive) {
        ReviewScreen(
            session = reviewSession,
            ttsSpeechRate = settings.ttsSpeechRate,
            onExit = { viewModel.exitReviewSession() },
            onRevealAnswer = { viewModel.revealAnswer() },
            onGrade = { rating -> viewModel.gradeCurrentCard(rating) },
            onUndo = { viewModel.undoLastReview() },
            onEditCard = { card -> viewModel.startEditingCard(card) },
            onBuryCard = { viewModel.buryCurrentCardInReview() },
            onSuspendCard = { viewModel.suspendCurrentCardInReview() },
            onSpeakText = { viewModel.speakFinnish(it) },
            onSpeakSlow = { viewModel.speakFinnishSlow(it) },
            onCycleSpeechRate = cycleTtsSpeed,
            onRegenerateMemoryTip = { card -> viewModel.regenerateMemoryTipForReviewCard(card) },
            onTypingInputChange = { viewModel.updateTypingInput(it) },
            onAppendFinnishChar = { viewModel.appendFinnishChar(it) },
            onSubmitTypedAnswer = { viewModel.submitTypedAnswer() },
            onSelectQuizOption = { viewModel.selectQuizOption(it) }
        )
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon(selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            AppTab.STUDY -> StudyScreen(
                                overview = studyOverview,
                                settings = settings,
                                selectedStudyMode = selectedStudyMode,
                                isOnline = isOnline,
                                signedInUser = signedInUser,
                                cloudSyncState = cloudSyncState,
                                showWeeklyBackupReminder = showWeeklyBackupReminder,
                                onSelectStudyMode = { viewModel.selectStudyMode(it) },
                                onStartDeckReview = { viewModel.startDeckReview(it) },
                                onStartLeechReview = { viewModel.startLeechReview() },
                                onCreateDeck = { name, desc, newLim, revLim ->
                                    viewModel.createDeck(name, desc, newLim, revLim)
                                },
                                onUpdateDeck = { viewModel.updateDeck(it) },
                                onDeleteDeck = { viewModel.deleteDeck(it) },
                                onNavigateToAdd = { viewModel.selectTab(AppTab.ADD) },
                                onNavigateToBackup = { viewModel.selectTab(AppTab.SETTINGS) },
                                onDismissBackupReminder = { viewModel.dismissWeeklyBackupReminder() },
                                onSyncNow = onSyncNow,
                                onOpenAccountSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                            )

                            AppTab.ADD -> AddWordHubScreen(
                                decks = decks,
                                aiState = aiLookupState,
                                activeModelName = settings.geminiModel,
                                isOnline = isOnline,
                                offlineQueueItems = offlineQueueItems,
                                isSyncingOfflineQueue = isSyncingOfflineQueue,
                                fileImportState = fileImportState,
                                importJobs = importJobs,
                                inspectedFailedItems = inspectedFailedItems,
                                onLookupWords = { raw, sentence, force, deckId ->
                                    viewModel.lookupWordsWithGemini(raw, sentence, force, deckId)
                                },
                                onLookupSingleWord = { word, sentence, force, deckId ->
                                    viewModel.lookupSingleWord(word, sentence, force, deckId)
                                },
                                onCancelLookup = { viewModel.cancelActiveLookup() },
                                onDismissResult = { viewModel.dismissLookupResult(it) },
                                onClearResults = { viewModel.clearLookupResults() },
                                onEditBeforeSave = { viewModel.startEditingCard(it) },
                                onQuickSaveCard = { card, onSaved ->
                                    viewModel.saveCard(card, onSuccess = onSaved)
                                },
                                onCreateDeckQuick = { name -> viewModel.createDeck(name) },
                                onSpeakText = { viewModel.speakFinnish(it) },
                                onSyncOfflineQueue = { viewModel.syncOfflineQueue(silentIfEmpty = false) },
                                onRetryFailedOfflineQueue = { viewModel.retryFailedOfflineQueue() },
                                onRemoveOfflineQueueItem = { id -> viewModel.removeOfflineQueueItem(id) },
                                onPickImportFile = { resolver, uri, name ->
                                    viewModel.parseImportFile(resolver, uri, name)
                                },
                                onClearImportPreview = { viewModel.clearImportPreview() },
                                onSetImportDuplicateAction = { viewModel.setImportDuplicateAction(it) },
                                onStartFileImport = { deckId -> viewModel.startImportFromPreview(deckId) },
                                onPauseImportJob = { jobId -> viewModel.pauseImportJob(jobId) },
                                onResumeImportJob = { jobId -> viewModel.resumeImportJob(jobId) },
                                onRetryFailedImportJob = { jobId -> viewModel.retryFailedImportJob(jobId) },
                                onDeleteImportJob = { jobId -> viewModel.deleteImportJob(jobId) },
                                onToggleInspectFailed = { jobId -> viewModel.toggleInspectFailedItems(jobId) }
                            )

                            AppTab.CARDS -> CardsScreen(
                                cards = allCards,
                                decks = decks,
                                onEditCard = { viewModel.startEditingCard(it) },
                                onDeleteCards = { viewModel.deleteCards(it) },
                                onMoveCards = { ids, targetId -> viewModel.moveCards(ids, targetId) },
                                onToggleSuspend = { viewModel.toggleSuspendCard(it) },
                                onSpeakText = { viewModel.speakFinnish(it) },
                                onNavigateToAdd = { viewModel.selectTab(AppTab.ADD) }
                            )

                            AppTab.STATS -> StatsScreen(
                                stats = stats,
                                onEditCard = { viewModel.startEditingCard(it) }
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                ttsStatus = ttsStatus,
                                totalCardsCount = allCards.size,
                                isBackupBusy = isBackupBusy,
                                isOnline = isOnline,
                                signedInUser = signedInUser,
                                cloudSyncState = cloudSyncState,
                                onGoogleAuthSuccess = {
                                    viewModel.setOfflineGuestMode(false)
                                    viewModel.showMessage("Đăng nhập Google thành công — đang đồng bộ dữ liệu...")
                                },
                                onGoogleAuthError = { msg -> viewModel.showMessage(msg) },
                                onSyncNow = onSyncNow,
                                onSignOut = onSignOut,
                                onSetTheme = { viewModel.setThemePreference(it) },
                                onSaveDailyLimits = { newLim, revLim, goal ->
                                    viewModel.setDailyLimits(newLim, revLim, goal)
                                },
                                onSetTtsRate = { viewModel.setTtsSpeechRate(it) },
                                onSpeakSample = { viewModel.speakFinnish(it) },
                                onSetGeminiModel = { viewModel.setGeminiModel(it) },
                                onSetCustomGeminiApiKey = { viewModel.setCustomGeminiApiKey(it) },
                                onExportJsonBackup = { resolver, uri ->
                                    viewModel.exportBackupJsonToUri(resolver, uri)
                                },
                                onRestoreJsonBackup = { resolver, uri, mode ->
                                    viewModel.restoreBackupJsonFromUri(resolver, uri, mode)
                                },
                                onExportAnkiTsv = { resolver, uri ->
                                    viewModel.exportAnkiTsvToUri(resolver, uri)
                                },
                                onOpenGuide = { viewModel.openOnboardingGuide() }
                            )
                        }
                    }
                }
            }
        }
    }

    duplicatePrompt?.let { prompt ->
        DuplicateResolutionDialog(
            prompt = prompt,
            onResolve = { action -> viewModel.resolveDuplicate(action) },
            onDismiss = { viewModel.dismissDuplicatePrompt() }
        )
    }

    if (!settings.onboardingCompleted || showOnboardingOverride) {
        OnboardingDialog(onDismiss = { viewModel.completeOnboarding() })
    }
}

private fun AppTab.icon(selected: Boolean): ImageVector = when (this) {
    AppTab.STUDY -> if (selected) Icons.Filled.School else Icons.Outlined.School
    AppTab.ADD -> if (selected) Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline
    AppTab.CARDS -> if (selected) Icons.Filled.Style else Icons.Outlined.Style
    AppTab.STATS -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
    AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
