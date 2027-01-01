package com.example.ui.screens

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Description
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importer.BatchImportManager
import com.example.data.importer.ImportJobStatus
import com.example.data.importer.ParsedFileResult
import com.example.data.local.DeckEntity
import com.example.data.local.ImportJobEntity
import com.example.data.local.OfflineQueueEntity
import com.example.domain.model.DuplicateAction
import com.example.ui.FileImportUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSuomiColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FileImportPane(
    decks: List<DeckEntity>,
    selectedDeckId: Long,
    onSelectDeck: (Long) -> Unit,
    onOpenQuickDeck: () -> Unit,
    importState: FileImportUiState,
    importJobs: List<ImportJobEntity>,
    inspectedFailedItems: List<OfflineQueueEntity>,
    onPickFileUri: (ContentResolver, Uri, String) -> Unit,
    onClearPreview: () -> Unit,
    onSetDuplicateAction: (DuplicateAction) -> Unit,
    onStartImport: (Long) -> Unit,
    onPauseJob: (Long) -> Unit,
    onResumeJob: (Long) -> Unit,
    onRetryFailedJob: (Long) -> Unit,
    onDeleteJob: (Long) -> Unit,
    onToggleInspectFailed: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val deckNameById = remember(decks) { decks.associate { it.id to it.name } }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            val name = resolveFileName(resolver, uri)
            onPickFileUri(resolver, uri, name)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ImportDeckSelectorCard(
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
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Nhập từ vựng từ file (.txt, .csv, .tsv)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = "Hỗ trợ file UTF-8 và file xuất từ Anki. Mỗi dòng: \"từ\", \"từ;nghĩa\" hoặc ngăn bằng Tab. Tự động bỏ dòng trống, dòng trùng và xử lý từng lô ${BatchImportManager.BATCH_SIZE} từ — tạm dừng/chạy tiếp kể cả sau khi đóng app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "text/plain",
                                    "text/csv",
                                    "text/tab-separated-values",
                                    "text/comma-separated-values",
                                    "application/csv",
                                    "*/*"
                                )
                            )
                        },
                        enabled = !importState.isParsingFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("pick_import_file_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Chọn file từ máy (.txt / .csv / .tsv)")
                    }

                    if (importState.isParsingFile) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                            Text(
                                text = importState.activeStatusMessage.ifBlank { "Đang đọc và lọc dòng trùng trong file..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    importState.parseError?.let { err ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        importState.parsedPreview?.let { preview ->
            item {
                ParsedFilePreviewCard(
                    preview = preview,
                    hasDecks = decks.isNotEmpty(),
                    selectedDuplicateAction = importState.duplicateAction,
                    onSetDuplicateAction = onSetDuplicateAction,
                    onStartImport = { onStartImport(selectedDeckId) },
                    onOpenQuickDeck = onOpenQuickDeck,
                    onCancel = onClearPreview
                )
            }
        }

        importState.lastPausedReason?.let { reason ->
            if (importState.activeJobId == null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = LocalSuomiColors.current.learningBadgeBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalSuomiColors.current.learningBadgeFg,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }

        if (importJobs.isNotEmpty()) {
            item {
                Text(
                    text = "Tiến trình nhập file (${importJobs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(items = importJobs, key = { it.id }) { job ->
                val isRunning = importState.activeJobId == job.id
                val isInspectingFailed = importState.inspectedFailedJobId == job.id
                ImportJobCard(
                    job = job,
                    deckName = deckNameById[job.deckId] ?: "Bộ thẻ #${job.deckId}",
                    isRunning = isRunning,
                    liveStatusMessage = if (isRunning) importState.activeStatusMessage else "",
                    isInspectingFailed = isInspectingFailed,
                    failedItems = if (isInspectingFailed) inspectedFailedItems else emptyList(),
                    onPause = { onPauseJob(job.id) },
                    onResume = { onResumeJob(job.id) },
                    onRetryFailed = { onRetryFailedJob(job.id) },
                    onToggleInspectFailed = { onToggleInspectFailed(job.id) },
                    onDelete = { onDeleteJob(job.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportDeckSelectorCard(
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
                    text = "Tạo bộ thẻ đích trước khi nhập file",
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
            label = { Text("Nhập vào bộ thẻ") },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParsedFilePreviewCard(
    preview: ParsedFileResult,
    hasDecks: Boolean,
    selectedDuplicateAction: DuplicateAction,
    onSetDuplicateAction: (DuplicateAction) -> Unit,
    onStartImport: () -> Unit,
    onOpenQuickDeck: () -> Unit,
    onCancel: () -> Unit
) {
    val batchCount = (preview.validRows.size + BatchImportManager.BATCH_SIZE - 1) / BatchImportManager.BATCH_SIZE

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parsed_file_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Xem trước: ${preview.fileName}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = "${preview.validRows.size} từ hợp lệ",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                StatusPill(
                    text = "$batchCount lô (${BatchImportManager.BATCH_SIZE} từ/lô)",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (preview.duplicateLinesRemoved > 0) {
                    StatusPill(
                        text = "Bỏ ${preview.duplicateLinesRemoved} dòng trùng",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (preview.blankOrCommentLines > 0) {
                    StatusPill(
                        text = "Bỏ ${preview.blankOrCommentLines} dòng trống/tiêu đề",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Khi gặp từ đã có trong bộ thẻ:",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DuplicatePolicyChip(
                    label = "Bỏ qua",
                    selected = selectedDuplicateAction == DuplicateAction.SKIP,
                    onClick = { onSetDuplicateAction(DuplicateAction.SKIP) }
                )
                DuplicatePolicyChip(
                    label = "Gộp nghĩa",
                    selected = selectedDuplicateAction == DuplicateAction.MERGE,
                    onClick = { onSetDuplicateAction(DuplicateAction.MERGE) }
                )
                DuplicatePolicyChip(
                    label = "Ghi đè",
                    selected = selectedDuplicateAction == DuplicateAction.OVERWRITE,
                    onClick = { onSetDuplicateAction(DuplicateAction.OVERWRITE) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Mẫu ${preview.sampleRows.size} dòng đầu tiên:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    preview.sampleRows.forEachIndexed { idx, row ->
                        val line = if (row.hintMeaning.isNotBlank()) {
                            "${idx + 1}. ${row.word} — ${row.hintMeaning}"
                        } else {
                            "${idx + 1}. ${row.word}"
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (preview.validRows.size > preview.sampleRows.size) {
                        Text(
                            text = "... và ${preview.validRows.size - preview.sampleRows.size} từ nữa",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Hủy")
                }
                Button(
                    onClick = if (hasDecks) onStartImport else onOpenQuickDeck,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("start_file_import_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasDecks) "Bắt đầu nhập (${preview.validRows.size})" else "Tạo bộ thẻ trước")
                }
            }
        }
    }
}

@Composable
private fun DuplicatePolicyChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportJobCard(
    job: ImportJobEntity,
    deckName: String,
    isRunning: Boolean,
    liveStatusMessage: String,
    isInspectingFailed: Boolean,
    failedItems: List<OfflineQueueEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetryFailed: () -> Unit,
    onToggleInspectFailed: () -> Unit,
    onDelete: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current
    val progress = if (job.totalLines > 0) {
        (job.processedLines.toFloat() / job.totalLines).coerceIn(0f, 1f)
    } else 0f
    val percent = (progress * 100).toInt()
    val hasRemaining = job.processedLines < job.totalLines

    val (statusLabel, badgeBg, badgeFg) = when {
        isRunning -> Triple(
            "Đang chạy",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        job.status == ImportJobStatus.DONE -> Triple(
            "Hoàn thành",
            suomiColors.reviewBadgeBg,
            suomiColors.reviewBadgeFg
        )
        job.status == ImportJobStatus.COMPLETED_WITH_ERRORS -> Triple(
            "Xong (có lỗi)",
            suomiColors.learningBadgeBg,
            suomiColors.learningBadgeFg
        )
        else -> Triple(
            "Tạm dừng",
            suomiColors.learningBadgeBg,
            suomiColors.learningBadgeFg
        )
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_job_card_${job.id}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Bộ thẻ: $deckName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    text = statusLabel,
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Xóa phiên nhập",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tiến độ: ${job.processedLines} / ${job.totalLines} từ",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isRunning && liveStatusMessage.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Text(
                        text = liveStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = "Thêm: ${job.successCount}",
                    containerColor = suomiColors.reviewBadgeBg,
                    contentColor = suomiColors.reviewBadgeFg
                )
                if (job.skippedCount > 0) {
                    StatusPill(
                        text = "Trùng: ${job.skippedCount}",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (job.failedCount > 0) {
                    StatusPill(
                        text = "Lỗi: ${job.failedCount}",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRunning) {
                    OutlinedButton(
                        onClick = onPause,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pause_import_job_${job.id}")
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tạm dừng")
                    }
                } else if (hasRemaining) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("resume_import_job_${job.id}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chạy tiếp")
                    }
                }

                if (!isRunning && job.failedCount > 0) {
                    FilledTonalButton(
                        onClick = onRetryFailed,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("retry_failed_job_${job.id}")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Thử lại lỗi (${job.failedCount})")
                    }
                }

                if (job.failedCount > 0) {
                    OutlinedButton(
                        onClick = onToggleInspectFailed,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("inspect_failed_job_${job.id}")
                    ) {
                        Icon(
                            if (isInspectingFailed) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isInspectingFailed) "Ẩn danh sách lỗi" else "Xem từ lỗi")
                    }
                }
            }

            if (isInspectingFailed) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (failedItems.isEmpty()) {
                    Text(
                        text = "Không còn từ lỗi trong phiên này.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Danh sách từ lỗi (${failedItems.size}):",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        failedItems.take(40).forEach { failed ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = failed.rawInput,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = failed.errorMessage ?: "Không tra được từ này.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (failedItems.size > 40) {
                            Text(
                                text = "... và ${failedItems.size - 40} từ lỗi khác. Bấm \"Thử lại lỗi\" để xử lý toàn bộ.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun resolveFileName(contentResolver: ContentResolver, uri: Uri): String {
    val queried = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()

    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "vocab_import.txt"
}
