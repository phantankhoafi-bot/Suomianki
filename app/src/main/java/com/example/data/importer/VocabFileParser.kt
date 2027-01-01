package com.example.data.importer

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class ParsedImportRow(
    val word: String,
    val hintMeaning: String = ""
)

data class ParsedFileResult(
    val fileName: String,
    val totalRawLines: Int,
    val validRows: List<ParsedImportRow>,
    val blankOrCommentLines: Int,
    val duplicateLinesRemoved: Int
) {
    val sampleRows: List<ParsedImportRow>
        get() = validRows.take(12)
}

/**
 * Streaming UTF-8 parser for .txt, .csv, .tsv and Anki export files.
 * Handles 5,000+ lines efficiently without blocking the UI thread.
 */
object VocabFileParser {
    private val htmlTagRegex = Regex("<[^>]+>")
    private val headerWords = setOf("word", "finnish", "suomi", "front", "term", "từ", "tu", "lemma")
    private val headerMeanings = setOf("meaning", "vietnamese", "viet", "back", "definition", "nghĩa", "nghia", "translation")

    fun parseStream(inputStream: InputStream, fileName: String): ParsedFileResult {
        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
        return parseReader(reader, fileName)
    }

    fun parseText(text: String, fileName: String = "import.txt"): ParsedFileResult {
        return parseReader(BufferedReader(text.reader()), fileName)
    }

    fun parseReader(reader: BufferedReader, fileName: String): ParsedFileResult {
        val seenWords = HashSet<String>(512)
        val rows = ArrayList<ParsedImportRow>(512)
        var totalRawLines = 0
        var blankOrCommentLines = 0
        var duplicateLinesRemoved = 0
        var explicitSeparator: Char? = null
        var firstDataLineChecked = false
        val isCsvFile = fileName.endsWith(".csv", ignoreCase = true)

        reader.useLines { sequence ->
            sequence.forEachIndexed { lineIndex, rawLine ->
                totalRawLines++
                val cleanedLine = if (lineIndex == 0) {
                    rawLine.removePrefix("\uFEFF")
                } else {
                    rawLine
                }.trim()

                if (cleanedLine.isEmpty()) {
                    blankOrCommentLines++
                    return@forEachIndexed
                }

                // Anki export metadata headers (e.g., #separator:tab, #html:true, #notetype column:1)
                if (cleanedLine.startsWith("#")) {
                    val lower = cleanedLine.lowercase()
                    if (lower.startsWith("#separator:")) {
                        val sepToken = lower.removePrefix("#separator:").trim()
                        explicitSeparator = when (sepToken) {
                            "tab" -> '\t'
                            "semicolon" -> ';'
                            "comma" -> ','
                            else -> null
                        }
                    }
                    blankOrCommentLines++
                    return@forEachIndexed
                }

                val parsed = parseSingleLine(cleanedLine, explicitSeparator, isCsvFile)
                if (parsed == null) {
                    blankOrCommentLines++
                    return@forEachIndexed
                }

                // Skip obvious CSV/TSV header line on first valid row
                if (!firstDataLineChecked) {
                    firstDataLineChecked = true
                    if (parsed.word.lowercase() in headerWords &&
                        (parsed.hintMeaning.isEmpty() || parsed.hintMeaning.lowercase() in headerMeanings)
                    ) {
                        blankOrCommentLines++
                        return@forEachIndexed
                    }
                }

                val dedupKey = parsed.word.lowercase()
                if (!seenWords.add(dedupKey)) {
                    duplicateLinesRemoved++
                    return@forEachIndexed
                }

                rows.add(parsed)
            }
        }

        return ParsedFileResult(
            fileName = fileName,
            totalRawLines = totalRawLines,
            validRows = rows,
            blankOrCommentLines = blankOrCommentLines,
            duplicateLinesRemoved = duplicateLinesRemoved
        )
    }

    private fun parseSingleLine(
        line: String,
        explicitSeparator: Char?,
        isCsvFile: Boolean
    ): ParsedImportRow? {
        val separator: Char? = when {
            explicitSeparator != null && line.contains(explicitSeparator) -> explicitSeparator
            line.contains('\t') -> '\t'
            line.contains(';') -> ';'
            isCsvFile && line.contains(',') -> ','
            else -> null
        }

        val (rawWord, rawMeaning) = if (separator != null) {
            val cols = splitRespectingQuotes(line, separator)
            val w = cols.getOrNull(0).orEmpty()
            val m = cols.getOrNull(1).orEmpty()
            w to m
        } else {
            line to ""
        }

        val cleanWord = cleanField(rawWord)
        if (cleanWord.isEmpty()) return null
        val cleanMeaning = cleanField(rawMeaning)
        return ParsedImportRow(word = cleanWord, hintMeaning = cleanMeaning)
    }

    private fun splitRespectingQuotes(line: String, delimiter: Char): List<String> {
        val result = ArrayList<String>(3)
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun cleanField(raw: String): String {
        val noHtml = raw
            .replace("<br>", " ", ignoreCase = true)
            .replace("<br/>", " ", ignoreCase = true)
            .replace("<br />", " ", ignoreCase = true)
            .replace(htmlTagRegex, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        return noHtml
            .trim()
            .removeSurrounding("\"")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
