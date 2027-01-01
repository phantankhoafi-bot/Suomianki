package com.example

import com.example.data.ai.FinnishPassageTokenizer
import com.example.data.ai.GeminiJsonParser
import com.example.data.ai.GeminiModelConfig
import com.example.data.ai.LookupStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun `ambiguous lookup response preserves all candidates without guessing`() {
        val rawJson = """
            {
              "status": "AMBIGUOUS",
              "messageVi": "Từ kuusi có 2 nghĩa phổ biến",
              "candidates": [
                {
                  "lemma": "kuusi",
                  "inputForm": "kuusi",
                  "inputFormExplanation": "Dạng gốc (nominatiivi)",
                  "meanings": ["số 6"],
                  "partOfSpeech": "numeral",
                  "cefrLevel": "A1",
                  "needsCheck": false,
                  "examples": [{"finnish": "Minulla on kuusi kirjaa.", "vietnamese": "Tôi có 6 quyển sách.", "level": "Dễ"}]
                },
                {
                  "lemma": "kuusi",
                  "inputForm": "kuusi",
                  "inputFormExplanation": "Dạng gốc (nominatiivi)",
                  "meanings": ["cây vân sam", "cây thông Noel"],
                  "partOfSpeech": "noun",
                  "cefrLevel": "A2",
                  "needsCheck": false,
                  "examples": [{"finnish": "Pihalla kasvaa iso kuusi.", "vietnamese": "Ngoài sân mọc một cây vân sam lớn.", "level": "Dễ"}]
                }
              ]
            }
        """.trimIndent()

        val result = GeminiJsonParser.parseAndValidateLookup(rawJson, "kuusi")
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals(LookupStatus.AMBIGUOUS, payload.parsedStatus)
        assertEquals(2, payload.candidates.size)
        assertEquals("số 6", payload.candidates[0].meanings.first())
        assertEquals("cây vân sam", payload.candidates[1].meanings.first())
    }

    @Test
    fun `typo and not finnish responses validate cleanly`() {
        val typoJson = """{"status":"TYPO","messageVi":"Có thể bạn gõ thiếu chữ s.","suggestions":["kaupassa","kauppa"]}"""
        val typoResult = GeminiJsonParser.parseAndValidateLookup(typoJson, "kaupasa")
        assertTrue(typoResult.isSuccess)
        assertEquals(LookupStatus.TYPO, typoResult.getOrThrow().parsedStatus)
        assertEquals(listOf("kaupassa", "kauppa"), typoResult.getOrThrow().suggestions)

        val notFiJson = """{"status":"NOT_FINNISH","messageVi":"Đây là từ tiếng Anh, không phải tiếng Phần."}"""
        val notFiResult = GeminiJsonParser.parseAndValidateLookup(notFiJson, "computer")
        assertTrue(notFiResult.isSuccess)
        assertEquals(LookupStatus.NOT_FINNISH, notFiResult.getOrThrow().parsedStatus)
    }

    @Test
    fun `validator rejects invalid json or candidate missing lemma and meanings`() {
        val malformed = GeminiJsonParser.parseAndValidateLookup("not json", "kauppa")
        assertTrue(malformed.isFailure)

        val emptyCandidate = GeminiJsonParser.parseAndValidateLookup(
            """{"status":"OK","candidates":[{"lemma":"","meanings":[]}]}""",
            "kauppa"
        )
        assertTrue(emptyCandidate.isFailure)
    }

    @Test
    fun `passage tokenizer preserves finnish diacritics and original sentence`() {
        val passage = "Kävin eilen kaupassa! Ostin käsissään olevaa leipää ja söisin sitä."
        val sentences = FinnishPassageTokenizer.tokenizePassage(passage)
        assertEquals(2, sentences.size)
        assertEquals("Kävin eilen kaupassa!", sentences[0].fullText)
        val kaupassaToken = sentences[0].tokens.first { it.lookupWord == "kaupassa" }
        assertTrue(kaupassaToken.isSelectable)
        assertEquals(0, kaupassaToken.sentenceIndex)

        val words = FinnishPassageTokenizer.splitMultiWordInput("kaupassa, menin, käsissään\nvesiä; söisin, oon")
        assertEquals(listOf("kaupassa", "menin", "käsissään", "vesiä", "söisin", "oon"), words)
    }

    @Test
    fun `model config defaults to gemini-3-5-flash-lite and allows gemini-3-8-flash`() {
        assertEquals("gemini-3.5-flash-lite", GeminiModelConfig.normalizeModelName("unknown"))
        assertEquals("gemini-3.5-flash-lite", GeminiModelConfig.normalizeModelName("gemini-3.5-flash-lite"))
        assertEquals("gemini-3.8-flash", GeminiModelConfig.normalizeModelName("gemini-3.8-flash"))
    }
}
