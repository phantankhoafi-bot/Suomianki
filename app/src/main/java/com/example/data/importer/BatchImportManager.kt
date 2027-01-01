package com.example.data.importer

import com.example.data.ai.BatchLookupOutcome
import com.example.data.ai.BatchWordInput
import com.example.data.ai.BatchWordLookupGateway
import com.example.data.ai.BatchWordLookupResult
import com.example.data.ai.GeminiModelConfig
import com.example.data.local.ImportJobDao
import com.example.data.local.ImportJobEntity
import com.example.data.local.OfflineQueueDao
import com.example.data.local.OfflineQueueEntity
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.VocabRepository
import com.example.domain.model.DuplicateAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

object ImportJobStatus {
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val DONE = "DONE"
    const val COMPLETED_WITH_ERRORS = "COMPLETED_WITH_ERRORS"
}

object QueueItemStatus {
    const val PENDING = "PENDING"
    const val PROCESSING = "PROCESSING"
    const val DONE = "DONE"
    const val FAILED = "FAILED"
}

sealed interface BatchRunOutcome {
    data class Completed(val job: ImportJobEntity) : BatchRunOutcome
    data class PausedByError(
        val job: ImportJobEntity,
        val messageVi: String,
        val isNetworkError: Boolean
    ) : BatchRunOutcome
    data object JobNotFound : BatchRunOutcome
}

class BatchImportManager(
    private val importJobDao: ImportJobDao,
    private val offlineQueueDao: OfflineQueueDao,
    private val vocabRepository: VocabRepository,
    private val lookupGateway: BatchWordLookupGateway
) {
    companion object {
        const val BATCH_SIZE = 15
        private const val INSERT_CHUNK_SIZE = 500
    }

    fun observeJobs(): Flow<List<ImportJobEntity>> = importJobDao.observeJobs()

    fun observeFailedItems(jobId: Long): Flow<List<OfflineQueueEntity>> =
        offlineQueueDao.observeFailedForJob(jobId)

    suspend fun getJobById(jobId: Long): ImportJobEntity? = importJobDao.getById(jobId)

    /**
     * Called on app launch so any job interrupted by app close/process death
     * can be safely resumed from the exact batch where it stopped.
     */
    suspend fun recoverInterruptedJobs() = withContext(Dispatchers.IO) {
        offlineQueueDao.resetProcessingToPending()
        importJobDao.pauseAllRunningJobs(System.currentTimeMillis())
    }

    suspend fun enqueueParsedFile(
        parsed: ParsedFileResult,
        deckId: Long
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val jobId = importJobDao.insert(
            ImportJobEntity(
                fileName = parsed.fileName,
                deckId = deckId,
                totalLines = parsed.validRows.size,
                processedLines = 0,
                successCount = 0,
                skippedCount = 0,
                failedCount = 0,
                status = ImportJobStatus.PAUSED,
                createdAt = now,
                updatedAt = now
            )
        )

        parsed.validRows.chunked(INSERT_CHUNK_SIZE).forEach { chunk ->
            val entities = chunk.map { row ->
                OfflineQueueEntity(
                    rawInput = row.word,
                    deckId = deckId,
                    sourceSentence = "",
                    hintMeaning = row.hintMeaning,
                    batchJobId = jobId,
                    status = QueueItemStatus.PENDING,
                    errorMessage = null,
                    retryCount = 0,
                    createdAt = now
                )
            }
            offlineQueueDao.insertAll(entities)
        }
        jobId
    }

    suspend fun prepareRetryFailed(jobId: Long): Int = withContext(Dispatchers.IO) {
        val job = importJobDao.getById(jobId) ?: return@withContext 0
        val resetCount = offlineQueueDao.resetFailedToPendingForJob(jobId)
        if (resetCount > 0) {
            val updatedJob = job.copy(
                failedCount = 0,
                processedLines = (job.successCount + job.skippedCount).coerceAtMost(job.totalLines),
                status = ImportJobStatus.PAUSED,
                updatedAt = System.currentTimeMillis()
            )
            importJobDao.update(updatedJob)
        }
        resetCount
    }

    suspend fun deleteJob(jobId: Long) = withContext(Dispatchers.IO) {
        offlineQueueDao.deleteByJobId(jobId)
        importJobDao.deleteById(jobId)
    }

    suspend fun runJob(
        jobId: Long,
        duplicateAction: DuplicateAction = DuplicateAction.SKIP,
        preferredModel: String = GeminiModelConfig.DEFAULT_MODEL,
        customApiKey: String = "",
        onStatusUpdate: (String) -> Unit = {}
    ): BatchRunOutcome {
        var job = withContext(Dispatchers.IO) {
            val existing = importJobDao.getById(jobId) ?: return@withContext null
            offlineQueueDao.resetProcessingToPending()
            val running = existing.copy(
                status = ImportJobStatus.RUNNING,
                updatedAt = System.currentTimeMillis()
            )
            importJobDao.update(running)
            running
        } ?: return BatchRunOutcome.JobNotFound

        try {
            while (true) {
                currentCoroutineContext().ensureActive()

                val batch = withContext(Dispatchers.IO) {
                    val items = offlineQueueDao.getPendingForJob(jobId, BATCH_SIZE)
                    if (items.isNotEmpty()) {
                        offlineQueueDao.markProcessing(items.map { it.id })
                    }
                    items
                }

                if (batch.isEmpty()) {
                    val finished = withContext(Dispatchers.IO) {
                        val finalStatus = if (job.failedCount > 0) {
                            ImportJobStatus.COMPLETED_WITH_ERRORS
                        } else {
                            ImportJobStatus.DONE
                        }
                        val doneJob = job.copy(
                            processedLines = (job.successCount + job.skippedCount + job.failedCount)
                                .coerceAtMost(job.totalLines),
                            status = finalStatus,
                            updatedAt = System.currentTimeMillis()
                        )
                        importJobDao.update(doneJob)
                        doneJob
                    }
                    onStatusUpdate("")
                    return BatchRunOutcome.Completed(finished)
                }

                val startIndex = job.processedLines + 1
                val endIndex = (job.processedLines + batch.size).coerceAtMost(job.totalLines)
                onStatusUpdate("Đang xử lý từ $startIndex–$endIndex / ${job.totalLines} (lô ${batch.size} từ)...")

                val inputs = batch.map { BatchWordInput(word = it.rawInput, hintMeaning = it.hintMeaning) }
                val outcome = lookupGateway.lookupBatch(
                    items = inputs,
                    preferredModel = preferredModel,
                    customApiKey = customApiKey,
                    onStatusUpdate = onStatusUpdate
                )

                when (outcome) {
                    is BatchLookupOutcome.Success -> {
                        var batchSuccess = 0
                        var batchSkipped = 0
                        var batchFailed = 0

                        withContext(Dispatchers.IO) {
                            for (queueItem in batch) {
                                val lookupRes = outcome.resultsByLowerWord[queueItem.rawInput.trim().lowercase()]
                                when (lookupRes) {
                                    is BatchWordLookupResult.Found -> {
                                        val card = lookupRes.candidate.toVocabCard(
                                            deckId = job.deckId,
                                            sourceSentence = queueItem.sourceSentence
                                        )
                                        when (vocabRepository.saveCard(card, duplicateAction = duplicateAction)) {
                                            is SaveCardOutcome.Saved -> {
                                                batchSuccess++
                                                offlineQueueDao.update(
                                                    queueItem.copy(
                                                        status = QueueItemStatus.DONE,
                                                        errorMessage = null
                                                    )
                                                )
                                            }
                                            SaveCardOutcome.Skipped -> {
                                                batchSkipped++
                                                offlineQueueDao.update(
                                                    queueItem.copy(
                                                        status = QueueItemStatus.DONE,
                                                        errorMessage = null
                                                    )
                                                )
                                            }
                                            is SaveCardOutcome.DuplicateFound -> {
                                                batchSkipped++
                                                offlineQueueDao.update(
                                                    queueItem.copy(
                                                        status = QueueItemStatus.DONE,
                                                        errorMessage = null
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    is BatchWordLookupResult.Invalid -> {
                                        batchFailed++
                                        offlineQueueDao.update(
                                            queueItem.copy(
                                                status = QueueItemStatus.FAILED,
                                                errorMessage = lookupRes.messageVi,
                                                retryCount = queueItem.retryCount + 1
                                            )
                                        )
                                    }
                                    null -> {
                                        batchFailed++
                                        offlineQueueDao.update(
                                            queueItem.copy(
                                                status = QueueItemStatus.FAILED,
                                                errorMessage = "Không nhận được kết quả cho \"${queueItem.rawInput}\".",
                                                retryCount = queueItem.retryCount + 1
                                            )
                                        )
                                    }
                                }
                            }

                            val nextSuccess = job.successCount + batchSuccess
                            val nextSkipped = job.skippedCount + batchSkipped
                            val nextFailed = job.failedCount + batchFailed
                            job = job.copy(
                                successCount = nextSuccess,
                                skippedCount = nextSkipped,
                                failedCount = nextFailed,
                                processedLines = (nextSuccess + nextSkipped + nextFailed)
                                    .coerceAtMost(job.totalLines),
                                updatedAt = System.currentTimeMillis()
                            )
                            importJobDao.update(job)
                        }
                    }

                    is BatchLookupOutcome.Failure -> {
                        val shouldPause = outcome.isNetworkError ||
                            outcome.isTransient ||
                            "401" in outcome.messageVi ||
                            "403" in outcome.messageVi ||
                            "API key" in outcome.messageVi

                        if (shouldPause) {
                            val pausedJob = withContext(Dispatchers.IO) {
                                batch.forEach { item ->
                                    offlineQueueDao.update(
                                        item.copy(status = QueueItemStatus.PENDING)
                                    )
                                }
                                val paused = job.copy(
                                    status = ImportJobStatus.PAUSED,
                                    updatedAt = System.currentTimeMillis()
                                )
                                importJobDao.update(paused)
                                paused
                            }
                            onStatusUpdate("")
                            return BatchRunOutcome.PausedByError(
                                job = pausedJob,
                                messageVi = outcome.messageVi,
                                isNetworkError = outcome.isNetworkError
                            )
                        } else {
                            withContext(Dispatchers.IO) {
                                batch.forEach { item ->
                                    offlineQueueDao.update(
                                        item.copy(
                                            status = QueueItemStatus.FAILED,
                                            errorMessage = outcome.messageVi,
                                            retryCount = item.retryCount + 1
                                        )
                                    )
                                }
                                val nextFailed = job.failedCount + batch.size
                                job = job.copy(
                                    failedCount = nextFailed,
                                    processedLines = (job.successCount + job.skippedCount + nextFailed)
                                        .coerceAtMost(job.totalLines),
                                    updatedAt = System.currentTimeMillis()
                                )
                                importJobDao.update(job)
                            }
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                offlineQueueDao.resetProcessingToPending()
                val latest = importJobDao.getById(jobId)
                if (latest != null && latest.status == ImportJobStatus.RUNNING) {
                    importJobDao.update(
                        latest.copy(
                            status = ImportJobStatus.PAUSED,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            throw ce
        }
    }
}
