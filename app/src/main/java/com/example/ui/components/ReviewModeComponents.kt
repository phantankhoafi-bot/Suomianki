package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.VocabCard
import com.example.domain.fsrs.FsrsRating
import com.example.domain.review.CharDiffKind
import com.example.domain.review.ClozePrompt
import com.example.domain.review.QuizOption
import com.example.domain.review.TypingGradeResult
import com.example.ui.theme.HeadwordSerifFamily
import com.example.ui.theme.LocalSuomiColors

@Composable
fun ViToFiFrontCard(
    card: VocabCard,
    typingInput: String,
    typingResult: TypingGradeResult?,
    isAnswerShown: Boolean,
    ttsSpeechRate: Float,
    onTypingChange: (String) -> Unit,
    onAppendChar: (String) -> Unit,
    onSubmitTyping: () -> Unit,
    onSpeakWord: () -> Unit,
    onCycleSpeechRate: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_vi_to_fi_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardMetaPills(card = card)

            Text(
                text = "Gõ từ tiếng Phần tương ứng",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = card.meanings.joinToString("; ").ifBlank { "(Chưa có nghĩa)" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!isAnswerShown) {
                FinnishTypingAnswerBox(
                    value = typingInput,
                    placeholder = "Nhập dạng gốc tiếng Phần...",
                    onValueChange = onTypingChange,
                    onAppendChar = onAppendChar,
                    onSubmit = onSubmitTyping
                )
            } else {
                typingResult?.let { result ->
                    TypingDiffResultCard(result = result)
                }
                RevealedHeadwordAudioRow(
                    headword = card.lemma,
                    ttsSpeechRate = ttsSpeechRate,
                    onSpeak = onSpeakWord,
                    onCycleSpeed = onCycleSpeechRate
                )
            }
        }
    }
}

@Composable
fun QuizFrontCard(
    card: VocabCard,
    choices: List<QuizOption>,
    selectedIndex: Int?,
    isAnswerShown: Boolean,
    ttsSpeechRate: Float,
    onSelectChoice: (Int) -> Unit,
    onSpeakWord: () -> Unit,
    onCycleSpeechRate: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_quiz_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardMetaPills(card = card)

            Text(
                text = card.lemma,
                fontFamily = HeadwordSerifFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 40.sp,
                lineHeight = 46.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("review_card_lemma")
            )

            AudioControlsRow(
                ttsSpeechRate = ttsSpeechRate,
                onSpeakWord = onSpeakWord,
                onCycleSpeechRate = onCycleSpeechRate
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Chọn nghĩa tiếng Việt đúng:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )

            val letters = listOf("A", "B", "C", "D")
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                choices.forEachIndexed { idx, option ->
                    val isSelected = selectedIndex == idx
                    val revealState = isAnswerShown || selectedIndex != null

                    val (bgColor, fgColor, borderColor) = when {
                        !revealState -> Triple(
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.onSurface,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                        option.isCorrect -> Triple(
                            suomiColors.reviewBadgeBg,
                            suomiColors.reviewBadgeFg,
                            suomiColors.reviewBadgeFg
                        )
                        isSelected && !option.isCorrect -> Triple(
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            MaterialTheme.colorScheme.error
                        )
                        else -> Triple(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    Surface(
                        onClick = { onSelectChoice(idx) },
                        enabled = !revealState,
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = BorderStroke(if (revealState && (option.isCorrect || isSelected)) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("quiz_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${letters.getOrElse(idx) { "${idx + 1}" }}.",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    modifier = Modifier.width(26.dp)
                                )
                                Text(
                                    text = option.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (revealState && option.isCorrect) FontWeight.Bold else FontWeight.Normal,
                                    color = fgColor
                                )
                            }
                            if (revealState && option.isCorrect) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Đáp án đúng", tint = fgColor)
                            } else if (revealState && isSelected) {
                                Icon(Icons.Filled.Close, contentDescription = "Đáp án sai", tint = fgColor)
                            }
                        }
                    }
                }
            }

            if (choices.size < 4) {
                Text(
                    text = "Mẹo: thêm ít nhất 4 thẻ từ vựng để có đủ 4 lựa chọn trắc nghiệm.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun DictationFrontCard(
    card: VocabCard,
    reviewStepKey: Int,
    typingInput: String,
    typingResult: TypingGradeResult?,
    isAnswerShown: Boolean,
    ttsSpeechRate: Float,
    onTypingChange: (String) -> Unit,
    onAppendChar: (String) -> Unit,
    onSubmitTyping: () -> Unit,
    onSpeakNormal: () -> Unit,
    onSpeakSlow: () -> Unit,
    onCycleSpeechRate: () -> Unit
) {
    LaunchedEffect(card.id, reviewStepKey) {
        if (!isAnswerShown) {
            onSpeakNormal()
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_dictation_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardMetaPills(card = card)

            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = "Nghe rồi viết",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )

            Text(
                text = "Nghe phát âm tiếng Phần và viết lại chính xác",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSpeakNormal,
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .testTag("dictation_play_normal_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nghe lại")
                }
                FilledTonalButton(
                    onClick = onSpeakSlow,
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .testTag("dictation_play_slow_button")
                ) {
                    Icon(Icons.Filled.SlowMotionVideo, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chậm (0.65x)")
                }
            }

            if (!isAnswerShown) {
                FinnishTypingAnswerBox(
                    value = typingInput,
                    placeholder = "Viết lại từ bạn vừa nghe...",
                    onValueChange = onTypingChange,
                    onAppendChar = onAppendChar,
                    onSubmit = onSubmitTyping
                )
            } else {
                typingResult?.let { result ->
                    TypingDiffResultCard(result = result)
                }
                RevealedHeadwordAudioRow(
                    headword = card.lemma,
                    ttsSpeechRate = ttsSpeechRate,
                    onSpeak = onSpeakNormal,
                    onCycleSpeed = onCycleSpeechRate
                )
            }
        }
    }
}

@Composable
fun ClozeFrontCard(
    card: VocabCard,
    prompt: ClozePrompt,
    typingInput: String,
    typingResult: TypingGradeResult?,
    isAnswerShown: Boolean,
    ttsSpeechRate: Float,
    onTypingChange: (String) -> Unit,
    onAppendChar: (String) -> Unit,
    onSubmitTyping: () -> Unit,
    onSpeakText: (String) -> Unit,
    onCycleSpeechRate: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_cloze_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CardMetaPills(card = card)

            if (prompt.isFallbackToHeadword) {
                Text(
                    text = "Thẻ này chưa có câu ví dụ — hãy điền dạng gốc tiếng Phần:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = prompt.vietnameseHint,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = "Điền từ còn thiếu vào câu tiếng Phần",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                val clozeText = buildAnnotatedString {
                    append(prompt.beforeBlank)
                    if (isAnswerShown) {
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.ExtraBold,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append(prompt.expectedWord)
                        }
                    } else {
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                background = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            append(" ______ ")
                        }
                    }
                    append(prompt.afterBlank)
                }

                Text(
                    text = clozeText,
                    style = MaterialTheme.typography.titleLarge,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("cloze_sentence_text")
                )

                if (prompt.vietnameseHint.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Gợi ý: ${prompt.vietnameseHint}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            if (!isAnswerShown) {
                FinnishTypingAnswerBox(
                    value = typingInput,
                    placeholder = "Gõ từ tiếng Phần cần điền...",
                    onValueChange = onTypingChange,
                    onAppendChar = onAppendChar,
                    onSubmit = onSubmitTyping
                )
            } else {
                typingResult?.let { result ->
                    TypingDiffResultCard(result = result)
                }
                if (!prompt.isFallbackToHeadword) {
                    FilledTonalButton(
                        onClick = { onSpeakText(prompt.fullSentence) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nghe cả câu hoàn chỉnh")
                    }
                }
                RevealedHeadwordAudioRow(
                    headword = card.lemma,
                    ttsSpeechRate = ttsSpeechRate,
                    onSpeak = { onSpeakText(card.lemma) },
                    onCycleSpeed = onCycleSpeechRate
                )
            }
        }
    }
}

@Composable
private fun FinnishTypingAnswerBox(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onAppendChar: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("review_typing_input")
        )

        // Quick one-handed Finnish umlaut bar (ä, ö, å)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("ä", "ö", "å").forEach { ch ->
                OutlinedButton(
                    onClick = { onAppendChar(ch) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("umlaut_key_$ch")
                ) {
                    Text(
                        text = ch,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Button(
                onClick = onSubmit,
                enabled = value.isNotBlank(),
                modifier = Modifier
                    .weight(1.8f)
                    .heightIn(min = 48.dp)
                    .testTag("review_check_typing_button")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Kiểm tra")
            }
        }
    }
}

@Composable
private fun TypingDiffResultCard(result: TypingGradeResult) {
    val suomiColors = LocalSuomiColors.current
    val matchColor = suomiColors.reviewBadgeFg
    val errorColor = MaterialTheme.colorScheme.error
    val errorBg = MaterialTheme.colorScheme.errorContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (result.isExactMatch) suomiColors.reviewBadgeBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = if (result.isExactMatch) matchColor else errorColor.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("typing_diff_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (result.isExactMatch) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = matchColor)
                    Text(
                        text = "Chính xác 100%! (${result.expected})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = matchColor
                    )
                }
            } else {
                Text(
                    text = "Chưa khớp hoàn toàn (${result.accuracyPercent}%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = errorColor
                )

                // User's typed answer with wrong/extra chars highlighted in red
                val userAnnotated = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)) {
                        append("Bạn gõ: ")
                    }
                    if (result.userDiffTokens.isEmpty()) {
                        withStyle(SpanStyle(color = errorColor, fontWeight = FontWeight.Bold)) {
                            append("(trống)")
                        }
                    } else {
                        result.userDiffTokens.forEach { tok ->
                            when (tok.kind) {
                                CharDiffKind.MATCH -> withStyle(
                                    SpanStyle(color = matchColor, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                                ) { append(tok.char) }
                                CharDiffKind.WRONG, CharDiffKind.EXTRA -> withStyle(
                                    SpanStyle(
                                        color = errorColor,
                                        background = errorBg,
                                        fontWeight = FontWeight.ExtraBold,
                                        textDecoration = TextDecoration.Underline,
                                        fontSize = 20.sp
                                    )
                                ) { append(tok.char) }
                                CharDiffKind.MISSING -> Unit
                            }
                        }
                    }
                }
                Text(text = userAnnotated)

                // Expected Finnish word with missing/wrong letters emphasized
                val expectedAnnotated = buildAnnotatedString {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)) {
                        append("Đáp án: ")
                    }
                    result.expectedDiffTokens.forEach { tok ->
                        when (tok.kind) {
                            CharDiffKind.MATCH -> withStyle(
                                SpanStyle(color = matchColor, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                            ) { append(tok.char) }
                            CharDiffKind.WRONG, CharDiffKind.MISSING -> withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.primary,
                                    background = MaterialTheme.colorScheme.primaryContainer,
                                    fontWeight = FontWeight.ExtraBold,
                                    textDecoration = TextDecoration.Underline,
                                    fontSize = 20.sp
                                )
                            ) { append(tok.char) }
                            CharDiffKind.EXTRA -> Unit
                        }
                    }
                }
                Text(text = expectedAnnotated)

                if (result.hasUmlautMistake) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = suomiColors.learningBadgeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = suomiColors.learningBadgeFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Chú ý phân biệt dấu a/ä và o/ö trong tiếng Phần!",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = suomiColors.learningBadgeFg
                            )
                        }
                    }
                }

                val hintLabel = when (result.suggestedRating) {
                    FsrsRating.HARD -> "Gợi ý chọn: Khó (chỉ nhầm dấu 1 ký tự)"
                    else -> "Gợi ý chọn: Quên để sớm ôn lại"
                }
                Text(
                    text = hintLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CardMetaPills(card: VocabCard) {
    val suomiColors = LocalSuomiColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill(
            text = card.cefrLevel.code,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        StatusPill(
            text = card.partOfSpeech.labelVi,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (card.isLeech) {
            StatusPill(
                text = "Hay quên · ${card.lapses}",
                containerColor = suomiColors.leechBadgeBg,
                contentColor = suomiColors.leechBadgeFg
            )
        }
    }
}

@Composable
private fun RevealedHeadwordAudioRow(
    headword: String,
    ttsSpeechRate: Float,
    onSpeak: () -> Unit,
    onCycleSpeed: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = headword,
            fontFamily = HeadwordSerifFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 38.sp,
            lineHeight = 44.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("review_card_lemma")
        )
        AudioControlsRow(
            ttsSpeechRate = ttsSpeechRate,
            onSpeakWord = onSpeak,
            onCycleSpeechRate = onCycleSpeed
        )
    }
}

@Composable
fun AudioControlsRow(
    ttsSpeechRate: Float,
    onSpeakWord: () -> Unit,
    onCycleSpeechRate: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onSpeakWord,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("review_speak_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Phát âm tiếng Phần"
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Nghe phát âm (fi-FI)")
        }

        FilledTonalButton(
            onClick = onCycleSpeechRate,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("review_tts_speed_button")
        ) {
            val speedLabel = String.format(java.util.Locale.US, "%.2fx", ttsSpeechRate)
            Text(speedLabel)
        }
    }
}
