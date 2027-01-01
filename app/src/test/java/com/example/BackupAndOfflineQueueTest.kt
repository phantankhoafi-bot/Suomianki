package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.BatchLookupOutcome
import com.example.data.ai.BatchWordInput
import com.example.data.ai.BatchWordLookupGateway
import com.example.data.ai.BatchWordLookupResult
import com.example.data.ai.GeminiCandidateDto
import com.example.data.backup.BackupExportManager
import com.example.data.backup.RestoreMode
import com.example.data.importer.QueueItemStatus
import com.example.data.local.LookupCacheEntity
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.offline.OfflineLookupQueueManager
import com.example.data.repository.SaveCardOutcome
import com.example.data.repository.VocabCard
import com.example.data.repository.VocabRepository
import com.example.domain.fsrs.FsrsRating
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.ExampleSentence
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.StudyMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndOfflineQueueTest {

    private fun createInMemoryDb(): SuomiKorttiDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, SuomiKorttiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @Test
    fun jsonBackupAndReplaceRestorePreservesAllDataAndFsrsHistory() {
        runBlocking {
            val db = createInMemoryDb()
            val repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
            val backupManager = BackupExportManager(db)

            val deckId = repo.createDeck("Suomi A1-A2", "Bộ từ nền tảng")
            val saveOutcome = repo.saveCard(
                VocabCard(
                    deckId = deckId,
                    lemma = "kauppa",
                    inputForm = "kaupassa",
                    inputFormExplanation = "Inessiivi số ít của kauppa (K-P-T: pp → p)",
                    meanings = listOf("cửa hàng", "tiệm tạp hóa"),
                    partOfSpeech = PartOfSpeech.NOUN,
                    cefrLevel = CefrLevel.A1,
                    tags = listOf("mua sắm", "A1"),
                    linguistics = CardLinguistics(
                        nounAdj = NounAdjInflection(
                            wordType = "Kotus 10 (koira)",
                            kptGradation = "pp → p",
                            sgGenetiivi = "kaupan",
                            sgPartitiivi = "kauppaa",
                            sgInessiivi = "kaupassa",
                            sgIllatiivi = "kauppaan",
                            plPartitiivi = "kauppoja"
                        ),
                        examples = listOf(
                            ExampleSentence(
                                level = "A1",
                                finnish = "Käyn kaupassa joka päivä.",
                                vietnamese = "Tôi đi cửa hàng mỗi ngày."
                            )
                        ),
                        kirjakieliVsPuhekieli = "kaupassa (văn viết) / kaupas (văn nói)",
                        memoryTip = "Nghe giống 'câu cá' đi chợ mua đồ."
                    )
                )
            )
            val savedId = (saveOutcome as SaveCardOutcome.Saved).cardId

            // Grade twice to create FSRS state + review logs
            val t1 = 1_700_000_000_000L
            repo.gradeCard(
                cardId = savedId,
                rating = FsrsRating.GOOD,
                durationMs = 2400L,
                studyMode = StudyMode.FI_TO_VI,
                nowMs = t1
            )
            repo.gradeCard(
                cardId = savedId,
                rating = FsrsRating.EASY,
                durationMs = 3100L,
                studyMode = StudyMode.VI_TO_FI,
                nowMs = t1 + 86_400_000L
            )
            val cardAfter2 = repo.getCardById(savedId)!!

            db.lookupCacheDao().upsert(
                LookupCacheEntity(
                    queryKey = "kaupassa",
                    responseJson = """{"status":"OK","candidates":[]}""",
                    modelUsed = "gemini-3.5-flash-lite",
                    cachedAt = t1
                )
            )

            val json = backupManager.exportBackupJson()
            assertTrue(json.contains("\"SuomiKortti\""))
            assertTrue(json.contains("kauppa"))

            // Wipe database completely
            db.reviewLogDao().deleteAllLogs()
            db.deckDao().deleteAllDecks()
            db.lookupCacheDao().deleteAll()
            assertEquals(0, db.deckDao().getAllDecks().size)
            assertEquals(0, db.cardDao().getAllCards().size)

            // Restore with REPLACE_ALL
            val summary = backupManager.restoreBackupJson(json, RestoreMode.REPLACE_ALL).getOrThrow()
            assertEquals(1, summary.decksCount)
            assertEquals(1, summary.cardsCount)
            assertEquals(2, summary.reviewLogsCount)
            assertEquals(1, summary.cacheCount)

            val restoredCard = repo.getCardById(savedId)
            assertNotNull(restoredCard)
            assertEquals("kauppa", restoredCard!!.lemma)
            assertEquals(cardAfter2.reps, restoredCard.reps)
            assertEquals(cardAfter2.stability, restoredCard.stability, 0.0001)
            assertEquals(cardAfter2.difficulty, restoredCard.difficulty, 0.0001)
            assertEquals(cardAfter2.dueAt, restoredCard.dueAt)
            assertEquals("kaupan", restoredCard.linguistics.nounAdj?.sgGenetiivi)
            assertEquals(2, db.reviewLogDao().getAllLogs().size)
            assertNotNull(db.lookupCacheDao().get("kaupassa"))

            db.close()
        }
    }

    @Test
    fun jsonRestoreMergeKeepsExistingAndAddsMissingWithoutDuplicates() {
        runBlocking {
            val db1 = createInMemoryDb()
            val repo1 = VocabRepository(db1.deckDao(), db1.cardDao(), db1.reviewLogDao())
            val deck1 = repo1.createDeck("Động từ")
            val saved1 = repo1.saveCard(
                VocabCard(
                    deckId = deck1,
                    lemma = "mennä",
                    meanings = listOf("đi"),
                    partOfSpeech = PartOfSpeech.VERB,
                    cefrLevel = CefrLevel.A1
                )
            ) as SaveCardOutcome.Saved
            repo1.gradeCard(
                cardId = saved1.cardId,
                rating = FsrsRating.GOOD,
                durationMs = 1500L,
                studyMode = StudyMode.FI_TO_VI,
                nowMs = 1_700_000_000_000L
            )
            val backupJson = BackupExportManager(db1).exportBackupJson()
            db1.close()

            // Restore into a second DB that already has another deck + card
            val db2 = createInMemoryDb()
            val repo2 = VocabRepository(db2.deckDao(), db2.cardDao(), db2.reviewLogDao())
            val existingDeck = repo2.createDeck("Danh từ")
            repo2.saveCard(
                VocabCard(
                    deckId = existingDeck,
                    lemma = "vesi",
                    meanings = listOf("nước"),
                    partOfSpeech = PartOfSpeech.NOUN,
                    cefrLevel = CefrLevel.A1
                )
            )

            val manager2 = BackupExportManager(db2)
            val firstMerge = manager2.restoreBackupJson(backupJson, RestoreMode.MERGE).getOrThrow()
            assertEquals(1, firstMerge.decksCount)
            assertEquals(1, firstMerge.cardsCount)
            assertEquals(1, firstMerge.reviewLogsCount)
            assertEquals(2, db2.deckDao().getAllDecks().size)
            assertEquals(2, db2.cardDao().getAllCards().size)

            // Merging the same backup again should add 0 duplicates
            val secondMerge = manager2.restoreBackupJson(backupJson, RestoreMode.MERGE).getOrThrow()
            assertEquals(0, secondMerge.decksCount)
            assertEquals(0, secondMerge.cardsCount)
            assertEquals(0, secondMerge.reviewLogsCount)
            assertEquals(2, db2.cardDao().getAllCards().size)
            assertEquals(1, db2.reviewLogDao().getAllLogs().size)

            db2.close()
        }
    }

    @Test
    fun ankiTsvExportProducesValidTabSeparatedHtml() {
        runBlocking {
            val db = createInMemoryDb()
            val repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
            val deckId = repo.createDeck("Giao tiếp")
            repo.saveCard(
                VocabCard(
                    deckId = deckId,
                    lemma = "käsi",
                    inputForm = "käsissään",
                    inputFormExplanation = "Inessiivi số nhiều + hậu tố sở hữu -än",
                    meanings = listOf("bàn tay", "cánh tay"),
                    partOfSpeech = PartOfSpeech.NOUN,
                    cefrLevel = CefrLevel.A1,
                    tags = listOf("cơ thể", "hay gặp"),
                    linguistics = CardLinguistics(
                        nounAdj = NounAdjInflection(
                            sgGenetiivi = "käden",
                            sgPartitiivi = "kättä",
                            sgInessiivi = "kädessä",
                            sgIllatiivi = "käteen",
                            plPartitiivi = "käsiä"
                        ),
                        examples = listOf(
                            ExampleSentence(
                                level = "A1",
                                finnish = "Pese kädet\ttrước khi ăn!",
                                vietnamese = "Rửa tay\ntrước khi ăn!"
                            )
                        ),
                        memoryTip = "Nhớ s → d → t trong biến cách käsi."
                    )
                )
            )

            val tsv = BackupExportManager(db).exportAnkiTsv()
            val lines = tsv.trim().lines()
            assertEquals("#separator:tab", lines[0])
            assertEquals("#html:true", lines[1])
            assertEquals("#deck column:1", lines[2])
            assertEquals("#tags column:4", lines[3])
            assertEquals(5, lines.size)

            val fields = lines[4].split('\t')
            assertEquals("Expected exactly 4 tab-separated columns", 4, fields.size)
            assertEquals("Giao tiếp", fields[0])
            assertTrue(fields[1].contains("<b>käsi</b>"))
            assertTrue(fields[1].contains("käsissään"))
            assertTrue(fields[2].contains("bàn tay; cánh tay"))
            assertTrue(fields[2].contains("Gen: käden"))
            assertTrue(fields[2].contains("Mẹo nhớ:"))
            assertTrue(fields[3].contains("cơ_thể"))
            assertTrue(fields[3].contains("A1"))

            db.close()
        }
    }

    @Test
    fun weeklyBackupReminderTriggersAfterSevenDays() {
        val now = 1_750_000_000_000L
        val threeDaysAgo = now - (3L * 24L * 60L * 60L * 1000L)
        val eightDaysAgo = now - (8L * 24L * 60L * 60L * 1000L)

        assertFalse(BackupExportManager.isWeeklyBackupDue(lastBackupAt = 0L, totalCards = 0, nowMs = now))
        assertTrue(BackupExportManager.isWeeklyBackupDue(lastBackupAt = 0L, totalCards = 5, nowMs = now))
        assertFalse(BackupExportManager.isWeeklyBackupDue(lastBackupAt = threeDaysAgo, totalCards = 5, nowMs = now))
        assertTrue(BackupExportManager.isWeeklyBackupDue(lastBackupAt = eightDaysAgo, totalCards = 5, nowMs = now))
    }

    @Test
    fun offlineQueueEnqueuesPausesOnNetworkErrorAndSyncsWhenOnline() {
        runBlocking {
            val db = createInMemoryDb()
            val repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
            val deckId = repo.createDeck("Offline Deck")

            var onlineAvailable = false
            val gateway = object : BatchWordLookupGateway {
                override suspend fun lookupBatch(
                    items: List<BatchWordInput>,
                    preferredModel: String,
                    customApiKey: String,
                    onStatusUpdate: (String) -> Unit
                ): BatchLookupOutcome {
                    if (!onlineAvailable) {
                        return BatchLookupOutcome.Failure(
                            messageVi = "Không có kết nối mạng.",
                            isNetworkError = true,
                            isTransient = false
                        )
                    }
                    val mapped = items.associate { item ->
                        val lower = item.word.lowercase()
                        val lemma = when (lower) {
                            "kaupassa" -> "kauppa"
                            "oon" -> "olla"
                            else -> item.word
                        }
                        lower to BatchWordLookupResult.Found(
                            candidate = GeminiCandidateDto(
                                lemma = lemma,
                                inputForm = item.word,
                                meanings = listOf(if (lemma == "olla") "là, ở" else "cửa hàng"),
                                partOfSpeech = if (lemma == "olla") "verb" else "noun",
                                cefrLevel = "A1"
                            ),
                            fromCache = false
                        )
                    }
                    return BatchLookupOutcome.Success(mapped)
                }
            }

            val queueManager = OfflineLookupQueueManager(
                offlineQueueDao = db.offlineQueueDao(),
                vocabRepository = repo,
                lookupGateway = gateway
            )

            // Enqueue while offline
            val enqueued = queueManager.enqueueWords(
                words = listOf("kaupassa", "oon", "kaupassa"),
                deckId = deckId,
                sourceSentence = "Oon nyt kaupassa."
            )
            assertEquals(2, enqueued)
            assertEquals(2, queueManager.observeStandaloneQueue().first().size)

            // Attempting sync while still offline pauses cleanly and keeps items PENDING
            val offlineResult = queueManager.processPendingQueue()
            assertTrue(offlineResult.pausedByNetwork)
            assertEquals(0, offlineResult.savedCount)
            val stillPending = queueManager.observeStandaloneQueue().first()
            assertEquals(2, stillPending.size)
            assertTrue(stillPending.all { it.status == QueueItemStatus.PENDING })

            // Come back online and sync
            onlineAvailable = true
            val onlineResult = queueManager.processPendingQueue()
            assertFalse(onlineResult.pausedByNetwork)
            assertEquals(2, onlineResult.savedCount)
            assertEquals(0, onlineResult.failedCount)
            assertTrue(queueManager.observeStandaloneQueue().first().isEmpty())

            val savedCards = db.cardDao().getCardsInDeck(deckId)
            assertEquals(2, savedCards.size)
            val lemmas = savedCards.map { it.lemma }.toSet()
            assertEquals(setOf("kauppa", "olla"), lemmas)
            assertTrue(savedCards.all { it.sourceSentence == "Oon nyt kaupassa." })

            db.close()
        }
    }
}
