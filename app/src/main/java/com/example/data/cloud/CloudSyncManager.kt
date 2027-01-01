package com.example.data.cloud

import androidx.room.withTransaction
import com.example.data.local.CardEntity
import com.example.data.local.DeckEntity
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.domain.model.ThemePreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CloudSyncSummary(
    val pulledDecks: Int = 0,
    val pushedDecks: Int = 0,
    val pulledCards: Int = 0,
    val pushedCards: Int = 0,
    val pulledLogs: Int = 0,
    val pushedLogs: Int = 0,
    val deletedRemoteItems: Int = 0,
    val syncedAtMs: Long = System.currentTimeMillis()
)

enum class CloudSyncStatus {
    IDLE,
    SYNCING,
    SYNCED,
    OFFLINE_LOCAL,
    ERROR
}

data class CloudSyncUiState(
    val status: CloudSyncStatus = CloudSyncStatus.IDLE,
    val lastSyncedAtMs: Long = 0L,
    val lastSummary: CloudSyncSummary? = null,
    val errorMessage: String? = null
)

/**
 * Offline-first two-way sync engine between local Room SQLite + SettingsDataStore and Cloud Firestore.
 *
 * Room remains the instant primary store so studying, FSRS grading, adding, and editing work 100%
 * offline with zero delay. When signed in with Google and online, CloudSyncManager reconciles
 * profiles, decks, cards (with FSRS progress conflict resolution), review logs, and offline delete
 * tombstones cleanly across devices.
 */
class CloudSyncManager(
    private val database: SuomiKorttiDatabase,
    private val settingsStore: SettingsDataStore,
    private val cloudGatewayProvider: () -> CloudStorageGateway
) {
    constructor(
        database: SuomiKorttiDatabase,
        settingsStore: SettingsDataStore,
        cloudGateway: CloudStorageGateway
    ) : this(database, settingsStore, { cloudGateway })

    private val syncMutex = Mutex()

    suspend fun recordDeckDeletedOffline(deckName: String) {
        if (deckName.isBlank()) return
        settingsStore.addPendingDeletedDeckId(CloudIdGenerator.deckDocId(deckName))
    }

    suspend fun clearDeckDeletedTombstone(deckName: String) {
        if (deckName.isBlank()) return
        settingsStore.removePendingDeletedDeckId(CloudIdGenerator.deckDocId(deckName))
    }

    suspend fun recordCardsDeletedOffline(deckNameToLemmas: List<Pair<String, String>>) {
        val ids = deckNameToLemmas
            .filter { it.first.isNotBlank() && it.second.isNotBlank() }
            .map { (deckName, lemma) -> CloudIdGenerator.cardDocId(deckName, lemma) }
        settingsStore.addPendingDeletedCardIds(ids)
    }

    suspend fun clearCardDeletedTombstone(deckName: String, lemma: String) {
        if (deckName.isBlank() || lemma.isBlank()) return
        settingsStore.removePendingDeletedCardId(CloudIdGenerator.cardDocId(deckName, lemma))
    }

    suspend fun syncAll(user: SignedInUser): Result<CloudSyncSummary> = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val uid = user.uid
                require(uid.isNotBlank()) { "UID không hợp lệ." }
                val cloudGateway = cloudGatewayProvider()

                var deletedRemote = 0

                // 1. Flush offline delete tombstones first so deleted items aren't resurrected
                val pendingDeletedDecks = settingsStore.getPendingDeletedDeckIds()
                for (deckDocId in pendingDeletedDecks) {
                    val res = cloudGateway.deleteDeck(uid, deckDocId)
                    if (res.isSuccess) {
                        settingsStore.removePendingDeletedDeckId(deckDocId)
                        deletedRemote++
                    } else {
                        return@withContext Result.failure(res.exceptionOrNull()!!)
                    }
                }

                val pendingDeletedCards = settingsStore.getPendingDeletedCardIds()
                for (cardDocId in pendingDeletedCards) {
                    val res = cloudGateway.deleteCard(uid, cardDocId)
                    if (res.isSuccess) {
                        settingsStore.removePendingDeletedCardId(cardDocId)
                        deletedRemote++
                    } else {
                        return@withContext Result.failure(res.exceptionOrNull()!!)
                    }
                }

                // 2. Sync user profile & study preferences
                val localSettings = settingsStore.getCurrentSettings()
                val remoteProfile = cloudGateway.getUserProfile(uid).getOrThrow()
                if (remoteProfile == null) {
                    val newProfile = CloudUserProfile.fromUserAndSettings(user, localSettings)
                    cloudGateway.upsertUserProfile(uid, newProfile, existsAlready = false).getOrThrow()
                } else {
                    if (remoteProfile.clientUpdatedAt > localSettings.settingsUpdatedAt) {
                        settingsStore.applyRemotePreferences(
                            themePreference = ThemePreference.fromCode(remoteProfile.themePreference),
                            dailyNewLimit = remoteProfile.dailyNewLimit,
                            dailyReviewLimit = remoteProfile.dailyReviewLimit,
                            dailyGoalReviews = remoteProfile.dailyGoalReviews,
                            ttsSpeechRate = remoteProfile.ttsSpeechRate.toFloat(),
                            geminiModel = remoteProfile.geminiModel,
                            remoteUpdatedAt = remoteProfile.clientUpdatedAt
                        )
                    } else {
                        val updatedProfile = CloudUserProfile.fromUserAndSettings(user, localSettings)
                        cloudGateway.upsertUserProfile(uid, updatedProfile, existsAlready = true).getOrThrow()
                    }
                }

                // 3. Pull remote decks & merge with local Room decks
                val remoteDecks = cloudGateway.getDecks(uid).getOrThrow()
                val remoteDeckByDocId = remoteDecks.associateBy {
                    it.id.ifBlank { CloudIdGenerator.deckDocId(it.name) }
                }

                var pulledDecks = 0
                var pushedDecks = 0

                val decksToPush = mutableListOf<Pair<CloudDeck, Boolean>>()
                database.withTransaction {
                    val localDecks = database.deckDao().getAllDecks()
                    val localDeckByDocId = localDecks.associateBy { CloudIdGenerator.deckDocId(it.name) }.toMutableMap()

                    // Remote -> Local
                    for ((docId, rDeck) in remoteDeckByDocId) {
                        val lDeck = localDeckByDocId[docId]
                        if (lDeck == null) {
                            val insertedId = database.deckDao().insertDeck(
                                DeckEntity(
                                    name = rDeck.name.trim(),
                                    description = rDeck.description.trim(),
                                    newLimitPerDay = rDeck.newLimitPerDay.coerceIn(1, 500),
                                    reviewLimitPerDay = rDeck.reviewLimitPerDay.coerceIn(1, 2000),
                                    createdAt = rDeck.clientCreatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                    updatedAt = rDeck.clientUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                            )
                            localDeckByDocId[docId] = DeckEntity(
                                id = insertedId,
                                name = rDeck.name.trim(),
                                description = rDeck.description.trim(),
                                newLimitPerDay = rDeck.newLimitPerDay,
                                reviewLimitPerDay = rDeck.reviewLimitPerDay,
                                createdAt = rDeck.clientCreatedAt,
                                updatedAt = rDeck.clientUpdatedAt
                            )
                            pulledDecks++
                        } else if (rDeck.clientUpdatedAt > lDeck.updatedAt) {
                            database.deckDao().updateDeck(
                                lDeck.copy(
                                    name = rDeck.name.trim(),
                                    description = rDeck.description.trim(),
                                    newLimitPerDay = rDeck.newLimitPerDay.coerceIn(1, 500),
                                    reviewLimitPerDay = rDeck.reviewLimitPerDay.coerceIn(1, 2000),
                                    updatedAt = rDeck.clientUpdatedAt
                                )
                            )
                            pulledDecks++
                        }
                    }

                    // Local -> Remote candidates
                    val refreshedLocalDecks = database.deckDao().getAllDecks()
                    for (lDeck in refreshedLocalDecks) {
                        val docId = CloudIdGenerator.deckDocId(lDeck.name)
                        val rDeck = remoteDeckByDocId[docId]
                        if (rDeck == null) {
                            decksToPush.add(CloudDeck.fromEntity(uid, lDeck) to false)
                        } else if (lDeck.updatedAt > rDeck.clientUpdatedAt) {
                            decksToPush.add(CloudDeck.fromEntity(uid, lDeck) to true)
                        }
                    }
                }

                for ((deck, existsAlready) in decksToPush) {
                    cloudGateway.upsertDeck(uid, deck, existsAlready).getOrThrow()
                    pushedDecks++
                }

                // Refresh local deck lookup maps after deck reconciliation
                val allLocalDecks = database.deckDao().getAllDecks()
                val deckById = allLocalDecks.associateBy { it.id }
                val deckByDocId = allLocalDecks.associateBy { CloudIdGenerator.deckDocId(it.name) }

                // 4. Pull remote cards & merge with local Room cards
                val remoteCards = cloudGateway.getCards(uid).getOrThrow()
                val remoteCardByDocId = remoteCards.associateBy {
                    it.id.ifBlank { CloudIdGenerator.cardDocId(it.deckName, it.lemma) }
                }

                var pulledCards = 0
                var pushedCards = 0
                val cardsToPush = mutableListOf<Pair<CloudCard, Boolean>>()

                database.withTransaction {
                    val localCards = database.cardDao().getAllCards()
                    val localCardByDocId = HashMap<String, CardEntity>()
                    for (lc in localCards) {
                        val dName = deckById[lc.deckId]?.name ?: continue
                        localCardByDocId[CloudIdGenerator.cardDocId(dName, lc.lemma)] = lc
                    }

                    // Remote -> Local
                    for ((cardDocId, rCard) in remoteCardByDocId) {
                        val targetDeck = deckByDocId[rCard.deckCloudId]
                            ?: deckByDocId[CloudIdGenerator.deckDocId(rCard.deckName)]
                            ?: continue

                        val lCard = localCardByDocId[cardDocId]
                        if (lCard == null) {
                            val entity = rCard.toRoomEntity(localDeckId = targetDeck.id, existingLocalId = 0L)
                            val insertedId = database.cardDao().insertCard(entity)
                            localCardByDocId[cardDocId] = entity.copy(id = insertedId)
                            pulledCards++
                        } else if (shouldRemoteCardWin(local = lCard, remote = rCard)) {
                            val merged = mergeRemoteCardIntoLocal(
                                local = lCard,
                                remote = rCard,
                                targetDeckId = targetDeck.id
                            )
                            database.cardDao().updateCard(merged)
                            localCardByDocId[cardDocId] = merged
                            pulledCards++
                        }
                    }

                    // Local -> Remote candidates
                    val refreshedLocalCards = database.cardDao().getAllCards()
                    for (lCard in refreshedLocalCards) {
                        val dName = deckById[lCard.deckId]?.name ?: continue
                        val cardDocId = CloudIdGenerator.cardDocId(dName, lCard.lemma)
                        val rCard = remoteCardByDocId[cardDocId]
                        if (rCard == null) {
                            cardsToPush.add(CloudCard.fromEntity(uid, dName, lCard) to false)
                        } else if (shouldLocalCardPush(local = lCard, remote = rCard)) {
                            cardsToPush.add(CloudCard.fromEntity(uid, dName, lCard) to true)
                        }
                    }
                }

                for ((card, existsAlready) in cardsToPush) {
                    cloudGateway.upsertCard(uid, card, existsAlready).getOrThrow()
                    pushedCards++
                }

                // 5. Merge append-only review logs (union across devices)
                val remoteLogs = cloudGateway.getReviewLogs(uid).getOrThrow()
                val remoteLogByDocId = remoteLogs.associateBy {
                    it.id.ifBlank {
                        CloudIdGenerator.reviewLogDocId(it.deckName, it.cardLemma, it.reviewedAt)
                    }
                }

                var pulledLogs = 0
                var pushedLogs = 0
                val logsToPush = mutableListOf<CloudReviewLog>()

                val finalCards = database.cardDao().getAllCards()
                val cardById = finalCards.associateBy { it.id }
                val cardByDocId = finalCards.mapNotNull { c ->
                    val dName = deckById[c.deckId]?.name ?: return@mapNotNull null
                    CloudIdGenerator.cardDocId(dName, c.lemma) to c
                }.toMap()

                database.withTransaction {
                    val existingLocalLogs = database.reviewLogDao().getAllLogs()
                    val existingKeys = existingLocalLogs.mapNotNull { log ->
                        val dName = deckById[log.deckId]?.name ?: return@mapNotNull null
                        val lemma = cardById[log.cardId]?.lemma ?: return@mapNotNull null
                        CloudIdGenerator.reviewLogDocId(dName, lemma, log.reviewedAt)
                    }.toHashSet()

                    val toInsertLocally = mutableListOf<com.example.data.local.ReviewLogEntity>()
                    for ((logDocId, rLog) in remoteLogByDocId) {
                        if (logDocId !in existingKeys) {
                            val localDeck = deckByDocId[rLog.deckCloudId]
                                ?: deckByDocId[CloudIdGenerator.deckDocId(rLog.deckName)]
                                ?: continue
                            val localCard = cardByDocId[rLog.cardCloudId]
                                ?: cardByDocId[CloudIdGenerator.cardDocId(rLog.deckName, rLog.cardLemma)]
                                ?: continue
                            toInsertLocally.add(rLog.toRoomEntity(localDeck.id, localCard.id))
                            existingKeys.add(logDocId)
                        }
                    }

                    if (toInsertLocally.isNotEmpty()) {
                        database.reviewLogDao().insertLogsReplace(toInsertLocally)
                        pulledLogs = toInsertLocally.size
                    }

                    for (log in existingLocalLogs) {
                        val dName = deckById[log.deckId]?.name ?: continue
                        val lemma = cardById[log.cardId]?.lemma ?: continue
                        val docId = CloudIdGenerator.reviewLogDocId(dName, lemma, log.reviewedAt)
                        if (docId !in remoteLogByDocId) {
                            logsToPush.add(CloudReviewLog.fromEntity(uid, dName, lemma, log))
                        }
                    }
                }

                for (log in logsToPush) {
                    cloudGateway.createReviewLog(uid, log).getOrThrow()
                    pushedLogs++
                }

                val nowMs = System.currentTimeMillis()
                settingsStore.setLastCloudSyncAt(nowMs)

                Result.success(
                    CloudSyncSummary(
                        pulledDecks = pulledDecks,
                        pushedDecks = pushedDecks,
                        pulledCards = pulledCards,
                        pushedCards = pushedCards,
                        pulledLogs = pulledLogs,
                        pushedLogs = pushedLogs,
                        deletedRemoteItems = deletedRemote,
                        syncedAtMs = nowMs
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /**
     * Applies remote snapshot updates into local Room when realtime listeners detect another device's edits.
     */
    suspend fun applyRemoteDecksSnapshot(remoteDecks: List<CloudDeck>) = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val pendingDeleted = settingsStore.getPendingDeletedDeckIds()
            database.withTransaction {
                val localByDocId = database.deckDao().getAllDecks()
                    .associateBy { CloudIdGenerator.deckDocId(it.name) }
                for (rDeck in remoteDecks) {
                    val docId = rDeck.id.ifBlank { CloudIdGenerator.deckDocId(rDeck.name) }
                    if (docId in pendingDeleted) continue
                    val lDeck = localByDocId[docId]
                    if (lDeck == null) {
                        database.deckDao().insertDeck(
                            DeckEntity(
                                name = rDeck.name.trim(),
                                description = rDeck.description.trim(),
                                newLimitPerDay = rDeck.newLimitPerDay.coerceIn(1, 500),
                                reviewLimitPerDay = rDeck.reviewLimitPerDay.coerceIn(1, 2000),
                                createdAt = rDeck.clientCreatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                                updatedAt = rDeck.clientUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                    } else if (rDeck.clientUpdatedAt > lDeck.updatedAt) {
                        database.deckDao().updateDeck(
                            lDeck.copy(
                                name = rDeck.name.trim(),
                                description = rDeck.description.trim(),
                                newLimitPerDay = rDeck.newLimitPerDay.coerceIn(1, 500),
                                reviewLimitPerDay = rDeck.reviewLimitPerDay.coerceIn(1, 2000),
                                updatedAt = rDeck.clientUpdatedAt
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun applyRemoteCardsSnapshot(remoteCards: List<CloudCard>) = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val pendingDeleted = settingsStore.getPendingDeletedCardIds()
            database.withTransaction {
                val localDecks = database.deckDao().getAllDecks()
                val deckById = localDecks.associateBy { it.id }
                val deckByDocId = localDecks.associateBy { CloudIdGenerator.deckDocId(it.name) }
                val localCardByDocId = database.cardDao().getAllCards().mapNotNull { c ->
                    val dName = deckById[c.deckId]?.name ?: return@mapNotNull null
                    CloudIdGenerator.cardDocId(dName, c.lemma) to c
                }.toMap()

                for (rCard in remoteCards) {
                    val cardDocId = rCard.id.ifBlank { CloudIdGenerator.cardDocId(rCard.deckName, rCard.lemma) }
                    if (cardDocId in pendingDeleted) continue
                    val targetDeck = deckByDocId[rCard.deckCloudId]
                        ?: deckByDocId[CloudIdGenerator.deckDocId(rCard.deckName)]
                        ?: continue
                    val lCard = localCardByDocId[cardDocId]
                    if (lCard == null) {
                        database.cardDao().insertCard(rCard.toRoomEntity(targetDeck.id))
                    } else if (shouldRemoteCardWin(lCard, rCard)) {
                        database.cardDao().updateCard(mergeRemoteCardIntoLocal(lCard, rCard, targetDeck.id))
                    }
                }
            }
        }
    }

    companion object {
        internal fun shouldRemoteCardWin(local: CardEntity, remote: CloudCard): Boolean {
            val remoteLastReview = remote.lastReviewAt ?: 0L
            val localLastReview = local.lastReviewAt ?: 0L
            if (remoteLastReview > localLastReview) return true
            if (remote.reps > local.reps) return true
            return remote.clientUpdatedAt > local.updatedAt
        }

        internal fun shouldLocalCardPush(local: CardEntity, remote: CloudCard): Boolean {
            val localLastReview = local.lastReviewAt ?: 0L
            val remoteLastReview = remote.lastReviewAt ?: 0L
            if (localLastReview > remoteLastReview) return true
            if (local.reps > remote.reps) return true
            return local.updatedAt > remote.clientUpdatedAt
        }

        /**
         * Merges remote card content & FSRS progress into local entity without losing
         * whichever side has newer FSRS review progress.
         */
        internal fun mergeRemoteCardIntoLocal(
            local: CardEntity,
            remote: CloudCard,
            targetDeckId: Long
        ): CardEntity {
            val remoteEntity = remote.toRoomEntity(localDeckId = targetDeckId, existingLocalId = local.id)
            val localLastReview = local.lastReviewAt ?: 0L
            val remoteLastReview = remote.lastReviewAt ?: 0L
            val keepLocalFsrs = localLastReview > remoteLastReview ||
                (localLastReview == remoteLastReview && local.reps > remote.reps)

            val contentSource = if (remote.clientUpdatedAt >= local.updatedAt) remoteEntity else local
            return if (keepLocalFsrs) {
                contentSource.copy(
                    id = local.id,
                    deckId = targetDeckId,
                    state = local.state,
                    dueAt = local.dueAt,
                    stability = local.stability,
                    difficulty = local.difficulty,
                    elapsedDays = local.elapsedDays,
                    scheduledDays = local.scheduledDays,
                    reps = local.reps,
                    lapses = local.lapses,
                    lastReviewAt = local.lastReviewAt,
                    updatedAt = maxOf(local.updatedAt, remote.clientUpdatedAt)
                )
            } else {
                contentSource.copy(
                    id = local.id,
                    deckId = targetDeckId,
                    state = remoteEntity.state,
                    dueAt = remoteEntity.dueAt,
                    stability = remoteEntity.stability,
                    difficulty = remoteEntity.difficulty,
                    elapsedDays = remoteEntity.elapsedDays,
                    scheduledDays = remoteEntity.scheduledDays,
                    reps = remoteEntity.reps,
                    lapses = remoteEntity.lapses,
                    lastReviewAt = remoteEntity.lastReviewAt,
                    updatedAt = maxOf(local.updatedAt, remote.clientUpdatedAt)
                )
            }
        }
    }
}
