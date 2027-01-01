package com.example.data.backup

import androidx.room.withTransaction
import com.example.data.local.CardEntity
import com.example.data.local.DeckEntity
import com.example.data.local.LookupCacheEntity
import com.example.data.local.ReviewLogEntity
import com.example.data.local.SuomiKorttiDatabase
import com.example.domain.model.LinguisticsSerializer
import com.example.domain.model.PartOfSpeech
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class RestoreMode {
    MERGE,
    REPLACE_ALL
}

@JsonClass(generateAdapter = true)
data class SuomiKorttiBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appName: String = "SuomiKortti",
    val exportedAt: Long = System.currentTimeMillis(),
    val decks: List<DeckEntity> = emptyList(),
    val cards: List<CardEntity> = emptyList(),
    val reviewLogs: List<ReviewLogEntity> = emptyList(),
    val lookupCache: List<LookupCacheEntity> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupRestoreSummary(
    val decksCount: Int,
    val cardsCount: Int,
    val reviewLogsCount: Int,
    val cacheCount: Int
)

class BackupExportManager(
    private val database: SuomiKorttiDatabase
) {
    companion object {
        const val WEEKLY_BACKUP_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

        fun isWeeklyBackupDue(
            lastBackupAt: Long,
            totalCards: Int,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (totalCards <= 0) return false
            if (lastBackupAt <= 0L) return true
            return (nowMs - lastBackupAt) >= WEEKLY_BACKUP_INTERVAL_MS
        }
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(SuomiKorttiBackupPayload::class.java).indent("  ")

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val payload = SuomiKorttiBackupPayload(
            schemaVersion = SuomiKorttiBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = System.currentTimeMillis(),
            decks = database.deckDao().getAllDecks(),
            cards = database.cardDao().getAllCards(),
            reviewLogs = database.reviewLogDao().getAllLogs(),
            lookupCache = database.lookupCacheDao().getAll()
        )
        backupAdapter.toJson(payload)
    }

    suspend fun restoreBackupJson(
        rawJson: String,
        mode: RestoreMode
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawJson.trim().removePrefix("\uFEFF")
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
                "File sao lưu không phải JSON hợp lệ."
            }
            val payload = backupAdapter.fromJson(trimmed)
                ?: error("Không đọc được nội dung file sao lưu SuomiKortti.")
            require(payload.schemaVersion in 1..SuomiKorttiBackupPayload.CURRENT_SCHEMA_VERSION) {
                "Phiên bản file sao lưu (${payload.schemaVersion}) chưa được hỗ trợ."
            }

            when (mode) {
                RestoreMode.REPLACE_ALL -> restoreReplaceAll(payload)
                RestoreMode.MERGE -> restoreMerge(payload)
            }
        }
    }

    private suspend fun restoreReplaceAll(payload: SuomiKorttiBackupPayload): BackupRestoreSummary {
        val validDeckIds = payload.decks.map { it.id }.toSet()
        val validCards = payload.cards.filter { it.deckId in validDeckIds }
        val validCardIds = validCards.map { it.id }.toSet()
        val validLogs = payload.reviewLogs.filter { it.cardId in validCardIds && it.deckId in validDeckIds }

        database.withTransaction {
            database.reviewLogDao().deleteAllLogs()
            database.deckDao().deleteAllDecks() // cascades cards
            database.lookupCacheDao().deleteAll()

            if (payload.decks.isNotEmpty()) {
                database.deckDao().insertDecksReplace(payload.decks)
            }
            if (validCards.isNotEmpty()) {
                database.cardDao().insertCardsReplace(validCards)
            }
            if (validLogs.isNotEmpty()) {
                database.reviewLogDao().insertLogsReplace(validLogs)
            }
            if (payload.lookupCache.isNotEmpty()) {
                database.lookupCacheDao().upsertAll(payload.lookupCache)
            }
        }

        return BackupRestoreSummary(
            decksCount = payload.decks.size,
            cardsCount = validCards.size,
            reviewLogsCount = validLogs.size,
            cacheCount = payload.lookupCache.size
        )
    }

    private suspend fun restoreMerge(payload: SuomiKorttiBackupPayload): BackupRestoreSummary {
        var addedOrUpdatedDecks = 0
        var addedOrUpdatedCards = 0
        var addedLogs = 0

        database.withTransaction {
            val existingDecks = database.deckDao().getAllDecks()
            val deckByLowerName = existingDecks.associateBy { it.name.trim().lowercase() }.toMutableMap()
            val oldDeckIdToNewDeckId = HashMap<Long, Long>()

            for (deck in payload.decks) {
                val key = deck.name.trim().lowercase()
                val existing = deckByLowerName[key]
                if (existing != null) {
                    oldDeckIdToNewDeckId[deck.id] = existing.id
                } else {
                    val insertedId = database.deckDao().insertDeck(deck.copy(id = 0L))
                    oldDeckIdToNewDeckId[deck.id] = insertedId
                    deckByLowerName[key] = deck.copy(id = insertedId)
                    addedOrUpdatedDecks++
                }
            }

            val oldCardIdToNewCardId = HashMap<Long, Long>()
            for (card in payload.cards) {
                val targetDeckId = oldDeckIdToNewDeckId[card.deckId] ?: continue
                val existing = database.cardDao().findByLemmaInDeck(targetDeckId, card.lemma)
                if (existing != null) {
                    oldCardIdToNewCardId[card.id] = existing.id
                } else {
                    val insertedId = database.cardDao().insertCard(
                        card.copy(id = 0L, deckId = targetDeckId)
                    )
                    oldCardIdToNewCardId[card.id] = insertedId
                    addedOrUpdatedCards++
                }
            }

            val existingLogKeys = database.reviewLogDao().getAllLogs()
                .map { "${it.cardId}|${it.reviewedAt}" }
                .toHashSet()

            val logsToInsert = mutableListOf<ReviewLogEntity>()
            for (log in payload.reviewLogs) {
                val mappedCardId = oldCardIdToNewCardId[log.cardId] ?: continue
                val mappedDeckId = oldDeckIdToNewDeckId[log.deckId] ?: continue
                val key = "$mappedCardId|${log.reviewedAt}"
                if (existingLogKeys.add(key)) {
                    logsToInsert.add(
                        log.copy(
                            id = 0L,
                            cardId = mappedCardId,
                            deckId = mappedDeckId
                        )
                    )
                }
            }
            if (logsToInsert.isNotEmpty()) {
                database.reviewLogDao().insertLogsReplace(logsToInsert)
                addedLogs = logsToInsert.size
            }

            if (payload.lookupCache.isNotEmpty()) {
                database.lookupCacheDao().upsertAll(payload.lookupCache)
            }
        }

        return BackupRestoreSummary(
            decksCount = addedOrUpdatedDecks,
            cardsCount = addedOrUpdatedCards,
            reviewLogsCount = addedLogs,
            cacheCount = payload.lookupCache.size
        )
    }

    /**
     * Generates a UTF-8 TSV file ready to import directly into Anki / AnkiDroid.
     * Columns: Deck \t Front \t Back (HTML) \t Tags
     */
    suspend fun exportAnkiTsv(deckIdFilter: Long? = null): String = withContext(Dispatchers.IO) {
        val decks = database.deckDao().getAllDecks().associateBy { it.id }
        val cards = if (deckIdFilter != null) {
            database.cardDao().getCardsInDeck(deckIdFilter)
        } else {
            database.cardDao().getAllCards()
        }

        buildString {
            appendLine("#separator:tab")
            appendLine("#html:true")
            appendLine("#deck column:1")
            appendLine("#tags column:4")

            for (card in cards) {
                val deckName = sanitizeTsvField(decks[card.deckId]?.name ?: "SuomiKortti")
                val meanings = LinguisticsSerializer.stringListFromJson(card.meaningsJson)
                val tags = LinguisticsSerializer.stringListFromJson(card.tagsJson)
                val linguistics = LinguisticsSerializer.fromJson(card.linguisticsJson)
                val posLabel = PartOfSpeech.fromCode(card.partOfSpeech).labelVi

                val frontHtml = buildString {
                    append("<b>").append(escapeHtml(card.lemma)).append("</b>")
                    if (card.inputForm.isNotBlank() && !card.inputForm.equals(card.lemma, ignoreCase = true)) {
                        append("<br><small>").append(escapeHtml(card.inputForm)).append("</small>")
                    }
                    append("<br><small>[").append(escapeHtml(card.cefrLevel)).append(" · ")
                        .append(escapeHtml(posLabel)).append("]</small>")
                }

                val backHtml = buildString {
                    if (meanings.isNotEmpty()) {
                        append("<b>").append(escapeHtml(meanings.joinToString("; "))).append("</b>")
                    }
                    if (card.inputFormExplanation.isNotBlank()) {
                        append("<br><i>").append(escapeHtml(card.inputFormExplanation)).append("</i>")
                    }
                    linguistics.nounAdj?.takeIf { it.hasContent() }?.let { na ->
                        append("<br><br><b>Biến cách:</b> ")
                        val parts = listOfNotNull(
                            na.sgGenetiivi.takeIf { it.isNotBlank() }?.let { "Gen: $it" },
                            na.sgPartitiivi.takeIf { it.isNotBlank() }?.let { "Part: $it" },
                            na.sgInessiivi.takeIf { it.isNotBlank() }?.let { "Iness: $it" },
                            na.sgIllatiivi.takeIf { it.isNotBlank() }?.let { "Illat: $it" },
                            na.plPartitiivi.takeIf { it.isNotBlank() }?.let { "Pl.Part: $it" }
                        )
                        append(escapeHtml(parts.joinToString(" | ")))
                    }
                    linguistics.verb?.takeIf { it.hasContent() }?.let { v ->
                        append("<br><br><b>Chia động từ (${escapeHtml(v.verbType)}):</b> ")
                        val parts = listOfNotNull(
                            v.presentMina.takeIf { it.isNotBlank() }?.let { "minä $it" },
                            v.imperfekti.takeIf { it.isNotBlank() }?.let { "Imp: $it" },
                            v.perfekti.takeIf { it.isNotBlank() }?.let { "Perf: $it" },
                            v.konditionaali.takeIf { it.isNotBlank() }?.let { "Kond: $it" },
                            v.passiivi.takeIf { it.isNotBlank() }?.let { "Pass: $it" }
                        )
                        append(escapeHtml(parts.joinToString(" | ")))
                    }
                    if (linguistics.examples.isNotEmpty()) {
                        append("<br><br><b>Ví dụ:</b>")
                        linguistics.examples.forEach { ex ->
                            append("<br>• ").append(escapeHtml(ex.finnish))
                            if (ex.vietnamese.isNotBlank()) {
                                append(" — <i>").append(escapeHtml(ex.vietnamese)).append("</i>")
                            }
                        }
                    }
                    if (linguistics.kirjakieliVsPuhekieli.isNotBlank()) {
                        append("<br><br><b>Văn viết / nói:</b> ").append(escapeHtml(linguistics.kirjakieliVsPuhekieli))
                    }
                    if (linguistics.memoryTip.isNotBlank()) {
                        append("<br><br><b>Mẹo nhớ:</b> ").append(escapeHtml(linguistics.memoryTip))
                    }
                }

                val ankiTags = (tags + listOf(card.cefrLevel, card.partOfSpeech))
                    .map { it.trim().replace(Regex("\\s+"), "_") }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(" ")

                append(deckName)
                append('\t')
                append(sanitizeTsvField(frontHtml))
                append('\t')
                append(sanitizeTsvField(backHtml))
                append('\t')
                appendLine(sanitizeTsvField(ankiTags))
            }
        }
    }

    private fun sanitizeTsvField(raw: String): String =
        raw.replace('\t', ' ').replace("\r\n", "<br>").replace('\n', ' ').replace('\r', ' ').trim()

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
