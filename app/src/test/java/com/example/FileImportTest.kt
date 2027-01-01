package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.BatchLookupOutcome
import com.example.data.ai.BatchWordInput
import com.example.data.ai.BatchWordLookupGateway
import com.example.data.ai.BatchWordLookupResult
import com.example.data.ai.GeminiCandidateDto
import com.example.data.ai.GeminiJsonParser
import com.example.data.ai.LookupStatus
import com.example.data.importer.BatchImportManager
import com.example.data.importer.BatchRunOutcome
import com.example.data.importer.ImportJobStatus
import com.example.data.importer.VocabFileParser
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.repository.VocabRepository
import com.example.domain.model.DuplicateAction
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileImportTest {

    @Test
    fun parserHandlesTxtCsvTsvAnkiBomBlanksAndDuplicates() {
        val ankiContent = "\uFEFF" + """
            #separator:tab
            #html:true
            #deck:Suomi A1
            Word	Meaning
            <b>kauppa</b>	cửa hàng<br>siêu thị
            
            menin	đã đi
            KAUPPA	trùng chữ hoa
            käsissään	trong tay họ
        """.trimIndent()

        val ankiResult = VocabFileParser.parseText(ankiContent, "anki_export.tsv")
        assertEquals(3, ankiResult.validRows.size)
        assertEquals(1, ankiResult.duplicateLinesRemoved)
        assertEquals("kauppa", ankiResult.validRows[0].word)
        assertEquals("cửa hàng siêu thị", ankiResult.validRows[0].hintMeaning)
        assertEquals("menin", ankiResult.validRows[1].word)
        assertEquals("käsissään", ankiResult.validRows[2].word)

        val semicolonTxt = """
            vesi;nước
            talo
            vesi;nước sạch
            
            hyvää päivää;chào buổi ngày
        """.trimIndent()
        val txtResult = VocabFileParser.parseText(semicolonTxt, "suomi.txt")
        assertEquals(3, txtResult.validRows.size)
        assertEquals(1, txtResult.duplicateLinesRemoved)
        assertEquals("talo", txtResult.validRows[1].word)
        assertEquals("", txtResult.validRows[1].hintMeaning)

        val csv = """
            "suomi","nghĩa"
            "hyvää päivää","chào buổi ngày, chúc tốt lành"
            "söisin","tôi sẽ ăn"
        """.trimIndent()
        val csvResult = VocabFileParser.parseText(csv, "words.csv")
        assertEquals(2, csvResult.validRows.size)
        assertEquals("hyvää päivää", csvResult.validRows[0].word)
        assertEquals("chào buổi ngày, chúc tốt lành", csvResult.validRows[0].hintMeaning)
    }

    @Test
    fun parserHandles5000LinesQuicklyWithoutFreezing() {
        val sb = StringBuilder(120_000)
        for (i in 1..5000) {
            sb.append("sana").append(i).append(";nghĩa ").append(i).append('\n')
        }
        val start = System.currentTimeMillis()
        val parsed = VocabFileParser.parseText(sb.toString(), "big_5000.txt")
        val elapsedMs = System.currentTimeMillis() - start

        assertEquals(5000, parsed.validRows.size)
        assertEquals(0, parsed.duplicateLinesRemoved)
        assertTrue("Parsing 5,000 lines took too long: ${elapsedMs}ms", elapsedMs < 3_000L)
    }

    @Test
    fun batchJsonParserValidatesOkTypoAndNotFinnish() {
        val json = """
            {
              "items": [
                {
                  "inputWord": "kaupassa",
                  "status": "OK",
                  "candidate": {
                    "lemma": "kauppa",
                    "inputForm": "kaupassa",
                    "meanings": ["cửa hàng"],
                    "partOfSpeech": "noun",
                    "cefrLevel": "A1"
                  }
                },
                {
                  "inputWord": "kaupaaa",
                  "status": "TYPO",
                  "messageVi": "Sai chính tả, ý bạn là kauppa?"
                },
                {
                  "inputWord": "hello",
                  "status": "NOT_FINNISH",
                  "messageVi": "Không phải tiếng Phần Lan"
                }
              ]
            }
        """.trimIndent()

        val parsed = GeminiJsonParser.parseBatchLookup(json).getOrThrow()
        assertEquals(3, parsed.items.size)
        assertEquals(LookupStatus.OK, parsed.items[0].parsedStatus)
        assertEquals("kauppa", parsed.items[0].candidate?.lemma)
        assertEquals(LookupStatus.TYPO, parsed.items[1].parsedStatus)
        assertEquals(LookupStatus.NOT_FINNISH, parsed.items[2].parsedStatus)
    }

    @Test
    fun import100WordsSurvivesNetworkDropAndAppRestartThenResumesToCompletion() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "test_import_100_${System.nanoTime()}.db"
            val dbFile = context.getDatabasePath(dbName)

            fun openDb(): SuomiKorttiDatabase = Room.databaseBuilder(
                context,
                SuomiKorttiDatabase::class.java,
                dbName
            ).allowMainThreadQueries().build()

            val batchSizes = mutableListOf<Int>()
            var failAfterBatches = 3
            var batchesAttempted = 0

            val gateway = object : BatchWordLookupGateway {
                override suspend fun lookupBatch(
                    items: List<BatchWordInput>,
                    preferredModel: String,
                    customApiKey: String,
                    onStatusUpdate: (String) -> Unit
                ): BatchLookupOutcome {
                    batchSizes.add(items.size)
                    batchesAttempted++
                    if (batchesAttempted > failAfterBatches) {
                        return BatchLookupOutcome.Failure(
                            messageVi = "Mất kết nối mạng.",
                            isNetworkError = true,
                            isTransient = false
                        )
                    }
                    val map = items.associate { input ->
                        input.word.lowercase() to BatchWordLookupResult.Found(
                            candidate = GeminiCandidateDto(
                                lemma = input.word,
                                inputForm = input.word,
                                meanings = listOf(input.hintMeaning.ifBlank { "nghĩa của ${input.word}" }),
                                partOfSpeech = "noun",
                                cefrLevel = "A1"
                            ),
                            fromCache = false
                        )
                    }
                    return BatchLookupOutcome.Success(map)
                }
            }

            // Session 1: Import 100 words, network drops on batch 4 (after 45 words)
            val db1 = openDb()
            val repo1 = VocabRepository(db1.deckDao(), db1.cardDao(), db1.reviewLogDao())
            val manager1 = BatchImportManager(db1.importJobDao(), db1.offlineQueueDao(), repo1, gateway)
            val deckId = repo1.createDeck("Suomi 100")

            val text100 = (1..100).joinToString("\n") { "sana$it;nghĩa $it" }
            val parsed100 = VocabFileParser.parseText(text100, "vocab_100.txt")
            val jobId = manager1.enqueueParsedFile(parsed100, deckId)

            val firstOutcome = manager1.runJob(jobId, duplicateAction = DuplicateAction.SKIP)
            assertTrue(firstOutcome is BatchRunOutcome.PausedByError)
            assertTrue((firstOutcome as BatchRunOutcome.PausedByError).isNetworkError)
            assertEquals(45, firstOutcome.job.processedLines)
            assertEquals(45, firstOutcome.job.successCount)
            assertEquals(0, firstOutcome.job.failedCount)
            assertEquals(ImportJobStatus.PAUSED, firstOutcome.job.status)
            assertTrue(batchSizes.all { it <= BatchImportManager.BATCH_SIZE })

            // Close database to simulate closing the app completely
            db1.close()

            // Session 2: Reopen app & DB, restore network, recover & resume
            failAfterBatches = Int.MAX_VALUE
            val db2 = openDb()
            val repo2 = VocabRepository(db2.deckDao(), db2.cardDao(), db2.reviewLogDao())
            val manager2 = BatchImportManager(db2.importJobDao(), db2.offlineQueueDao(), repo2, gateway)

            manager2.recoverInterruptedJobs()
            val resumedOutcome = manager2.runJob(jobId, duplicateAction = DuplicateAction.SKIP)
            assertTrue(resumedOutcome is BatchRunOutcome.Completed)
            val doneJob = (resumedOutcome as BatchRunOutcome.Completed).job
            assertEquals(ImportJobStatus.DONE, doneJob.status)
            assertEquals(100, doneJob.processedLines)
            assertEquals(100, doneJob.successCount)
            assertEquals(0, doneJob.failedCount)

            val savedCards = db2.cardDao().getCardsInDeck(deckId)
            assertEquals(100, savedCards.size)

            db2.close()
            dbFile.delete()
            File("${dbFile.path}-wal").delete()
            File("${dbFile.path}-shm").delete()
        }
    }

    @Test
    fun failedItemsAreListedAndCanBeRetriedToCompletion() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SuomiKorttiDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val repo = VocabRepository(db.deckDao(), db.cardDao(), db.reviewLogDao())
        val deckId = repo.createDeck("Retry Deck")

        var failBadWords = true
        val badWords = setOf("virhe1", "virhe2", "virhe3")

        val gateway = object : BatchWordLookupGateway {
            override suspend fun lookupBatch(
                items: List<BatchWordInput>,
                preferredModel: String,
                customApiKey: String,
                onStatusUpdate: (String) -> Unit
            ): BatchLookupOutcome {
                val map = items.associate { input ->
                    val lower = input.word.lowercase()
                    if (failBadWords && lower in badWords) {
                        lower to BatchWordLookupResult.Invalid("Từ bị lỗi tạm thời")
                    } else {
                        lower to BatchWordLookupResult.Found(
                            candidate = GeminiCandidateDto(
                                lemma = input.word,
                                inputForm = input.word,
                                meanings = listOf("nghĩa ${input.word}"),
                                partOfSpeech = "noun",
                                cefrLevel = "A1"
                            ),
                            fromCache = false
                        )
                    }
                }
                return BatchLookupOutcome.Success(map)
            }
        }

        val manager = BatchImportManager(db.importJobDao(), db.offlineQueueDao(), repo, gateway)
        val lines = ((1..17).map { "sana$it" } + badWords).joinToString("\n")
        val jobId = manager.enqueueParsedFile(VocabFileParser.parseText(lines, "mixed.txt"), deckId)

        val firstRun = manager.runJob(jobId) as BatchRunOutcome.Completed
        assertEquals(ImportJobStatus.COMPLETED_WITH_ERRORS, firstRun.job.status)
        assertEquals(17, firstRun.job.successCount)
        assertEquals(3, firstRun.job.failedCount)

        val failedList = manager.observeFailedItems(jobId).first()
        assertEquals(3, failedList.size)
        assertEquals(badWords, failedList.map { it.rawInput }.toSet())

        // Retry failed items now that they succeed
        failBadWords = false
        val resetCount = manager.prepareRetryFailed(jobId)
        assertEquals(3, resetCount)

        val retryRun = manager.runJob(jobId) as BatchRunOutcome.Completed
        assertEquals(ImportJobStatus.DONE, retryRun.job.status)
        assertEquals(20, retryRun.job.successCount)
        assertEquals(0, retryRun.job.failedCount)
        assertEquals(20, db.cardDao().getCardsInDeck(deckId).size)

        db.close()
        }
    }
}
