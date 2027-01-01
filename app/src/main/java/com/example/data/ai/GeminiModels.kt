package com.example.data.ai

import com.example.data.repository.VocabCard
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.CompoundPart
import com.example.domain.model.ExampleSentence
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.RektioItem
import com.example.domain.model.VerbConjugation
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

object GeminiModelConfig {
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    const val ALTERNATE_MODEL = "gemini-3.8-flash"

    val SUPPORTED_MODELS = listOf(DEFAULT_MODEL, ALTERNATE_MODEL)

    const val CORE_SYSTEM_INSTRUCTION =
        "Mày là từ điển Phần–Việt. Đưa từ về dạng gốc, nghĩa tự nhiên, dạng biến đổi phải đúng kirjakieli. " +
            "Không chắc thì đánh dấu needsCheck, không bịa. Không phải tiếng Phần thì báo."

    val DETAILED_SYSTEM_INSTRUCTION = """
        $CORE_SYSTEM_INSTRUCTION
        
        Quy tắc phân tích tiếng Phần Lan bắt buộc:
        1. Hỗ trợ cả văn nói (puhekieli) như oon -> olla, meen -> mennä, tuun -> tulla, mä -> minä, sekä hậu tố sở hữu và biến đổi K-P-T như kaupassa -> kauppa, menin -> mennä, käsissään -> käsi, vesiä -> vesi, söisin -> syödä.
        2. Nếu từ đầu vào có nhiều dạng gốc/nghĩa đồng âm khác hẳn nhau (ví dụ: kuusi = số 6 / cây vân sam; voin = voida / voi; tapaan = tavata / tapa; palaa = palaa / palata) và ngữ cảnh không loại trừ được hoàn toàn, trả status="AMBIGUOUS" và liệt kê TẤT CẢ các khả năng trong mảng candidates (mỗi khả năng đủ thông tin). Không tự đoán 1 khả năng duy nhất.
        3. Nếu người dùng gõ sai chính tả tiếng Phần, trả status="TYPO", ghi rõ lời giải thích tiếng Việt trong messageVi, và điền 1-5 từ gợi ý đúng vào suggestions.
        4. Nếu không phải tiếng Phần Lan (ví dụ tiếng Việt, tiếng Anh, chuỗi vô nghĩa), trả status="NOT_FINNISH" và giải thích ngắn gọn trong messageVi.
        5. Nếu hợp lệ (status="OK" hoặc "AMBIGUOUS"):
           - lemma: dạng gốc chuẩn kirjakieli.
           - inputForm: đúng từ người dùng nhập.
           - inputFormExplanation: giải thích rõ dạng ngữ pháp đã nhập bằng tiếng Việt (ví dụ: "Inessiivi số ít của kauppa", "Dạng văn nói của olen (ngôi 1 số ít hiện tại của olla)").
           - meanings: mảng nghĩa tiếng Việt tự nhiên, nghĩa phổ biến nhất đứng đầu.
           - partOfSpeech: một trong [noun, verb, adjective, adverb, pronoun, numeral, adposition, conjunction, phrase, other].
           - cefrLevel: một trong [A1, A2, B1, B2, C1, C2].
           - Với danh từ/tính từ/số từ/đại từ: điền đầy đủ nounAdj (loại biến cách, K-P-T, genetiivi, partitiivi, inessiivi, illatiivi, số nhiều nominatiivi/genetiivi/partitiivi/illatiivi; tính từ thêm comparative và superlative) đúng chuẩn kirjakieli.
           - Với động từ: điền đầy đủ verb (verbityyppi 1-6, K-P-T, 6 ngôi hiện tại minä/sinä/hän/me/te/he, phủ định, imperfekti, perfekti, konditionaali, imperatiivi, passiivi) đúng chuẩn kirjakieli.
           - rektio: kèm ví dụ nếu có.
           - compoundParts: tách thành phần nếu là từ ghép.
           - examples: đúng 3 ví dụ từ dễ đến khó (level: "Dễ", "Trung bình", "Khó") kèm dịch tiếng Việt tự nhiên.
           - collocations: các cụm từ hay đi cùng.
           - kirjakieliVsPuhekieli: so sánh sự khác nhau giữa văn viết và văn nói (nếu có).
           - memoryTip: mẹo nhớ ngắn gọn, dễ liên tưởng cho người Việt.
           - needsCheck: true nếu có bất kỳ dạng biến đổi hiếm hoặc chi tiết nào không chắc chắn 100%.
    """.trimIndent()

    fun normalizeModelName(model: String): String =
        if (model in SUPPORTED_MODELS) model else DEFAULT_MODEL
}

enum class LookupStatus(val code: String) {
    OK("OK"),
    AMBIGUOUS("AMBIGUOUS"),
    TYPO("TYPO"),
    NOT_FINNISH("NOT_FINNISH");

    companion object {
        fun fromCode(code: String): LookupStatus =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: NOT_FINNISH
    }
}

@JsonClass(generateAdapter = true)
data class GeminiCandidateDto(
    val lemma: String = "",
    val inputForm: String = "",
    val inputFormExplanation: String = "",
    val meanings: List<String> = emptyList(),
    val partOfSpeech: String = "other",
    val cefrLevel: String = "A1",
    val needsCheck: Boolean = false,
    val nounAdj: NounAdjInflection? = null,
    val verb: VerbConjugation? = null,
    val rektio: List<RektioItem> = emptyList(),
    val compoundParts: List<CompoundPart> = emptyList(),
    val examples: List<ExampleSentence> = emptyList(),
    val collocations: List<String> = emptyList(),
    val kirjakieliVsPuhekieli: String = "",
    val memoryTip: String = ""
) {
    fun toVocabCard(deckId: Long, sourceSentence: String = ""): VocabCard {
        val pos = PartOfSpeech.fromCode(partOfSpeech)
        val cleanMeanings = meanings.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanExamples = examples
            .filter { it.finnish.isNotBlank() }
            .mapIndexed { index, ex ->
                ex.copy(
                    finnish = ex.finnish.trim(),
                    vietnamese = ex.vietnamese.trim(),
                    level = ex.level.trim().ifBlank {
                        when (index) {
                            0 -> "Dễ"
                            1 -> "Trung bình"
                            else -> "Khó"
                        }
                    }
                )
            }
        val cleanRektio = rektio.filter { it.pattern.isNotBlank() }.map {
            it.copy(
                pattern = it.pattern.trim(),
                explanation = it.explanation.trim(),
                example = it.example.trim()
            )
        }
        val cleanCompounds = compoundParts.filter { it.part.isNotBlank() }.map {
            it.copy(part = it.part.trim(), meaning = it.meaning.trim())
        }
        val cleanCollocations = collocations.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        return VocabCard(
            deckId = deckId,
            lemma = lemma.trim(),
            inputForm = inputForm.trim(),
            inputFormExplanation = inputFormExplanation.trim(),
            meanings = cleanMeanings,
            partOfSpeech = pos,
            cefrLevel = CefrLevel.fromCode(cefrLevel),
            sourceSentence = sourceSentence.trim(),
            linguistics = CardLinguistics(
                nounAdj = nounAdj?.takeIf { it.hasContent() },
                verb = verb?.takeIf { it.hasContent() },
                rektio = cleanRektio,
                compoundParts = cleanCompounds,
                examples = cleanExamples,
                collocations = cleanCollocations,
                kirjakieliVsPuhekieli = kirjakieliVsPuhekieli.trim(),
                memoryTip = memoryTip.trim()
            ),
            needsCheck = needsCheck
        )
    }
}

@JsonClass(generateAdapter = true)
data class GeminiLookupPayload(
    val status: String = "NOT_FINNISH",
    val messageVi: String = "",
    val suggestions: List<String> = emptyList(),
    val candidates: List<GeminiCandidateDto> = emptyList()
) {
    val parsedStatus: LookupStatus
        get() = LookupStatus.fromCode(status)
}

@JsonClass(generateAdapter = true)
data class MemoryTipPayload(
    val memoryTip: String = ""
)

data class BatchWordInput(
    val word: String,
    val hintMeaning: String = ""
)

@JsonClass(generateAdapter = true)
data class BatchLookupItemResult(
    val inputWord: String = "",
    val status: String = "NOT_FINNISH",
    val messageVi: String = "",
    val candidate: GeminiCandidateDto? = null
) {
    val parsedStatus: LookupStatus
        get() = LookupStatus.fromCode(status)
}

@JsonClass(generateAdapter = true)
data class BatchLookupPayload(
    val items: List<BatchLookupItemResult> = emptyList()
)

object GeminiJsonParser {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val lookupAdapter = moshi.adapter(GeminiLookupPayload::class.java)
    private val batchLookupAdapter = moshi.adapter(BatchLookupPayload::class.java)
    private val tipAdapter = moshi.adapter(MemoryTipPayload::class.java)

    fun toJson(payload: GeminiLookupPayload): String = lookupAdapter.toJson(payload)

    fun parseAndValidateLookup(rawJson: String, originalInput: String): Result<GeminiLookupPayload> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
                "Phản hồi từ Gemini không phải JSON hợp lệ."
            }
            val parsed = lookupAdapter.fromJson(trimmed)
                ?: error("Không đọc được dữ liệu JSON từ Gemini.")

            val status = parsed.parsedStatus
            when (status) {
                LookupStatus.OK, LookupStatus.AMBIGUOUS -> {
                    val validCandidates = parsed.candidates.mapNotNull { candidate ->
                        val cleanLemma = candidate.lemma.trim()
                        val cleanMeanings = candidate.meanings.map { it.trim() }.filter { it.isNotEmpty() }
                        if (cleanLemma.isEmpty() || cleanMeanings.isEmpty()) {
                            null
                        } else {
                            candidate.copy(
                                lemma = cleanLemma,
                                inputForm = candidate.inputForm.trim().ifBlank { originalInput.trim() },
                                meanings = cleanMeanings
                            )
                        }
                    }
                    require(validCandidates.isNotEmpty()) {
                        "Gemini không trả về dạng gốc và nghĩa hợp lệ cho \"$originalInput\"."
                    }
                    val resolvedStatus = if (validCandidates.size > 1) {
                        LookupStatus.AMBIGUOUS.code
                    } else {
                        LookupStatus.OK.code
                    }
                    parsed.copy(
                        status = resolvedStatus,
                        candidates = validCandidates
                    )
                }
                LookupStatus.TYPO -> {
                    val cleanSuggestions = parsed.suggestions
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                    parsed.copy(
                        status = LookupStatus.TYPO.code,
                        suggestions = cleanSuggestions,
                        messageVi = parsed.messageVi.trim().ifBlank {
                            "Từ \"$originalInput\" có thể bị sai chính tả tiếng Phần."
                        }
                    )
                }
                LookupStatus.NOT_FINNISH -> {
                    parsed.copy(
                        status = LookupStatus.NOT_FINNISH.code,
                        messageVi = parsed.messageVi.trim().ifBlank {
                            "\"$originalInput\" không phải là từ tiếng Phần Lan."
                        }
                    )
                }
            }
        }
    }

    fun parseBatchLookup(rawJson: String): Result<BatchLookupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
            "Phản hồi lô từ Gemini không phải JSON hợp lệ."
        }
        val parsed = batchLookupAdapter.fromJson(trimmed)
            ?: error("Không đọc được JSON lô từ Gemini.")
        val normalized = parsed.items.map { item ->
            val cleanInput = item.inputWord.trim()
            val cleanCandidate = item.candidate?.let { cand ->
                val cleanLemma = cand.lemma.trim()
                val cleanMeanings = cand.meanings.map { it.trim() }.filter { it.isNotEmpty() }
                if (cleanLemma.isNotEmpty() && cleanMeanings.isNotEmpty()) {
                    cand.copy(
                        lemma = cleanLemma,
                        inputForm = cand.inputForm.trim().ifBlank { cleanInput },
                        meanings = cleanMeanings
                    )
                } else null
            }
            val effectiveStatus = when {
                (item.parsedStatus == LookupStatus.OK || item.parsedStatus == LookupStatus.AMBIGUOUS) && cleanCandidate != null ->
                    LookupStatus.OK.code
                item.parsedStatus == LookupStatus.TYPO -> LookupStatus.TYPO.code
                item.parsedStatus == LookupStatus.NOT_FINNISH -> LookupStatus.NOT_FINNISH.code
                else -> LookupStatus.NOT_FINNISH.code
            }
            item.copy(
                inputWord = cleanInput,
                status = effectiveStatus,
                messageVi = item.messageVi.trim(),
                candidate = cleanCandidate
            )
        }
        BatchLookupPayload(items = normalized)
    }

    fun parseMemoryTip(rawJson: String): Result<String> = runCatching {
        val parsed = tipAdapter.fromJson(rawJson.trim())
            ?: error("Không đọc được mẹo nhớ từ Gemini.")
        val tip = parsed.memoryTip.trim()
        require(tip.isNotEmpty()) { "Gemini trả về mẹo nhớ trống." }
        tip
    }
}

data class PassageToken(
    val displayText: String,
    val lookupWord: String,
    val sentenceIndex: Int,
    val isSelectable: Boolean
)

data class PassageSentence(
    val index: Int,
    val fullText: String,
    val tokens: List<PassageToken>
)

object FinnishPassageTokenizer {
    private val sentenceSplitRegex = Regex("(?<=[.!?\\n])\\s+")
    private val trimEdgePunctuationRegex = Regex("^[^\\p{L}]+|[^\\p{L}]+$")
    private val finnishLetterRegex = Regex("\\p{L}")

    fun tokenizePassage(passage: String): List<PassageSentence> {
        val trimmed = passage.trim()
        if (trimmed.isEmpty()) return emptyList()

        val rawSentences = trimmed
            .split(sentenceSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return rawSentences.mapIndexed { sIdx, sentence ->
            val words = sentence.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val tokens = words.map { rawWord ->
                val cleaned = rawWord.replace(trimEdgePunctuationRegex, "")
                val selectable = cleaned.length >= 2 && finnishLetterRegex.containsMatchIn(cleaned)
                PassageToken(
                    displayText = rawWord,
                    lookupWord = cleaned,
                    sentenceIndex = sIdx,
                    isSelectable = selectable
                )
            }
            PassageSentence(
                index = sIdx,
                fullText = sentence,
                tokens = tokens
            )
        }
    }

    fun splitMultiWordInput(input: String): List<String> {
        return input
            .split(Regex("[\\n,;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }
}
