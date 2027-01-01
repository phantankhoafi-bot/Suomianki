package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudStorageGateway
import com.example.data.cloud.CloudSyncManager
import com.example.data.cloud.CloudSyncStatus
import com.example.data.cloud.CloudSyncUiState
import com.example.data.cloud.SignedInUser
import com.example.data.cloud.formatFriendlySyncError
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.util.NetworkMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UID-scoped ViewModel instantiated ONLY when a user is authenticated with Google (keyed by uid).
 * Orchestrates automatic two-way offline-first cloud sync and realtime Firestore snapshot listeners.
 */
class CloudSyncViewModel(
    private val user: SignedInUser,
    private val syncManager: CloudSyncManager,
    private val cloudGateway: CloudStorageGateway,
    private val database: SuomiKorttiDatabase,
    private val settingsStore: SettingsDataStore,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val _syncState = MutableStateFlow(
        CloudSyncUiState(
            status = if (networkMonitor.checkCurrentlyOnline()) CloudSyncStatus.IDLE else CloudSyncStatus.OFFLINE_LOCAL
        )
    )
    val syncState: StateFlow<CloudSyncUiState> = _syncState.asStateFlow()

    private var realtimeDecksJob: Job? = null
    private var realtimeCardsJob: Job? = null
    private var autoSyncDebounceJob: Job? = null
    private var activeManualSyncJob: Job? = null
    private var isApplyingRemoteSnapshot = false

    init {
        viewModelScope.launch {
            val savedSettings = settingsStore.getCurrentSettings()
            _syncState.update { it.copy(lastSyncedAtMs = savedSettings.lastCloudSyncAt) }
        }

        // React to connectivity changes: sync immediately when coming back online
        viewModelScope.launch {
            networkMonitor.isOnline
                .collect { online ->
                    if (online) {
                        triggerSync(showSuccessOnlyOnChange = true)
                        startRealtimeListeners()
                    } else {
                        stopRealtimeListeners()
                        _syncState.update {
                            it.copy(
                                status = CloudSyncStatus.OFFLINE_LOCAL,
                                errorMessage = null
                            )
                        }
                    }
                }
        }

        // Watch local Room & settings mutations and schedule a debounced cloud push when online
        viewModelScope.launch {
            combine(
                database.deckDao().observeAllDecks(),
                database.cardDao().observeAllCards(),
                database.reviewLogDao().observeAllLogs(),
                settingsStore.settingsFlow
            ) { decks, cards, logs, prefs ->
                listOf(
                    decks.size,
                    decks.maxOfOrNull { it.updatedAt } ?: 0L,
                    cards.size,
                    cards.maxOfOrNull { it.updatedAt } ?: 0L,
                    logs.size,
                    prefs.settingsUpdatedAt
                )
            }
                .distinctUntilChanged()
                .drop(1) // Skip initial cold emission (handled by initial sync above)
                .collect {
                    if (isApplyingRemoteSnapshot) return@collect
                    if (!networkMonitor.checkCurrentlyOnline()) {
                        _syncState.update { it.copy(status = CloudSyncStatus.OFFLINE_LOCAL) }
                        return@collect
                    }
                    scheduleDebouncedSync()
                }
        }
    }

    private fun startRealtimeListeners() {
        if (realtimeDecksJob?.isActive == true && realtimeCardsJob?.isActive == true) return
        stopRealtimeListeners()

        realtimeDecksJob = viewModelScope.launch {
            cloudGateway.observeDecks(user.uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing remote decks", root)
                    _syncState.update {
                        it.copy(
                            status = if (networkMonitor.checkCurrentlyOnline()) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE_LOCAL,
                            errorMessage = formatFriendlySyncError(root)
                        )
                    }
                }
                .collect { remoteDecks ->
                    isApplyingRemoteSnapshot = true
                    try {
                        syncManager.applyRemoteDecksSnapshot(remoteDecks)
                    } finally {
                        isApplyingRemoteSnapshot = false
                    }
                }
        }

        realtimeCardsJob = viewModelScope.launch {
            cloudGateway.observeCards(user.uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing remote cards", root)
                    _syncState.update {
                        it.copy(
                            status = if (networkMonitor.checkCurrentlyOnline()) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE_LOCAL,
                            errorMessage = formatFriendlySyncError(root)
                        )
                    }
                }
                .collect { remoteCards ->
                    isApplyingRemoteSnapshot = true
                    try {
                        syncManager.applyRemoteCardsSnapshot(remoteCards)
                    } finally {
                        isApplyingRemoteSnapshot = false
                    }
                }
        }
    }

    fun stopRealtimeListeners() {
        autoSyncDebounceJob?.cancel()
        autoSyncDebounceJob = null
        realtimeDecksJob?.cancel()
        realtimeDecksJob = null
        realtimeCardsJob?.cancel()
        realtimeCardsJob = null
    }

    private fun scheduleDebouncedSync() {
        autoSyncDebounceJob?.cancel()
        autoSyncDebounceJob = viewModelScope.launch {
            delay(2_500L)
            triggerSync(showSuccessOnlyOnChange = true)
        }
    }

    fun triggerSync(
        showSuccessOnlyOnChange: Boolean = false,
        onCompleteMessage: ((String) -> Unit)? = null
    ) {
        if (!networkMonitor.checkCurrentlyOnline()) {
            _syncState.update {
                it.copy(
                    status = CloudSyncStatus.OFFLINE_LOCAL,
                    errorMessage = null
                )
            }
            if (!showSuccessOnlyOnChange) {
                onCompleteMessage?.invoke("Đang ngoại tuyến — dữ liệu vẫn lưu an toàn trên máy và sẽ tự đồng bộ khi có mạng.")
            }
            return
        }

        if (activeManualSyncJob?.isActive == true) return
        activeManualSyncJob = viewModelScope.launch {
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }
            isApplyingRemoteSnapshot = true
            val result = try {
                syncManager.syncAll(user)
            } finally {
                isApplyingRemoteSnapshot = false
            }

            result.fold(
                onSuccess = { summary ->
                    _syncState.update {
                        it.copy(
                            status = CloudSyncStatus.SYNCED,
                            lastSyncedAtMs = summary.syncedAtMs,
                            lastSummary = summary,
                            errorMessage = null
                        )
                    }
                    if (!showSuccessOnlyOnChange) {
                        val totalMoved = summary.pulledDecks + summary.pushedDecks +
                            summary.pulledCards + summary.pushedCards +
                            summary.pulledLogs + summary.pushedLogs + summary.deletedRemoteItems
                        val msg = if (totalMoved == 0) {
                            "Dữ liệu đã đồng bộ mới nhất với tài khoản Google."
                        } else {
                            "Đã đồng bộ đám mây: nhận ${summary.pulledDecks} bộ / ${summary.pulledCards} thẻ, đẩy ${summary.pushedDecks} bộ / ${summary.pushedCards} thẻ."
                        }
                        onCompleteMessage?.invoke(msg)
                    }
                },
                onFailure = { error ->
                    val friendly = formatFriendlySyncError(error)
                    _syncState.update {
                        it.copy(
                            status = if (networkMonitor.checkCurrentlyOnline()) CloudSyncStatus.ERROR else CloudSyncStatus.OFFLINE_LOCAL,
                            errorMessage = friendly
                        )
                    }
                    if (!showSuccessOnlyOnChange) {
                        onCompleteMessage?.invoke(friendly)
                    }
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopRealtimeListeners()
        activeManualSyncJob?.cancel()
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}
