package com.example.domain.model

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

enum class PartOfSpeech(val code: String, val labelVi: String) {
    NOUN("noun", "Danh từ"),
    VERB("verb", "Động từ"),
    ADJECTIVE("adjective", "Tính từ"),
    ADVERB("adverb", "Trạng từ"),
    PRONOUN("pronoun", "Đại từ"),
    NUMERAL("numeral", "Số từ"),
    ADPOSITION("adposition", "Giới từ / Hậu giới từ"),
    CONJUNCTION("conjunction", "Liên từ"),
    PHRASE("phrase", "Cụm từ"),
    OTHER("other", "Khác");

    val isNominal: Boolean
        get() = this == NOUN || this == ADJECTIVE || this == PRONOUN || this == NUMERAL

    companion object {
        fun fromCode(code: String): PartOfSpeech {
            val normalized = code.trim().lowercase()
            return entries.firstOrNull {
                it.code == normalized || it.labelVi.lowercase() == normalized
            } ?: OTHER
        }
    }
}

enum class CefrLevel(val code: String) {
    A1("A1"),
    A2("A2"),
    B1("B1"),
    B2("B2"),
    C1("C1"),
    C2("C2");

    companion object {
        fun fromCode(code: String): CefrLevel =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: A1
    }
}

enum class StudyMode(val code: String, val labelVi: String) {
    FI_TO_VI("FI_TO_VI", "Phần → Việt"),
    VI_TO_FI("VI_TO_FI", "Việt → Phần (gõ)"),
    QUIZ("QUIZ", "Trắc nghiệm"),
    DICTATION("DICTATION", "Nghe rồi viết"),
    CLOZE("CLOZE", "Điền vào câu")
}

enum class DuplicateAction {
    SKIP,
    OVERWRITE,
    MERGE
}

enum class ThemePreference(val code: String, val labelVi: String) {
    SYSTEM("system", "Theo hệ thống"),
    LIGHT("light", "Sáng"),
    DARK("dark", "Tối");

    companion object {
        fun fromCode(code: String?): ThemePreference =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

@JsonClass(generateAdapter = true)
data class NounAdjInflection(
    val wordType: String = "",
    val kptGradation: String = "",
    val sgGenetiivi: String = "",
    val sgPartitiivi: String = "",
    val sgInessiivi: String = "",
    val sgIllatiivi: String = "",
    val plNominatiivi: String = "",
    val plGenetiivi: String = "",
    val plPartitiivi: String = "",
    val plIllatiivi: String = "",
    val comparative: String = "",
    val superlative: String = ""
) {
    fun hasContent(): Boolean = listOf(
        wordType, kptGradation, sgGenetiivi, sgPartitiivi, sgInessiivi, sgIllatiivi,
        plNominatiivi, plGenetiivi, plPartitiivi, plIllatiivi, comparative, superlative
    ).any { it.isNotBlank() }

    fun allForms(): List<String> = listOf(
        sgGenetiivi, sgPartitiivi, sgInessiivi, sgIllatiivi,
        plNominatiivi, plGenetiivi, plPartitiivi, plIllatiivi,
        comparative, superlative
    ).filter { it.isNotBlank() }
}

@JsonClass(generateAdapter = true)
data class VerbConjugation(
    val verbType: String = "",
    val kptGradation: String = "",
    val presentMina: String = "",
    val presentSina: String = "",
    val presentHan: String = "",
    val presentMe: String = "",
    val presentTe: String = "",
    val presentHe: String = "",
    val presentNegative: String = "",
    val imperfekti: String = "",
    val perfekti: String = "",
    val konditionaali: String = "",
    val imperatiivi: String = "",
    val passiivi: String = ""
) {
    fun hasContent(): Boolean = listOf(
        verbType, kptGradation, presentMina, presentSina, presentHan,
        presentMe, presentTe, presentHe, presentNegative,
        imperfekti, perfekti, konditionaali, imperatiivi, passiivi
    ).any { it.isNotBlank() }

    fun allForms(): List<String> = listOf(
        presentMina, presentSina, presentHan, presentMe, presentTe, presentHe,
        presentNegative, imperfekti, perfekti, konditionaali, imperatiivi, passiivi
    ).filter { it.isNotBlank() }
}

@JsonClass(generateAdapter = true)
data class RektioItem(
    val pattern: String = "",
    val explanation: String = "",
    val example: String = ""
)

@JsonClass(generateAdapter = true)
data class CompoundPart(
    val part: String = "",
    val meaning: String = ""
)

@JsonClass(generateAdapter = true)
data class ExampleSentence(
    val finnish: String = "",
    val vietnamese: String = "",
    val level: String = ""
)

@JsonClass(generateAdapter = true)
data class CardLinguistics(
    val nounAdj: NounAdjInflection? = null,
    val verb: VerbConjugation? = null,
    val rektio: List<RektioItem> = emptyList(),
    val compoundParts: List<CompoundPart> = emptyList(),
    val examples: List<ExampleSentence> = emptyList(),
    val collocations: List<String> = emptyList(),
    val kirjakieliVsPuhekieli: String = "",
    val memoryTip: String = ""
)

object LinguisticsSerializer {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val linguisticsAdapter = moshi.adapter(CardLinguistics::class.java)
    private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(stringListType)

    fun toJson(linguistics: CardLinguistics): String =
        linguisticsAdapter.toJson(linguistics)

    fun fromJson(json: String): CardLinguistics =
        runCatching {
            if (json.isBlank()) CardLinguistics()
            else linguisticsAdapter.fromJson(json) ?: CardLinguistics()
        }.getOrDefault(CardLinguistics())

    fun stringListToJson(items: List<String>): String =
        stringListAdapter.toJson(items.map { it.trim() }.filter { it.isNotEmpty() }.distinct())

    fun stringListFromJson(json: String): List<String> =
        runCatching {
            if (json.isBlank()) emptyList()
            else stringListAdapter.fromJson(json).orEmpty()
        }.getOrDefault(emptyList())

    fun buildSearchableForms(
        lemma: String,
        inputForm: String,
        meanings: List<String>,
        tags: List<String>,
        linguistics: CardLinguistics
    ): String {
        val tokens = buildList {
            add(lemma)
            add(inputForm)
            addAll(meanings)
            addAll(tags)
            linguistics.nounAdj?.let { addAll(it.allForms()) }
            linguistics.verb?.let { addAll(it.allForms()) }
            linguistics.compoundParts.forEach { add(it.part) }
            linguistics.collocations.forEach { add(it) }
        }
        return tokens
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" | ")
    }
}
