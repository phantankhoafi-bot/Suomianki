package com.example.domain.fsrs

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * FSRS-5 spaced repetition algorithm ported faithfully from ts-fsrs.
 * Supports 4 grades (Again/Hard/Good/Easy), learning/relearning steps,
 * stability/difficulty/retrievability math, and leech tracking.
 */
enum class FsrsState(val code: Int, val labelVi: String) {
    NEW(0, "Mới"),
    LEARNING(1, "Đang học"),
    REVIEW(2, "Cần ôn"),
    RELEARNING(3, "Học lại");

    companion object {
        fun fromCode(code: Int): FsrsState =
            entries.firstOrNull { it.code == code } ?: NEW
    }
}

enum class FsrsRating(val value: Int, val labelVi: String) {
    AGAIN(1, "Quên"),
    HARD(2, "Khó"),
    GOOD(3, "Nhớ"),
    EASY(4, "Dễ");

    companion object {
        fun fromValue(value: Int): FsrsRating =
            entries.firstOrNull { it.value == value } ?: GOOD
    }
}

data class FsrsParameters(
    val requestRetention: Double = 0.9,
    val maximumInterval: Int = 36500,
    // Default FSRS-5 weights (matching ts-fsrs v4/v5 default parameters)
    val w: DoubleArray = doubleArrayOf(
        0.40255, 1.18385, 3.173, 15.69105,
        7.1949, 0.5345, 1.4604, 0.0046,
        1.54575, 0.1192, 1.01925, 1.9395,
        0.11, 0.29605, 2.2698, 0.2315,
        2.9898, 0.51655, 0.6621
    )
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FsrsParameters) return false
        return requestRetention == other.requestRetention &&
            maximumInterval == other.maximumInterval &&
            w.contentEquals(other.w)
    }

    override fun hashCode(): Int {
        var result = requestRetention.hashCode()
        result = 31 * result + maximumInterval
        result = 31 * result + w.contentHashCode()
        return result
    }
}

data class FsrsCardState(
    val state: FsrsState = FsrsState.NEW,
    val dueAt: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val elapsedDays: Int = 0,
    val scheduledDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewAt: Long? = null
)

data class FsrsScheduleResult(
    val rating: FsrsRating,
    val nextState: FsrsCardState,
    val intervalMs: Long
)

class FsrsScheduler(
    private val params: FsrsParameters = FsrsParameters()
) {
    companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
        const val LEECH_LAPSE_THRESHOLD = 3

        private const val DECAY = -0.5
        private val FACTOR = 0.9.pow(1.0 / DECAY) - 1.0 // 19.0 / 81.0

        fun formatIntervalVi(intervalMs: Long): String {
            val minutes = max(1L, (intervalMs + 30_000L) / MINUTE_MS)
            if (minutes < 60L) {
                return "$minutes phút"
            }
            val hours = minutes / 60.0
            if (hours < 24.0) {
                val roundedHours = hours.roundToInt()
                return "$roundedHours giờ"
            }
            val days = intervalMs.toDouble() / DAY_MS
            if (days < 30.0) {
                val roundedDays = max(1, days.roundToInt())
                return "$roundedDays ngày"
            }
            if (days < 365.0) {
                val months = days / 30.0
                return if (months < 10.0) {
                    val formatted = String.format(java.util.Locale.US, "%.1f", months).replace(".0", "").replace(".", ",")
                    "$formatted tháng"
                } else {
                    "${months.roundToInt()} tháng"
                }
            }
            val years = days / 365.0
            val formatted = String.format(java.util.Locale.US, "%.1f", years).replace(".0", "").replace(".", ",")
            return "$formatted năm"
        }
    }

    fun scheduleAll(card: FsrsCardState, nowMs: Long): Map<FsrsRating, FsrsScheduleResult> {
        return FsrsRating.entries.associateWith { rating ->
            schedule(card, rating, nowMs)
        }
    }

    fun schedule(card: FsrsCardState, rating: FsrsRating, nowMs: Long): FsrsScheduleResult {
        val elapsedDays = if (card.state == FsrsState.NEW || card.lastReviewAt == null) {
            0
        } else {
            max(0, ((nowMs - card.lastReviewAt) / DAY_MS).toInt())
        }

        val reps = card.reps + 1

        return when (card.state) {
            FsrsState.NEW -> scheduleNew(card, rating, nowMs, reps)
            FsrsState.LEARNING, FsrsState.RELEARNING -> scheduleLearning(card, rating, nowMs, elapsedDays, reps)
            FsrsState.REVIEW -> scheduleReview(card, rating, nowMs, elapsedDays, reps)
        }
    }

    private fun scheduleNew(
        card: FsrsCardState,
        rating: FsrsRating,
        nowMs: Long,
        reps: Int
    ): FsrsScheduleResult {
        val stability = initStability(rating)
        val difficulty = initDifficulty(rating)

        return when (rating) {
            FsrsRating.AGAIN -> {
                val intervalMs = 1L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.LEARNING,
                        dueAt = nowMs + intervalMs,
                        stability = stability,
                        difficulty = difficulty,
                        elapsedDays = 0,
                        scheduledDays = 0,
                        reps = reps,
                        lapses = card.lapses,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.HARD -> {
                val intervalMs = 5L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.LEARNING,
                        dueAt = nowMs + intervalMs,
                        stability = stability,
                        difficulty = difficulty,
                        elapsedDays = 0,
                        scheduledDays = 0,
                        reps = reps,
                        lapses = card.lapses,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.GOOD -> {
                val intervalMs = 10L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.LEARNING,
                        dueAt = nowMs + intervalMs,
                        stability = stability,
                        difficulty = difficulty,
                        elapsedDays = 0,
                        scheduledDays = 0,
                        reps = reps,
                        lapses = card.lapses,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.EASY -> {
                val easyDays = nextInterval(stability)
                val intervalMs = easyDays * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = stability,
                        difficulty = difficulty,
                        elapsedDays = 0,
                        scheduledDays = easyDays,
                        reps = reps,
                        lapses = card.lapses,
                        lastReviewAt = nowMs
                    )
                )
            }
        }
    }

    private fun scheduleLearning(
        card: FsrsCardState,
        rating: FsrsRating,
        nowMs: Long,
        elapsedDays: Int,
        reps: Int
    ): FsrsScheduleResult {
        val currentStability = if (card.stability > 0.0) card.stability else initStability(FsrsRating.GOOD)
        val currentDifficulty = if (card.difficulty > 0.0) card.difficulty else initDifficulty(FsrsRating.GOOD)

        val nextS = shortTermStability(currentStability, rating)
        val nextD = nextDifficulty(currentDifficulty, rating)

        return when (rating) {
            FsrsRating.AGAIN -> {
                val intervalMs = 5L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = card.state,
                        dueAt = nowMs + intervalMs,
                        stability = nextS,
                        difficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = 0,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.HARD -> {
                val intervalMs = 10L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = card.state,
                        dueAt = nowMs + intervalMs,
                        stability = nextS,
                        difficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = 0,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.GOOD -> {
                val goodDays = nextInterval(nextS)
                val intervalMs = goodDays * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = nextS,
                        difficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = goodDays,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.EASY -> {
                val goodDays = nextInterval(shortTermStability(currentStability, FsrsRating.GOOD))
                val easyDays = max(nextInterval(nextS), goodDays + 1)
                val intervalMs = easyDays * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = nextS,
                        difficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = easyDays,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
        }
    }

    private fun scheduleReview(
        card: FsrsCardState,
        rating: FsrsRating,
        nowMs: Long,
        elapsedDays: Int,
        reps: Int
    ): FsrsScheduleResult {
        val currentS = max(card.stability, 0.1)
        val currentD = clampDifficulty(if (card.difficulty > 0.0) card.difficulty else initDifficulty(FsrsRating.GOOD))
        val retrievability = forgettingCurve(elapsedDays, currentS)

        val hardS = nextRecallStability(currentD, currentS, retrievability, FsrsRating.HARD)
        val goodS = nextRecallStability(currentD, currentS, retrievability, FsrsRating.GOOD)
        val easyS = nextRecallStability(currentD, currentS, retrievability, FsrsRating.EASY)
        val againS = nextForgetStability(currentD, currentS, retrievability)

        var hardInterval = nextInterval(hardS)
        var goodInterval = nextInterval(goodS)
        hardInterval = min(hardInterval, goodInterval)
        goodInterval = max(goodInterval, hardInterval + 1)
        val easyInterval = max(nextInterval(easyS), goodInterval + 1)

        return when (rating) {
            FsrsRating.AGAIN -> {
                val intervalMs = 10L * MINUTE_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.RELEARNING,
                        dueAt = nowMs + intervalMs,
                        stability = againS,
                        difficulty = nextDifficulty(currentD, FsrsRating.AGAIN),
                        elapsedDays = elapsedDays,
                        scheduledDays = 0,
                        reps = reps,
                        lapses = card.lapses + 1,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.HARD -> {
                val intervalMs = hardInterval * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = hardS,
                        difficulty = nextDifficulty(currentD, FsrsRating.HARD),
                        elapsedDays = elapsedDays,
                        scheduledDays = hardInterval,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.GOOD -> {
                val intervalMs = goodInterval * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = goodS,
                        difficulty = nextDifficulty(currentD, FsrsRating.GOOD),
                        elapsedDays = elapsedDays,
                        scheduledDays = goodInterval,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
            FsrsRating.EASY -> {
                val intervalMs = easyInterval * DAY_MS
                FsrsScheduleResult(
                    rating = rating,
                    intervalMs = intervalMs,
                    nextState = card.copy(
                        state = FsrsState.REVIEW,
                        dueAt = nowMs + intervalMs,
                        stability = easyS,
                        difficulty = nextDifficulty(currentD, FsrsRating.EASY),
                        elapsedDays = elapsedDays,
                        scheduledDays = easyInterval,
                        reps = reps,
                        lastReviewAt = nowMs
                    )
                )
            }
        }
    }

    fun forgettingCurve(elapsedDays: Int, stability: Double): Double {
        if (stability <= 0.0) return 0.0
        return (1.0 + FACTOR * elapsedDays / stability).pow(DECAY)
    }

    private fun initStability(rating: FsrsRating): Double =
        max(params.w[rating.value - 1], 0.1)

    private fun initDifficulty(rating: FsrsRating): Double {
        val raw = params.w[4] - exp(params.w[5] * (rating.value - 1)) + 1.0
        return clampDifficulty(raw)
    }

    private fun nextDifficulty(d: Double, rating: FsrsRating): Double {
        val deltaD = -params.w[6] * (rating.value - 3)
        val damped = d + deltaD * (10.0 - d) / 9.0
        val meanReverted = params.w[7] * initDifficulty(FsrsRating.EASY) + (1.0 - params.w[7]) * damped
        return clampDifficulty(meanReverted)
    }

    private fun shortTermStability(s: Double, rating: FsrsRating): Double {
        val factor = exp(params.w[17] * (rating.value - 3 + params.w[18]))
        return max(0.1, s * factor)
    }

    private fun nextRecallStability(d: Double, s: Double, r: Double, rating: FsrsRating): Double {
        val hardPenalty = if (rating == FsrsRating.HARD) params.w[15] else 1.0
        val easyBonus = if (rating == FsrsRating.EASY) params.w[16] else 1.0
        val growth = exp(params.w[8]) *
            (11.0 - d) *
            s.pow(-params.w[9]) *
            (exp((1.0 - r) * params.w[10]) - 1.0) *
            hardPenalty *
            easyBonus
        return max(0.1, s * (1.0 + growth))
    }

    private fun nextForgetStability(d: Double, s: Double, r: Double): Double {
        val raw = params.w[11] *
            d.pow(-params.w[12]) *
            ((s + 1.0).pow(params.w[13]) - 1.0) *
            exp((1.0 - r) * params.w[14])
        return max(0.1, min(raw, s))
    }

    private fun nextInterval(stability: Double): Int {
        val raw = stability / FACTOR * (params.requestRetention.pow(1.0 / DECAY) - 1.0)
        return raw.roundToInt().coerceIn(1, params.maximumInterval)
    }

    private fun clampDifficulty(value: Double): Double = value.coerceIn(1.0, 10.0)
}
