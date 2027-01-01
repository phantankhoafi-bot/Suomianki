package com.example

import com.example.domain.fsrs.FsrsCardState
import com.example.domain.fsrs.FsrsRating
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.fsrs.FsrsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsSchedulerTest {

    private val scheduler = FsrsScheduler()
    private val baseTime = 1_700_000_000_000L

    @Test
    fun `new card grades follow learning steps and immediate easy graduation`() {
        val newCard = FsrsCardState(state = FsrsState.NEW)
        val previews = scheduler.scheduleAll(newCard, baseTime)

        assertEquals(FsrsState.LEARNING, previews[FsrsRating.AGAIN]!!.nextState.state)
        assertEquals(1 * FsrsScheduler.MINUTE_MS, previews[FsrsRating.AGAIN]!!.intervalMs)

        assertEquals(FsrsState.LEARNING, previews[FsrsRating.HARD]!!.nextState.state)
        assertEquals(5 * FsrsScheduler.MINUTE_MS, previews[FsrsRating.HARD]!!.intervalMs)

        assertEquals(FsrsState.LEARNING, previews[FsrsRating.GOOD]!!.nextState.state)
        assertEquals(10 * FsrsScheduler.MINUTE_MS, previews[FsrsRating.GOOD]!!.intervalMs)

        assertEquals(FsrsState.REVIEW, previews[FsrsRating.EASY]!!.nextState.state)
        assertTrue(previews[FsrsRating.EASY]!!.nextState.scheduledDays >= 1)
    }

    @Test
    fun `review card intervals strictly increase from hard to good to easy`() {
        val newCard = FsrsCardState(state = FsrsState.NEW)
        val learning = scheduler.schedule(newCard, FsrsRating.GOOD, baseTime).nextState
        val review = scheduler.schedule(learning, FsrsRating.GOOD, baseTime + 10 * FsrsScheduler.MINUTE_MS).nextState
        assertEquals(FsrsState.REVIEW, review.state)

        val later = review.dueAt
        val previews = scheduler.scheduleAll(review, later)
        val hardDays = previews[FsrsRating.HARD]!!.nextState.scheduledDays
        val goodDays = previews[FsrsRating.GOOD]!!.nextState.scheduledDays
        val easyDays = previews[FsrsRating.EASY]!!.nextState.scheduledDays

        assertTrue("Expected hard ($hardDays) < good ($goodDays)", hardDays < goodDays)
        assertTrue("Expected good ($goodDays) < easy ($easyDays)", goodDays < easyDays)
    }

    @Test
    fun `forgetting review card increments lapses and enters relearning`() {
        val reviewCard = FsrsCardState(
            state = FsrsState.REVIEW,
            stability = 10.0,
            difficulty = 5.0,
            reps = 3,
            lapses = 2,
            lastReviewAt = baseTime,
            dueAt = baseTime + 10 * FsrsScheduler.DAY_MS
        )

        val forgotten = scheduler.schedule(reviewCard, FsrsRating.AGAIN, reviewCard.dueAt).nextState
        assertEquals(FsrsState.RELEARNING, forgotten.state)
        assertEquals(3, forgotten.lapses)
        assertTrue("Stability should decrease after lapse", forgotten.stability <= reviewCard.stability)
    }

    @Test
    fun `vietnamese interval formatting covers minutes days months and years`() {
        assertEquals("1 phút", FsrsScheduler.formatIntervalVi(FsrsScheduler.MINUTE_MS))
        assertEquals("10 phút", FsrsScheduler.formatIntervalVi(10 * FsrsScheduler.MINUTE_MS))
        assertEquals("4 ngày", FsrsScheduler.formatIntervalVi(4 * FsrsScheduler.DAY_MS))
        assertEquals("2 tháng", FsrsScheduler.formatIntervalVi(60 * FsrsScheduler.DAY_MS))
        assertEquals("1,5 năm", FsrsScheduler.formatIntervalVi((548 * FsrsScheduler.DAY_MS)))
    }
}
