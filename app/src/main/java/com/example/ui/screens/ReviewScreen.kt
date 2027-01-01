package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.VocabCard
import com.example.domain.fsrs.FsrsRating
import com.example.domain.fsrs.FsrsScheduleResult
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.model.StudyMode
import com.example.domain.review.ClozePrompt
import com.example.ui.ReviewSessionState
import com.example.ui.components.CardLinguisticsBody
import com.example.ui.components.ClozeFrontCard
import com.example.ui.components.DictationFrontCard
import com.example.ui.components.QuizFrontCard
import com.example.ui.components.StatusPill
import com.example.ui.components.ViToFiFrontCard
import com.example.ui.theme.HeadwordSerifFamily
import com.example.ui.theme.LocalSuomiColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    session: ReviewSessionState,
    ttsSpeechRate: Float,
    onExit: () -> Unit,
    onRevealAnswer: () -> Unit,
    onGrade: (FsrsRating) -> Unit,
    onUndo: () -> Unit,
    onEditCard: (VocabCard) -> Unit,
    onBuryCard: () -> Unit,
    onSuspendCard: () -> Unit,
    onSpeakText: (String) -> Unit,
    onSpeakSlow: (String) -> Unit,
    onCycleSpeechRate: () -> Unit,
    onRegenerateMemoryTip: (VocabCard) -> Unit,
    onTypingInputChange: (String) -> Unit,
    onAppendFinnishChar: (String) -> Unit,
    onSubmitTypedAnswer: () -> Unit,
    onSelectQuizOption: (Int) -> Unit
) {
    BackHandler { onExit() }

    val currentCard = session.currentCard
    var overflowExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onExit,
                        modifier = Modifier.testTag("review_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Thoát phiên ôn")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = session.sessionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        if (!session.isCompleted) {
                            Text(
                                text = "Còn ${session.queue.size} thẻ · ${session.studyMode.labelVi}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    if (session.canUndo) {
                        IconButton(
                            onClick = onUndo,
                            modifier = Modifier.testTag("review_undo_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Hoàn tác lượt ôn trước")
                        }
                    }
                    if (currentCard != null && !session.isCompleted) {
                        IconButton(
                            onClick = { onEditCard(currentCard) },
                            modifier = Modifier.testTag("review_edit_card_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Sửa thẻ đang ôn")
                        }
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("review_more_button")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn thẻ")
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Tạm ẩn đến ngày mai") },
                                    leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onBuryCard()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Tạm ẩn vĩnh viễn") },
                                    leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                                    onClick = {
                                        overflowExpanded = false
                                        onSuspendCard()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!session.isCompleted && currentCard != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!session.isAnswerShown) {
                            Button(
                                onClick = onRevealAnswer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                                    .heightIn(min = 56.dp)
                                    .testTag("review_show_answer_button")
                            ) {
                                Text(
                                    text = "Hiện đáp án",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        } else {
                            FsrsRatingBar(
                                previews = session.ratingPreviews,
                                onGrade = onGrade,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!session.isCompleted && session.totalInitialCount > 0) {
                val doneRatio = (1f - session.queue.size.toFloat() / session.totalInitialCount.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { doneRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                )
            }

            if (session.isCompleted || currentCard == null) {
                ReviewCompletedView(
                    reviewedCount = session.reviewedCount,
                    correctCount = session.correctCount,
                    onExit = onExit
                )
            } else {
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (session.studyMode) {
                        StudyMode.FI_TO_VI -> ReviewFrontCard(
                            card = currentCard,
                            ttsSpeechRate = ttsSpeechRate,
                            onSpeakWord = { onSpeakText(currentCard.lemma) },
                            onCycleSpeechRate = onCycleSpeechRate
                        )

                        StudyMode.VI_TO_FI -> ViToFiFrontCard(
                            card = currentCard,
                            typingInput = session.typingInput,
                            typingResult = session.typingResult,
                            isAnswerShown = session.isAnswerShown,
                            ttsSpeechRate = ttsSpeechRate,
                            onTypingChange = onTypingInputChange,
                            onAppendChar = onAppendFinnishChar,
                            onSubmitTyping = onSubmitTypedAnswer,
                            onSpeakWord = { onSpeakText(currentCard.lemma) },
                            onCycleSpeechRate = onCycleSpeechRate
                        )

                        StudyMode.QUIZ -> QuizFrontCard(
                            card = currentCard,
                            choices = session.quizChoices,
                            selectedIndex = session.selectedQuizIndex,
                            isAnswerShown = session.isAnswerShown,
                            ttsSpeechRate = ttsSpeechRate,
                            onSelectChoice = onSelectQuizOption,
                            onSpeakWord = { onSpeakText(currentCard.lemma) },
                            onCycleSpeechRate = onCycleSpeechRate
                        )

                        StudyMode.DICTATION -> DictationFrontCard(
                            card = currentCard,
                            reviewStepKey = session.reviewedCount,
                            typingInput = session.typingInput,
                            typingResult = session.typingResult,
                            isAnswerShown = session.isAnswerShown,
                            ttsSpeechRate = ttsSpeechRate,
                            onTypingChange = onTypingInputChange,
                            onAppendChar = onAppendFinnishChar,
                            onSubmitTyping = onSubmitTypedAnswer,
                            onSpeakNormal = { onSpeakText(currentCard.lemma) },
                            onSpeakSlow = { onSpeakSlow(currentCard.lemma) },
                            onCycleSpeechRate = onCycleSpeechRate
                        )

                        StudyMode.CLOZE -> ClozeFrontCard(
                            card = currentCard,
                            prompt = session.clozePrompt ?: ClozePrompt(
                                beforeBlank = "",
                                afterBlank = "",
                                expectedWord = currentCard.lemma,
                                fullSentence = currentCard.lemma,
                                vietnameseHint = currentCard.meanings.joinToString("; "),
                                isFallbackToHeadword = true
                            ),
                            typingInput = session.typingInput,
                            typingResult = session.typingResult,
                            isAnswerShown = session.isAnswerShown,
                            ttsSpeechRate = ttsSpeechRate,
                            onTypingChange = onTypingInputChange,
                            onAppendChar = onAppendFinnishChar,
                            onSubmitTyping = onSubmitTypedAnswer,
                            onSpeakText = onSpeakText,
                            onCycleSpeechRate = onCycleSpeechRate
                        )
                    }

                    if (session.isAnswerShown) {
                        if (currentCard.isLeech) {
                            FilledTonalButton(
                                onClick = { onRegenerateMemoryTip(currentCard) },
                                enabled = !session.isGeneratingTip,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("review_regenerate_tip_button")
                            ) {
                                if (session.isGeneratingTip) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Đang tạo mẹo nhớ mới bằng Gemini...")
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gợi ý mẹo nhớ mới cho từ hay quên (AI)")
                                }
                            }
                        }

                        CardLinguisticsBody(
                            card = currentCard,
                            onSpeakText = onSpeakText
                        )
                    } else if (session.studyMode == StudyMode.FI_TO_VI) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Hãy tự nhớ nghĩa tiếng Việt và cách biến đổi trước khi chạm \"Hiện đáp án\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ReviewFrontCard(
    card: VocabCard,
    ttsSpeechRate: Float,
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
            .testTag("review_front_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                        text = "Hay quên · ${card.lapses} lần",
                        containerColor = suomiColors.leechBadgeBg,
                        contentColor = suomiColors.leechBadgeFg
                    )
                }
            }

            // Headword at 40sp (within 36-44sp specification)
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

            if (card.inputForm.isNotBlank() && !card.inputForm.equals(card.lemma, ignoreCase = true)) {
                Text(
                    text = "Gặp trong dạng: ${card.inputForm}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }

            if (card.isLeech) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = suomiColors.leechBadgeFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Gợi ý: hãy thêm mẹo nhớ hoặc ví dụ gần gũi cho từ này",
                        style = MaterialTheme.typography.bodySmall,
                        color = suomiColors.leechBadgeFg,
                        textAlign = TextAlign.Center
                    )
                }
            }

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
    }
}

@Composable
private fun FsrsRatingBar(
    previews: Map<FsrsRating, FsrsScheduleResult>,
    onGrade: (FsrsRating) -> Unit,
    modifier: Modifier = Modifier
) {
    val suomiColors = LocalSuomiColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RatingButton(
            label = "Quên",
            intervalText = previews[FsrsRating.AGAIN]?.let { FsrsScheduler.formatIntervalVi(it.intervalMs) } ?: "1 phút",
            bg = suomiColors.ratingAgainBg,
            fg = suomiColors.ratingAgainFg,
            onClick = { onGrade(FsrsRating.AGAIN) },
            modifier = Modifier
                .weight(1f)
                .testTag("rating_again_button")
        )
        RatingButton(
            label = "Khó",
            intervalText = previews[FsrsRating.HARD]?.let { FsrsScheduler.formatIntervalVi(it.intervalMs) } ?: "5 phút",
            bg = suomiColors.ratingHardBg,
            fg = suomiColors.ratingHardFg,
            onClick = { onGrade(FsrsRating.HARD) },
            modifier = Modifier
                .weight(1f)
                .testTag("rating_hard_button")
        )
        RatingButton(
            label = "Nhớ",
            intervalText = previews[FsrsRating.GOOD]?.let { FsrsScheduler.formatIntervalVi(it.intervalMs) } ?: "10 phút",
            bg = suomiColors.ratingGoodBg,
            fg = suomiColors.ratingGoodFg,
            onClick = { onGrade(FsrsRating.GOOD) },
            modifier = Modifier
                .weight(1f)
                .testTag("rating_good_button")
        )
        RatingButton(
            label = "Dễ",
            intervalText = previews[FsrsRating.EASY]?.let { FsrsScheduler.formatIntervalVi(it.intervalMs) } ?: "4 ngày",
            bg = suomiColors.ratingEasyBg,
            fg = suomiColors.ratingEasyFg,
            onClick = { onGrade(FsrsRating.EASY) },
            modifier = Modifier
                .weight(1f)
                .testTag("rating_easy_button")
        )
    }
}

@Composable
private fun RatingButton(
    label: String,
    intervalText: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 60.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = intervalText,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReviewCompletedView(
    reviewedCount: Int,
    correctCount: Int,
    onExit: () -> Unit
) {
    val accuracy = if (reviewedCount > 0) (correctCount * 100) / reviewedCount else 100
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Hoàn thành phiên ôn",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
                Text(
                    text = "Hyvää työtä! Hoàn thành phiên ôn",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Bạn đã ôn $reviewedCount lượt với tỷ lệ nhớ $accuracy%.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onExit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("review_complete_done_button")
                ) {
                    Text("Quay lại màn hình Học")
                }
            }
        }
    }
}
