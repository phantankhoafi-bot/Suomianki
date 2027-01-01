package com.example.domain.review

import com.example.data.repository.VocabCard
import com.example.domain.fsrs.FsrsRating
import java.util.Locale

enum class CharDiffKind {
    MATCH,
    WRONG,
    EXTRA,
    MISSING
}

data class CharDiffToken(
    val char: Char,
    val expectedChar: Char? = null,
    val kind: CharDiffKind,
    val isUmlautConfusion: Boolean = false
)

data class TypingGradeResult(
    val userInput: String,
    val expected: String,
    val isExactMatch: Boolean,
    val hasUmlautMistake: Boolean,
    val accuracyPercent: Int,
    val userDiffTokens: List<CharDiffToken>,
    val expectedDiffTokens: List<CharDiffToken>,
    val suggestedRating: FsrsRating
)

data class QuizOption(
    val text: String,
    val isCorrect: Boolean
)

data class ClozePrompt(
    val beforeBlank: String,
    val afterBlank: String,
    val expectedWord: String,
    val fullSentence: String,
    val vietnameseHint: String,
    val isFallbackToHeadword: Boolean
)

/**
 * Strict Finnish typing grader:
 * - Case-insensitive (using fi-FI locale)
 * - Strictly distinguishes a/ä and o/ö (never strips umlauts!)
 * - Computes exact character-level alignment to highlight wrong, extra, and missing characters
 */
object FinnishTypingGrader {
    private val fiLocale = Locale("fi", "FI")
    private val multiSpaceRegex = Regex("\\s+")

    fun normalize(text: String): String =
        text.trim().replace(multiSpaceRegex, " ").lowercase(fiLocale)

    fun isUmlautPair(a: Char, b: Char): Boolean {
        val la = a.lowercaseChar()
        val lb = b.lowercaseChar()
        return (la == 'a' && lb == 'ä') || (la == 'ä' && lb == 'a') ||
            (la == 'o' && lb == 'ö') || (la == 'ö' && lb == 'o')
    }

    fun grade(rawInput: String, rawExpected: String): TypingGradeResult {
        val cleanInput = rawInput.trim().replace(multiSpaceRegex, " ")
        val cleanExpected = rawExpected.trim().replace(multiSpaceRegex, " ")

        val normInput = cleanInput.lowercase(fiLocale)
        val normExpected = cleanExpected.lowercase(fiLocale)

        if (normInput == normExpected && normExpected.isNotEmpty()) {
            val matchedUser = cleanInput.map { CharDiffToken(char = it, expectedChar = it, kind = CharDiffKind.MATCH) }
            val matchedExp = cleanExpected.map { CharDiffToken(char = it, expectedChar = it, kind = CharDiffKind.MATCH) }
            return TypingGradeResult(
                userInput = cleanInput,
                expected = cleanExpected,
                isExactMatch = true,
                hasUmlautMistake = false,
                accuracyPercent = 100,
                userDiffTokens = matchedUser,
                expectedDiffTokens = matchedExp,
                suggestedRating = FsrsRating.GOOD
            )
        }

        // Standard Levenshtein DP table for optimal character alignment
        val n = normInput.length
        val m = normExpected.length
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (normInput[i - 1] == normExpected[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,      // extra char in user input
                    dp[i][j - 1] + 1,      // missing char from expected
                    dp[i - 1][j - 1] + cost // match or substitution
                )
            }
        }

        val userTokens = ArrayList<CharDiffToken>(maxOf(n, m))
        val expectedTokens = ArrayList<CharDiffToken>(maxOf(n, m))
        var umlautMistake = false
        var matchedChars = 0

        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && normInput[i - 1] == normExpected[j - 1] && dp[i][j] == dp[i - 1][j - 1] -> {
                    val uCh = cleanInput[i - 1]
                    val eCh = cleanExpected[j - 1]
                    userTokens.add(CharDiffToken(char = uCh, expectedChar = eCh, kind = CharDiffKind.MATCH))
                    expectedTokens.add(CharDiffToken(char = eCh, expectedChar = eCh, kind = CharDiffKind.MATCH))
                    matchedChars++
                    i--
                    j--
                }
                i > 0 && j > 0 && dp[i][j] == dp[i - 1][j - 1] + 1 -> {
                    val uCh = cleanInput[i - 1]
                    val eCh = cleanExpected[j - 1]
                    val isUmlaut = isUmlautPair(normInput[i - 1], normExpected[j - 1])
                    if (isUmlaut) umlautMistake = true
                    userTokens.add(
                        CharDiffToken(
                            char = uCh,
                            expectedChar = eCh,
                            kind = CharDiffKind.WRONG,
                            isUmlautConfusion = isUmlaut
                        )
                    )
                    expectedTokens.add(
                        CharDiffToken(
                            char = eCh,
                            expectedChar = eCh,
                            kind = CharDiffKind.WRONG,
                            isUmlautConfusion = isUmlaut
                        )
                    )
                    i--
                    j--
                }
                i > 0 && dp[i][j] == dp[i - 1][j] + 1 -> {
                    userTokens.add(CharDiffToken(char = cleanInput[i - 1], kind = CharDiffKind.EXTRA))
                    i--
                }
                else -> {
                    expectedTokens.add(CharDiffToken(char = cleanExpected[j - 1], kind = CharDiffKind.MISSING))
                    j--
                }
            }
        }

        userTokens.reverse()
        expectedTokens.reverse()

        val maxLen = maxOf(n, m, 1)
        val distance = dp[n][m]
        val accuracy = (((maxLen - distance).coerceAtLeast(0) * 100) / maxLen).coerceIn(0, 99)

        val suggested = when {
            distance == 1 && umlautMistake && m >= 4 -> FsrsRating.HARD
            else -> FsrsRating.AGAIN
        }

        return TypingGradeResult(
            userInput = cleanInput,
            expected = cleanExpected,
            isExactMatch = false,
            hasUmlautMistake = umlautMistake,
            accuracyPercent = accuracy,
            userDiffTokens = userTokens,
            expectedDiffTokens = expectedTokens,
            suggestedRating = suggested
        )
    }
}

object QuizQuestionGenerator {
    fun generateChoices(
        targetCard: VocabCard,
        allCards: List<VocabCard>,
        maxChoices: Int = 4
    ): List<QuizOption> {
        val correctText = targetCard.primaryMeaning.ifBlank { targetCard.lemma }
        val normalizedCorrect = correctText.trim().lowercase()

        val sameDeckDistractors = allCards
            .asSequence()
            .filter { it.id != targetCard.id && it.deckId == targetCard.deckId }
            .map { it.primaryMeaning.trim() }
            .filter { it.isNotEmpty() && it.lowercase() != normalizedCorrect }
            .distinctBy { it.lowercase() }
            .toList()
            .shuffled()

        val otherDeckDistractors = allCards
            .asSequence()
            .filter { it.id != targetCard.id && it.deckId != targetCard.deckId }
            .map { it.primaryMeaning.trim() }
            .filter { it.isNotEmpty() && it.lowercase() != normalizedCorrect }
            .distinctBy { it.lowercase() }
            .toList()
            .shuffled()

        val distractors = (sameDeckDistractors + otherDeckDistractors)
            .distinctBy { it.lowercase() }
            .take((maxChoices - 1).coerceAtLeast(0))

        val options = buildList {
            add(QuizOption(text = correctText, isCorrect = true))
            distractors.forEach { add(QuizOption(text = it, isCorrect = false)) }
        }
        return options.shuffled()
    }
}

object ClozeQuestionGenerator {
    private val wordRegex = Regex("[\\p{L}äöåÄÖÅ-]+")
    private val fiLocale = Locale("fi", "FI")

    fun generate(card: VocabCard): ClozePrompt {
        val candidateSentences = buildList {
            if (card.sourceSentence.isNotBlank()) {
                add(card.sourceSentence.trim() to card.primaryMeaning)
            }
            card.linguistics.examples
                .filter { it.finnish.isNotBlank() }
                .forEach { ex ->
                    add(ex.finnish.trim() to ex.vietnamese.trim())
                }
        }

        val knownForms = buildKnownForms(card)
        val stem = buildStem(card.lemma)

        for ((sentence, viHint) in candidateSentences) {
            val match = findBestWordMatch(sentence, knownForms, stem)
            if (match != null) {
                return ClozePrompt(
                    beforeBlank = sentence.substring(0, match.range.first),
                    afterBlank = sentence.substring(match.range.last + 1),
                    expectedWord = match.value,
                    fullSentence = sentence,
                    vietnameseHint = viHint.ifBlank { card.primaryMeaning },
                    isFallbackToHeadword = false
                )
            }
        }

        // Clean fallback when a card has no matching example sentence yet
        return ClozePrompt(
            beforeBlank = "",
            afterBlank = "",
            expectedWord = card.lemma,
            fullSentence = card.lemma,
            vietnameseHint = card.meanings.joinToString("; "),
            isFallbackToHeadword = true
        )
    }

    private fun buildKnownForms(card: VocabCard): Set<String> {
        val forms = LinkedHashSet<String>()
        fun addToken(raw: String) {
            raw.split(Regex("[\\s/,;()]+"))
                .map { it.trim().lowercase(fiLocale) }
                .filter { it.length >= 2 }
                .forEach { forms.add(it) }
        }
        addToken(card.inputForm)
        addToken(card.lemma)
        card.linguistics.nounAdj?.allForms()?.forEach { addToken(it) }
        card.linguistics.verb?.allForms()?.forEach { addToken(it) }
        return forms
    }

    private fun buildStem(lemma: String): String {
        val clean = lemma.trim().lowercase(fiLocale)
        return when {
            clean.length >= 6 -> clean.substring(0, clean.length - 2)
            clean.length >= 4 -> clean.substring(0, clean.length - 1)
            else -> clean
        }
    }

    private fun findBestWordMatch(
        sentence: String,
        knownForms: Set<String>,
        stem: String
    ): MatchResult? {
        val matches = wordRegex.findAll(sentence).toList()
        if (matches.isEmpty()) return null

        // Priority 1: Exact match with inputForm, lemma, or any known inflected form
        val exactMatch = matches.firstOrNull { m ->
            m.value.lowercase(fiLocale) in knownForms
        }
        if (exactMatch != null) return exactMatch

        // Priority 2: Inflected Finnish word sharing stem (>= 3 chars)
        if (stem.length >= 3) {
            val stemMatch = matches.firstOrNull { m ->
                val lower = m.value.lowercase(fiLocale)
                lower.startsWith(stem) && lower.length <= stem.length + 7
            }
            if (stemMatch != null) return stemMatch
        }

        return null
    }
}
