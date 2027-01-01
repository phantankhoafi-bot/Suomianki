package com.example.data.ai

import android.util.Log
import com.example.data.local.LookupCacheDao
import com.example.data.local.LookupCacheEntity
import com.example.data.repository.VocabCard
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiDictService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val BATCH_PRIMARY_TIMEOUT_MS = 45_000L
private const val BATCH_FALLBACK_TIMEOUT_MS = 60_000L
private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

private enum class GeminiRequestKind {
    SINGLE_LOOKUP,
    BATCH_LOOKUP,
    MEMORY_TIP
}

sealed interface LookupOutcome {
    data class Success(
        val queryWord: String,
        val sourceSentence: String,
        val payload: GeminiLookupPayload,
        val fromCache: Boolean,
        val modelUsed: String
    ) : LookupOutcome

    data class Error(
        val queryWord: String,
        val sourceSentence: String,
        val messageVi: String,
        val isTransient: Boolean = false
    ) : LookupOutcome
}

sealed interface BatchWordLookupResult {
    data class Found(
        val candidate: GeminiCandidateDto,
        val fromCache: Boolean
    ) : BatchWordLookupResult

    data class Invalid(
        val messageVi: String
    ) : BatchWordLookupResult
}

sealed interface BatchLookupOutcome {
    data class Success(
        val resultsByLowerWord: Map<String, BatchWordLookupResult>
    ) : BatchLookupOutcome

    data class Failure(
        val messageVi: String,
        val isNetworkError: Boolean = false,
        val isTransient: Boolean = false
    ) : BatchLookupOutcome
}

interface BatchWordLookupGateway {
    suspend fun lookupBatch(
        items: List<BatchWordInput>,
        preferredModel: String = GeminiModelConfig.DEFAULT_MODEL,
        customApiKey: String = "",
        onStatusUpdate: (String) -> Unit = {}
    ): BatchLookupOutcome
}

class GeminiDictionaryService(
    private val lookupCacheDao: LookupCacheDao
) : BatchWordLookupGateway {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val candidateSchema: Schema by lazy {
        val nounAdjSchema = Schema.obj(
            properties = mapOf(
                "wordType" to Schema.string("Loại từ biến cách (sanatyypit)"),
                "kptGradation" to Schema.string("Quy tắc K-P-T nếu có, VD: pp → p"),
                "sgGenetiivi" to Schema.string("Genetiivi số ít"),
                "sgPartitiivi" to Schema.string("Partitiivi số ít"),
                "sgInessiivi" to Schema.string("Inessiivi số ít"),
                "sgIllatiivi" to Schema.string("Illatiivi số ít"),
                "plNominatiivi" to Schema.string("Nominatiivi số nhiều"),
                "plGenetiivi" to Schema.string("Genetiivi số nhiều"),
                "plPartitiivi" to Schema.string("Partitiivi số nhiều"),
                "plIllatiivi" to Schema.string("Illatiivi số nhiều"),
                "comparative" to Schema.string("So sánh hơn (tính từ)"),
                "superlative" to Schema.string("So sánh nhất (tính từ)")
            ),
            optionalProperties = listOf(
                "wordType", "kptGradation", "sgGenetiivi", "sgPartitiivi",
                "sgInessiivi", "sgIllatiivi", "plNominatiivi", "plGenetiivi",
                "plPartitiivi", "plIllatiivi", "comparative", "superlative"
            )
        )

        val verbSchema = Schema.obj(
            properties = mapOf(
                "verbType" to Schema.string("Verbityyppi 1-6"),
                "kptGradation" to Schema.string("Quy tắc K-P-T nếu có"),
                "presentMina" to Schema.string("Hiện tại ngôi minä"),
                "presentSina" to Schema.string("Hiện tại ngôi sinä"),
                "presentHan" to Schema.string("Hiện tại ngôi hän"),
                "presentMe" to Schema.string("Hiện tại ngôi me"),
                "presentTe" to Schema.string("Hiện tại ngôi te"),
                "presentHe" to Schema.string("Hiện tại ngôi he"),
                "presentNegative" to Schema.string("Dạng phủ định hiện tại (en ...)"),
                "imperfekti" to Schema.string("Thì quá khứ đơn imperfekti (ngôi 1/3)"),
                "perfekti" to Schema.string("Thì hiện tại hoàn thành perfekti"),
                "konditionaali" to Schema.string("Thể điều kiện konditionaali"),
                "imperatiivi" to Schema.string("Thể mệnh lệnh imperatiivi"),
                "passiivi" to Schema.string("Thể bị động passiivi hiện tại")
            ),
            optionalProperties = listOf(
                "verbType", "kptGradation", "presentMina", "presentSina", "presentHan",
                "presentMe", "presentTe", "presentHe", "presentNegative",
                "imperfekti", "perfekti", "konditionaali", "imperatiivi", "passiivi"
            )
        )

        val rektioSchema = Schema.obj(
            properties = mapOf(
                "pattern" to Schema.string("Cấu trúc rektio, VD: tykätä + elatiivi (-sta)"),
                "explanation" to Schema.string("Giải thích ngắn tiếng Việt"),
                "example" to Schema.string("Ví dụ ngắn tiếng Phần")
            ),
            optionalProperties = listOf("explanation", "example")
        )

        val compoundSchema = Schema.obj(
            properties = mapOf(
                "part" to Schema.string("Thành phần từ ghép"),
                "meaning" to Schema.string("Nghĩa tiếng Việt của thành phần")
            ),
            optionalProperties = listOf("meaning")
        )

        val exampleSchema = Schema.obj(
            properties = mapOf(
                "finnish" to Schema.string("Câu ví dụ tiếng Phần"),
                "vietnamese" to Schema.string("Dịch tiếng Việt tự nhiên"),
                "level" to Schema.string("Mức độ: Dễ, Trung bình, hoặc Khó")
            )
        )

        Schema.obj(
            properties = mapOf(
                "lemma" to Schema.string("Dạng gốc kirjakieli"),
                "inputForm" to Schema.string("Dạng từ người dùng đã nhập"),
                "inputFormExplanation" to Schema.string("Giải thích dạng từ đã nhập bằng tiếng Việt"),
                "meanings" to Schema.array(Schema.string(), "Danh sách nghĩa tiếng Việt, phổ biến nhất trước"),
                "partOfSpeech" to Schema.enumeration(
                    listOf("noun", "verb", "adjective", "adverb", "pronoun", "numeral", "adposition", "conjunction", "phrase", "other"),
                    "Loại từ"
                ),
                "cefrLevel" to Schema.enumeration(
                    listOf("A1", "A2", "B1", "B2", "C1", "C2"),
                    "Cấp độ CEFR"
                ),
                "needsCheck" to Schema.boolean("true nếu không chắc chắn 100%"),
                "nounAdj" to nounAdjSchema,
                "verb" to verbSchema,
                "rektio" to Schema.array(rektioSchema, "Danh sách rektio"),
                "compoundParts" to Schema.array(compoundSchema, "Thành phần từ ghép nếu có"),
                "examples" to Schema.array(exampleSchema, "3 câu ví dụ từ dễ đến khó"),
                "collocations" to Schema.array(Schema.string(), "Cụm từ hay đi cùng"),
                "kirjakieliVsPuhekieli" to Schema.string("Khác nhau giữa văn viết và văn nói"),
                "memoryTip" to Schema.string("Mẹo nhớ ngắn cho người Việt")
            ),
            optionalProperties = listOf(
                "inputFormExplanation", "nounAdj", "verb", "rektio",
                "compoundParts", "collocations", "kirjakieliVsPuhekieli", "memoryTip"
            )
        )
    }

    private val lookupResponseSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "status" to Schema.enumeration(
                    listOf("OK", "AMBIGUOUS", "TYPO", "NOT_FINNISH"),
                    "Trạng thái phân tích"
                ),
                "messageVi" to Schema.string("Thông báo tiếng Việt nếu có"),
                "suggestions" to Schema.array(Schema.string(), "Gợi ý sửa chính tả khi status=TYPO"),
                "candidates" to Schema.array(candidateSchema, "Danh sách ứng viên khi status=OK hoặc AMBIGUOUS")
            ),
            optionalProperties = listOf("messageVi", "suggestions", "candidates")
        )
    }

    private val batchLookupResponseSchema: Schema by lazy {
        val batchItemSchema = Schema.obj(
            properties = mapOf(
                "inputWord" to Schema.string("Chính xác từ đầu vào trong danh sách"),
                "status" to Schema.enumeration(
                    listOf("OK", "TYPO", "NOT_FINNISH"),
                    "Trạng thái của từ này"
                ),
                "messageVi" to Schema.string("Giải thích ngắn tiếng Việt nếu lỗi/sai chính tả/không phải tiếng Phần"),
                "candidate" to candidateSchema
            ),
            optionalProperties = listOf("messageVi", "candidate")
        )
        Schema.obj(
            properties = mapOf(
                "items" to Schema.array(batchItemSchema, "Kết quả cho từng từ trong lô")
            )
        )
    }

    private val memoryTipSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "memoryTip" to Schema.string("Mẹo nhớ sáng tạo, ngắn gọn bằng tiếng Việt")
            )
        )
    }

    private val firebaseLookupModels = mutableMapOf<String, GenerativeModel>()
    private val firebaseBatchModels = mutableMapOf<String, GenerativeModel>()
    private val firebaseTipModels = mutableMapOf<String, GenerativeModel>()

    private fun getOrCreateLookupModel(modelName: String): GenerativeModel {
        val safeModel = GeminiModelConfig.normalizeModelName(modelName)
        return synchronized(firebaseLookupModels) {
            firebaseLookupModels.getOrPut(safeModel) {
                val level = thinkingLevelFor(safeModel)
                Firebase.ai.generativeModel(
                    modelName = safeModel,
                    systemInstruction = content { text(GeminiModelConfig.DETAILED_SYSTEM_INSTRUCTION) },
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = lookupResponseSchema
                        maxOutputTokens = 4096
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = level
                        }
                    }
                )
            }
        }
    }

    private fun getOrCreateBatchModel(modelName: String): GenerativeModel {
        val safeModel = GeminiModelConfig.normalizeModelName(modelName)
        return synchronized(firebaseBatchModels) {
            firebaseBatchModels.getOrPut(safeModel) {
                val level = thinkingLevelFor(safeModel)
                Firebase.ai.generativeModel(
                    modelName = safeModel,
                    systemInstruction = content { text(GeminiModelConfig.DETAILED_SYSTEM_INSTRUCTION) },
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = batchLookupResponseSchema
                        maxOutputTokens = 16384
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = level
                        }
                    }
                )
            }
        }
    }

    private fun getOrCreateTipModel(modelName: String): GenerativeModel {
        val safeModel = GeminiModelConfig.normalizeModelName(modelName)
        return synchronized(firebaseTipModels) {
            firebaseTipModels.getOrPut(safeModel) {
                val level = thinkingLevelFor(safeModel)
                Firebase.ai.generativeModel(
                    modelName = safeModel,
                    systemInstruction = content {
                        text("Mày là gia sư tiếng Phần Lan cho người Việt. Hãy tạo 1 mẹo nhớ ngắn gọn, sinh động, dễ hình dung khác hẳn mẹo cũ.")
                    },
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = memoryTipSchema
                        maxOutputTokens = 1024
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = level
                        }
                    }
                )
            }
        }
    }

    private fun thinkingLevelFor(modelName: String): ThinkingLevel =
        if (modelName == GeminiModelConfig.DEFAULT_MODEL) ThinkingLevel.MINIMAL else ThinkingLevel.LOW

    suspend fun lookupWord(
        rawWord: String,
        sourceSentence: String = "",
        preferredModel: String = GeminiModelConfig.DEFAULT_MODEL,
        customApiKey: String = "",
        forceRefresh: Boolean = false,
        onStatusUpdate: (String) -> Unit = {}
    ): LookupOutcome {
        val word = rawWord.trim()
        val sentence = sourceSentence.trim()
        if (word.isEmpty()) {
            return LookupOutcome.Error(word, sentence, "Vui lòng nhập từ cần tra.")
        }

        val cacheKey = buildCacheKey(word, sentence)
        if (!forceRefresh) {
            val cached = lookupCacheDao.get(cacheKey)
                ?: if (sentence.isNotEmpty()) lookupCacheDao.get(buildCacheKey(word, "")) else null
            if (cached != null) {
                val parsed = GeminiJsonParser.parseAndValidateLookup(cached.responseJson, word)
                if (parsed.isSuccess) {
                    return LookupOutcome.Success(
                        queryWord = word,
                        sourceSentence = sentence,
                        payload = parsed.getOrThrow(),
                        fromCache = true,
                        modelUsed = cached.modelUsed
                    )
                }
            }
        }

        val prompt = buildLookupPrompt(word, sentence)
        val primaryModelName = GeminiModelConfig.normalizeModelName(preferredModel)

        val result = executeWithRetryAndFailover(
            primaryModelName = primaryModelName,
            customApiKey = customApiKey.trim(),
            prompt = prompt,
            kind = GeminiRequestKind.SINGLE_LOOKUP,
            onStatusUpdate = onStatusUpdate
        )

        return result.fold(
            onSuccess = { (rawJson, usedModel) ->
                val validated = GeminiJsonParser.parseAndValidateLookup(rawJson, word)
                validated.fold(
                    onSuccess = { payload ->
                        if (payload.parsedStatus == LookupStatus.OK || payload.parsedStatus == LookupStatus.AMBIGUOUS) {
                            val normalizedJson = GeminiJsonParser.toJson(payload)
                            lookupCacheDao.upsert(
                                LookupCacheEntity(
                                    queryKey = cacheKey,
                                    responseJson = normalizedJson,
                                    modelUsed = usedModel,
                                    cachedAt = System.currentTimeMillis()
                                )
                            )
                        }
                        LookupOutcome.Success(
                            queryWord = word,
                            sourceSentence = sentence,
                            payload = payload,
                            fromCache = false,
                            modelUsed = usedModel
                        )
                    },
                    onFailure = { parseErr ->
                        Log.e(TAG, "Schema validation failed for '$word'", parseErr)
                        LookupOutcome.Error(
                            queryWord = word,
                            sourceSentence = sentence,
                            messageVi = "Dữ liệu Gemini trả về chưa đúng chuẩn (${parseErr.message ?: "lỗi JSON"}). Hãy thử lại."
                        )
                    }
                )
            },
            onFailure = { err ->
                Log.e(TAG, "Gemini lookup failed for '$word'", err)
                val transient = isTransientError(err)
                LookupOutcome.Error(
                    queryWord = word,
                    sourceSentence = sentence,
                    messageVi = formatUserFriendlyError(err),
                    isTransient = transient
                )
            }
        )
    }

    suspend fun generateNewMemoryTip(
        card: VocabCard,
        preferredModel: String = GeminiModelConfig.DEFAULT_MODEL,
        customApiKey: String = "",
        onStatusUpdate: (String) -> Unit = {}
    ): Result<String> {
        val prompt = buildString {
            appendLine("Từ tiếng Phần: ${card.lemma}")
            appendLine("Nghĩa tiếng Việt: ${card.meanings.joinToString("; ")}")
            appendLine("Loại từ: ${card.partOfSpeech.labelVi}")
            if (card.linguistics.memoryTip.isNotBlank()) {
                appendLine("Mẹo nhớ cũ (người học vẫn hay quên, hãy tạo mẹo KHÁC hẳn, ấn tượng hơn): ${card.linguistics.memoryTip}")
            }
            appendLine("Hãy trả JSON {\"memoryTip\": \"...\"} bằng tiếng Việt tự nhiên, 1-3 câu ngắn.")
        }

        val primaryModelName = GeminiModelConfig.normalizeModelName(preferredModel)
        val rawResult = executeWithRetryAndFailover(
            primaryModelName = primaryModelName,
            customApiKey = customApiKey.trim(),
            prompt = prompt,
            kind = GeminiRequestKind.MEMORY_TIP,
            onStatusUpdate = onStatusUpdate
        )

        return rawResult.mapCatching { (json, _) ->
            GeminiJsonParser.parseMemoryTip(json).getOrThrow()
        }
    }

    override suspend fun lookupBatch(
        items: List<BatchWordInput>,
        preferredModel: String,
        customApiKey: String,
        onStatusUpdate: (String) -> Unit
    ): BatchLookupOutcome {
        if (items.isEmpty()) return BatchLookupOutcome.Success(emptyMap())

        val results = LinkedHashMap<String, BatchWordLookupResult>(items.size)
        val uncached = mutableListOf<BatchWordInput>()

        for (item in items) {
            val cleanWord = item.word.trim()
            if (cleanWord.isEmpty()) continue
            val cacheKey = buildCacheKey(cleanWord, "")
            val cached = lookupCacheDao.get(cacheKey)
            val cachedCandidate = cached?.let {
                GeminiJsonParser.parseAndValidateLookup(it.responseJson, cleanWord)
                    .getOrNull()
                    ?.candidates
                    ?.firstOrNull()
            }
            if (cachedCandidate != null) {
                results[cleanWord.lowercase()] = BatchWordLookupResult.Found(
                    candidate = mergeHintMeaning(cachedCandidate, item.hintMeaning),
                    fromCache = true
                )
            } else {
                uncached.add(item.copy(word = cleanWord))
            }
        }

        if (uncached.isEmpty()) {
            return BatchLookupOutcome.Success(results)
        }

        return lookupBatchUncached(
            uncached = uncached,
            accumulated = results,
            preferredModel = preferredModel,
            customApiKey = customApiKey.trim(),
            allowSplit = true,
            onStatusUpdate = onStatusUpdate
        )
    }

    private suspend fun lookupBatchUncached(
        uncached: List<BatchWordInput>,
        accumulated: MutableMap<String, BatchWordLookupResult>,
        preferredModel: String,
        customApiKey: String,
        allowSplit: Boolean,
        onStatusUpdate: (String) -> Unit
    ): BatchLookupOutcome {
        val prompt = buildBatchLookupPrompt(uncached)
        val primaryModelName = GeminiModelConfig.normalizeModelName(preferredModel)

        val rawResult = executeWithRetryAndFailover(
            primaryModelName = primaryModelName,
            customApiKey = customApiKey,
            prompt = prompt,
            kind = GeminiRequestKind.BATCH_LOOKUP,
            onStatusUpdate = onStatusUpdate
        )

        return rawResult.fold(
            onSuccess = { (rawJson, usedModel) ->
                val parsed = GeminiJsonParser.parseBatchLookup(rawJson)
                parsed.fold(
                    onSuccess = { payload ->
                        val returnedByLower = payload.items.associateBy { it.inputWord.trim().lowercase() }
                        for (input in uncached) {
                            val lower = input.word.lowercase()
                            val matched = returnedByLower[lower]
                            if (matched == null) {
                                accumulated[lower] = BatchWordLookupResult.Invalid(
                                    "Gemini chưa trả về kết quả cho \"${input.word}\". Bấm Thử lại để tra riêng."
                                )
                                continue
                            }
                            if (matched.parsedStatus == LookupStatus.OK && matched.candidate != null) {
                                val enriched = mergeHintMeaning(matched.candidate, input.hintMeaning)
                                val singlePayload = GeminiLookupPayload(
                                    status = LookupStatus.OK.code,
                                    candidates = listOf(enriched)
                                )
                                lookupCacheDao.upsert(
                                    LookupCacheEntity(
                                        queryKey = buildCacheKey(input.word, ""),
                                        responseJson = GeminiJsonParser.toJson(singlePayload),
                                        modelUsed = usedModel,
                                        cachedAt = System.currentTimeMillis()
                                    )
                                )
                                accumulated[lower] = BatchWordLookupResult.Found(
                                    candidate = enriched,
                                    fromCache = false
                                )
                            } else {
                                val msg = matched.messageVi.ifBlank {
                                    when (matched.parsedStatus) {
                                        LookupStatus.TYPO -> "\"${input.word}\" có vẻ sai chính tả tiếng Phần."
                                        else -> "\"${input.word}\" không phải từ tiếng Phần hợp lệ."
                                    }
                                }
                                accumulated[lower] = BatchWordLookupResult.Invalid(msg)
                            }
                        }
                        BatchLookupOutcome.Success(accumulated)
                    },
                    onFailure = { parseErr ->
                        if (allowSplit && uncached.size > 5) {
                            Log.w(TAG, "Batch JSON parse failed for ${uncached.size} words, splitting in half", parseErr)
                            onStatusUpdate("Lô ${uncached.size} từ quá dài, tự động chia nhỏ để tra lại...")
                            val mid = uncached.size / 2
                            val firstHalf = lookupBatchUncached(
                                uncached = uncached.subList(0, mid),
                                accumulated = accumulated,
                                preferredModel = preferredModel,
                                customApiKey = customApiKey,
                                allowSplit = false,
                                onStatusUpdate = onStatusUpdate
                            )
                            if (firstHalf is BatchLookupOutcome.Failure) return@fold firstHalf
                            lookupBatchUncached(
                                uncached = uncached.subList(mid, uncached.size),
                                accumulated = accumulated,
                                preferredModel = preferredModel,
                                customApiKey = customApiKey,
                                allowSplit = false,
                                onStatusUpdate = onStatusUpdate
                            )
                        } else {
                            Log.e(TAG, "Batch JSON parse failed", parseErr)
                            BatchLookupOutcome.Failure(
                                messageVi = "Dữ liệu lô Gemini trả về chưa đúng JSON (${parseErr.message ?: "lỗi định dạng"}).",
                                isNetworkError = false,
                                isTransient = false
                            )
                        }
                    }
                )
            },
            onFailure = { err ->
                Log.e(TAG, "Batch lookup failed", err)
                BatchLookupOutcome.Failure(
                    messageVi = formatUserFriendlyError(err),
                    isNetworkError = isNetworkError(err),
                    isTransient = isTransientError(err)
                )
            }
        )
    }

    private fun mergeHintMeaning(candidate: GeminiCandidateDto, hintMeaning: String): GeminiCandidateDto {
        val cleanHint = hintMeaning.trim()
        if (cleanHint.isEmpty()) return candidate
        val exists = candidate.meanings.any { it.equals(cleanHint, ignoreCase = true) }
        return if (exists) candidate else candidate.copy(meanings = candidate.meanings + cleanHint)
    }

    private suspend fun executeWithRetryAndFailover(
        primaryModelName: String,
        customApiKey: String,
        prompt: String,
        kind: GeminiRequestKind,
        onStatusUpdate: (String) -> Unit
    ): Result<Pair<String, String>> {
        val retryDelaysMs = listOf(2_000L, 4_000L)
        var lastError: Throwable? = null

        for (attempt in 0..retryDelaysMs.size) {
            currentCoroutineContext().ensureActive()
            try {
                val pair = callPrimaryWithFailover(
                    primaryModelName = primaryModelName,
                    customApiKey = customApiKey,
                    prompt = prompt,
                    kind = kind,
                    onStatusUpdate = onStatusUpdate
                )
                return Result.success(pair)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val isTransient = isTransientError(e)
                if (!isTransient || isNetworkError(e) || attempt >= retryDelaysMs.size) {
                    return Result.failure(e)
                }
                val waitMs = retryDelaysMs[attempt]
                val waitSec = waitMs / 1000
                onStatusUpdate("Máy chủ Gemini đang quá tải (429/503). Đợi ${waitSec}s rồi thử lại (${attempt + 2}/${retryDelaysMs.size + 1})...")
                delay(waitMs)
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Không thể kết nối Gemini."))
    }

    private suspend fun callPrimaryWithFailover(
        primaryModelName: String,
        customApiKey: String,
        prompt: String,
        kind: GeminiRequestKind,
        onStatusUpdate: (String) -> Unit
    ): Pair<String, String> {
        val fallbackModelName = GeminiModelConfig.DEFAULT_MODEL
        val canFailover = primaryModelName != fallbackModelName
        val primaryTimeout = if (kind == GeminiRequestKind.BATCH_LOOKUP) BATCH_PRIMARY_TIMEOUT_MS else PRIMARY_TIMEOUT_MS
        val fallbackTimeout = if (kind == GeminiRequestKind.BATCH_LOOKUP) BATCH_FALLBACK_TIMEOUT_MS else FALLBACK_TIMEOUT_MS

        try {
            val raw = withTimeout(primaryTimeout) {
                if (customApiKey.isNotEmpty()) {
                    callCustomKeyRestApi(customApiKey, primaryModelName, prompt, kind)
                } else {
                    callFirebaseAiStream(primaryModelName, prompt, kind)
                }
            }
            return raw to primaryModelName
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!canFailover) throw e
            Log.w(TAG, "Primary model $primaryModelName timed out, failing over to $fallbackModelName", e)
            onStatusUpdate("$primaryModelName phản hồi chậm, tự động chuyển sang $fallbackModelName...")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!canFailover || !isTransientError(e) || isNetworkError(e)) throw e
            Log.w(TAG, "Primary model $primaryModelName transient error, failing over to $fallbackModelName", e)
            onStatusUpdate("$primaryModelName đang bận, tự động chuyển sang $fallbackModelName...")
        }

        val fallbackRaw = withTimeout(fallbackTimeout) {
            if (customApiKey.isNotEmpty()) {
                callCustomKeyRestApi(customApiKey, fallbackModelName, prompt, kind)
            } else {
                callFirebaseAiStream(fallbackModelName, prompt, kind)
            }
        }
        return fallbackRaw to fallbackModelName
    }

    private suspend fun callFirebaseAiStream(
        modelName: String,
        prompt: String,
        kind: GeminiRequestKind
    ): String {
        val model = when (kind) {
            GeminiRequestKind.SINGLE_LOOKUP -> getOrCreateLookupModel(modelName)
            GeminiRequestKind.BATCH_LOOKUP -> getOrCreateBatchModel(modelName)
            GeminiRequestKind.MEMORY_TIP -> getOrCreateTipModel(modelName)
        }
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val text = chunk.text
            if (!text.isNullOrEmpty()) {
                buffer.append(text)
            }
        }
        val output = buffer.toString().trim()
        if (output.isEmpty()) {
            throw IOException("Gemini trả về phản hồi trống.")
        }
        return output
    }

    private suspend fun callCustomKeyRestApi(
        apiKey: String,
        modelName: String,
        prompt: String,
        kind: GeminiRequestKind
    ): String = withContext(Dispatchers.IO) {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
        val systemText = when (kind) {
            GeminiRequestKind.MEMORY_TIP ->
                "Mày là gia sư tiếng Phần Lan cho người Việt. Trả JSON thuần {\"memoryTip\": \"...\"}."
            GeminiRequestKind.SINGLE_LOOKUP ->
                GeminiModelConfig.DETAILED_SYSTEM_INSTRUCTION +
                    "\nTrả JSON thuần khớp chính xác khóa: status, messageVi, suggestions, candidates[{lemma, inputForm, inputFormExplanation, meanings, partOfSpeech, cefrLevel, needsCheck, nounAdj{wordType,kptGradation,sgGenetiivi,sgPartitiivi,sgInessiivi,sgIllatiivi,plNominatiivi,plGenetiivi,plPartitiivi,plIllatiivi,comparative,superlative}, verb{verbType,kptGradation,presentMina,presentSina,presentHan,presentMe,presentTe,presentHe,presentNegative,imperfekti,perfekti,konditionaali,imperatiivi,passiivi}, rektio[{pattern,explanation,example}], compoundParts[{part,meaning}], examples[{finnish,vietnamese,level}], collocations, kirjakieliVsPuhekieli, memoryTip}]."
            GeminiRequestKind.BATCH_LOOKUP ->
                GeminiModelConfig.DETAILED_SYSTEM_INSTRUCTION +
                    "\nTrả JSON thuần cho cả lô với khóa: {\"items\": [{\"inputWord\": \"...\", \"status\": \"OK|TYPO|NOT_FINNISH\", \"messageVi\": \"...\", \"candidate\": {lemma, inputForm, inputFormExplanation, meanings, partOfSpeech, cefrLevel, needsCheck, nounAdj{...}, verb{...}, rektio[...], compoundParts[...], examples[...], collocations, kirjakieliVsPuhekieli, memoryTip}}]}."
        }

        val maxTokens = when (kind) {
            GeminiRequestKind.MEMORY_TIP -> 1024
            GeminiRequestKind.SINGLE_LOOKUP -> 4096
            GeminiRequestKind.BATCH_LOOKUP -> 16384
        }

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("maxOutputTokens", maxTokens)
                }
            )
        }

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${extractRestErrorMessage(bodyStr)}")
            }
            val root = JSONObject(bodyStr)
            val candidates = root.optJSONArray("candidates")
                ?: throw IOException("Gemini API không trả về candidates.")
            if (candidates.length() == 0) {
                throw IOException("Gemini API trả về danh sách rỗng.")
            }
            val parts = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            val text = StringBuilder()
            for (i in 0 until parts.length()) {
                text.append(parts.getJSONObject(i).optString("text", ""))
            }
            val result = text.toString().trim()
            if (result.isEmpty()) throw IOException("Gemini API trả về nội dung trống.")
            result
        }
    }

    private fun extractRestErrorMessage(body: String): String {
        return runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("").ifBlank { body.take(180) }
    }

    private fun buildLookupPrompt(word: String, sourceSentence: String): String {
        return buildString {
            appendLine("Từ cần tra: $word")
            if (sourceSentence.isNotBlank()) {
                appendLine("Câu gốc chứa từ này: $sourceSentence")
                appendLine("Nếu câu gốc giúp xác định rõ nghĩa nào đang dùng, ưu tiên nghĩa phù hợp nhưng nếu từ vẫn có nhiều dạng gốc/nghĩa đồng âm quan trọng thì vẫn trả status=\"AMBIGUOUS\" để người học chọn.")
            } else {
                appendLine("Không có câu ngữ cảnh. Nếu từ có nhiều dạng gốc hoặc nghĩa đồng âm rõ rệt (ví dụ kuusi, voin, tapaan), bắt buộc trả status=\"AMBIGUOUS\" kèm đầy đủ các candidates.")
            }
        }
    }

    private fun buildBatchLookupPrompt(items: List<BatchWordInput>): String {
        return buildString {
            appendLine("Hãy phân tích toàn bộ ${items.size} từ tiếng Phần Lan sau đây và trả về đúng ${items.size} phần tử trong mảng items.")
            appendLine("Giữ nguyên inputWord khớp CHÍNH XÁC với từng từ đã cho. Mỗi từ hợp lệ trả status=\"OK\" kèm 1 candidate đầy đủ (dạng gốc kirjakieli, nghĩa tiếng Việt tự nhiên, biến cách/chia động từ đúng chuẩn, 3 ví dụ ngắn gọn dễ→khó, mẹo nhớ). Nếu có nghĩa gợi ý từ file thì ưu tiên nghĩa phù hợp ngữ cảnh đó. Nếu sai chính tả hoặc không phải tiếng Phần thì đặt status=\"TYPO\" hoặc \"NOT_FINNISH\" và giải thích ngắn trong messageVi.")
            items.forEachIndexed { idx, item ->
                if (item.hintMeaning.isNotBlank()) {
                    appendLine("${idx + 1}. ${item.word} (gợi ý nghĩa: ${item.hintMeaning})")
                } else {
                    appendLine("${idx + 1}. ${item.word}")
                }
            }
        }
    }

    private fun buildCacheKey(word: String, sentence: String): String =
        "${word.trim().lowercase()}|${sentence.trim().lowercase()}"

    private fun isNetworkError(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is UnknownHostException || cur is ConnectException ||
                cur is SocketException || cur is NoRouteToHostException
            ) {
                return true
            }
            val msg = cur.message.orEmpty().lowercase()
            if ("unable to resolve host" in msg ||
                "failed to connect" in msg ||
                "no address associated" in msg ||
                "network is unreachable" in msg ||
                "connection reset" in msg ||
                "software caused connection abort" in msg
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    private fun isTransientError(e: Throwable): Boolean {
        if (e is TimeoutCancellationException || e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val msg = e.message.orEmpty().lowercase()
        if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
            return false
        }
        if (e is ServerException || e is IOException) {
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return TRANSIENT_HTTP_REGEX.containsMatchIn(msg)
    }

    private fun formatUserFriendlyError(e: Throwable): String {
        val msg = e.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            isNetworkError(e) ->
                "Mất kết nối mạng. Kiểm tra Wi-Fi/4G rồi bấm Chạy tiếp."
            e is TimeoutCancellationException ->
                "Hết thời gian chờ phản hồi từ Gemini. Hãy kiểm tra mạng và thử lại."
            "429" in lower || "quota" in lower || "rate limit" in lower || "resource_exhausted" in lower ->
                "Gemini đang giới hạn tốc độ (429) dù đã thử lại. Hãy đợi vài chục giây rồi bấm thử lại."
            "503" in lower || "unavailable" in lower || "overloaded" in lower ->
                "Máy chủ Gemini đang quá tải (503). Hãy thử lại sau ít phút."
            "401" in lower || "api key" in lower ->
                "API key Gemini không hợp lệ. Kiểm tra lại trong Cài đặt hoặc xóa key để dùng mặc định."
            "403" in lower || "app check" in lower ->
                "Lỗi xác thực App Check / quyền truy cập Gemini (403)."
            "firebaseapp" in lower && "not initialized" in lower ->
                "Bản APK này chưa được đóng gói cấu hình Firebase (google-services.json). Hãy tải APK xuất trực tiếp từ AI Studio, thêm GOOGLE_SERVICES_JSON vào GitHub Secrets, hoặc dán API key Gemini riêng trong Cài đặt."
            else ->
                "Không tra được từ: ${msg.ifBlank { "Lỗi không xác định" }}"
        }
    }
}
