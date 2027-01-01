package com.example.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FinnishPassageTokenizer
import com.example.data.ai.GeminiDictionaryService
import com.example.data.ai.GeminiModelConfig
import com.example.data.ai.LookupOutcome
import com.example.data.backup.BackupExportManager
import com.example.data.backup.RestoreMode
import com.example.data.cloud.CloudSyncManager
import com.example.data.importer.BatchImportManager
import com.example.data.importer.BatchRunOutcome
import com.example.data.importer.ParsedFileResult
import com.example.data.importer.QueueItemStatus
import com.example.data.importer.VocabFileParser
import com.example.data.local.DeckEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.OfflineQueueEntity
import com.example.data.offline.OfflineLookupQueueManager
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.ReviewGradeReceipt
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.StatsSnapshot
import com.example.data.repository.StudyOverview
import com.example.data.repository.VocabCard
import com.example.data.repository.VocabRepository
import com.example.domain.fsrs.FsrsRating
import com.example.domain.fsrs.FsrsScheduleResult
import com.example.domain.fsrs.FsrsState
import com.example.domain.model.DuplicateAction
import com.example.domain.model.StudyMode
import com.example.domain.model.ThemePreference
import com.example.domain.review.ClozePrompt
import com.example.domain.review.ClozeQuestionGenerator
import com.example.domain.review.FinnishTypingGrader
import com.example.domain.review.QuizOption
import com.example.domain.review.QuizQuestionGenerator
import com.example.domain.review.TypingGradeResult
import com.example.util.FinnishTtsManager
import com.example.util.NetworkMonitor
import com.example.util.TtsStatus
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    STUDY("Học"),
    ADD("Thêm"),
    CARDS("Thẻ"),
    STATS("Thống kê"),
    SETTINGS("Cài đặt")
}

data class ReviewUndoEntry(
    val receipt: ReviewGradeReceipt,
    val previousQueue: List<VocabCard>,
    val wasCorrect: Boolean
)

data class ReviewSessionState(
    val isActive: Boolean = false,
    val sessionTitle: String = "",
    val deckId: Long? = null,
    val leechOnly: Boolean = false,
    val studyMode: StudyMode = StudyMode.FI_TO_VI,
    val queue: List<VocabCard> = emptyList(),
    val isAnswerShown: Boolean = false,
    val ratingPreviews: Map<FsrsRating, FsrsScheduleResult> = emptyMap(),
    val totalInitialCount: Int = 0,
    val reviewedCount: Int = 0,
    val correctCount: Int = 0,
    val cardShownAtMs: Long = 0L,
    val undoStack: List<ReviewUndoEntry> = emptyList(),
    val isCompleted: Boolean = false,
    val isGeneratingTip: Boolean = false,
    // Interactive mode states
    val typingInput: String = "",
    val typingResult: TypingGradeResult? = null,
    val quizChoices: List<QuizOption> = emptyList(),
    val selectedQuizIndex: Int? = null,
    val clozePrompt: ClozePrompt? = null
) {
    val currentCard: VocabCard? get() = queue.firstOrNull()
    val canUndo: Boolean get() = undoStack.isNotEmpty()
}

data class DuplicatePromptState(
    val pendingCard: VocabCard,
    val existingCard: VocabCard
)

data class AiLookupUiState(
    val isLoading: Boolean = false,
    val statusMessage: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val results: List<LookupOutcome> = emptyList()
)

data class FileImportUiState(
    val isParsingFile: Boolean = false,
    val parsedPreview: ParsedFileResult? = null,
    val parseError: String? = null,
    val activeJobId: Long? = null,
    val activeStatusMessage: String = "",
    val lastPausedReason: String? = null,
    val duplicateAction: DuplicateAction = DuplicateAction.SKIP,
    val inspectedFailedJobId: Long? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: VocabRepository,
    private val settingsStore: SettingsDataStore,
    private val ttsManager: FinnishTtsManager,
    private val geminiService: GeminiDictionaryService,
    private val batchImportManager: BatchImportManager,
    private val backupExportManager: BackupExportManager,
    private val offlineQueueManager: OfflineLookupQueueManager,
    private val cloudSyncManager: CloudSyncManager,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val decks: StateFlow<List<DeckEntity>> = repository.allDecks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allCards: StateFlow<List<VocabCard>> = repository.allCards
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val studyOverview: StateFlow<StudyOverview> = settings
        .flatMapLatest { prefs ->
            repository.observeStudyOverview(
                globalNewLimit = prefs.dailyNewLimit,
                globalReviewLimit = prefs.dailyReviewLimit
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StudyOverview(
                decks = emptyList(),
                streakDays = 0,
                reviewsToday = 0,
                studyMinutesToday = 0,
                totalLeechCards = 0
            )
        )

    val stats: StateFlow<StatsSnapshot> = repository.observeStats()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StatsSnapshot(
                streakDays = 0,
                reviewsToday = 0,
                totalReviews = 0,
                studyMinutesToday = 0,
                totalStudyMinutes = 0,
                retentionPercent = 0,
                totalCards = 0,
                newCards = 0,
                learningCards = 0,
                reviewCards = 0,
                leechCards = 0,
                suspendedCards = 0,
                forecast30Days = emptyList(),
                hardestCards = emptyList()
            )
        )

    val ttsStatus: StateFlow<TtsStatus> = ttsManager.status

    private val _selectedTab = MutableStateFlow(AppTab.STUDY)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedStudyMode = MutableStateFlow(StudyMode.FI_TO_VI)
    val selectedStudyMode: StateFlow<StudyMode> = _selectedStudyMode.asStateFlow()

    private val _reviewSession = MutableStateFlow(ReviewSessionState())
    val reviewSession: StateFlow<ReviewSessionState> = _reviewSession.asStateFlow()

    private val _editingCard = MutableStateFlow<VocabCard?>(null)
    val editingCard: StateFlow<VocabCard?> = _editingCard.asStateFlow()

    private val _duplicatePrompt = MutableStateFlow<DuplicatePromptState?>(null)
    val duplicatePrompt: StateFlow<DuplicatePromptState?> = _duplicatePrompt.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _showOnboardingOverride = MutableStateFlow(false)
    val showOnboardingOverride: StateFlow<Boolean> = _showOnboardingOverride.asStateFlow()

    private val _aiLookupState = MutableStateFlow(AiLookupUiState())
    val aiLookupState: StateFlow<AiLookupUiState> = _aiLookupState.asStateFlow()

    private val _fileImportState = MutableStateFlow(FileImportUiState())
    val fileImportState: StateFlow<FileImportUiState> = _fileImportState.asStateFlow()

    val importJobs: StateFlow<List<ImportJobEntity>> = batchImportManager.observeJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val inspectedFailedItems: StateFlow<List<OfflineQueueEntity>> = _fileImportState
        .map { it.inspectedFailedJobId }
        .distinctUntilChanged()
        .flatMapLatest { jobId ->
            if (jobId == null) flowOf(emptyList()) else batchImportManager.observeFailedItems(jobId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val offlineQueueItems: StateFlow<List<OfflineQueueEntity>> = offlineQueueManager.observeStandaloneQueue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSyncingOfflineQueue = MutableStateFlow(false)
    val isSyncingOfflineQueue: StateFlow<Boolean> = _isSyncingOfflineQueue.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _backupReminderDismissed = MutableStateFlow(false)
    val showWeeklyBackupReminder: StateFlow<Boolean> = combine(
        settings,
        allCards,
        _backupReminderDismissed
    ) { prefs, cards, dismissed ->
        !dismissed && BackupExportManager.isWeeklyBackupDue(
            lastBackupAt = prefs.lastBackupAt,
            totalCards = cards.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var activeLookupJob: Job? = null
    private var activeImportJob: Job? = null
    private var activeOfflineSyncJob: Job? = null
    private var saveCardSuccessCallback: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            batchImportManager.recoverInterruptedJobs()
        }
        // Automatically process queued offline lookups whenever connectivity returns
        viewModelScope.launch {
            combine(isOnline, offlineQueueItems) { online, items ->
                online && items.any { it.status == QueueItemStatus.PENDING }
            }
                .distinctUntilChanged()
                .collect { shouldAutoSync ->
                    if (shouldAutoSync && !_isSyncingOfflineQueue.value) {
                        syncOfflineQueue(silentIfEmpty = true)
                    }
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectStudyMode(mode: StudyMode) {
        _selectedStudyMode.value = mode
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun completeOnboarding() {
        _showOnboardingOverride.value = false
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(true)
        }
    }

    fun openOnboardingGuide() {
        _showOnboardingOverride.value = true
    }

    // --- Settings ---

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            settingsStore.setThemePreference(theme)
        }
    }

    fun setOfflineGuestMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setOfflineGuestMode(enabled)
        }
    }

    fun setDailyLimits(newLimit: Int, reviewLimit: Int, goalReviews: Int) {
        viewModelScope.launch {
            settingsStore.setDailyLimits(newLimit, reviewLimit, goalReviews)
            showMessage("Đã lưu giới hạn học hằng ngày")
        }
    }

    fun setTtsSpeechRate(rate: Float) {
        ttsManager.setSpeechRate(rate)
        viewModelScope.launch {
            settingsStore.setTtsSpeechRate(rate)
        }
    }

    fun setGeminiModel(model: String) {
        val safeModel = GeminiModelConfig.normalizeModelName(model)
        viewModelScope.launch {
            settingsStore.setGeminiModel(safeModel)
            showMessage("Đã chọn model $safeModel")
        }
    }

    fun setCustomGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            val clean = apiKey.trim()
            settingsStore.setCustomGeminiApiKey(clean)
            showMessage(
                if (clean.isEmpty()) "Đã xóa API key riêng — quay về dùng Firebase AI Logic mặc định"
                else "Đã lưu API key Gemini riêng"
            )
        }
    }

    fun speakFinnish(text: String) {
        ttsManager.speak(text, settings.value.ttsSpeechRate)
    }

    fun speakFinnishSlow(text: String) {
        ttsManager.speak(text, 0.65f)
    }

    // --- Gemini Dictionary Lookup + Offline Queue ---

    fun lookupWordsWithGemini(
        rawInput: String,
        sourceSentence: String = "",
        forceRefresh: Boolean = false,
        targetDeckId: Long = 0L
    ) {
        val words = FinnishPassageTokenizer.splitMultiWordInput(rawInput)
        if (words.isEmpty()) {
            showMessage("Vui lòng nhập ít nhất 1 từ tiếng Phần để tra.")
            return
        }

        if (!networkMonitor.checkCurrentlyOnline()) {
            enqueueWordsOffline(words, targetDeckId, sourceSentence)
            return
        }

        activeLookupJob?.cancel()
        activeLookupJob = viewModelScope.launch {
            val currentSettings = settings.value
            val accumulated = mutableListOf<LookupOutcome>()

            _aiLookupState.value = AiLookupUiState(
                isLoading = true,
                statusMessage = "Đang tra ${words.size} từ bằng ${currentSettings.geminiModel}...",
                completedCount = 0,
                totalCount = words.size,
                results = emptyList()
            )

            try {
                words.forEachIndexed { index, word ->
                    _aiLookupState.update {
                        it.copy(
                            statusMessage = "Đang tra \"${word}\" (${index + 1}/${words.size})...",
                            completedCount = index
                        )
                    }
                    val outcome = geminiService.lookupWord(
                        rawWord = word,
                        sourceSentence = sourceSentence,
                        preferredModel = currentSettings.geminiModel,
                        customApiKey = currentSettings.customGeminiApiKey,
                        forceRefresh = forceRefresh,
                        onStatusUpdate = { statusMsg ->
                            _aiLookupState.update { it.copy(statusMessage = statusMsg) }
                        }
                    )
                    accumulated.add(outcome)
                    _aiLookupState.update {
                        it.copy(
                            completedCount = index + 1,
                            results = accumulated.toList()
                        )
                    }
                }
                _aiLookupState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = ""
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiLookupState.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = ""
                    )
                }
                showMessage("Lỗi khi tra từ: ${e.localizedMessage ?: "Không xác định"}")
            }
        }
    }

    fun lookupSingleWord(
        word: String,
        sourceSentence: String = "",
        forceRefresh: Boolean = false,
        targetDeckId: Long = 0L
    ) {
        val clean = word.trim()
        if (clean.isEmpty()) return

        if (!networkMonitor.checkCurrentlyOnline()) {
            enqueueWordsOffline(listOf(clean), targetDeckId, sourceSentence)
            return
        }

        activeLookupJob?.cancel()
        activeLookupJob = viewModelScope.launch {
            val currentSettings = settings.value
            _aiLookupState.update {
                it.copy(
                    isLoading = true,
                    statusMessage = "Đang tra \"$clean\" bằng ${currentSettings.geminiModel}...",
                    completedCount = 0,
                    totalCount = 1
                )
            }
            try {
                val outcome = geminiService.lookupWord(
                    rawWord = clean,
                    sourceSentence = sourceSentence,
                    preferredModel = currentSettings.geminiModel,
                    customApiKey = currentSettings.customGeminiApiKey,
                    forceRefresh = forceRefresh,
                    onStatusUpdate = { statusMsg ->
                        _aiLookupState.update { it.copy(statusMessage = statusMsg) }
                    }
                )
                _aiLookupState.update { state ->
                    val filtered = state.results.filterNot {
                        val existingWord = when (it) {
                            is LookupOutcome.Success -> it.queryWord
                            is LookupOutcome.Error -> it.queryWord
                        }
                        existingWord.equals(clean, ignoreCase = true)
                    }
                    state.copy(
                        isLoading = false,
                        statusMessage = "",
                        completedCount = 1,
                        totalCount = 1,
                        results = listOf(outcome) + filtered
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiLookupState.update { it.copy(isLoading = false, statusMessage = "") }
                showMessage("Lỗi khi tra \"$clean\": ${e.localizedMessage ?: "Không xác định"}")
            }
        }
    }

    fun cancelActiveLookup() {
        activeLookupJob?.cancel()
        _aiLookupState.update { it.copy(isLoading = false, statusMessage = "") }
    }

    fun dismissLookupResult(queryWord: String) {
        _aiLookupState.update { state ->
            state.copy(
                results = state.results.filterNot { item ->
                    val w = when (item) {
                        is LookupOutcome.Success -> item.queryWord
                        is LookupOutcome.Error -> item.queryWord
                    }
                    w.equals(queryWord, ignoreCase = true)
                }
            )
        }
    }

    fun clearLookupResults() {
        activeLookupJob?.cancel()
        _aiLookupState.value = AiLookupUiState()
    }

    fun regenerateMemoryTipForReviewCard(card: VocabCard) {
        viewModelScope.launch {
            _reviewSession.update { it.copy(isGeneratingTip = true) }
            val currentSettings = settings.value
            val result = geminiService.generateNewMemoryTip(
                card = card,
                preferredModel = currentSettings.geminiModel,
                customApiKey = currentSettings.customGeminiApiKey
            )
            result.fold(
                onSuccess = { newTip ->
                    val updated = card.copy(
                        linguistics = card.linguistics.copy(memoryTip = newTip)
                    )
                    repository.saveCard(updated)
                    refreshActiveReviewCard(card.id)
                    _reviewSession.update { it.copy(isGeneratingTip = false) }
                    showMessage("Đã cập nhật mẹo nhớ mới cho \"${card.lemma}\"")
                },
                onFailure = { err ->
                    _reviewSession.update { it.copy(isGeneratingTip = false) }
                    showMessage("Không tạo được mẹo nhớ mới: ${err.localizedMessage ?: "Hãy thử lại"}")
                }
            )
        }
    }

    // --- Offline Queue & Backup / Export ---

    fun dismissWeeklyBackupReminder() {
        _backupReminderDismissed.value = true
    }

    fun enqueueWordsOffline(
        words: List<String>,
        targetDeckId: Long,
        sourceSentence: String = ""
    ) {
        viewModelScope.launch {
            val resolvedDeckId = when {
                targetDeckId != 0L -> targetDeckId
                decks.value.isNotEmpty() -> decks.value.first().id
                else -> repository.createDeck("Từ vựng ngoại tuyến", "Tự tạo khi thêm từ ngoại tuyến")
            }
            val added = offlineQueueManager.enqueueWords(words, resolvedDeckId, sourceSentence)
            if (added > 0) {
                showMessage("Đang ngoại tuyến — đã xếp $added từ vào hàng đợi, tự động tra khi có mạng.")
            }
        }
    }

    fun syncOfflineQueue(silentIfEmpty: Boolean = false) {
        if (_isSyncingOfflineQueue.value) return
        if (!networkMonitor.checkCurrentlyOnline()) {
            if (!silentIfEmpty) showMessage("Vẫn chưa có kết nối mạng. Hàng đợi sẽ tự đồng bộ khi có mạng.")
            return
        }
        activeOfflineSyncJob?.cancel()
        activeOfflineSyncJob = viewModelScope.launch {
            _isSyncingOfflineQueue.value = true
            try {
                val prefs = settings.value
                val summary = offlineQueueManager.processPendingQueue(
                    preferredModel = prefs.geminiModel,
                    customApiKey = prefs.customGeminiApiKey
                )
                if (summary.savedCount > 0 || summary.failedCount > 0 || !silentIfEmpty) {
                    val msg = when {
                        summary.pausedByNetwork ->
                            "Tạm dừng đồng bộ ngoại tuyến: ${summary.errorMessage ?: "Mất kết nối mạng"}"
                        summary.savedCount > 0 && summary.failedCount > 0 ->
                            "Hàng đợi ngoại tuyến: đã lưu ${summary.savedCount} thẻ, lỗi ${summary.failedCount} từ."
                        summary.savedCount > 0 ->
                            "Đã tự động tra và lưu ${summary.savedCount} thẻ từ hàng đợi ngoại tuyến!"
                        summary.failedCount > 0 ->
                            "${summary.failedCount} từ trong hàng đợi ngoại tuyến gặp lỗi — kiểm tra mục Thêm."
                        else -> "Không có từ nào đang chờ trong hàng đợi ngoại tuyến."
                    }
                    showMessage(msg)
                }
            } finally {
                _isSyncingOfflineQueue.value = false
            }
        }
    }

    fun retryFailedOfflineQueue() {
        viewModelScope.launch {
            val reset = offlineQueueManager.retryFailedItems()
            if (reset > 0) {
                syncOfflineQueue(silentIfEmpty = false)
            } else {
                showMessage("Không có từ lỗi trong hàng đợi ngoại tuyến.")
            }
        }
    }

    fun removeOfflineQueueItem(id: Long) {
        viewModelScope.launch {
            offlineQueueManager.removeItem(id)
        }
    }

    fun exportBackupJsonToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = backupExportManager.exportBackupJson()
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(StandardCharsets.UTF_8))
                        out.flush()
                    } ?: error("Không thể ghi file sao lưu.")
                }
            }
            _isBackupBusy.value = false
            result.fold(
                onSuccess = {
                    settingsStore.setLastBackupAt(System.currentTimeMillis())
                    _backupReminderDismissed.value = false
                    showMessage("Đã xuất file sao lưu JSON thành công!")
                },
                onFailure = { err ->
                    showMessage("Lỗi xuất sao lưu: ${err.localizedMessage ?: "Không xác định"}")
                }
            )
        }
    }

    fun restoreBackupJsonFromUri(contentResolver: ContentResolver, uri: Uri, mode: RestoreMode) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Không thể mở file sao lưu.")
                    backupExportManager.restoreBackupJson(raw, mode).getOrThrow()
                }
            }
            _isBackupBusy.value = false
            result.fold(
                onSuccess = { summary ->
                    val actionText = if (mode == RestoreMode.REPLACE_ALL) "Đã khôi phục toàn bộ" else "Đã gộp"
                    showMessage(
                        "$actionText: ${summary.decksCount} bộ thẻ, ${summary.cardsCount} thẻ, ${summary.reviewLogsCount} lượt ôn."
                    )
                },
                onFailure = { err ->
                    showMessage("Không khôi phục được: ${err.localizedMessage ?: "File JSON không hợp lệ"}")
                }
            )
        }
    }

    fun exportAnkiTsvToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val tsv = backupExportManager.exportAnkiTsv()
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(tsv.toByteArray(StandardCharsets.UTF_8))
                        out.flush()
                    } ?: error("Không thể ghi file TSV.")
                }
            }
            _isBackupBusy.value = false
            result.fold(
                onSuccess = {
                    showMessage("Đã xuất file TSV tương thích Anki thành công!")
                },
                onFailure = { err ->
                    showMessage("Lỗi xuất TSV: ${err.localizedMessage ?: "Không xác định"}")
                }
            )
        }
    }

    // --- File Import (15-word resumable batches) ---

    fun parseImportFile(contentResolver: ContentResolver, uri: Uri, displayName: String) {
        viewModelScope.launch {
            _fileImportState.update {
                it.copy(isParsingFile = true, parseError = null, parsedPreview = null)
            }
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        VocabFileParser.parseStream(stream, displayName)
                    } ?: error("Không thể mở file đã chọn.")
                }
            }
            parsed.fold(
                onSuccess = { result ->
                    if (result.validRows.isEmpty()) {
                        _fileImportState.update {
                            it.copy(
                                isParsingFile = false,
                                parsedPreview = null,
                                parseError = "File \"$displayName\" không có dòng từ vựng hợp lệ nào (tổng ${result.totalRawLines} dòng)."
                            )
                        }
                    } else {
                        _fileImportState.update {
                            it.copy(
                                isParsingFile = false,
                                parsedPreview = result,
                                parseError = null
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _fileImportState.update {
                        it.copy(
                            isParsingFile = false,
                            parsedPreview = null,
                            parseError = "Không đọc được file: ${err.localizedMessage ?: "Lỗi định dạng UTF-8"}"
                        )
                    }
                }
            )
        }
    }

    fun clearImportPreview() {
        _fileImportState.update { it.copy(parsedPreview = null, parseError = null) }
    }

    fun setImportDuplicateAction(action: DuplicateAction) {
        _fileImportState.update { it.copy(duplicateAction = action) }
    }

    fun startImportFromPreview(deckId: Long) {
        val preview = _fileImportState.value.parsedPreview ?: return
        if (deckId == 0L) {
            showMessage("Vui lòng chọn hoặc tạo một bộ thẻ trước khi nhập.")
            return
        }
        viewModelScope.launch {
            _fileImportState.update {
                it.copy(
                    isParsingFile = true,
                    activeStatusMessage = "Đang lưu hàng đợi ${preview.validRows.size} từ vào máy..."
                )
            }
            val jobId = batchImportManager.enqueueParsedFile(preview, deckId)
            _fileImportState.update {
                it.copy(
                    isParsingFile = false,
                    parsedPreview = null,
                    parseError = null,
                    lastPausedReason = null
                )
            }
            resumeImportJob(jobId)
        }
    }

    fun resumeImportJob(jobId: Long) {
        activeImportJob?.cancel()
        val dupAction = _fileImportState.value.duplicateAction
        val currentSettings = settings.value

        activeImportJob = viewModelScope.launch {
            _fileImportState.update {
                it.copy(
                    activeJobId = jobId,
                    activeStatusMessage = "Đang khởi động lô nhập 15 từ...",
                    lastPausedReason = null
                )
            }
            try {
                when (
                    val result = batchImportManager.runJob(
                        jobId = jobId,
                        duplicateAction = dupAction,
                        preferredModel = currentSettings.geminiModel,
                        customApiKey = currentSettings.customGeminiApiKey,
                        onStatusUpdate = { status ->
                            _fileImportState.update { it.copy(activeStatusMessage = status) }
                        }
                    )
                ) {
                    is BatchRunOutcome.Completed -> {
                        val j = result.job
                        _fileImportState.update {
                            it.copy(activeJobId = null, activeStatusMessage = "", lastPausedReason = null)
                        }
                        val msg = if (j.failedCount > 0) {
                            "Xong \"${j.fileName}\": thêm ${j.successCount}, bỏ qua ${j.skippedCount}, lỗi ${j.failedCount} từ."
                        } else {
                            "Nhập xong \"${j.fileName}\": ${j.successCount} thẻ mới (${j.skippedCount} trùng bỏ qua)."
                        }
                        showMessage(msg)
                    }
                    is BatchRunOutcome.PausedByError -> {
                        _fileImportState.update {
                            it.copy(
                                activeJobId = null,
                                activeStatusMessage = "",
                                lastPausedReason = result.messageVi
                            )
                        }
                        showMessage("Đã tạm dừng tự động: ${result.messageVi}")
                    }
                    BatchRunOutcome.JobNotFound -> {
                        _fileImportState.update { it.copy(activeJobId = null, activeStatusMessage = "") }
                    }
                }
            } catch (ce: CancellationException) {
                _fileImportState.update { it.copy(activeJobId = null, activeStatusMessage = "") }
                throw ce
            } catch (e: Exception) {
                _fileImportState.update {
                    it.copy(
                        activeJobId = null,
                        activeStatusMessage = "",
                        lastPausedReason = e.localizedMessage ?: "Lỗi nhập file"
                    )
                }
                showMessage("Lỗi khi nhập file: ${e.localizedMessage ?: "Hãy thử lại"}")
            }
        }
    }

    fun pauseImportJob(jobId: Long) {
        if (_fileImportState.value.activeJobId == jobId) {
            activeImportJob?.cancel()
            _fileImportState.update {
                it.copy(
                    activeJobId = null,
                    activeStatusMessage = "",
                    lastPausedReason = "Bạn đã tạm dừng. Tiến độ đã được lưu — có thể đóng app và chạy tiếp bất cứ lúc nào."
                )
            }
            showMessage("Đã tạm dừng phiên nhập file")
        }
    }

    fun retryFailedImportJob(jobId: Long) {
        viewModelScope.launch {
            val resetCount = batchImportManager.prepareRetryFailed(jobId)
            if (resetCount > 0) {
                showMessage("Đang thử lại $resetCount từ lỗi...")
                resumeImportJob(jobId)
            } else {
                showMessage("Không có từ lỗi nào để thử lại.")
            }
        }
    }

    fun deleteImportJob(jobId: Long) {
        if (_fileImportState.value.activeJobId == jobId) {
            activeImportJob?.cancel()
        }
        viewModelScope.launch {
            batchImportManager.deleteJob(jobId)
            _fileImportState.update { state ->
                state.copy(
                    activeJobId = if (state.activeJobId == jobId) null else state.activeJobId,
                    inspectedFailedJobId = if (state.inspectedFailedJobId == jobId) null else state.inspectedFailedJobId
                )
            }
            showMessage("Đã xóa phiên nhập file")
        }
    }

    fun toggleInspectFailedItems(jobId: Long) {
        _fileImportState.update { state ->
            val next = if (state.inspectedFailedJobId == jobId) null else jobId
            state.copy(inspectedFailedJobId = next)
        }
    }

    // --- Deck CRUD ---

    fun createDeck(
        name: String,
        description: String = "",
        newLimit: Int = 20,
        reviewLimit: Int = 100,
        onCreated: ((Long) -> Unit)? = null
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = repository.createDeck(clean, description, newLimit, reviewLimit)
            cloudSyncManager.clearDeckDeletedTombstone(clean)
            showMessage("Đã tạo bộ thẻ \"$clean\"")
            onCreated?.invoke(id)
        }
    }

    fun updateDeck(deck: DeckEntity) {
        viewModelScope.launch {
            val previous = decks.value.firstOrNull { it.id == deck.id }
            repository.updateDeck(deck)
            if (previous != null && !previous.name.equals(deck.name.trim(), ignoreCase = true)) {
                val deckCards = allCards.value.filter { it.deckId == deck.id }
                cloudSyncManager.recordCardsDeletedOffline(deckCards.map { previous.name to it.lemma })
                cloudSyncManager.recordDeckDeletedOffline(previous.name)
                cloudSyncManager.clearDeckDeletedTombstone(deck.name.trim())
            }
            showMessage("Đã cập nhật bộ thẻ \"${deck.name}\"")
        }
    }

    fun deleteDeck(deck: DeckEntity) {
        viewModelScope.launch {
            val deckCards = allCards.value.filter { it.deckId == deck.id }
            repository.deleteDeck(deck.id)
            cloudSyncManager.recordCardsDeletedOffline(deckCards.map { deck.name to it.lemma })
            cloudSyncManager.recordDeckDeletedOffline(deck.name)
            showMessage("Đã xóa bộ thẻ \"${deck.name}\"")
        }
    }

    // --- Card CRUD & Duplicate Resolution ---

    fun startEditingCard(card: VocabCard) {
        _editingCard.value = card
    }

    fun closeEditingCard() {
        _editingCard.value = null
    }

    fun saveCard(
        card: VocabCard,
        duplicateAction: DuplicateAction? = null,
        onSuccess: (() -> Unit)? = null
    ) {
        saveCardSuccessCallback = onSuccess
        viewModelScope.launch {
            when (val outcome = repository.saveCard(card, duplicateAction)) {
                is SaveCardOutcome.Saved -> {
                    _duplicatePrompt.value = null
                    val wasEditing = card.id != 0L
                    _editingCard.value = null
                    val deckName = decks.value.firstOrNull { it.id == card.deckId }?.name.orEmpty()
                    if (deckName.isNotBlank()) {
                        cloudSyncManager.clearCardDeletedTombstone(deckName, card.lemma)
                    }
                    refreshActiveReviewCard(outcome.cardId)
                    showMessage(if (wasEditing) "Đã cập nhật thẻ \"${card.lemma}\"" else "Đã lưu thẻ \"${card.lemma}\"")
                    saveCardSuccessCallback?.invoke()
                    saveCardSuccessCallback = null
                }
                SaveCardOutcome.Skipped -> {
                    _duplicatePrompt.value = null
                    showMessage("Đã bỏ qua thẻ trùng \"${card.lemma}\"")
                    saveCardSuccessCallback?.invoke()
                    saveCardSuccessCallback = null
                }
                is SaveCardOutcome.DuplicateFound -> {
                    _duplicatePrompt.value = DuplicatePromptState(
                        pendingCard = card,
                        existingCard = outcome.existingCard
                    )
                }
            }
        }
    }

    fun resolveDuplicate(action: DuplicateAction) {
        val prompt = _duplicatePrompt.value ?: return
        saveCard(prompt.pendingCard, duplicateAction = action, onSuccess = saveCardSuccessCallback)
    }

    fun dismissDuplicatePrompt() {
        _duplicatePrompt.value = null
    }

    fun deleteCards(cardIds: List<Long>) {
        viewModelScope.launch {
            val deckMap = decks.value.associateBy { it.id }
            val toTombstone = allCards.value
                .filter { it.id in cardIds }
                .mapNotNull { c -> deckMap[c.deckId]?.name?.let { it to c.lemma } }
            repository.deleteCards(cardIds)
            cloudSyncManager.recordCardsDeletedOffline(toTombstone)
            showMessage("Đã xóa ${cardIds.size} thẻ")
        }
    }

    fun moveCards(cardIds: List<Long>, targetDeckId: Long) {
        viewModelScope.launch {
            repository.moveCards(cardIds, targetDeckId)
            showMessage("Đã chuyển ${cardIds.size} thẻ sang bộ mới")
        }
    }

    fun toggleSuspendCard(card: VocabCard) {
        viewModelScope.launch {
            val next = !card.isSuspended
            repository.setCardSuspended(card.id, next)
            showMessage(if (next) "Đã tạm ẩn thẻ \"${card.lemma}\"" else "Đã mở lại thẻ \"${card.lemma}\"")
        }
    }

    // --- Review Session (FSRS + 5 Study Modes) ---

    fun startDeckReview(deck: DeckEntity, mode: StudyMode = _selectedStudyMode.value) {
        viewModelScope.launch {
            val prefs = settings.value
            val queue = repository.buildReviewQueue(
                deckId = deck.id,
                leechOnly = false,
                globalNewLimit = prefs.dailyNewLimit,
                globalReviewLimit = prefs.dailyReviewLimit
            )
            if (queue.isEmpty()) {
                showMessage("Bộ \"${deck.name}\" không còn thẻ đến hạn hôm nay!")
                return@launch
            }
            val now = System.currentTimeMillis()
            val firstCard = queue.first()
            val modePayload = prepareModeState(firstCard, mode, allCards.value)
            _reviewSession.value = ReviewSessionState(
                isActive = true,
                sessionTitle = deck.name,
                deckId = deck.id,
                leechOnly = false,
                studyMode = mode,
                queue = queue,
                isAnswerShown = false,
                ratingPreviews = repository.previewRatings(firstCard, now),
                totalInitialCount = queue.size,
                reviewedCount = 0,
                correctCount = 0,
                cardShownAtMs = now,
                undoStack = emptyList(),
                isCompleted = false,
                typingInput = "",
                typingResult = null,
                quizChoices = modePayload.first,
                selectedQuizIndex = null,
                clozePrompt = modePayload.second
            )
        }
    }

    fun startLeechReview(mode: StudyMode = _selectedStudyMode.value) {
        viewModelScope.launch {
            val prefs = settings.value
            val queue = repository.buildReviewQueue(
                deckId = null,
                leechOnly = true,
                globalNewLimit = prefs.dailyNewLimit,
                globalReviewLimit = prefs.dailyReviewLimit
            )
            if (queue.isEmpty()) {
                showMessage("Không có từ hay quên nào cần luyện.")
                return@launch
            }
            val now = System.currentTimeMillis()
            val firstCard = queue.first()
            val modePayload = prepareModeState(firstCard, mode, allCards.value)
            _reviewSession.value = ReviewSessionState(
                isActive = true,
                sessionTitle = "Luyện từ hay quên",
                deckId = null,
                leechOnly = true,
                studyMode = mode,
                queue = queue,
                isAnswerShown = false,
                ratingPreviews = repository.previewRatings(firstCard, now),
                totalInitialCount = queue.size,
                reviewedCount = 0,
                correctCount = 0,
                cardShownAtMs = now,
                undoStack = emptyList(),
                isCompleted = false,
                typingInput = "",
                typingResult = null,
                quizChoices = modePayload.first,
                selectedQuizIndex = null,
                clozePrompt = modePayload.second
            )
        }
    }

    fun exitReviewSession() {
        ttsManager.stop()
        _reviewSession.value = ReviewSessionState()
    }

    fun updateTypingInput(text: String) {
        _reviewSession.update { it.copy(typingInput = text) }
    }

    fun appendFinnishChar(ch: String) {
        _reviewSession.update { it.copy(typingInput = it.typingInput + ch) }
    }

    fun submitTypedAnswer() {
        val session = _reviewSession.value
        val current = session.currentCard ?: return
        val expected = when (session.studyMode) {
            StudyMode.CLOZE -> session.clozePrompt?.expectedWord?.ifBlank { current.lemma } ?: current.lemma
            else -> current.lemma
        }
        val gradeResult = FinnishTypingGrader.grade(session.typingInput, expected)
        val previews = repository.previewRatings(current, System.currentTimeMillis())
        _reviewSession.update {
            it.copy(
                typingResult = gradeResult,
                isAnswerShown = true,
                ratingPreviews = previews
            )
        }
    }

    fun selectQuizOption(index: Int) {
        val session = _reviewSession.value
        val current = session.currentCard ?: return
        if (session.selectedQuizIndex != null || index !in session.quizChoices.indices) return
        val previews = repository.previewRatings(current, System.currentTimeMillis())
        _reviewSession.update {
            it.copy(
                selectedQuizIndex = index,
                isAnswerShown = true,
                ratingPreviews = previews
            )
        }
    }

    fun revealAnswer() {
        _reviewSession.update { session ->
            val current = session.currentCard ?: return@update session
            val previews = repository.previewRatings(current, System.currentTimeMillis())
            val computedTyping = if (
                session.typingResult == null &&
                session.typingInput.isNotBlank() &&
                (session.studyMode == StudyMode.VI_TO_FI ||
                    session.studyMode == StudyMode.DICTATION ||
                    session.studyMode == StudyMode.CLOZE)
            ) {
                val expected = if (session.studyMode == StudyMode.CLOZE) {
                    session.clozePrompt?.expectedWord?.ifBlank { current.lemma } ?: current.lemma
                } else current.lemma
                FinnishTypingGrader.grade(session.typingInput, expected)
            } else {
                session.typingResult
            }
            session.copy(
                isAnswerShown = true,
                ratingPreviews = previews,
                typingResult = computedTyping
            )
        }
    }

    fun gradeCurrentCard(rating: FsrsRating) {
        val session = _reviewSession.value
        val current = session.currentCard ?: return
        val now = System.currentTimeMillis()
        val durationMs = (now - session.cardShownAtMs).coerceAtLeast(300L)

        viewModelScope.launch {
            val receipt = repository.gradeCard(
                cardId = current.id,
                rating = rating,
                durationMs = durationMs,
                studyMode = session.studyMode,
                nowMs = now
            ) ?: return@launch

            val updatedCard = receipt.updatedCard
            val remaining = session.queue.drop(1).toMutableList()

            val reinsertWithinSession = (updatedCard.fsrsState == FsrsState.LEARNING ||
                updatedCard.fsrsState == FsrsState.RELEARNING) &&
                updatedCard.dueAt <= now + 15 * 60_000L

            if (reinsertWithinSession) {
                val insertPos = when (rating) {
                    FsrsRating.AGAIN -> minOf(1, remaining.size)
                    FsrsRating.HARD -> minOf(2, remaining.size)
                    else -> remaining.size
                }
                remaining.add(insertPos, updatedCard)
            }

            val wasCorrect = rating != FsrsRating.AGAIN
            val nextCard = remaining.firstOrNull()
            val nextNow = System.currentTimeMillis()
            val nextModePayload = nextCard?.let { prepareModeState(it, session.studyMode, allCards.value) }

            _reviewSession.update { currentSession ->
                currentSession.copy(
                    queue = remaining,
                    isAnswerShown = false,
                    ratingPreviews = nextCard?.let { repository.previewRatings(it, nextNow) } ?: emptyMap(),
                    reviewedCount = currentSession.reviewedCount + 1,
                    correctCount = currentSession.correctCount + if (wasCorrect) 1 else 0,
                    cardShownAtMs = nextNow,
                    undoStack = (currentSession.undoStack + ReviewUndoEntry(
                        receipt = receipt,
                        previousQueue = currentSession.queue,
                        wasCorrect = wasCorrect
                    )).takeLast(20),
                    isCompleted = remaining.isEmpty(),
                    typingInput = "",
                    typingResult = null,
                    quizChoices = nextModePayload?.first ?: emptyList(),
                    selectedQuizIndex = null,
                    clozePrompt = nextModePayload?.second
                )
            }
        }
    }

    fun undoLastReview() {
        val session = _reviewSession.value
        val last = session.undoStack.lastOrNull() ?: return
        viewModelScope.launch {
            val restored = repository.undoGrade(last.receipt)
            val restoredQueue = last.previousQueue.map { if (it.id == restored.id) restored else it }
            val now = System.currentTimeMillis()
            val topCard = restoredQueue.firstOrNull()
            val modePayload = topCard?.let { prepareModeState(it, session.studyMode, allCards.value) }
            _reviewSession.update {
                it.copy(
                    queue = restoredQueue,
                    isAnswerShown = false,
                    ratingPreviews = topCard?.let { c -> repository.previewRatings(c, now) } ?: emptyMap(),
                    reviewedCount = (it.reviewedCount - 1).coerceAtLeast(0),
                    correctCount = (it.correctCount - if (last.wasCorrect) 1 else 0).coerceAtLeast(0),
                    cardShownAtMs = now,
                    undoStack = it.undoStack.dropLast(1),
                    isCompleted = false,
                    typingInput = "",
                    typingResult = null,
                    quizChoices = modePayload?.first ?: emptyList(),
                    selectedQuizIndex = null,
                    clozePrompt = modePayload?.second
                )
            }
            showMessage("Đã hoàn tác lượt ôn \"${restored.lemma}\"")
        }
    }

    fun buryCurrentCardInReview() {
        val session = _reviewSession.value
        val current = session.currentCard ?: return
        viewModelScope.launch {
            repository.buryCardUntilTomorrow(current.id)
            removeCardFromReviewQueue(current.id)
            showMessage("Đã tạm ẩn \"${current.lemma}\" đến ngày mai")
        }
    }

    fun suspendCurrentCardInReview() {
        val session = _reviewSession.value
        val current = session.currentCard ?: return
        viewModelScope.launch {
            repository.setCardSuspended(current.id, true)
            removeCardFromReviewQueue(current.id)
            showMessage("Đã tạm ẩn vĩnh viễn \"${current.lemma}\"")
        }
    }

    private fun removeCardFromReviewQueue(cardId: Long) {
        val now = System.currentTimeMillis()
        _reviewSession.update { session ->
            val remaining = session.queue.filterNot { it.id == cardId }
            val nextCard = remaining.firstOrNull()
            val nextModePayload = nextCard?.let { prepareModeState(it, session.studyMode, allCards.value) }
            session.copy(
                queue = remaining,
                isAnswerShown = false,
                ratingPreviews = nextCard?.let { repository.previewRatings(it, now) } ?: emptyMap(),
                cardShownAtMs = now,
                isCompleted = remaining.isEmpty(),
                typingInput = "",
                typingResult = null,
                quizChoices = nextModePayload?.first ?: emptyList(),
                selectedQuizIndex = null,
                clozePrompt = nextModePayload?.second
            )
        }
    }

    private fun prepareModeState(
        card: VocabCard,
        mode: StudyMode,
        pool: List<VocabCard>
    ): Pair<List<QuizOption>, ClozePrompt?> {
        return when (mode) {
            StudyMode.QUIZ -> QuizQuestionGenerator.generateChoices(card, pool) to null
            StudyMode.CLOZE -> emptyList<QuizOption>() to ClozeQuestionGenerator.generate(card)
            else -> emptyList<QuizOption>() to null
        }
    }

    private suspend fun refreshActiveReviewCard(cardId: Long) {
        val session = _reviewSession.value
        if (!session.isActive) return
        val fresh = repository.getCardById(cardId) ?: return
        _reviewSession.update { current ->
            if (current.queue.none { it.id == cardId }) current
            else current.copy(queue = current.queue.map { if (it.id == cardId) fresh else it })
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeLookupJob?.cancel()
        activeImportJob?.cancel()
        activeOfflineSyncJob?.cancel()
        ttsManager.stop()
    }

    class Factory(
        private val repository: VocabRepository,
        private val settingsStore: SettingsDataStore,
        private val ttsManager: FinnishTtsManager,
        private val geminiService: GeminiDictionaryService,
        private val batchImportManager: BatchImportManager,
        private val backupExportManager: BackupExportManager,
        private val offlineQueueManager: OfflineLookupQueueManager,
        private val cloudSyncManager: CloudSyncManager,
        private val networkMonitor: NetworkMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = repository,
                settingsStore = settingsStore,
                ttsManager = ttsManager,
                geminiService = geminiService,
                batchImportManager = batchImportManager,
                backupExportManager = backupExportManager,
                offlineQueueManager = offlineQueueManager,
                cloudSyncManager = cloudSyncManager,
                networkMonitor = networkMonitor
            ) as T
        }
    }
}
