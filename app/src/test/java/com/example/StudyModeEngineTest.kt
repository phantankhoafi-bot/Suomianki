package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.VocabCard
import com.example.data.repository.VocabRepository
import com.example.domain.fsrs.FsrsRating
import com.example.domain.model.CardLinguistics
import com.example.domain.model.ExampleSentence
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.StudyMode
import com.example.domain.model.VerbConjugation
import com.example.domain.review.CharDiffKind
import com.example.domain.review.ClozeQuestionGenerator
import com.example.domain.review.FinnishTypingGrader
import com.example.domain.review.QuizQuestionGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyModeEngineTest {

    @Test
    fun typingGraderIgnoresCaseAndStrictlyDistinguishesUmlauts() {
        // Case-insensitive match including Finnish Ä/Ö
        val okCase = FinnishTypingGrader.grade("  HYVÄÄ   PÄIVÄÄ ", "hyvää päivää")
        assertTrue(okCase.isExactMatch)
        assertFalse(okCase.hasUmlautMistake)
        assertEquals(100, okCase.accuracyPercent)

        // a vs ä must FAIL and flag umlaut confusion
        val aVsAuml = FinnishTypingGrader.grade("paa", "pää")
        assertFalse(aVsAuml.isExactMatch)
        assertTrue(aVsAuml.hasUmlautMistake)
        val wrongChars = aVsAuml.userDiffTokens.filter { it.kind == CharDiffKind.WRONG }
        assertEquals(2, wrongChars.size)
        assertTrue(wrongChars.all { it.isUmlautConfusion })

        // o vs ö must FAIL and flag umlaut confusion
        val oVsOuml = FinnishTypingGrader.grade("syoda", "syödä")
        assertFalse(oVsOuml.isExactMatch)
        assertTrue(oVsOuml.hasUmlautMistake)
        assertEquals(2, oVsOuml.userDiffTokens.count { it.kind == CharDiffKind.WRONG && it.isUmlautConfusion })

        // Missing & extra characters highlighted accurately
        val missingChar = FinnishTypingGrader.grade("kaupa", "kauppa")
        assertFalse(missingChar.isExactMatch)
        assertTrue(missingChar.expectedDiffTokens.any { it.kind == CharDiffKind.MISSING })

        val extraChar = FinnishTypingGrader.grade("kaupppa", "kauppa")
        assertFalse(extraChar.isExactMatch)
        assertTrue(extraChar.userDiffTokens.any { it.kind == CharDiffKind.EXTRA })
    }

    @Test
    fun quizGeneratorProducesFourUniqueChoicesFromRealCards() {
        val cards = listOf(
            VocabCard(id = 1, deckId = 1, lemma = "kauppa", meanings = listOf("cửa hàng")),
            VocabCard(id = 2, deckId = 1, lemma = "talo", meanings = listOf("ngôi nhà")),
            VocabCard(id = 3, deckId = 1, lemma = "vesi", meanings = listOf("nước")),
            VocabCard(id = 4, deckId = 1, lemma = "kirja", meanings = listOf("quyển sách")),
            VocabCard(id = 5, deckId = 1, lemma = "kahvi", meanings = listOf("cà phê"))
        )

        val options = QuizQuestionGenerator.generateChoices(cards[0], cards)
        assertEquals(4, options.size)
        assertEquals(1, options.count { it.isCorrect })
        assertEquals("cửa hàng", options.first { it.isCorrect }.text)
        assertEquals(4, options.map { it.text }.distinct().size)

        // With only 2 cards, does not invent fake distractors
        val smallOptions = QuizQuestionGenerator.generateChoices(cards[0], cards.take(2))
        assertEquals(2, smallOptions.size)
        assertEquals(1, smallOptions.count { it.isCorrect })
    }

    @Test
    fun clozeGeneratorBlanksInflectedWordInSentenceAndFallsBackCleanly() {
        val cardWithSource = VocabCard(
            id = 1,
            deckId = 1,
            lemma = "kauppa",
            inputForm = "kaupassa",
            meanings = listOf("cửa hàng"),
            sourceSentence = "Kävin eilen kaupassa ostamassa maitoa."
        )
        val cloze1 = ClozeQuestionGenerator.generate(cardWithSource)
        assertFalse(cloze1.isFallbackToHeadword)
        assertEquals("kaupassa", cloze1.expectedWord)
        assertEquals("Kävin eilen ", cloze1.beforeBlank)
        assertEquals(" ostamassa maitoa.", cloze1.afterBlank)

        val verbCardWithExample = VocabCard(
            id = 2,
            deckId = 1,
            lemma = "mennä",
            meanings = listOf("đi"),
            partOfSpeech = PartOfSpeech.VERB,
            linguistics = CardLinguistics(
                verb = VerbConjugation(imperfekti = "menin"),
                examples = listOf(
                    ExampleSentence(
                        finnish = "Eilen menin kirjastoon.",
                        vietnamese = "Hôm qua tôi đã đi thư viện.",
                        level = "Dễ"
                    )
                )
            )
        )
        val cloze2 = ClozeQuestionGenerator.generate(verbCardWithExample)
        assertFalse(cloze2.isFallbackToHeadword)
        assertEquals("menin", cloze2.expectedWord)
        assertEquals("Hôm qua tôi đã đi thư viện.", cloze2.vietnameseHint)

        val bareCard = VocabCard(id = 3, deckId = 1, lemma = "kissa", meanings = listOf("con mèo"))
        val cloze3 = ClozeQuestionGenerator.generate(bareCard)
        assertTrue(cloze3.isFallbackToHeadword)
        assertEquals("kissa", cloze3.expectedWord)
    }

    @Test
    fun statsTracksPerStudyModeBreakdown() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = Room.inMemoryDatabaseBuilder(context, SuomiKorttiDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
            val deckId = repo.createDeck("Mode Stats Deck")
            val saved = repo.saveCard(
                VocabCard(deckId = deckId, lemma = "pää", meanings = listOf("cái đầu"))
            ) as SaveCardOutcome.Saved

            repo.gradeCard(saved.cardId, FsrsRating.GOOD, 2000L, StudyMode.VI_TO_FI)
            repo.gradeCard(saved.cardId, FsrsRating.AGAIN, 3000L, StudyMode.DICTATION)
            repo.gradeCard(saved.cardId, FsrsRating.GOOD, 1500L, StudyMode.CLOZE)

            val stats = repo.observeStats().first()
            assertEquals(3, stats.totalReviews)
            val byMode = stats.modeStats.associateBy { it.mode }
            assertEquals(100, byMode[StudyMode.VI_TO_FI]?.retentionPercent)
            assertEquals(0, byMode[StudyMode.DICTATION]?.retentionPercent)
            assertEquals(100, byMode[StudyMode.CLOZE]?.retentionPercent)

            db.close()
        }
    }
}
