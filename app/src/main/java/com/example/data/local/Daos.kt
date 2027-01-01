package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks ORDER BY createdAt ASC")
    fun observeAllDecks(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks ORDER BY createdAt ASC")
    suspend fun getAllDecks(): List<DeckEntity>

    @Query("SELECT * FROM decks WHERE id = :deckId")
    suspend fun getDeckById(deckId: Long): DeckEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDeck(deck: DeckEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDecksReplace(decks: List<DeckEntity>)

    @Update
    suspend fun updateDeck(deck: DeckEntity)

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteDeckById(deckId: Long)

    @Query("DELETE FROM decks")
    suspend fun deleteAllDecks()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY updatedAt DESC")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY updatedAt DESC")
    fun observeCardsByDeck(deckId: Long): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE id = :cardId")
    suspend fun getCardById(cardId: Long): CardEntity?

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND LOWER(lemma) = LOWER(:lemma) LIMIT 1")
    suspend fun findByLemmaInDeck(deckId: Long, lemma: String): CardEntity?

    @Query("SELECT * FROM cards WHERE LOWER(lemma) = LOWER(:lemma) LIMIT 1")
    suspend fun findByLemmaAnywhere(lemma: String): CardEntity?

    @Query("SELECT * FROM cards WHERE deckId = :deckId")
    suspend fun getCardsInDeck(deckId: Long): List<CardEntity>

    @Query("SELECT * FROM cards WHERE lapses >= :threshold AND isSuspended = 0 ORDER BY lapses DESC, difficulty DESC")
    suspend fun getLeechCards(threshold: Int = 3): List<CardEntity>

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardsReplace(cards: List<CardEntity>)

    @Update
    suspend fun updateCard(card: CardEntity)

    @Delete
    suspend fun deleteCard(card: CardEntity)

    @Query("DELETE FROM cards WHERE id IN (:cardIds)")
    suspend fun deleteCardsByIds(cardIds: List<Long>)

    @Query("UPDATE cards SET deckId = :targetDeckId, updatedAt = :updatedAt WHERE id IN (:cardIds)")
    suspend fun moveCardsToDeck(cardIds: List<Long>, targetDeckId: Long, updatedAt: Long)

    @Query("UPDATE cards SET isSuspended = :suspended, updatedAt = :updatedAt WHERE id = :cardId")
    suspend fun setSuspended(cardId: Long, suspended: Boolean, updatedAt: Long)

    @Query("UPDATE cards SET buriedUntil = :buriedUntil, updatedAt = :updatedAt WHERE id = :cardId")
    suspend fun setBuriedUntil(cardId: Long, buriedUntil: Long, updatedAt: Long)
}

@Dao
interface ReviewLogDao {
    @Query("SELECT * FROM review_logs ORDER BY reviewedAt DESC")
    fun observeAllLogs(): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs WHERE reviewedAt >= :sinceMs ORDER BY reviewedAt ASC")
    fun observeLogsSince(sinceMs: Long): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs WHERE reviewedAt >= :sinceMs AND deckId = :deckId")
    suspend fun getDeckLogsSince(deckId: Long, sinceMs: Long): List<ReviewLogEntity>

    @Query("SELECT * FROM review_logs WHERE cardId = :cardId ORDER BY reviewedAt DESC")
    suspend fun getLogsForCard(cardId: Long): List<ReviewLogEntity>

    @Query("SELECT * FROM review_logs ORDER BY reviewedAt ASC")
    suspend fun getAllLogs(): List<ReviewLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ReviewLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogsReplace(logs: List<ReviewLogEntity>)

    @Query("DELETE FROM review_logs WHERE id = :logId")
    suspend fun deleteLogById(logId: Long)

    @Query("DELETE FROM review_logs")
    suspend fun deleteAllLogs()
}

@Dao
interface LookupCacheDao {
    @Query("SELECT * FROM lookup_cache WHERE queryKey = :queryKey LIMIT 1")
    suspend fun get(queryKey: String): LookupCacheEntity?

    @Query("SELECT * FROM lookup_cache")
    suspend fun getAll(): List<LookupCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LookupCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<LookupCacheEntity>)

    @Query("DELETE FROM lookup_cache")
    suspend fun deleteAll()
}

@Dao
interface OfflineQueueDao {
    @Query("SELECT * FROM offline_queue ORDER BY createdAt ASC")
    fun observeQueue(): Flow<List<OfflineQueueEntity>>

    @Query("SELECT * FROM offline_queue WHERE batchJobId = :jobId AND status = 'FAILED' ORDER BY id ASC")
    fun observeFailedForJob(jobId: Long): Flow<List<OfflineQueueEntity>>

    @Query("SELECT * FROM offline_queue WHERE status = :status ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getByStatus(status: String, limit: Int): List<OfflineQueueEntity>

    @Query("SELECT * FROM offline_queue WHERE batchJobId = :jobId AND status = 'PENDING' ORDER BY id ASC LIMIT :limit")
    suspend fun getPendingForJob(jobId: Long, limit: Int): List<OfflineQueueEntity>

    @Query("SELECT COUNT(*) FROM offline_queue WHERE batchJobId = :jobId AND status = :status")
    suspend fun countForJobByStatus(jobId: Long, status: String): Int

    @Query("UPDATE offline_queue SET status = 'PENDING' WHERE status = 'PROCESSING'")
    suspend fun resetProcessingToPending()

    @Query("UPDATE offline_queue SET status = 'PENDING', errorMessage = NULL WHERE batchJobId = :jobId AND status = 'FAILED'")
    suspend fun resetFailedToPendingForJob(jobId: Long): Int

    @Query("UPDATE offline_queue SET status = 'PROCESSING' WHERE id IN (:ids)")
    suspend fun markProcessing(ids: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<OfflineQueueEntity>)

    @Update
    suspend fun update(item: OfflineQueueEntity)

    @Query("SELECT * FROM offline_queue WHERE batchJobId IS NULL ORDER BY createdAt ASC")
    fun observeStandaloneQueue(): Flow<List<OfflineQueueEntity>>

    @Query("SELECT * FROM offline_queue WHERE batchJobId IS NULL AND status = 'PENDING' ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getPendingStandalone(limit: Int): List<OfflineQueueEntity>

    @Query("UPDATE offline_queue SET status = 'PENDING', errorMessage = NULL WHERE batchJobId IS NULL AND status = 'FAILED'")
    suspend fun resetFailedStandaloneToPending(): Int

    @Query("DELETE FROM offline_queue WHERE batchJobId IS NULL AND status = 'DONE'")
    suspend fun clearCompletedStandalone()

    @Query("DELETE FROM offline_queue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM offline_queue WHERE batchJobId = :jobId")
    suspend fun deleteByJobId(jobId: Long)
}

@Dao
interface ImportJobDao {
    @Query("SELECT * FROM import_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE id = :jobId LIMIT 1")
    suspend fun getById(jobId: Long): ImportJobEntity?

    @Query("UPDATE import_jobs SET status = 'PAUSED', updatedAt = :updatedAt WHERE status = 'RUNNING'")
    suspend fun pauseAllRunningJobs(updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(job: ImportJobEntity): Long

    @Update
    suspend fun update(job: ImportJobEntity)

    @Query("DELETE FROM import_jobs WHERE id = :jobId")
    suspend fun deleteById(jobId: Long)
}
