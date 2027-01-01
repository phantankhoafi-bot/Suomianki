package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.CloudCard
import com.example.data.cloud.CloudDeck
import com.example.data.cloud.CloudIdGenerator
import com.example.data.cloud.CloudLinguisticsMapper
import com.example.data.cloud.CloudReviewLog
import com.example.data.cloud.CloudStorageGateway
import com.example.data.cloud.CloudSyncManager
import com.example.data.cloud.CloudUserProfile
import com.example.data.cloud.SignedInUser
import com.example.data.local.CardEntity
import com.example.data.local.DeckEntity
import com.example.data.local.ReviewLogEntity
import com.example.data.local.SuomiKorttiDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CompoundPart
import com.example.domain.model.ExampleSentence
import com.example.domain.model.LinguisticsSerializer
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.RektioItem
import com.example.domain.model.VerbConjugation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSyncManagerTest {

    private lateinit var context: Context
    private lateinit var db: SuomiKorttiDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var fakeGateway: FakeCloudStorageGateway
    private lateinit var syncManager: CloudSyncManager

    private val testUser = SignedInUser(
        uid = "google_uid_tester_123",
        displayName = "Minh Học Tiếng Phần",
        email = "minh@example.com",
        photoUrl = null
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SuomiKorttiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsStore = SettingsDataStore(context)
        fakeGateway = FakeCloudStorageGateway()
        syncManager = CloudSyncManager(db, settingsStore, fakeGateway)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `two way initial sync pushes offline items and pulls cloud items`() {
        runBlocking {
            val now = System.currentTimeMillis()
            // Local offline deck + card + review log
            val localDeckId = db.deckDao().insertDeck(
                DeckEntity(
                    name = "Offline A1",
                    description = "Học không cần mạng",
                    createdAt = now - 5_000,
                    updatedAt = now - 1_000
                )
            )
            val localCardId = db.cardDao().insertCard(
                CardEntity(
                    deckId = localDeckId,
                    lemma = "kauppa",
                    inputForm = "kaupassa",
                    inputFormExplanation = "inessiivi của kauppa",
                    meaningsJson = LinguisticsSerializer.stringListToJson(listOf("cửa hàng")),
                    partOfSpeech = "noun",
                    cefrLevel = "A1",
                    state = 2,
                    reps = 3,
                    stability = 4.2,
                    difficulty = 5.1,
                    lastReviewAt = now - 2_000,
                    createdAt = now - 5_000,
                    updatedAt = now - 1_000
                )
            )
            db.reviewLogDao().insertLog(
                ReviewLogEntity(
                    cardId = localCardId,
                    deckId = localDeckId,
                    rating = 3,
                    studyMode = "fi_to_vi",
                    stateBefore = 1,
                    stateAfter = 2,
                    stabilityBefore = 1.5,
                    stabilityAfter = 4.2,
                    difficultyBefore = 5.3,
                    difficultyAfter = 5.1,
                    elapsedDays = 1,
                    scheduledDays = 4,
                    durationMs = 3400,
                    reviewedAt = now - 2_000
                )
            )

            // Remote cloud-only deck + card + review log (from another device)
            val remoteDeckDocId = CloudIdGenerator.deckDocId("Cloud B1")
            fakeGateway.decks[remoteDeckDocId] = CloudDeck(
                id = remoteDeckDocId,
                userId = testUser.uid,
                name = "Cloud B1",
                description = "Từ máy khác",
                clientCreatedAt = now - 10_000,
                clientUpdatedAt = now - 500
            )
            val remoteCardDocId = CloudIdGenerator.cardDocId("Cloud B1", "kirjasto")
            fakeGateway.cards[remoteCardDocId] = CloudCard(
                id = remoteCardDocId,
                userId = testUser.uid,
                deckCloudId = remoteDeckDocId,
                deckName = "Cloud B1",
                lemma = "kirjasto",
                inputForm = "kirjastossa",
                meanings = listOf("thư viện"),
                partOfSpeech = "noun",
                cefrLevel = "A2",
                reps = 2,
                state = 2,
                lastReviewAt = now - 3_000,
                clientCreatedAt = now - 9_000,
                clientUpdatedAt = now - 500
            )
            val remoteLogDocId = CloudIdGenerator.reviewLogDocId("Cloud B1", "kirjasto", now - 3_000)
            fakeGateway.logs[remoteLogDocId] = CloudReviewLog(
                id = remoteLogDocId,
                userId = testUser.uid,
                deckCloudId = remoteDeckDocId,
                deckName = "Cloud B1",
                cardCloudId = remoteCardDocId,
                cardLemma = "kirjasto",
                rating = 4,
                studyMode = "vi_to_fi_typing",
                reviewedAt = now - 3_000
            )

            val result = syncManager.syncAll(testUser)
            assertTrue("Expected syncAll to succeed: ${result.exceptionOrNull()}", result.isSuccess)
            val summary = result.getOrThrow()

            assertEquals(1, summary.pulledDecks)
            assertEquals(1, summary.pushedDecks)
            assertEquals(1, summary.pulledCards)
            assertEquals(1, summary.pushedCards)
            assertEquals(1, summary.pulledLogs)
            assertEquals(1, summary.pushedLogs)

            val finalLocalDecks = db.deckDao().getAllDecks().map { it.name }.toSet()
            assertEquals(setOf("Offline A1", "Cloud B1"), finalLocalDecks)

            val finalLocalCards = db.cardDao().getAllCards().map { it.lemma }.toSet()
            assertEquals(setOf("kauppa", "kirjasto"), finalLocalCards)

            val finalRemoteCardLemmas = fakeGateway.cards.values.map { it.lemma }.toSet()
            assertEquals(setOf("kauppa", "kirjasto"), finalRemoteCardLemmas)
            assertEquals(2, db.reviewLogDao().getAllLogs().size)
            assertEquals(2, fakeGateway.logs.size)
        }
    }

    @Test
    fun `offline FSRS progress is preserved when merging newer remote content edit`() {
        runBlocking {
            val now = System.currentTimeMillis()
            val deckName = "Động từ"
            val deckId = db.deckDao().insertDeck(
                DeckEntity(name = deckName, createdAt = now - 20_000, updatedAt = now - 10_000)
            )
            val deckDocId = CloudIdGenerator.deckDocId(deckName)
            fakeGateway.decks[deckDocId] = CloudDeck(
                id = deckDocId,
                userId = testUser.uid,
                name = deckName,
                clientCreatedAt = now - 20_000,
                clientUpdatedAt = now - 10_000
            )

            // Local device reviewed the card offline (reps=5, lastReviewAt=now-1000)
            db.cardDao().insertCard(
                CardEntity(
                    deckId = deckId,
                    lemma = "mennä",
                    meaningsJson = LinguisticsSerializer.stringListToJson(listOf("đi")),
                    partOfSpeech = "verb",
                    cefrLevel = "A1",
                    state = 2,
                    reps = 5,
                    stability = 12.5,
                    difficulty = 4.2,
                    lastReviewAt = now - 1_000,
                    createdAt = now - 20_000,
                    updatedAt = now - 2_000
                )
            )

            // Another device edited meanings/example later (clientUpdatedAt=now-100) but had older FSRS reps=2
            val cardDocId = CloudIdGenerator.cardDocId(deckName, "mennä")
            fakeGateway.cards[cardDocId] = CloudCard(
                id = cardDocId,
                userId = testUser.uid,
                deckCloudId = deckDocId,
                deckName = deckName,
                lemma = "mennä",
                meanings = listOf("đi", "đi đến (một nơi)"),
                partOfSpeech = "verb",
                cefrLevel = "A1",
                state = 2,
                reps = 2,
                stability = 3.0,
                difficulty = 5.5,
                lastReviewAt = now - 8_000,
                clientCreatedAt = now - 20_000,
                clientUpdatedAt = now - 100
            )

            val result = syncManager.syncAll(testUser)
            assertTrue(result.isSuccess)

            val mergedLocal = db.cardDao().getAllCards().single { it.lemma == "mennä" }
            val mergedMeanings = LinguisticsSerializer.stringListFromJson(mergedLocal.meaningsJson)
            // Newer remote content won
            assertEquals(listOf("đi", "đi đến (một nơi)"), mergedMeanings)
            // Higher/newer local FSRS progress preserved
            assertEquals(5, mergedLocal.reps)
            assertEquals(12.5, mergedLocal.stability, 0.01)

            // And merged state pushed back to cloud so other devices receive the FSRS progress
            val syncedRemote = fakeGateway.cards[cardDocId]
            assertNotNull(syncedRemote)
            assertEquals(5, syncedRemote!!.reps)
            assertEquals(listOf("đi", "đi đến (một nơi)"), syncedRemote.meanings)
        }
    }

    @Test
    fun `offline delete tombstones remove remote docs instead of resurrecting them`() {
        runBlocking {
            val now = System.currentTimeMillis()
            val deckName = "Bộ cần xóa"
            val deckDocId = CloudIdGenerator.deckDocId(deckName)
            val cardDocId = CloudIdGenerator.cardDocId(deckName, "kuusi")

            fakeGateway.decks[deckDocId] = CloudDeck(
                id = deckDocId,
                userId = testUser.uid,
                name = deckName,
                clientCreatedAt = now - 5_000,
                clientUpdatedAt = now - 5_000
            )
            fakeGateway.cards[cardDocId] = CloudCard(
                id = cardDocId,
                userId = testUser.uid,
                deckCloudId = deckDocId,
                deckName = deckName,
                lemma = "kuusi",
                meanings = listOf("số 6", "cây vân sam"),
                clientCreatedAt = now - 5_000,
                clientUpdatedAt = now - 5_000
            )

            // Simulate user deleting the deck & card while offline
            syncManager.recordDeckDeletedOffline(deckName)
            syncManager.recordCardsDeletedOffline(listOf(deckName to "kuusi"))

            val result = syncManager.syncAll(testUser)
            assertTrue(result.isSuccess)
            assertEquals(2, result.getOrThrow().deletedRemoteItems)

            assertFalse(fakeGateway.decks.containsKey(deckDocId))
            assertFalse(fakeGateway.cards.containsKey(cardDocId))
            assertTrue(db.deckDao().getAllDecks().isEmpty())
            assertTrue(db.cardDao().getAllCards().isEmpty())
            assertTrue(settingsStore.getPendingDeletedDeckIds().isEmpty())
            assertTrue(settingsStore.getPendingDeletedCardIds().isEmpty())
        }
    }

    @Test
    fun `native CloudLinguisticsMapper round trip preserves full Finnish grammar`() {
        val original = CardLinguistics(
            nounAdj = NounAdjInflection(
                wordType = "kauppa-tyyppi",
                kptGradation = "pp -> p",
                sgGenetiivi = "kaupan",
                sgPartitiivi = "kauppaa",
                sgInessiivi = "kaupassa",
                sgIllatiivi = "kauppaan",
                plNominatiivi = "kaupat",
                plGenetiivi = "kauppojen",
                plPartitiivi = "kauppoja",
                plIllatiivi = "kauppoihin",
                comparative = "",
                superlative = ""
            ),
            verb = VerbConjugation(
                verbType = "Verbityyppi 3",
                kptGradation = "không đổi",
                presentMina = "menen",
                presentSina = "menet",
                presentHan = "menee",
                presentMe = "menemme",
                presentTe = "menette",
                presentHe = "menevät",
                presentNegative = "en mene",
                imperfekti = "menin",
                perfekti = "olen mennyt",
                konditionaali = "menisin",
                imperatiivi = "mene!",
                passiivi = "mennään"
            ),
            rektio = listOf(RektioItem("mennä + illatiivi", "đi vào đâu", "Menen kauppaan.")),
            compoundParts = listOf(CompoundPart("ruoka", "thức ăn"), CompoundPart("kauppa", "cửa hàng")),
            examples = listOf(ExampleSentence("Menen kauppaan.", "Tôi đi cửa hàng.", "A1")),
            collocations = listOf("käydä kaupassa"),
            kirjakieliVsPuhekieli = "menen -> meen",
            memoryTip = "Nhớ kauppa biến pp -> p ở kaupassa"
        )

        val map = CloudLinguisticsMapper.toMap(original)
        val restored = CloudLinguisticsMapper.fromMap(map)

        assertEquals(original, restored)
    }

    private class FakeCloudStorageGateway : CloudStorageGateway {
        var profile: CloudUserProfile? = null
        val decks = linkedMapOf<String, CloudDeck>()
        val cards = linkedMapOf<String, CloudCard>()
        val logs = linkedMapOf<String, CloudReviewLog>()

        private val decksFlow = MutableStateFlow<List<CloudDeck>>(emptyList())
        private val cardsFlow = MutableStateFlow<List<CloudCard>>(emptyList())

        override suspend fun getUserProfile(uid: String): Result<CloudUserProfile?> = Result.success(profile)

        override suspend fun upsertUserProfile(
            uid: String,
            profile: CloudUserProfile,
            existsAlready: Boolean
        ): Result<Unit> {
            this.profile = profile.copy(id = uid, userId = uid)
            return Result.success(Unit)
        }

        override suspend fun getDecks(uid: String): Result<List<CloudDeck>> =
            Result.success(decks.values.toList())

        override suspend fun upsertDeck(
            uid: String,
            deck: CloudDeck,
            existsAlready: Boolean
        ): Result<Unit> {
            val id = deck.id.ifBlank { CloudIdGenerator.deckDocId(deck.name) }
            decks[id] = deck.copy(id = id, userId = uid)
            decksFlow.value = decks.values.toList()
            return Result.success(Unit)
        }

        override suspend fun deleteDeck(uid: String, deckDocId: String): Result<Unit> {
            decks.remove(deckDocId)
            decksFlow.value = decks.values.toList()
            return Result.success(Unit)
        }

        override suspend fun getCards(uid: String): Result<List<CloudCard>> =
            Result.success(cards.values.toList())

        override suspend fun upsertCard(
            uid: String,
            card: CloudCard,
            existsAlready: Boolean
        ): Result<Unit> {
            val id = card.id.ifBlank { CloudIdGenerator.cardDocId(card.deckName, card.lemma) }
            cards[id] = card.copy(id = id, userId = uid)
            cardsFlow.value = cards.values.toList()
            return Result.success(Unit)
        }

        override suspend fun deleteCard(uid: String, cardDocId: String): Result<Unit> {
            cards.remove(cardDocId)
            cardsFlow.value = cards.values.toList()
            return Result.success(Unit)
        }

        override suspend fun getReviewLogs(uid: String): Result<List<CloudReviewLog>> =
            Result.success(logs.values.toList())

        override suspend fun createReviewLog(uid: String, log: CloudReviewLog): Result<Unit> {
            val id = log.id.ifBlank {
                CloudIdGenerator.reviewLogDocId(log.deckName, log.cardLemma, log.reviewedAt)
            }
            logs[id] = log.copy(id = id, userId = uid)
            return Result.success(Unit)
        }

        override fun observeDecks(uid: String): Flow<List<CloudDeck>> = decksFlow.map { it }

        override fun observeCards(uid: String): Flow<List<CloudCard>> = cardsFlow.map { it }
    }
}
