package com.example.data.offline

import com.example.data.ai.BatchLookupOutcome
import com.example.data.ai.BatchWordInput
import com.example.data.ai.BatchWordLookupGateway
import com.example.data.ai.BatchWordLookupResult
import com.example.data.ai.GeminiModelConfig
import com.example.data.importer.QueueItemStatus
import com.example.data.local.OfflineQueueDao
import com.example.data.local.OfflineQueueEntity
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.VocabRepository
import com.example.domain.model.DuplicateAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class OfflineSyncSummary(
    val savedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val pausedByNetwork: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Persists words added while offline (batchJobId == null) in Room and
 * automatically looks them up with Gemini and saves cards once online.
 */
class OfflineLookupQueueManager(
    private val offlineQueueDao: OfflineQueueDao,
    private val vocabRepository: VocabRepository,
    private val lookupGateway: BatchWordLookupGateway
) {
    companion object {
        private const val SYNC_BATCH_SIZE = 15
    }

    fun observeStandaloneQueue(): Flow<List<OfflineQueueEntity>> =
        offlineQueueDao.observeStandaloneQueue()

    suspend fun enqueueWords(
        words: List<String>,
        deckId: Long,
        sourceSentence: String = ""
    ): Int = withContext(Dispatchers.IO) {
        val cleanWords = words.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        if (cleanWords.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        val entities = cleanWords.map { w ->
            OfflineQueueEntity(
                rawInput = w,
                deckId = deckId,
                sourceSentence = sourceSentence.trim(),
                hintMeaning = "",
                batchJobId = null,
                status = QueueItemStatus.PENDING,
                errorMessage = null,
                retryCount = 0,
                createdAt = now
            )
        }
        offlineQueueDao.insertAll(entities)
        entities.size
    }

    suspend fun removeItem(id: Long) = withContext(Dispatchers.IO) {
        offlineQueueDao.deleteById(id)
    }

    suspend fun retryFailedItems(): Int = withContext(Dispatchers.IO) {
        offlineQueueDao.resetFailedStandaloneToPending()
    }

    suspend fun processPendingQueue(
        preferredModel: String = GeminiModelConfig.DEFAULT_MODEL,
        customApiKey: String = "",
        onStatusUpdate: (String) -> Unit = {}
    ): OfflineSyncSummary {
        var totalSaved = 0
        var totalSkipped = 0
        var totalFailed = 0

        while (true) {
            val batch = withContext(Dispatchers.IO) {
                val pending = offlineQueueDao.getPendingStandalone(SYNC_BATCH_SIZE)
                if (pending.isNotEmpty()) {
                    offlineQueueDao.markProcessing(pending.map { it.id })
                }
                pending
            }

            if (batch.isEmpty()) {
                withContext(Dispatchers.IO) {
                    offlineQueueDao.clearCompletedStandalone()
                }
                return OfflineSyncSummary(
                    savedCount = totalSaved,
                    skippedCount = totalSkipped,
                    failedCount = totalFailed
                )
            }

            onStatusUpdate("Đang đồng bộ ${batch.size} từ trong hàng đợi ngoại tuyến...")
            val inputs = batch.map { BatchWordInput(word = it.rawInput, hintMeaning = it.hintMeaning) }

            when (
                val outcome = lookupGateway.lookupBatch(
                    items = inputs,
                    preferredModel = preferredModel,
                    customApiKey = customApiKey,
                    onStatusUpdate = onStatusUpdate
                )
            ) {
                is BatchLookupOutcome.Success -> {
                    withContext(Dispatchers.IO) {
                        for (item in batch) {
                            val res = outcome.resultsByLowerWord[item.rawInput.trim().lowercase()]
                            when (res) {
                                is BatchWordLookupResult.Found -> {
                                    val card = res.candidate.toVocabCard(
                                        deckId = item.deckId,
                                        sourceSentence = item.sourceSentence
                                    )
                                    when (vocabRepository.saveCard(card, duplicateAction = DuplicateAction.MERGE)) {
                                        is SaveCardOutcome.Saved -> totalSaved++
                                        SaveCardOutcome.Skipped, is SaveCardOutcome.DuplicateFound -> totalSkipped++
                                    }
                                    offlineQueueDao.deleteById(item.id)
                                }
                                is BatchWordLookupResult.Invalid -> {
                                    totalFailed++
                                    offlineQueueDao.update(
                                        item.copy(
                                            status = QueueItemStatus.FAILED,
                                            errorMessage = res.messageVi,
                                            retryCount = item.retryCount + 1
                                        )
                                    )
                                }
                                null -> {
                                    totalFailed++
                                    offlineQueueDao.update(
                                        item.copy(
                                            status = QueueItemStatus.FAILED,
                                            errorMessage = "Không nhận được phản hồi cho \"${item.rawInput}\".",
                                            retryCount = item.retryCount + 1
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                is BatchLookupOutcome.Failure -> {
                    withContext(Dispatchers.IO) {
                        batch.forEach { item ->
                            offlineQueueDao.update(item.copy(status = QueueItemStatus.PENDING))
                        }
                    }
                    return OfflineSyncSummary(
                        savedCount = totalSaved,
                        skippedCount = totalSkipped,
                        failedCount = totalFailed,
                        pausedByNetwork = outcome.isNetworkError || outcome.isTransient,
                        errorMessage = outcome.messageVi
                    )
                }
            }
        }
    }
}
