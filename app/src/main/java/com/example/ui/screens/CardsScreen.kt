package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DeckEntity
import com.example.data.repository.VocabCard
import com.example.domain.fsrs.FsrsScheduler
import com.example.domain.fsrs.FsrsState
import com.example.domain.model.CefrLevel
import com.example.domain.model.PartOfSpeech
import com.example.ui.components.CardLinguisticsBody
import com.example.ui.components.StatusPill
import com.example.ui.theme.HeadwordSerifFamily
import com.example.ui.theme.LocalSuomiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CardStatusFilter(val label: String) {
    ALL("Tất cả"),
    NEW("Mới"),
    LEARNING("Đang học"),
    REVIEW("Cần ôn"),
    LEECH("Hay quên"),
    SUSPENDED("Đang ẩn")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CardsScreen(
    cards: List<VocabCard>,
    decks: List<DeckEntity>,
    onEditCard: (VocabCard) -> Unit,
    onDeleteCards: (List<Long>) -> Unit,
    onMoveCards: (List<Long>, Long) -> Unit,
    onToggleSuspend: (VocabCard) -> Unit,
    onSpeakText: (String) -> Unit,
    onNavigateToAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedDeckId by remember { mutableStateOf<Long?>(null) }
    var selectedCefr by remember { mutableStateOf<CefrLevel?>(null) }
    var selectedPos by remember { mutableStateOf<PartOfSpeech?>(null) }
    var selectedStatus by remember { mutableStateOf(CardStatusFilter.ALL) }

    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val inSelectionMode = selectedIds.isNotEmpty()

    var inspectingCardId by remember { mutableStateOf<Long?>(null) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val deckNames = remember(decks) { decks.associate { it.id to it.name } }

    val filteredCards = remember(
        cards, searchQuery, selectedDeckId, selectedCefr, selectedPos, selectedStatus
    ) {
        val q = searchQuery.trim().lowercase()
        cards.filter { card ->
            if (selectedDeckId != null && card.deckId != selectedDeckId) return@filter false
            if (selectedCefr != null && card.cefrLevel != selectedCefr) return@filter false
            if (selectedPos != null && card.partOfSpeech != selectedPos) return@filter false
            val statusOk = when (selectedStatus) {
                CardStatusFilter.ALL -> true
                CardStatusFilter.NEW -> !card.isSuspended && card.fsrsState == FsrsState.NEW
                CardStatusFilter.LEARNING -> !card.isSuspended &&
                    (card.fsrsState == FsrsState.LEARNING || card.fsrsState == FsrsState.RELEARNING)
                CardStatusFilter.REVIEW -> !card.isSuspended && card.fsrsState == FsrsState.REVIEW
                CardStatusFilter.LEECH -> !card.isSuspended && card.isLeech
                CardStatusFilter.SUSPENDED -> card.isSuspended
            }
            if (!statusOk) return@filter false
            if (q.isEmpty()) return@filter true

            card.lemma.lowercase().contains(q) ||
                card.inputForm.lowercase().contains(q) ||
                card.meanings.any { it.lowercase().contains(q) } ||
                card.tags.any { it.lowercase().contains(q) } ||
                card.linguistics.nounAdj?.allForms()?.any { it.lowercase().contains(q) } == true ||
                card.linguistics.verb?.allForms()?.any { it.lowercase().contains(q) } == true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
        ) {
            if (inSelectionMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedIds = emptySet() }) {
                                Icon(Icons.Filled.Close, contentDescription = "Hủy chọn nhiều")
                            }
                            Text(
                                text = "Đã chọn ${selectedIds.size} thẻ",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { showMoveDialog = true },
                                modifier = Modifier.testTag("batch_move_cards_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.DriveFileMove,
                                    contentDescription = "Chuyển sang bộ thẻ khác"
                                )
                            }
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("batch_delete_cards_button")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Xóa các thẻ đã chọn")
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm từ gốc, nghĩa, dạng biến đổi (VD: kaupassa)...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cards_search_input")
                )

                // Status & Deck filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardStatusFilter.entries.forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                // Deck, CEFR, POS filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedDeckId == null,
                        onClick = { selectedDeckId = null },
                        label = { Text("Mọi bộ thẻ") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    decks.forEach { deck ->
                        FilterChip(
                            selected = selectedDeckId == deck.id,
                            onClick = { selectedDeckId = if (selectedDeckId == deck.id) null else deck.id },
                            label = { Text(deck.name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    CefrLevel.entries.forEach { level ->
                        FilterChip(
                            selected = selectedCefr == level,
                            onClick = { selectedCefr = if (selectedCefr == level) null else level },
                            label = { Text(level.code) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    listOf(PartOfSpeech.NOUN, PartOfSpeech.VERB, PartOfSpeech.ADJECTIVE, PartOfSpeech.ADVERB).forEach { pos ->
                        FilterChip(
                            selected = selectedPos == pos,
                            onClick = { selectedPos = if (selectedPos == pos) null else pos },
                            label = { Text(pos.labelVi) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    text = "Hiển thị ${filteredCards.size} / ${cards.size} thẻ · Nhấn giữ thẻ để chọn nhiều",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (cards.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Kho thẻ đang trống",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Thêm thẻ tiếng Phần đầu tiên để tra cứu biến cách, lọc theo cấp độ và ôn tập hằng ngày.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onNavigateToAdd,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cards_empty_add_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Thêm thẻ mới")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredCards, key = { it.id }) { card ->
                        val isSelected = card.id in selectedIds
                        CardBrowserRow(
                            card = card,
                            deckName = deckNames[card.deckId].orEmpty(),
                            inSelectionMode = inSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (inSelectionMode) {
                                    selectedIds = if (isSelected) selectedIds - card.id else selectedIds + card.id
                                } else {
                                    inspectingCardId = card.id
                                }
                            },
                            onLongClick = {
                                selectedIds = if (isSelected) selectedIds - card.id else selectedIds + card.id
                            },
                            onSpeak = { onSpeakText(card.lemma) }
                        )
                    }
                }
            }
        }
    }

    val inspectingCard = remember(inspectingCardId, cards) {
        cards.firstOrNull { it.id == inspectingCardId }
    }
    if (inspectingCard != null) {
        CardInspectorBottomSheet(
            card = inspectingCard,
            deckName = deckNames[inspectingCard.deckId].orEmpty(),
            onDismiss = { inspectingCardId = null },
            onSpeakText = onSpeakText,
            onEdit = {
                inspectingCardId = null
                onEditCard(inspectingCard)
            },
            onToggleSuspend = { onToggleSuspend(inspectingCard) },
            onDelete = {
                inspectingCardId = null
                onDeleteCards(listOf(inspectingCard.id))
            }
        )
    }

    if (showMoveDialog) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Chuyển ${selectedIds.size} thẻ tới bộ nào?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    decks.forEach { deck ->
                        OutlinedButton(
                            onClick = {
                                onMoveCards(selectedIds.toList(), deck.id)
                                selectedIds = emptySet()
                                showMoveDialog = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(deck.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Xóa ${selectedIds.size} thẻ đã chọn?") },
            text = { Text("Hành động này sẽ xóa cả lịch sử ôn của các thẻ này.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCards(selectedIds.toList())
                        selectedIds = emptySet()
                        showDeleteConfirm = false
                    }
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Hủy") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardBrowserRow(
    card: VocabCard,
    deckName: String,
    inSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSpeak: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("card_row_${card.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (inSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                    contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = card.lemma,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusPill(
                        text = card.cefrLevel.code,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (card.isLeech) {
                        StatusPill(
                            text = "Hay quên",
                            containerColor = suomiColors.leechBadgeBg,
                            contentColor = suomiColors.leechBadgeFg
                        )
                    }
                    if (card.isSuspended) {
                        StatusPill(
                            text = "Đang ẩn",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = card.meanings.joinToString("; ").ifBlank { "(Chưa có nghĩa)" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
                Text(
                    text = "$deckName · ${card.partOfSpeech.labelVi} · ${card.fsrsState.labelVi}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onSpeak) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Nghe phát âm ${card.lemma}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardInspectorBottomSheet(
    card: VocabCard,
    deckName: String,
    onDismiss: () -> Unit,
    onSpeakText: (String) -> Unit,
    onEdit: () -> Unit,
    onToggleSuspend: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deckName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = card.lemma,
                        fontFamily = HeadwordSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { onSpeakText(card.lemma) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Nghe từ ${card.lemma}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // FSRS metadata bar
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "FSRS: ${card.fsrsState.labelVi} · Ôn ${card.reps} lần · Quên ${card.lapses} lần",
                        style = MaterialTheme.typography.labelLarge
                    )
                    val nextDueText = if (card.fsrsState == FsrsState.NEW) {
                        "Chưa học"
                    } else {
                        dateFormat.format(Date(card.dueAt))
                    }
                    Text(
                        text = "Lịch ôn kế: $nextDueText · Độ ổn định: ${String.format(Locale.US, "%.1f", card.stability)} · Độ khó: ${String.format(Locale.US, "%.1f", card.difficulty)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            CardLinguisticsBody(card = card, onSpeakText = onSpeakText)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sheet_edit_card_button")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sửa")
                }
                OutlinedButton(
                    onClick = onToggleSuspend,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sheet_suspend_card_button")
                ) {
                    Icon(
                        imageVector = if (card.isSuspended) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (card.isSuspended) "Mở lại" else "Tạm ẩn")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("sheet_delete_card_button")
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Xóa thẻ",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
