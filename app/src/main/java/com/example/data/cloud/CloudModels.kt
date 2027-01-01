package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.local.CardEntity
import com.example.data.local.DeckEntity
import com.example.data.local.ReviewLogEntity
import com.example.data.preferences.AppSettings
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.CompoundPart
import com.example.domain.model.ExampleSentence
import com.example.domain.model.LinguisticsSerializer
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.RektioItem
import com.example.domain.model.StudyMode
import com.example.domain.model.ThemePreference
import com.example.domain.model.VerbConjugation
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object CloudIdGenerator {
    private fun sha256Prefix(input: String, length: Int): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                append(((b.toInt() ushr 4) and 0xF).toString(16))
                append((b.toInt() and 0xF).toString(16))
            }
        }
        return hex.take(length)
    }

    fun deckDocId(deckName: String): String {
        val norm = deckName.trim().lowercase()
        return "deck_${sha256Prefix(norm, 20)}"
    }

    fun cardDocId(deckName: String, lemma: String): String {
        val norm = "${deckName.trim().lowercase()}|${lemma.trim().lowercase()}"
        return "card_${sha256Prefix(norm, 24)}"
    }

    fun reviewLogDocId(deckName: String, cardLemma: String, reviewedAt: Long): String {
        val norm = "${deckName.trim().lowercase()}|${cardLemma.trim().lowercase()}|$reviewedAt"
        return "log_${sha256Prefix(norm, 24)}"
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val dailyNewLimit: Int = 20,
    val dailyReviewLimit: Int = 100,
    val dailyGoalReviews: Int = 30,
    val themePreference: String = ThemePreference.SYSTEM.code,
    val ttsSpeechRate: Double = 0.95,
    val geminiModel: String = "gemini-3.5-flash-lite",
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "userId" to userId,
            "displayName" to displayName.take(120),
            "email" to email.take(200),
            "photoUrl" to photoUrl?.take(600),
            "dailyNewLimit" to dailyNewLimit.coerceIn(1, 500),
            "dailyReviewLimit" to dailyReviewLimit.coerceIn(1, 2000),
            "dailyGoalReviews" to dailyGoalReviews.coerceIn(1, 2000),
            "themePreference" to ThemePreference.fromCode(themePreference).code,
            "ttsSpeechRate" to ttsSpeechRate.coerceIn(0.5, 1.5),
            "geminiModel" to geminiModel.take(80).ifBlank { "gemini-3.5-flash-lite" },
            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "displayName" to displayName.take(120),
            "email" to email.take(200),
            "photoUrl" to photoUrl?.take(600),
            "dailyNewLimit" to dailyNewLimit.coerceIn(1, 500),
            "dailyReviewLimit" to dailyReviewLimit.coerceIn(1, 2000),
            "dailyGoalReviews" to dailyGoalReviews.coerceIn(1, 2000),
            "themePreference" to ThemePreference.fromCode(themePreference).code,
            "ttsSpeechRate" to ttsSpeechRate.coerceIn(0.5, 1.5),
            "geminiModel" to geminiModel.take(80).ifBlank { "gemini-3.5-flash-lite" },
            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }

    companion object {
        fun fromUserAndSettings(user: SignedInUser, settings: AppSettings): CloudUserProfile =
            CloudUserProfile(
                userId = user.uid,
                displayName = user.displayName,
                email = user.email,
                photoUrl = user.photoUrl,
                dailyNewLimit = settings.dailyNewLimit,
                dailyReviewLimit = settings.dailyReviewLimit,
                dailyGoalReviews = settings.dailyGoalReviews,
                themePreference = settings.themePreference.code,
                ttsSpeechRate = settings.ttsSpeechRate.toDouble(),
                geminiModel = settings.geminiModel,
                clientUpdatedAt = settings.settingsUpdatedAt
            )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudDeck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val newLimitPerDay: Int = 20,
    val reviewLimitPerDay: Int = 100,
    val clientCreatedAt: Long = 0L,
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "name" to name.trim().take(160).ifBlank { "Bộ thẻ" },
        "description" to description.trim().take(500),
        "newLimitPerDay" to newLimitPerDay.coerceIn(1, 500),
        "reviewLimitPerDay" to reviewLimitPerDay.coerceIn(1, 2000),
        "clientCreatedAt" to clientCreatedAt.coerceAtLeast(0L),
        "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(160).ifBlank { "Bộ thẻ" },
        "description" to description.trim().take(500),
        "newLimitPerDay" to newLimitPerDay.coerceIn(1, 500),
        "reviewLimitPerDay" to reviewLimitPerDay.coerceIn(1, 2000),
        "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        fun fromEntity(uid: String, entity: DeckEntity): CloudDeck = CloudDeck(
            id = CloudIdGenerator.deckDocId(entity.name),
            userId = uid,
            name = entity.name.trim(),
            description = entity.description.trim(),
            newLimitPerDay = entity.newLimitPerDay,
            reviewLimitPerDay = entity.reviewLimitPerDay,
            clientCreatedAt = entity.createdAt,
            clientUpdatedAt = entity.updatedAt
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudCard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deckCloudId: String = "",
    val deckName: String = "",
    val lemma: String = "",
    val inputForm: String = "",
    val inputFormExplanation: String = "",
    val meanings: List<String> = emptyList(),
    val partOfSpeech: String = PartOfSpeech.NOUN.code,
    val cefrLevel: String = CefrLevel.A1.code,
    val sourceSentence: String = "",
    val tags: List<String> = emptyList(),
    val linguistics: Map<String, Any> = emptyMap(),
    val needsCheck: Boolean = false,
    val state: Int = 0,
    val dueAt: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val elapsedDays: Int = 0,
    val scheduledDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewAt: Long? = null,
    val suspended: Boolean = false,
    val buriedUntil: Long = 0L,
    val clientCreatedAt: Long = 0L,
    val clientUpdatedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "userId" to userId,
            "deckCloudId" to deckCloudId,
            "deckName" to deckName.trim().take(160).ifBlank { "Bộ thẻ" },
            "lemma" to lemma.trim().take(200).ifBlank { "?" },
            "inputForm" to inputForm.trim().take(200),
            "inputFormExplanation" to inputFormExplanation.trim().take(1000),
            "meanings" to meanings.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30),
            "partOfSpeech" to PartOfSpeech.fromCode(partOfSpeech).code,
            "cefrLevel" to CefrLevel.fromCode(cefrLevel).code,
            "sourceSentence" to sourceSentence.trim().take(1000),
            "tags" to tags.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30),
            "linguistics" to linguistics,
            "needsCheck" to needsCheck,
            "state" to state.coerceIn(0, 3),
            "dueAt" to dueAt.coerceAtLeast(0L),
            "stability" to stability.coerceAtLeast(0.0),
            "difficulty" to difficulty.coerceAtLeast(0.0),
            "elapsedDays" to elapsedDays.coerceAtLeast(0),
            "scheduledDays" to scheduledDays.coerceAtLeast(0),
            "reps" to reps.coerceAtLeast(0),
            "lapses" to lapses.coerceAtLeast(0),
            "lastReviewAt" to lastReviewAt?.coerceAtLeast(0L),
            "suspended" to suspended,
            "buriedUntil" to buriedUntil.coerceAtLeast(0L),
            "clientCreatedAt" to clientCreatedAt.coerceAtLeast(0L),
            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }

    fun toUpdateMap(): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "deckCloudId" to deckCloudId,
            "deckName" to deckName.trim().take(160).ifBlank { "Bộ thẻ" },
            "lemma" to lemma.trim().take(200).ifBlank { "?" },
            "inputForm" to inputForm.trim().take(200),
            "inputFormExplanation" to inputFormExplanation.trim().take(1000),
            "meanings" to meanings.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30),
            "partOfSpeech" to PartOfSpeech.fromCode(partOfSpeech).code,
            "cefrLevel" to CefrLevel.fromCode(cefrLevel).code,
            "sourceSentence" to sourceSentence.trim().take(1000),
            "tags" to tags.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30),
            "linguistics" to linguistics,
            "needsCheck" to needsCheck,
            "state" to state.coerceIn(0, 3),
            "dueAt" to dueAt.coerceAtLeast(0L),
            "stability" to stability.coerceAtLeast(0.0),
            "difficulty" to difficulty.coerceAtLeast(0.0),
            "elapsedDays" to elapsedDays.coerceAtLeast(0),
            "scheduledDays" to scheduledDays.coerceAtLeast(0),
            "reps" to reps.coerceAtLeast(0),
            "lapses" to lapses.coerceAtLeast(0),
            "lastReviewAt" to lastReviewAt?.coerceAtLeast(0L),
            "suspended" to suspended,
            "buriedUntil" to buriedUntil.coerceAtLeast(0L),
            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }

    fun toRoomEntity(localDeckId: Long, existingLocalId: Long = 0L): CardEntity {
        val domainLinguistics = CloudLinguisticsMapper.fromMap(linguistics)
        return CardEntity(
            id = existingLocalId,
            deckId = localDeckId,
            lemma = lemma.trim(),
            inputForm = inputForm.trim(),
            inputFormExplanation = inputFormExplanation.trim(),
            meaningsJson = LinguisticsSerializer.stringListToJson(meanings),
            partOfSpeech = PartOfSpeech.fromCode(partOfSpeech).code,
            cefrLevel = CefrLevel.fromCode(cefrLevel).code,
            sourceSentence = sourceSentence.trim(),
            tagsJson = LinguisticsSerializer.stringListToJson(tags),
            linguisticsJson = LinguisticsSerializer.toJson(domainLinguistics),
            searchableForms = LinguisticsSerializer.buildSearchableForms(
                lemma = lemma,
                inputForm = inputForm,
                meanings = meanings,
                tags = tags,
                linguistics = domainLinguistics
            ),
            needsCheck = needsCheck,
            state = state.coerceIn(0, 3),
            dueAt = dueAt,
            stability = stability,
            difficulty = difficulty,
            elapsedDays = elapsedDays,
            scheduledDays = scheduledDays,
            reps = reps,
            lapses = lapses,
            lastReviewAt = lastReviewAt,
            isSuspended = suspended,
            buriedUntil = buriedUntil,
            createdAt = clientCreatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            updatedAt = clientUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }

    companion object {
        fun fromEntity(uid: String, deckName: String, entity: CardEntity): CloudCard {
            val deckDocId = CloudIdGenerator.deckDocId(deckName)
            val cardDocId = CloudIdGenerator.cardDocId(deckName, entity.lemma)
            val meanings = LinguisticsSerializer.stringListFromJson(entity.meaningsJson)
            val tags = LinguisticsSerializer.stringListFromJson(entity.tagsJson)
            val linguistics = LinguisticsSerializer.fromJson(entity.linguisticsJson)
            return CloudCard(
                id = cardDocId,
                userId = uid,
                deckCloudId = deckDocId,
                deckName = deckName.trim(),
                lemma = entity.lemma.trim(),
                inputForm = entity.inputForm.trim(),
                inputFormExplanation = entity.inputFormExplanation.trim(),
                meanings = meanings,
                partOfSpeech = PartOfSpeech.fromCode(entity.partOfSpeech).code,
                cefrLevel = CefrLevel.fromCode(entity.cefrLevel).code,
                sourceSentence = entity.sourceSentence.trim(),
                tags = tags,
                linguistics = CloudLinguisticsMapper.toMap(linguistics),
                needsCheck = entity.needsCheck,
                state = entity.state,
                dueAt = entity.dueAt,
                stability = entity.stability,
                difficulty = entity.difficulty,
                elapsedDays = entity.elapsedDays,
                scheduledDays = entity.scheduledDays,
                reps = entity.reps,
                lapses = entity.lapses,
                lastReviewAt = entity.lastReviewAt,
                suspended = entity.isSuspended,
                buriedUntil = entity.buriedUntil,
                clientCreatedAt = entity.createdAt,
                clientUpdatedAt = entity.updatedAt
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudReviewLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deckCloudId: String = "",
    val deckName: String = "",
    val cardCloudId: String = "",
    val cardLemma: String = "",
    val rating: Int = 3,
    val studyMode: String = StudyMode.FI_TO_VI.code,
    val stateBefore: Int = 0,
    val stateAfter: Int = 0,
    val stabilityBefore: Double = 0.0,
    val stabilityAfter: Double = 0.0,
    val difficultyBefore: Double = 0.0,
    val difficultyAfter: Double = 0.0,
    val elapsedDays: Int = 0,
    val scheduledDays: Int = 0,
    val durationMs: Long = 0L,
    val reviewedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val safeMode = StudyMode.entries.firstOrNull { it.code == studyMode }?.code ?: StudyMode.FI_TO_VI.code
        return mapOf(
            "userId" to userId,
            "deckCloudId" to deckCloudId,
            "deckName" to deckName.trim().take(160).ifBlank { "Bộ thẻ" },
            "cardCloudId" to cardCloudId,
            "cardLemma" to cardLemma.trim().take(200).ifBlank { "?" },
            "rating" to rating.coerceIn(1, 4),
            "studyMode" to safeMode,
            "stateBefore" to stateBefore.coerceIn(0, 3),
            "stateAfter" to stateAfter.coerceIn(0, 3),
            "stabilityBefore" to stabilityBefore.coerceAtLeast(0.0),
            "stabilityAfter" to stabilityAfter.coerceAtLeast(0.0),
            "difficultyBefore" to difficultyBefore.coerceAtLeast(0.0),
            "difficultyAfter" to difficultyAfter.coerceAtLeast(0.0),
            "elapsedDays" to elapsedDays.coerceAtLeast(0),
            "scheduledDays" to scheduledDays.coerceAtLeast(0),
            "durationMs" to durationMs.coerceIn(0L, 3_600_000L),
            "reviewedAt" to reviewedAt.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    fun toRoomEntity(localDeckId: Long, localCardId: Long): ReviewLogEntity = ReviewLogEntity(
        id = 0L,
        cardId = localCardId,
        deckId = localDeckId,
        rating = rating.coerceIn(1, 4),
        studyMode = StudyMode.entries.firstOrNull { it.code == studyMode }?.code ?: StudyMode.FI_TO_VI.code,
        stateBefore = stateBefore.coerceIn(0, 3),
        stateAfter = stateAfter.coerceIn(0, 3),
        stabilityBefore = stabilityBefore,
        stabilityAfter = stabilityAfter,
        difficultyBefore = difficultyBefore,
        difficultyAfter = difficultyAfter,
        elapsedDays = elapsedDays,
        scheduledDays = scheduledDays,
        durationMs = durationMs,
        reviewedAt = reviewedAt
    )

    companion object {
        fun fromEntity(
            uid: String,
            deckName: String,
            cardLemma: String,
            entity: ReviewLogEntity
        ): CloudReviewLog = CloudReviewLog(
            id = CloudIdGenerator.reviewLogDocId(deckName, cardLemma, entity.reviewedAt),
            userId = uid,
            deckCloudId = CloudIdGenerator.deckDocId(deckName),
            deckName = deckName.trim(),
            cardCloudId = CloudIdGenerator.cardDocId(deckName, cardLemma),
            cardLemma = cardLemma.trim(),
            rating = entity.rating,
            studyMode = entity.studyMode,
            stateBefore = entity.stateBefore,
            stateAfter = entity.stateAfter,
            stabilityBefore = entity.stabilityBefore,
            stabilityAfter = entity.stabilityAfter,
            difficultyBefore = entity.difficultyBefore,
            difficultyAfter = entity.difficultyAfter,
            elapsedDays = entity.elapsedDays,
            scheduledDays = entity.scheduledDays,
            durationMs = entity.durationMs,
            reviewedAt = entity.reviewedAt
        )
    }
}

/**
 * Converts CardLinguistics to/from native Firestore Maps & Lists (never JSON strings).
 */
object CloudLinguisticsMapper {
    fun toMap(linguistics: CardLinguistics): Map<String, Any> {
        val result = mutableMapOf<String, Any>()

        linguistics.nounAdj?.takeIf { it.hasContent() }?.let { na ->
            result["nounAdj"] = mapOf(
                "wordType" to na.wordType,
                "kptGradation" to na.kptGradation,
                "sgGenetiivi" to na.sgGenetiivi,
                "sgPartitiivi" to na.sgPartitiivi,
                "sgInessiivi" to na.sgInessiivi,
                "sgIllatiivi" to na.sgIllatiivi,
                "plNominatiivi" to na.plNominatiivi,
                "plGenetiivi" to na.plGenetiivi,
                "plPartitiivi" to na.plPartitiivi,
                "plIllatiivi" to na.plIllatiivi,
                "comparative" to na.comparative,
                "superlative" to na.superlative
            )
        }

        linguistics.verb?.takeIf { it.hasContent() }?.let { v ->
            result["verb"] = mapOf(
                "verbType" to v.verbType,
                "kptGradation" to v.kptGradation,
                "presentMina" to v.presentMina,
                "presentSina" to v.presentSina,
                "presentHan" to v.presentHan,
                "presentMe" to v.presentMe,
                "presentTe" to v.presentTe,
                "presentHe" to v.presentHe,
                "presentNegative" to v.presentNegative,
                "imperfekti" to v.imperfekti,
                "perfekti" to v.perfekti,
                "konditionaali" to v.konditionaali,
                "imperatiivi" to v.imperatiivi,
                "passiivi" to v.passiivi
            )
        }

        if (linguistics.rektio.isNotEmpty()) {
            result["rektio"] = linguistics.rektio.map { r ->
                mapOf(
                    "pattern" to r.pattern,
                    "explanation" to r.explanation,
                    "example" to r.example
                )
            }
        }

        if (linguistics.compoundParts.isNotEmpty()) {
            result["compoundParts"] = linguistics.compoundParts.map { c ->
                mapOf("part" to c.part, "meaning" to c.meaning)
            }
        }

        if (linguistics.examples.isNotEmpty()) {
            result["examples"] = linguistics.examples.map { ex ->
                mapOf(
                    "finnish" to ex.finnish,
                    "vietnamese" to ex.vietnamese,
                    "level" to ex.level
                )
            }
        }

        if (linguistics.collocations.isNotEmpty()) {
            result["collocations"] = linguistics.collocations
        }
        if (linguistics.kirjakieliVsPuhekieli.isNotBlank()) {
            result["kirjakieliVsPuhekieli"] = linguistics.kirjakieliVsPuhekieli
        }
        if (linguistics.memoryTip.isNotBlank()) {
            result["memoryTip"] = linguistics.memoryTip
        }
        return result
    }

    fun fromMap(raw: Map<String, Any>?): CardLinguistics {
        if (raw.isNullOrEmpty()) return CardLinguistics()

        @Suppress("UNCHECKED_CAST")
        val naMap = raw["nounAdj"] as? Map<String, Any?>
        val nounAdj = naMap?.let {
            NounAdjInflection(
                wordType = it["wordType"] as? String ?: "",
                kptGradation = it["kptGradation"] as? String ?: "",
                sgGenetiivi = it["sgGenetiivi"] as? String ?: "",
                sgPartitiivi = it["sgPartitiivi"] as? String ?: "",
                sgInessiivi = it["sgInessiivi"] as? String ?: "",
                sgIllatiivi = it["sgIllatiivi"] as? String ?: "",
                plNominatiivi = it["plNominatiivi"] as? String ?: "",
                plGenetiivi = it["plGenetiivi"] as? String ?: "",
                plPartitiivi = it["plPartitiivi"] as? String ?: "",
                plIllatiivi = it["plIllatiivi"] as? String ?: "",
                comparative = it["comparative"] as? String ?: "",
                superlative = it["superlative"] as? String ?: ""
            )
        }?.takeIf { it.hasContent() }

        @Suppress("UNCHECKED_CAST")
        val vMap = raw["verb"] as? Map<String, Any?>
        val verb = vMap?.let {
            VerbConjugation(
                verbType = it["verbType"] as? String ?: "",
                kptGradation = it["kptGradation"] as? String ?: "",
                presentMina = it["presentMina"] as? String ?: "",
                presentSina = it["presentSina"] as? String ?: "",
                presentHan = it["presentHan"] as? String ?: "",
                presentMe = it["presentMe"] as? String ?: "",
                presentTe = it["presentTe"] as? String ?: "",
                presentHe = it["presentHe"] as? String ?: "",
                presentNegative = it["presentNegative"] as? String ?: "",
                imperfekti = it["imperfekti"] as? String ?: "",
                perfekti = it["perfekti"] as? String ?: "",
                konditionaali = it["konditionaali"] as? String ?: "",
                imperatiivi = it["imperatiivi"] as? String ?: "",
                passiivi = it["passiivi"] as? String ?: ""
            )
        }?.takeIf { it.hasContent() }

        @Suppress("UNCHECKED_CAST")
        val rektioList = (raw["rektio"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            RektioItem(
                pattern = m["pattern"] as? String ?: "",
                explanation = m["explanation"] as? String ?: "",
                example = m["example"] as? String ?: ""
            )
        }.orEmpty()

        @Suppress("UNCHECKED_CAST")
        val compounds = (raw["compoundParts"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            CompoundPart(
                part = m["part"] as? String ?: "",
                meaning = m["meaning"] as? String ?: ""
            )
        }.orEmpty()

        @Suppress("UNCHECKED_CAST")
        val examples = (raw["examples"] as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            ExampleSentence(
                finnish = m["finnish"] as? String ?: "",
                vietnamese = m["vietnamese"] as? String ?: "",
                level = m["level"] as? String ?: ""
            )
        }.orEmpty()

        val collocations = (raw["collocations"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()

        return CardLinguistics(
            nounAdj = nounAdj,
            verb = verb,
            rektio = rektioList,
            compoundParts = compounds,
            examples = examples,
            collocations = collocations,
            kirjakieliVsPuhekieli = raw["kirjakieliVsPuhekieli"] as? String ?: "",
            memoryTip = raw["memoryTip"] as? String ?: ""
        )
    }
}
