package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.fsrs.FsrsCardState
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.fsrs.FsrsState

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val newLimitPerDay: Int = 20,
    val reviewLimitPerDay: Int = 100,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deckId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["deckId"]),
        Index(value = ["lemma"]),
        Index(value = ["state", "dueAt"])
    ]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deckId: Long,
    val lemma: String,
    val inputForm: String = "",
    val inputFormExplanation: String = "",
    val meaningsJson: String = "[]",
    val partOfSpeech: String = "noun",
    val cefrLevel: String = "A1",
    val sourceSentence: String = "",
    val tagsJson: String = "[]",
    val linguisticsJson: String = "{}",
    val searchableForms: String = "",
    val needsCheck: Boolean = false,
    // FSRS scheduling columns
    val state: Int = FsrsState.NEW.code,
    val dueAt: Long = System.currentTimeMillis(),
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val elapsedDays: Int = 0,
    val scheduledDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewAt: Long? = null,
    val isSuspended: Boolean = false,
    val buriedUntil: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isLeech: Boolean
        get() = lapses >= FsrsScheduler.LEECH_LAPSE_THRESHOLD

    fun toFsrsState(): FsrsCardState = FsrsCardState(
        state = FsrsState.fromCode(state),
        dueAt = dueAt,
        stability = stability,
        difficulty = difficulty,
        elapsedDays = elapsedDays,
        scheduledDays = scheduledDays,
        reps = reps,
        lapses = lapses,
        lastReviewAt = lastReviewAt
    )

    fun withFsrsState(fsrs: FsrsCardState, updatedAtMs: Long = System.currentTimeMillis()): CardEntity = copy(
        state = fsrs.state.code,
        dueAt = fsrs.dueAt,
        stability = fsrs.stability,
        difficulty = fsrs.difficulty,
        elapsedDays = fsrs.elapsedDays,
        scheduledDays = fsrs.scheduledDays,
        reps = fsrs.reps,
        lapses = fsrs.lapses,
        lastReviewAt = fsrs.lastReviewAt,
        updatedAt = updatedAtMs
    )
}

@Entity(
    tableName = "review_logs",
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["cardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cardId"]),
        Index(value = ["deckId"]),
        Index(value = ["reviewedAt"])
    ]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cardId: Long,
    val deckId: Long,
    val rating: Int,
    val studyMode: String = "FI_TO_VI",
    val stateBefore: Int,
    val stateAfter: Int,
    val stabilityBefore: Double,
    val stabilityAfter: Double,
    val difficultyBefore: Double,
    val difficultyAfter: Double,
    val elapsedDays: Int,
    val scheduledDays: Int,
    val durationMs: Long,
    val reviewedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "lookup_cache")
data class LookupCacheEntity(
    @PrimaryKey val queryKey: String,
    val responseJson: String,
    val modelUsed: String,
    val cachedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "offline_queue",
    indices = [Index(value = ["status"]), Index(value = ["batchJobId"])]
)
data class OfflineQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rawInput: String,
    val deckId: Long,
    val sourceSentence: String = "",
    val hintMeaning: String = "",
    val batchJobId: Long? = null,
    val status: String = "PENDING",
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "import_jobs")
data class ImportJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val deckId: Long,
    val totalLines: Int,
    val processedLines: Int = 0,
    val successCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val status: String = "RUNNING",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
