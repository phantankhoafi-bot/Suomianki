package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.FinnishPassageTokenizer
import com.example.data.ai.GeminiCandidateDto
import com.example.data.ai.LookupOutcome
import com.example.data.ai.LookupStatus
import com.example.data.ai.PassageToken
import android.content.ContentResolver
import android.net.Uri
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.local.DeckEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.OfflineQueueEntity
import com.example.data.repository.VocabCard
import com.example.domain.model.DuplicateAction
import com.example.ui.AiLookupUiState
import com.example.ui.FileImportUiState
import com.example.ui.components.CardLinguisticsBody
import com.example.ui.components.StatusPill
import com.example.ui.theme.HeadwordSerifFamily
import com.example.ui.theme.LocalSuomiColors

private enum class AddWordTab(val label: String) {
    AI_LOOKUP("Tra từ"),
    PASSAGE("Đoạn văn"),
    FILE_IMPORT("Nhập file"),
    MANUAL("Thủ công")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWordHubScreen(
    decks: List<DeckEntity>,
    aiState: AiLookupUiState,
    activeModelName: String,
    isOnline: Boolean,
    offlineQueueItems: List<OfflineQueueEntity>,
    isSyncingOfflineQueue: Boolean,
    fileImportState: FileImportUiState,
    importJobs: List<ImportJobEntity>,
    inspectedFailedItems: List<OfflineQueueEntity>,
    onLookupWords: (rawInput: String, sourceSentence: String, forceRefresh: Boolean, targetDeckId: Long) -> Unit,
    onLookupSingleWord: (word: String, sourceSentence: String, forceRefresh: Boolean, targetDeckId: Long) -> Unit,
    onCancelLookup: () -> Unit,
    onDismissResult: (String) -> Unit,
    onClearResults: () -> Unit,
    onEditBeforeSave: (VocabCard) -> Unit,
    onQuickSaveCard: (VocabCard, onSaved: () -> Unit) -> Unit,
    onCreateDeckQuick: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onSyncOfflineQueue: () -> Unit,
    onRetryFailedOfflineQueue: () -> Unit,
    onRemoveOfflineQueueItem: (Long) -> Unit,
    onPickImportFile: (ContentResolver, Uri, String) -> Unit,
    onClearImportPreview: () -> Unit,
    onSetImportDuplicateAction: (DuplicateAction) -> Unit,
    onStartFileImport: (Long) -> Unit,
    onPauseImportJob: (Long) -> Unit,
    onResumeImportJob: (Long) -> Unit,
    onRetryFailedImportJob: (Long) -> Unit,
    onDeleteImportJob: (Long) -> Unit,
    onToggleInspectFailed: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(AddWordTab.AI_LOOKUP) }
    var selectedDeckId by remember(decks) { mutableStateOf(decks.firstOrNull()?.id ?: 0L) }
    var showQuickDeckDialog by remember { mutableStateOf(false) }

    LaunchedEffect(decks) {
        if (selectedDeckId == 0L && decks.isNotEmpty()) {
            selectedDeckId = decks.first().id
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        // Mode switcher
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AddWordTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = AddWordTab.entries.size
                        ),
                        icon = {},
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_mode_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        when (activeTab) {
            AddWordTab.AI_LOOKUP -> AiLookupPane(
                decks = decks,
                selectedDeckId = selectedDeckId,
                onSelectDeck = { selectedDeckId = it },
                onOpenQuickDeck = { showQuickDeckDialog = true },
                aiState = aiState,
                activeModelName = activeModelName,
                isOnline = isOnline,
                offlineQueueItems = offlineQueueItems,
                isSyncingOfflineQueue = isSyncingOfflineQueue,
                onLookupWords = { raw, sentence, force ->
                    onLookupWords(raw, sentence, force, selectedDeckId)
                },
                onLookupSingleWord = { word, sentence, force ->
                    onLookupSingleWord(word, sentence, force, selectedDeckId)
                },
                onCancelLookup = onCancelLookup,
                onDismissResult = onDismissResult,
                onClearResults = onClearResults,
                onEditBeforeSave = onEditBeforeSave,
                onQuickSaveCard = onQuickSaveCard,
                onSpeakText = onSpeakText,
                onSyncOfflineQueue = onSyncOfflineQueue,
                onRetryFailedOfflineQueue = onRetryFailedOfflineQueue,
                onRemoveOfflineQueueItem = onRemoveOfflineQueueItem,
                modifier = Modifier.weight(1f)
            )

            AddWordTab.PASSAGE -> PassageTapPane(
                decks = decks,
                selectedDeckId = selectedDeckId,
                onSelectDeck = { selectedDeckId = it },
                onOpenQuickDeck = { showQuickDeckDialog = true },
                aiState = aiState,
                isOnline = isOnline,
                onLookupSingleWord = { word, sentence, force ->
                    onLookupSingleWord(word, sentence, force, selectedDeckId)
                },
                onCancelLookup = onCancelLookup,
                onDismissResult = onDismissResult,
                onEditBeforeSave = onEditBeforeSave,
                onQuickSaveCard = onQuickSaveCard,
                onSpeakText = onSpeakText,
                modifier = Modifier.weight(1f)
            )

            AddWordTab.FILE_IMPORT -> FileImportPane(
                decks = decks,
                selectedDeckId = selectedDeckId,
                onSelectDeck = { selectedDeckId = it },
                onOpenQuickDeck = { showQuickDeckDialog = true },
                importState = fileImportState,
                importJobs = importJobs,
                inspectedFailedItems = inspectedFailedItems,
                onPickFileUri = onPickImportFile,
                onClearPreview = onClearImportPreview,
                onSetDuplicateAction = onSetImportDuplicateAction,
                onStartImport = onStartFileImport,
                onPauseJob = onPauseImportJob,
                onResumeJob = onResumeImportJob,
                onRetryFailedJob = onRetryFailedImportJob,
                onDeleteJob = onDeleteImportJob,
                onToggleInspectFailed = onToggleInspectFailed,
                modifier = Modifier.weight(1f)
            )

            AddWordTab.MANUAL -> CardEditorScreen(
                decks = decks,
                editingCard = null,
                isFullScreenModal = false,
                onCloseModal = null,
                onCreateDeckQuick = onCreateDeckQuick,
                onSaveCard = onQuickSaveCard,
                onSpeakText = onSpeakText,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showQuickDeckDialog) {
        DeckEditorDialog(
            initialDeck = null,
            defaultNewLimit = 20,
            defaultReviewLimit = 100,
            onDismiss = { showQuickDeckDialog = false },
            onSave = { name, _, _, _ ->
                onCreateDeckQuick(name)
                showQuickDeckDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckSelectorBar(
    decks: List<DeckEntity>,
    selectedDeckId: Long,
    onSelectDeck: (Long) -> Unit,
    onOpenQuickDeck: () -> Unit
) {
    if (decks.isEmpty()) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tạo bộ thẻ trước khi lưu từ",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onOpenQuickDeck,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tạo bộ")
                }
            }
        }
        return
    }

    var expanded by remember { mutableStateOf(false) }
    val currentName = decks.firstOrNull { it.id == selectedDeckId }?.name ?: decks.first().name
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = currentName,
            onValueChange = {},
            readOnly = true,
            label = { Text("Lưu vào bộ thẻ") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            decks.forEach { deck ->
                DropdownMenuItem(
                    text = { Text(deck.name) },
                    onClick = {
                        onSelectDeck(deck.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AiLookupPane(
    decks: List<DeckEntity>,
    selectedDeckId: Long,
    onSelectDeck: (Long) -> Unit,
    onOpenQuickDeck: () -> Unit,
    aiState: AiLookupUiState,
    activeModelName: String,
    isOnline: Boolean,
    offlineQueueItems: List<OfflineQueueEntity>,
    isSyncingOfflineQueue: Boolean,
    onLookupWords: (String, String, Boolean) -> Unit,
    onLookupSingleWord: (String, String, Boolean) -> Unit,
    onCancelLookup: () -> Unit,
    onDismissResult: (String) -> Unit,
    onClearResults: () -> Unit,
    onEditBeforeSave: (VocabCard) -> Unit,
    onQuickSaveCard: (VocabCard, () -> Unit) -> Unit,
    onSpeakText: (String) -> Unit,
    onSyncOfflineQueue: () -> Unit,
    onRetryFailedOfflineQueue: () -> Unit,
    onRemoveOfflineQueueItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var wordInput by rememberSaveable { mutableStateOf("") }
    var contextSentence by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DeckSelectorBar(
                decks = decks,
                selectedDeckId = selectedDeckId,
                onSelectDeck = onSelectDeck,
                onOpenQuickDeck = onOpenQuickDeck
            )
        }

        if (!isOnline) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = LocalSuomiColors.current.learningBadgeBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CloudOff, contentDescription = null, tint = LocalSuomiColors.current.learningBadgeFg)
                        Text(
                            text = "Đang ngoại tuyến: bấm nút bên dưới để xếp từ vào hàng đợi, app sẽ tự tra và lưu khi có mạng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalSuomiColors.current.learningBadgeFg
                        )
                    }
                }
            }
        }

        if (offlineQueueItems.isNotEmpty()) {
            item {
                OfflineQueueCard(
                    items = offlineQueueItems,
                    isOnline = isOnline,
                    isSyncing = isSyncingOfflineQueue,
                    onSyncNow = onSyncOfflineQueue,
                    onRetryFailed = onRetryFailedOfflineQueue,
                    onRemoveItem = onRemoveOfflineQueueItem
                )
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tra từ tiếng Phần bằng Gemini",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        StatusPill(
                            text = activeModelName,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Text(
                        text = "Gõ 1 hoặc nhiều từ (ngăn bằng dấu phẩy hoặc xuống dòng) ở bất kỳ dạng nào, kể cả văn nói (oon, meen). Từ có nhiều khả năng (kuusi, voin, tapaan) sẽ hiện tất cả để bạn chọn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = wordInput,
                        onValueChange = { wordInput = it },
                        label = { Text("Từ tiếng Phần cần tra *") },
                        placeholder = { Text("VD: kaupassa, menin, käsissään, vesiä, söisin, oon") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_word_input")
                    )

                    OutlinedTextField(
                        value = contextSentence,
                        onValueChange = { contextSentence = it },
                        label = { Text("Câu ngữ cảnh gốc (tùy chọn)") },
                        placeholder = { Text("VD: Kävin eilen kaupassa ostamassa maitoa.") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_context_sentence_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (aiState.isLoading) {
                            OutlinedButton(
                                onClick = onCancelLookup,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("ai_cancel_lookup_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dừng tra")
                            }
                        } else {
                            Button(
                                onClick = {
                                    onLookupWords(wordInput, contextSentence, false)
                                    if (!isOnline) {
                                        wordInput = ""
                                    }
                                },
                                enabled = wordInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("ai_lookup_button")
                            ) {
                                Icon(
                                    if (isOnline) Icons.Filled.AutoAwesome else Icons.Filled.CloudSync,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isOnline) "Tra từ bằng Gemini" else "Xếp vào hàng đợi ngoại tuyến")
                            }
                        }
                    }
                }
            }
        }

        if (aiState.isLoading) {
            item {
                LookupProgressBanner(aiState = aiState)
            }
        }

        if (aiState.results.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kết quả tra cứu (${aiState.results.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(
                        onClick = onClearResults,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Xóa kết quả")
                    }
                }
            }

            items(
                items = aiState.results,
                key = { outcome ->
                    when (outcome) {
                        is LookupOutcome.Success -> "ok_${outcome.queryWord}_${outcome.fromCache}_${outcome.payload.candidates.size}"
                        is LookupOutcome.Error -> "err_${outcome.queryWord}"
                    }
                }
            ) { outcome ->
                LookupOutcomeCard(
                    outcome = outcome,
                    selectedDeckId = selectedDeckId,
                    hasDecks = decks.isNotEmpty(),
                    onOpenQuickDeck = onOpenQuickDeck,
                    onPickSuggestion = { suggested ->
                        onLookupSingleWord(suggested, contextSentence, false)
                    },
                    onRetry = { word, sentence, force ->
                        onLookupSingleWord(word, sentence, force)
                    },
                    onDismiss = onDismissResult,
                    onEditBeforeSave = onEditBeforeSave,
                    onQuickSaveCard = onQuickSaveCard,
                    onSpeakText = onSpeakText
                )
            }
        }
    }
}

@Composable
private fun OfflineQueueCard(
    items: List<OfflineQueueEntity>,
    isOnline: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onRetryFailed: () -> Unit,
    onRemoveItem: (Long) -> Unit
) {
    val pendingCount = items.count { it.status == "PENDING" || it.status == "PROCESSING" }
    val failedCount = items.count { it.status == "FAILED" }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_queue_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Hàng đợi ngoại tuyến (${items.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                if (isSyncing) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                }
            }

            items.take(8).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.rawInput,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (!item.errorMessage.isNullOrBlank()) {
                            Text(
                                text = item.errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (item.sourceSentence.isNotBlank()) {
                            Text(
                                text = item.sourceSentence,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { onRemoveItem(item.id) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Xóa khỏi hàng đợi",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (items.size > 8) {
                Text(
                    text = "... và ${items.size - 8} từ khác trong hàng đợi",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingCount > 0) {
                    Button(
                        onClick = onSyncNow,
                        enabled = isOnline && !isSyncing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("offline_queue_sync_button")
                    ) {
                        Text(if (isOnline) "Tra ngay ($pendingCount)" else "Đợi có mạng...")
                    }
                }
                if (failedCount > 0) {
                    OutlinedButton(
                        onClick = onRetryFailed,
                        enabled = isOnline && !isSyncing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("offline_queue_retry_button")
                    ) {
                        Text("Thử lại lỗi ($failedCount)")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassageTapPane(
    decks: List<DeckEntity>,
    selectedDeckId: Long,
    onSelectDeck: (Long) -> Unit,
    onOpenQuickDeck: () -> Unit,
    aiState: AiLookupUiState,
    isOnline: Boolean,
    onLookupSingleWord: (String, String, Boolean) -> Unit,
    onCancelLookup: () -> Unit,
    onDismissResult: (String) -> Unit,
    onEditBeforeSave: (VocabCard) -> Unit,
    onQuickSaveCard: (VocabCard, () -> Unit) -> Unit,
    onSpeakText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var passageText by rememberSaveable { mutableStateOf("") }
    var selectedToken by remember { mutableStateOf<PassageToken?>(null) }
    var selectedSentenceText by remember { mutableStateOf("") }

    val sentences = remember(passageText) {
        FinnishPassageTokenizer.tokenizePassage(passageText)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DeckSelectorBar(
                decks = decks,
                selectedDeckId = selectedDeckId,
                onSelectDeck = onSelectDeck,
                onOpenQuickDeck = onOpenQuickDeck
            )
        }

        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Article, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Dán đoạn văn tiếng Phần", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Dán bài đọc hoặc đoạn hội thoại, sau đó chạm trực tiếp vào từ muốn học bên dưới. App sẽ tự động trích câu gốc đi kèm.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = passageText,
                        onValueChange = {
                            passageText = it
                            selectedToken = null
                            selectedSentenceText = ""
                        },
                        label = { Text("Đoạn văn tiếng Phần") },
                        placeholder = {
                            Text("VD: Kävin eilen kaupassa. Ostin tuoretta leipää ja join kahvia ystävän kanssa.")
                        },
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("passage_text_input")
                    )
                }
            }
        }

        if (sentences.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Chạm vào từ muốn tra:",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )

                        sentences.forEach { sentence ->
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                sentence.tokens.forEach { token ->
                                    val isSelected = selectedToken?.lookupWord == token.lookupWord &&
                                        selectedToken?.sentenceIndex == token.sentenceIndex
                                    if (token.isSelectable) {
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                selectedToken = token
                                                selectedSentenceText = sentence.fullText
                                            },
                                            label = { Text(token.displayText) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = token.displayText,
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        selectedToken?.let { token ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Từ đang chọn: ${token.lookupWord}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Câu gốc: $selectedSentenceText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                onLookupSingleWord(token.lookupWord, selectedSentenceText, false)
                                            },
                                            enabled = !aiState.isLoading,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("passage_lookup_selected_button")
                                        ) {
                                            Icon(
                                                if (isOnline) Icons.Filled.AutoAwesome else Icons.Filled.CloudSync,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (isOnline) "Tra từ kèm câu gốc" else "Xếp hàng đợi kèm câu gốc"
                                            )
                                        }
                                        IconButton(onClick = { onSpeakText(selectedSentenceText) }) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "Nghe câu gốc",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (aiState.isLoading) {
            item { LookupProgressBanner(aiState = aiState) }
            item {
                OutlinedButton(
                    onClick = onCancelLookup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Hủy tra")
                }
            }
        }

        items(
            items = aiState.results,
            key = { outcome ->
                when (outcome) {
                    is LookupOutcome.Success -> "p_ok_${outcome.queryWord}_${outcome.fromCache}_${outcome.payload.candidates.size}"
                    is LookupOutcome.Error -> "p_err_${outcome.queryWord}"
                }
            }
        ) { outcome ->
            LookupOutcomeCard(
                outcome = outcome,
                selectedDeckId = selectedDeckId,
                hasDecks = decks.isNotEmpty(),
                onOpenQuickDeck = onOpenQuickDeck,
                onPickSuggestion = { suggested ->
                    onLookupSingleWord(suggested, selectedSentenceText, false)
                },
                onRetry = { word, sentence, force ->
                    onLookupSingleWord(word, sentence, force)
                },
                onDismiss = onDismissResult,
                onEditBeforeSave = onEditBeforeSave,
                onQuickSaveCard = onQuickSaveCard,
                onSpeakText = onSpeakText
            )
        }
    }
}

@Composable
private fun LookupProgressBanner(aiState: AiLookupUiState) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = aiState.statusMessage.ifBlank { "Đang kết nối Gemini..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (aiState.totalCount > 1) {
                val progress = aiState.completedCount.toFloat() / aiState.totalCount.coerceAtLeast(1)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookupOutcomeCard(
    outcome: LookupOutcome,
    selectedDeckId: Long,
    hasDecks: Boolean,
    onOpenQuickDeck: () -> Unit,
    onPickSuggestion: (String) -> Unit,
    onRetry: (word: String, sentence: String, forceRefresh: Boolean) -> Unit,
    onDismiss: (String) -> Unit,
    onEditBeforeSave: (VocabCard) -> Unit,
    onQuickSaveCard: (VocabCard, () -> Unit) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val suomiColors = LocalSuomiColors.current

    when (outcome) {
        is LookupOutcome.Error -> {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Không tra được \"${outcome.queryWord}\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        IconButton(onClick = { onDismiss(outcome.queryWord) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Đóng")
                        }
                    }
                    Text(
                        text = outcome.messageVi,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(
                        onClick = { onRetry(outcome.queryWord, outcome.sourceSentence, true) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thử lại")
                    }
                }
            }
        }

        is LookupOutcome.Success -> {
            val payload = outcome.payload
            when (payload.parsedStatus) {
                LookupStatus.NOT_FINNISH -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = suomiColors.learningBadgeBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = suomiColors.learningBadgeFg)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "\"${outcome.queryWord}\" không phải tiếng Phần",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = suomiColors.learningBadgeFg
                                    )
                                }
                                IconButton(onClick = { onDismiss(outcome.queryWord) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                                }
                            }
                            Text(
                                text = payload.messageVi,
                                style = MaterialTheme.typography.bodyMedium,
                                color = suomiColors.learningBadgeFg
                            )
                        }
                    }
                }

                LookupStatus.TYPO -> {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Spellcheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Gợi ý sửa chính tả cho \"${outcome.queryWord}\"",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                IconButton(onClick = { onDismiss(outcome.queryWord) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                                }
                            }
                            Text(
                                text = payload.messageVi,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (payload.suggestions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    payload.suggestions.forEach { suggestion ->
                                        AssistChip(
                                            onClick = { onPickSuggestion(suggestion) },
                                            label = { Text("Tra: $suggestion") },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                LookupStatus.OK, LookupStatus.AMBIGUOUS -> {
                    val isAmbiguous = payload.candidates.size > 1
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Đã nhập: ${outcome.queryWord}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (outcome.fromCache) {
                                        StatusPill(
                                            text = "Bộ nhớ đệm",
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = {
                                        onRetry(outcome.queryWord, outcome.sourceSentence, true)
                                    }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Tra lại mới")
                                    }
                                    IconButton(onClick = { onDismiss(outcome.queryWord) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Đóng kết quả")
                                    }
                                }
                            }

                            if (isAmbiguous) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = suomiColors.learningBadgeBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Từ \"${outcome.queryWord}\" có ${payload.candidates.size} khả năng. Chọn đúng từ bạn muốn xem trước hoặc lưu:",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = suomiColors.learningBadgeFg,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            payload.candidates.forEachIndexed { idx, candidate ->
                                CandidatePreviewBlock(
                                    index = idx,
                                    total = payload.candidates.size,
                                    candidate = candidate,
                                    sourceSentence = outcome.sourceSentence,
                                    selectedDeckId = selectedDeckId,
                                    hasDecks = hasDecks,
                                    onOpenQuickDeck = onOpenQuickDeck,
                                    onEditBeforeSave = onEditBeforeSave,
                                    onQuickSaveCard = { card ->
                                        onQuickSaveCard(card) {
                                            if (!isAmbiguous) {
                                                onDismiss(outcome.queryWord)
                                            }
                                        }
                                    },
                                    onSpeakText = onSpeakText
                                )
                                if (idx < payload.candidates.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidatePreviewBlock(
    index: Int,
    total: Int,
    candidate: GeminiCandidateDto,
    sourceSentence: String,
    selectedDeckId: Long,
    hasDecks: Boolean,
    onOpenQuickDeck: () -> Unit,
    onEditBeforeSave: (VocabCard) -> Unit,
    onQuickSaveCard: (VocabCard) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val cardDraft = remember(candidate, selectedDeckId, sourceSentence) {
        candidate.toVocabCard(deckId = selectedDeckId, sourceSentence = sourceSentence)
    }
    var showFullDetails by remember(candidate.lemma, index) { mutableStateOf(total == 1) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (total > 1) {
                    Text(
                        text = "Khả năng ${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = cardDraft.lemma,
                    fontFamily = HeadwordSerifFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = cardDraft.cefrLevel.code,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.width(6.dp))
                StatusPill(
                    text = cardDraft.partOfSpeech.labelVi,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = { onSpeakText(cardDraft.lemma) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Nghe ${cardDraft.lemma}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (!showFullDetails) {
            Text(
                text = cardDraft.meanings.joinToString("; "),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (cardDraft.inputFormExplanation.isNotBlank()) {
                Text(
                    text = cardDraft.inputFormExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { showFullDetails = true },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Xem đầy đủ biến cách & ví dụ")
            }
        } else {
            CardLinguisticsBody(card = cardDraft, onSpeakText = onSpeakText)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (!hasDecks) onOpenQuickDeck() else onEditBeforeSave(cardDraft)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ai_edit_candidate_${index}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sửa trước khi lưu")
            }
            Button(
                onClick = {
                    if (!hasDecks) onOpenQuickDeck() else onQuickSaveCard(cardDraft)
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ai_save_candidate_${index}")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lưu thẻ")
            }
        }
    }
}
