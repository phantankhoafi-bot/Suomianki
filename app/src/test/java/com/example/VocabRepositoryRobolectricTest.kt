package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.VocabCard
import com.example.data.repository.VocabRepository
import com.example.domain.fsrs.FsrsRating
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.fsrs.FsrsState
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.DuplicateAction
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.PartOfSpeech
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VocabRepositoryRobolectricTest {

    private lateinit var db: SuomiKorttiDatabase
    private lateinit var repo: VocabRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SuomiKorttiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `create deck save card duplicate merge and undo review work end to end`() = runTest {
        val deckId = repo.createDeck("Phần Lan A1")
        val initialCard = VocabCard(
            deckId = deckId,
            lemma = "kauppa",
            inputForm = "kaupassa",
            inputFormExplanation = "Inessiivi số ít của kauppa",
            meanings = listOf("cửa hàng"),
            partOfSpeech = PartOfSpeech.NOUN,
            cefrLevel = CefrLevel.A1,
            linguistics = CardLinguistics(
                nounAdj = NounAdjInflection(
                    wordType = "K-P-T mạnh → yếu",
                    kptGradation = "pp → p",
                    sgGenetiivi = "kaupan",
                    sgPartitiivi = "kauppaa",
                    sgInessiivi = "kaupassa",
                    sgIllatiivi = "kauppaan"
                )
            )
        )

        val save1 = repo.saveCard(initialCard)
        assertTrue(save1 is SaveCardOutcome.Saved)
        val cardId = (save1 as SaveCardOutcome.Saved).cardId

        // Duplicate detection + merge
        val duplicateCheck = repo.saveCard(
            initialCard.copy(meanings = listOf("mua bán", "cửa hàng"))
        )
        assertTrue(duplicateCheck is SaveCardOutcome.DuplicateFound)

        val merged = repo.saveCard(
            initialCard.copy(meanings = listOf("mua bán")),
            duplicateAction = DuplicateAction.MERGE
        )
        assertTrue(merged is SaveCardOutcome.Saved)
        val loaded = repo.getCardById(cardId)
        assertNotNull(loaded)
        assertEquals(listOf("cửa hàng", "mua bán"), loaded!!.meanings)

        // Review queue + grade + undo
        val queue = repo.buildReviewQueue(deckId, leechOnly = false, globalNewLimit = 20, globalReviewLimit = 100)
        assertEquals(1, queue.size)

        val receipt = repo.gradeCard(cardId, FsrsRating.EASY, durationMs = 2500L)
        assertNotNull(receipt)
        assertEquals(FsrsState.REVIEW, receipt!!.updatedCard.fsrsState)
        assertEquals(1, repo.observeStats().first().totalReviews)

        val restored = repo.undoGrade(receipt)
        assertEquals(FsrsState.NEW, restored.fsrsState)
        assertEquals(0, repo.observeStats().first().totalReviews)
    }

    @Test
    fun `card becomes leech after 3 lapses and appears in leech queue`() = runTest {
        val deckId = repo.createDeck("Động từ")
        val cardId = (repo.saveCard(
            VocabCard(
                deckId = deckId,
                lemma = "mennä",
                meanings = listOf("đi"),
                partOfSpeech = PartOfSpeech.VERB,
                fsrsState = FsrsState.REVIEW,
                stability = 5.0,
                difficulty = 6.0,
                reps = 4,
                lapses = 2,
                lastReviewAt = System.currentTimeMillis() - 5 * FsrsScheduler.DAY_MS,
                dueAt = System.currentTimeMillis() - 1_000L
            )
        ) as SaveCardOutcome.Saved).cardId

        val receipt = repo.gradeCard(cardId, FsrsRating.AGAIN, durationMs = 1500L)
        assertNotNull(receipt)
        assertEquals(3, receipt!!.updatedCard.lapses)
        assertTrue(receipt.updatedCard.isLeech)

        val leechQueue = repo.buildReviewQueue(null, leechOnly = true, globalNewLimit = 20, globalReviewLimit = 100)
        assertEquals(1, leechQueue.size)
        assertEquals("mennä", leechQueue.first().lemma)
    }

    @Test
    fun `persistent database retains decks cards and review logs after reopen`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_persist_suomi.db"
        context.deleteDatabase(dbName)

        val db1 = Room.databaseBuilder(context, SuomiKorttiDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = VocabRepository(db1.deckDao(), db1.cardDao(), db1.reviewLogDao())
        val deckId = repo1.createDeck("Bộ bền vững")
        val savedId = (repo1.saveCard(
            VocabCard(deckId = deckId, lemma = "vesi", meanings = listOf("nước"))
        ) as SaveCardOutcome.Saved).cardId
        repo1.gradeCard(savedId, FsrsRating.GOOD, durationMs = 1200L)
        db1.close()

        val db2 = Room.databaseBuilder(context, SuomiKorttiDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = VocabRepository(db2.deckDao(), db2.cardDao(), db2.reviewLogDao())
        val reopenedCard = repo2.getCardById(savedId)
        assertNotNull(reopenedCard)
        assertEquals("vesi", reopenedCard!!.lemma)
        assertEquals(1, reopenedCard.reps)
        assertEquals(1, repo2.observeStats().first().totalReviews)
        db2.close()
        context.deleteDatabase(dbName)
    }
}
