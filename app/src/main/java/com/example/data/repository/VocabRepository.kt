package com.example.data.repository

import com.example.data.local.CardDao
import com.example.data.local.CardEntity
import com.example.data.local.DeckDao
import com.example.data.local.DeckEntity
import com.example.data.local.ReviewLogDao
import com.example.data.local.ReviewLogEntity
import com.example.domain.fsrs.FsrsRating
import com.example.domain.fsrs.FsrsScheduleResult
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.fsrs.FsrsState
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.DuplicateAction
import com.example.domain.model.LinguisticsSerializer
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.StudyMode
import java.util.Calendar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.max

data class VocabCard(
    val id: Long = 0L,
    val deckId: Long,
    val lemma: String,
    val inputForm: String = "",
    val inputFormExplanation: String = "",
    val meanings: List<String> = emptyList(),
    val partOfSpeech: PartOfSpeech = PartOfSpeech.NOUN,
    val cefrLevel: CefrLevel = CefrLevel.A1,
    val sourceSentence: String = "",
    val tags: List<String> = emptyList(),
    val linguistics: CardLinguistics = CardLinguistics(),
    val needsCheck: Boolean = false,
    val fsrsState: FsrsState = FsrsState.NEW,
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
    val isLeech: Boolean get() = lapses >= FsrsScheduler.LEECH_LAPSE_THRESHOLD
    val primaryMeaning: String get() = meanings.firstOrNull().orEmpty()
}

data class DeckSummary(
    val deck: DeckEntity,
    val totalCards: Int,
    val newAvailable: Int,
    val learningDue: Int,
    val reviewDue: Int,
    val leechCount: Int
) {
    val totalDue: Int get() = newAvailable + learningDue + reviewDue
}

data class StudyOverview(
    val decks: List<DeckSummary>,
    val streakDays: Int,
    val reviewsToday: Int,
    val studyMinutesToday: Int,
    val totalLeechCards: Int
)

data class ForecastDay(
    val dayOffset: Int,
    val label: String,
    val dueCount: Int
)

data class StudyModeStat(
    val mode: StudyMode,
    val totalReviews: Int,
    val retentionPercent: Int
)

data class StatsSnapshot(
    val streakDays: Int,
    val reviewsToday: Int,
    val totalReviews: Int,
    val studyMinutesToday: Int,
    val totalStudyMinutes: Int,
    val retentionPercent: Int,
    val totalCards: Int,
    val newCards: Int,
    val learningCards: Int,
    val reviewCards: Int,
    val leechCards: Int,
    val suspendedCards: Int,
    val forecast30Days: List<ForecastDay>,
    val hardestCards: List<VocabCard>,
    val modeStats: List<StudyModeStat> = emptyList()
)

data class ReviewGradeReceipt(
    val previousEntity: CardEntity,
    val updatedCard: VocabCard,
    val insertedLogId: Long
)

sealed interface SaveCardOutcome {
    data class Saved(val cardId: Long) : SaveCardOutcome
    data object Skipped : SaveCardOutcome
    data class DuplicateFound(val existingCard: VocabCard) : SaveCardOutcome
}

class VocabRepository(
    private val deckDao: DeckDao,
    private val cardDao: CardDao,
    private val reviewLogDao: ReviewLogDao,
    private val scheduler: FsrsScheduler = FsrsScheduler()
) {
    val allDecks: Flow<List<DeckEntity>> = deckDao.observeAllDecks()

    val allCards: Flow<List<VocabCard>> = cardDao.observeAllCards().combine(deckDao.observeAllDecks()) { cards, _ ->
        cards.map { it.toDomain() }
    }

    fun observeStudyOverview(
        globalNewLimit: Int,
        globalReviewLimit: Int
    ): Flow<StudyOverview> {
        return combine(
            deckDao.observeAllDecks(),
            cardDao.observeAllCards(),
            reviewLogDao.observeAllLogs()
        ) { decks, cards, logs ->
            val now = System.currentTimeMillis()
            val startOfToday = startOfDayMs(now)
            val todayLogs = logs.filter { it.reviewedAt >= startOfToday }

            val summaries = decks.map { deck ->
                val deckCards = cards.filter { it.deckId == deck.id }
                val activeCards = deckCards.filter { !it.isSuspended && it.buriedUntil <= now }
                val newStudiedToday = todayLogs.count {
                    it.deckId == deck.id && it.stateBefore == FsrsState.NEW.code
                }
                val reviewStudiedToday = todayLogs.count {
                    it.deckId == deck.id && it.stateBefore == FsrsState.REVIEW.code
                }

                val effectiveNewLimit = minOf(deck.newLimitPerDay, globalNewLimit)
                val effectiveReviewLimit = minOf(deck.reviewLimitPerDay, globalReviewLimit)

                val newRemaining = max(0, effectiveNewLimit - newStudiedToday)
                val reviewRemaining = max(0, effectiveReviewLimit - reviewStudiedToday)

                val newCount = activeCards.count { it.state == FsrsState.NEW.code }
                val learningDue = activeCards.count {
                    (it.state == FsrsState.LEARNING.code || it.state == FsrsState.RELEARNING.code) &&
                        it.dueAt <= now
                }
                val reviewDueRaw = activeCards.count {
                    it.state == FsrsState.REVIEW.code && it.dueAt <= now
                }
                val leechCount = deckCards.count { !it.isSuspended && it.isLeech }

                DeckSummary(
                    deck = deck,
                    totalCards = deckCards.size,
                    newAvailable = minOf(newCount, newRemaining),
                    learningDue = learningDue,
                    reviewDue = minOf(reviewDueRaw, reviewRemaining),
                    leechCount = leechCount
                )
            }

            val studyMinutesToday = (todayLogs.sumOf { it.durationMs } / 60_000L).toInt()
            val totalLeeches = cards.count { !it.isSuspended && it.isLeech }

            StudyOverview(
                decks = summaries,
                streakDays = calculateStreakDays(logs, now),
                reviewsToday = todayLogs.size,
                studyMinutesToday = studyMinutesToday,
                totalLeechCards = totalLeeches
            )
        }
    }

    fun observeStats(): Flow<StatsSnapshot> {
        return combine(
            cardDao.observeAllCards(),
            reviewLogDao.observeAllLogs()
        ) { cards, logs ->
            val now = System.currentTimeMillis()
            val startOfToday = startOfDayMs(now)
            val todayLogs = logs.filter { it.reviewedAt >= startOfToday }

            val reviewOnlyLogs = logs.filter { it.stateBefore == FsrsState.REVIEW.code }
            val retentionPercent = if (reviewOnlyLogs.isEmpty()) {
                if (logs.isEmpty()) 0 else {
                    val passed = logs.count { it.rating != FsrsRating.AGAIN.value }
                    (passed * 100) / logs.size
                }
            } else {
                val passed = reviewOnlyLogs.count { it.rating != FsrsRating.AGAIN.value }
                (passed * 100) / reviewOnlyLogs.size
            }

            val forecast = build30DayForecast(cards, now)
            val hardest = cards
                .filter { it.reps > 0 || it.lapses > 0 }
                .sortedWith(
                    compareByDescending<CardEntity> { it.lapses }
                        .thenByDescending { it.difficulty }
                        .thenBy { it.stability }
                )
                .take(20)
                .map { it.toDomain() }

            val modeStats = StudyMode.entries.mapNotNull { mode ->
                val modeLogs = logs.filter { it.studyMode == mode.code }
                if (modeLogs.isEmpty()) null else {
                    val passed = modeLogs.count { it.rating != FsrsRating.AGAIN.value }
                    StudyModeStat(
                        mode = mode,
                        totalReviews = modeLogs.size,
                        retentionPercent = (passed * 100) / modeLogs.size
                    )
                }
            }

            StatsSnapshot(
                streakDays = calculateStreakDays(logs, now),
                reviewsToday = todayLogs.size,
                totalReviews = logs.size,
                studyMinutesToday = (todayLogs.sumOf { it.durationMs } / 60_000L).toInt(),
                totalStudyMinutes = (logs.sumOf { it.durationMs } / 60_000L).toInt(),
                retentionPercent = retentionPercent,
                totalCards = cards.size,
                newCards = cards.count { !it.isSuspended && it.state == FsrsState.NEW.code },
                learningCards = cards.count {
                    !it.isSuspended &&
                        (it.state == FsrsState.LEARNING.code || it.state == FsrsState.RELEARNING.code)
                },
                reviewCards = cards.count { !it.isSuspended && it.state == FsrsState.REVIEW.code },
                leechCards = cards.count { !it.isSuspended && it.isLeech },
                suspendedCards = cards.count { it.isSuspended },
                forecast30Days = forecast,
                hardestCards = hardest,
                modeStats = modeStats
            )
        }
    }

    suspend fun createDeck(
        name: String,
        description: String = "",
        newLimitPerDay: Int = 20,
        reviewLimitPerDay: Int = 100
    ): Long {
        val now = System.currentTimeMillis()
        return deckDao.insertDeck(
            DeckEntity(
                name = name.trim(),
                description = description.trim(),
                newLimitPerDay = newLimitPerDay.coerceIn(1, 200),
                reviewLimitPerDay = reviewLimitPerDay.coerceIn(5, 1000),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateDeck(deck: DeckEntity) {
        deckDao.updateDeck(deck.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteDeck(deckId: Long) {
        deckDao.deleteDeckById(deckId)
    }

    suspend fun getCardById(cardId: Long): VocabCard? =
        cardDao.getCardById(cardId)?.toDomain()

    suspend fun saveCard(
        card: VocabCard,
        duplicateAction: DuplicateAction? = null
    ): SaveCardOutcome {
        val cleanLemma = card.lemma.trim()
        require(cleanLemma.isNotEmpty()) { "Dạng gốc không được để trống" }

        if (card.id != 0L) {
            val existing = cardDao.getCardById(card.id)
            val entity = card.copy(lemma = cleanLemma).toEntity(existing)
            cardDao.updateCard(entity)
            return SaveCardOutcome.Saved(entity.id)
        }

        val duplicate = cardDao.findByLemmaInDeck(card.deckId, cleanLemma)
        if (duplicate != null) {
            if (duplicateAction == null) {
                return SaveCardOutcome.DuplicateFound(duplicate.toDomain())
            }
            return when (duplicateAction) {
                DuplicateAction.SKIP -> SaveCardOutcome.Skipped
                DuplicateAction.OVERWRITE -> {
                    val overwritten = card.copy(
                        id = duplicate.id,
                        lemma = cleanLemma
                    ).toEntity(existing = duplicate)
                    cardDao.updateCard(overwritten)
                    SaveCardOutcome.Saved(overwritten.id)
                }
                DuplicateAction.MERGE -> {
                    val existingDomain = duplicate.toDomain()
                    val mergedMeanings = (existingDomain.meanings + card.meanings)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinctBy { it.lowercase() }
                    val mergedTags = (existingDomain.tags + card.tags)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinctBy { it.lowercase() }
                    val mergedExamples = (existingDomain.linguistics.examples + card.linguistics.examples)
                        .distinctBy { it.finnish.trim().lowercase() }
                    val mergedCollocations = (existingDomain.linguistics.collocations + card.linguistics.collocations)
                        .distinctBy { it.trim().lowercase() }
                    val mergedRektio = (existingDomain.linguistics.rektio + card.linguistics.rektio)
                        .distinctBy { it.pattern.trim().lowercase() }
                    val mergedLinguistics = existingDomain.linguistics.copy(
                        nounAdj = card.linguistics.nounAdj?.takeIf { it.hasContent() }
                            ?: existingDomain.linguistics.nounAdj,
                        verb = card.linguistics.verb?.takeIf { it.hasContent() }
                            ?: existingDomain.linguistics.verb,
                        rektio = mergedRektio,
                        compoundParts = card.linguistics.compoundParts.ifEmpty {
                            existingDomain.linguistics.compoundParts
                        },
                        examples = mergedExamples,
                        collocations = mergedCollocations,
                        kirjakieliVsPuhekieli = card.linguistics.kirjakieliVsPuhekieli.ifBlank {
                            existingDomain.linguistics.kirjakieliVsPuhekieli
                        },
                        memoryTip = card.linguistics.memoryTip.ifBlank {
                            existingDomain.linguistics.memoryTip
                        }
                    )
                    val merged = existingDomain.copy(
                        inputForm = card.inputForm.ifBlank { existingDomain.inputForm },
                        inputFormExplanation = card.inputFormExplanation.ifBlank { existingDomain.inputFormExplanation },
                        meanings = mergedMeanings,
                        sourceSentence = card.sourceSentence.ifBlank { existingDomain.sourceSentence },
                        tags = mergedTags,
                        linguistics = mergedLinguistics
                    ).toEntity(existing = duplicate)
                    cardDao.updateCard(merged)
                    SaveCardOutcome.Saved(merged.id)
                }
            }
        }

        val insertedId = cardDao.insertCard(card.copy(lemma = cleanLemma).toEntity(existing = null))
        return SaveCardOutcome.Saved(insertedId)
    }

    suspend fun deleteCards(cardIds: List<Long>) {
        if (cardIds.isNotEmpty()) {
            cardDao.deleteCardsByIds(cardIds)
        }
    }

    suspend fun moveCards(cardIds: List<Long>, targetDeckId: Long) {
        if (cardIds.isNotEmpty()) {
            cardDao.moveCardsToDeck(cardIds, targetDeckId, System.currentTimeMillis())
        }
    }

    suspend fun setCardSuspended(cardId: Long, suspended: Boolean) {
        cardDao.setSuspended(cardId, suspended, System.currentTimeMillis())
    }

    suspend fun buryCardUntilTomorrow(cardId: Long) {
        val tomorrowStart = startOfDayMs(System.currentTimeMillis()) + FsrsScheduler.DAY_MS
        cardDao.setBuriedUntil(cardId, tomorrowStart, System.currentTimeMillis())
    }

    suspend fun buildReviewQueue(
        deckId: Long?,
        leechOnly: Boolean,
        globalNewLimit: Int,
        globalReviewLimit: Int
    ): List<VocabCard> {
        val now = System.currentTimeMillis()
        if (leechOnly) {
            return cardDao.getLeechCards(FsrsScheduler.LEECH_LAPSE_THRESHOLD)
                .filter { it.buriedUntil <= now }
                .map { it.toDomain() }
        }
        if (deckId == null) return emptyList()

        val deck = deckDao.getDeckById(deckId) ?: return emptyList()
        val startOfToday = startOfDayMs(now)
        val todayLogs = reviewLogDao.getDeckLogsSince(deckId, startOfToday)
        val newStudiedToday = todayLogs.count { it.stateBefore == FsrsState.NEW.code }
        val reviewStudiedToday = todayLogs.count { it.stateBefore == FsrsState.REVIEW.code }

        val newQuota = max(0, minOf(deck.newLimitPerDay, globalNewLimit) - newStudiedToday)
        val reviewQuota = max(0, minOf(deck.reviewLimitPerDay, globalReviewLimit) - reviewStudiedToday)

        val active = cardDao.getCardsInDeck(deckId).filter { !it.isSuspended && it.buriedUntil <= now }
        val learningDue = active
            .filter {
                (it.state == FsrsState.LEARNING.code || it.state == FsrsState.RELEARNING.code) &&
                    it.dueAt <= now
            }
            .sortedBy { it.dueAt }

        val reviewDue = active
            .filter { it.state == FsrsState.REVIEW.code && it.dueAt <= now }
            .sortedBy { it.dueAt }
            .take(reviewQuota)

        val newCards = active
            .filter { it.state == FsrsState.NEW.code }
            .sortedBy { it.createdAt }
            .take(newQuota)

        return (learningDue + reviewDue + newCards).map { it.toDomain() }
    }

    fun previewRatings(card: VocabCard, nowMs: Long = System.currentTimeMillis()): Map<FsrsRating, FsrsScheduleResult> {
        val entity = card.toEntity(existing = null)
        return scheduler.scheduleAll(entity.toFsrsState(), nowMs)
    }

    suspend fun gradeCard(
        cardId: Long,
        rating: FsrsRating,
        durationMs: Long,
        studyMode: StudyMode = StudyMode.FI_TO_VI,
        nowMs: Long = System.currentTimeMillis()
    ): ReviewGradeReceipt? {
        val current = cardDao.getCardById(cardId) ?: return null
        val beforeFsrs = current.toFsrsState()
        val result = scheduler.schedule(beforeFsrs, rating, nowMs)
        val updatedEntity = current.withFsrsState(result.nextState, nowMs)
        cardDao.updateCard(updatedEntity)

        val logId = reviewLogDao.insertLog(
            ReviewLogEntity(
                cardId = current.id,
                deckId = current.deckId,
                rating = rating.value,
                studyMode = studyMode.code,
                stateBefore = beforeFsrs.state.code,
                stateAfter = result.nextState.state.code,
                stabilityBefore = beforeFsrs.stability,
                stabilityAfter = result.nextState.stability,
                difficultyBefore = beforeFsrs.difficulty,
                difficultyAfter = result.nextState.difficulty,
                elapsedDays = result.nextState.elapsedDays,
                scheduledDays = result.nextState.scheduledDays,
                durationMs = durationMs.coerceIn(0L, 600_000L),
                reviewedAt = nowMs
            )
        )
        return ReviewGradeReceipt(
            previousEntity = current,
            updatedCard = updatedEntity.toDomain(),
            insertedLogId = logId
        )
    }

    suspend fun undoGrade(receipt: ReviewGradeReceipt): VocabCard {
        cardDao.updateCard(receipt.previousEntity)
        reviewLogDao.deleteLogById(receipt.insertedLogId)
        return receipt.previousEntity.toDomain()
    }

    private fun build30DayForecast(cards: List<CardEntity>, nowMs: Long): List<ForecastDay> {
        val todayStart = startOfDayMs(nowMs)
        val activeReview = cards.filter { !it.isSuspended && it.state != FsrsState.NEW.code }
        val cal = Calendar.getInstance()
        return (0 until 30).map { offset ->
            val dayStart = todayStart + offset * FsrsScheduler.DAY_MS
            val dayEnd = dayStart + FsrsScheduler.DAY_MS
            val count = if (offset == 0) {
                activeReview.count { it.dueAt < dayEnd }
            } else {
                activeReview.count { it.dueAt in dayStart until dayEnd }
            }
            cal.timeInMillis = dayStart
            val label = "${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}"
            ForecastDay(dayOffset = offset, label = label, dueCount = count)
        }
    }

    private fun calculateStreakDays(logs: List<ReviewLogEntity>, nowMs: Long): Int {
        if (logs.isEmpty()) return 0
        val reviewedDayStarts = logs.map { startOfDayMs(it.reviewedAt) }.toSet()
        val todayStart = startOfDayMs(nowMs)
        var cursor = if (todayStart in reviewedDayStarts) {
            todayStart
        } else if ((todayStart - FsrsScheduler.DAY_MS) in reviewedDayStarts) {
            todayStart - FsrsScheduler.DAY_MS
        } else {
            return 0
        }
        var streak = 0
        while (cursor in reviewedDayStarts) {
            streak++
            cursor -= FsrsScheduler.DAY_MS
        }
        return streak
    }

    private fun startOfDayMs(timeMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timeMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun CardEntity.toDomain(): VocabCard = VocabCard(
        id = id,
        deckId = deckId,
        lemma = lemma,
        inputForm = inputForm,
        inputFormExplanation = inputFormExplanation,
        meanings = LinguisticsSerializer.stringListFromJson(meaningsJson),
        partOfSpeech = PartOfSpeech.fromCode(partOfSpeech),
        cefrLevel = CefrLevel.fromCode(cefrLevel),
        sourceSentence = sourceSentence,
        tags = LinguisticsSerializer.stringListFromJson(tagsJson),
        linguistics = LinguisticsSerializer.fromJson(linguisticsJson),
        needsCheck = needsCheck,
        fsrsState = FsrsState.fromCode(state),
        dueAt = dueAt,
        stability = stability,
        difficulty = difficulty,
        elapsedDays = elapsedDays,
        scheduledDays = scheduledDays,
        reps = reps,
        lapses = lapses,
        lastReviewAt = lastReviewAt,
        isSuspended = isSuspended,
        buriedUntil = buriedUntil,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun VocabCard.toEntity(existing: CardEntity?): CardEntity {
        val now = System.currentTimeMillis()
        val cleanMeanings = meanings.map { it.trim() }.filter { it.isNotEmpty() }
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }
        val searchable = LinguisticsSerializer.buildSearchableForms(
            lemma = lemma,
            inputForm = inputForm,
            meanings = cleanMeanings,
            tags = cleanTags,
            linguistics = linguistics
        )
        return CardEntity(
            id = existing?.id ?: id,
            deckId = deckId,
            lemma = lemma.trim(),
            inputForm = inputForm.trim(),
            inputFormExplanation = inputFormExplanation.trim(),
            meaningsJson = LinguisticsSerializer.stringListToJson(cleanMeanings),
            partOfSpeech = partOfSpeech.code,
            cefrLevel = cefrLevel.code,
            sourceSentence = sourceSentence.trim(),
            tagsJson = LinguisticsSerializer.stringListToJson(cleanTags),
            linguisticsJson = LinguisticsSerializer.toJson(linguistics),
            searchableForms = searchable,
            needsCheck = needsCheck,
            state = existing?.state ?: fsrsState.code,
            dueAt = existing?.dueAt ?: dueAt,
            stability = existing?.stability ?: stability,
            difficulty = existing?.difficulty ?: difficulty,
            elapsedDays = existing?.elapsedDays ?: elapsedDays,
            scheduledDays = existing?.scheduledDays ?: scheduledDays,
            reps = existing?.reps ?: reps,
            lapses = existing?.lapses ?: lapses,
            lastReviewAt = existing?.lastReviewAt ?: lastReviewAt,
            isSuspended = existing?.isSuspended ?: isSuspended,
            buriedUntil = existing?.buriedUntil ?: buriedUntil,
            createdAt = existing?.createdAt ?: createdAt,
            updatedAt = now
        )
    }
}
