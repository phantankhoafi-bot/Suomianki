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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.CloudSyncStatus
import com.example.data.cloud.CloudSyncUiState
import com.example.data.cloud.SignedInUser
import com.example.data.local.DeckEntity
import com.example.data.preferences.AppSettings
import com.example.data.repository.DeckSummary
import com.example.data.repository.StudyOverview
import com.example.domain.model.StudyMode
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSuomiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudyScreen(
    overview: StudyOverview,
    settings: AppSettings,
    selectedStudyMode: StudyMode,
    isOnline: Boolean,
    signedInUser: SignedInUser?,
    cloudSyncState: CloudSyncUiState,
    showWeeklyBackupReminder: Boolean,
    onSelectStudyMode: (StudyMode) -> Unit,
    onStartDeckReview: (DeckEntity) -> Unit,
    onStartLeechReview: () -> Unit,
    onCreateDeck: (name: String, description: String, newLimit: Int, reviewLimit: Int) -> Unit,
    onUpdateDeck: (DeckEntity) -> Unit,
    onDeleteDeck: (DeckEntity) -> Unit,
    onNavigateToAdd: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onDismissBackupReminder: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingDeck by remember { mutableStateOf<DeckEntity?>(null) }
    var deletingDeck by remember { mutableStateOf<DeckEntity?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                StudyProgressHeroCard(
                    overview = overview,
                    dailyGoal = settings.dailyGoalReviews
                )
            }

            item {
                StudyCloudSyncStrip(
                    signedInUser = signedInUser,
                    syncState = cloudSyncState,
                    isOnline = isOnline,
                    onSyncNow = onSyncNow,
                    onOpenAccountSettings = onOpenAccountSettings
                )
            }

            if (!isOnline) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("study_offline_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.CloudOff,
                                contentDescription = "Ngoại tuyến",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Đang ngoại tuyến — bạn vẫn ôn thẻ bình thường. Từ mới thêm và lượt ôn sẽ tự đồng bộ khi có mạng.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (showWeeklyBackupReminder) {
                item {
                    WeeklyBackupReminderBanner(
                        onBackupNow = onNavigateToBackup,
                        onDismiss = onDismissBackupReminder
                    )
                }
            }

            if (overview.decks.isNotEmpty()) {
                item {
                    StudyModeSelectorCard(
                        selectedMode = selectedStudyMode,
                        onSelectMode = onSelectStudyMode
                    )
                }
            }

            if (overview.totalLeechCards > 0) {
                item {
                    LeechPracticeBanner(
                        leechCount = overview.totalLeechCards,
                        onStartLeechReview = onStartLeechReview
                    )
                }
            }

            if (overview.decks.isEmpty()) {
                item {
                    EmptyStudyGuideCard(
                        onCreateDeck = { showCreateDialog = true },
                        onNavigateToAdd = onNavigateToAdd
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bộ thẻ của bạn (${overview.decks.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(
                            onClick = onNavigateToAdd,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("study_quick_add_word_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm từ")
                        }
                    }
                }

                items(overview.decks, key = { it.deck.id }) { summary ->
                    DeckSummaryCard(
                        summary = summary,
                        onStartReview = { onStartDeckReview(summary.deck) },
                        onEditDeck = { editingDeck = summary.deck },
                        onDeleteDeck = { deletingDeck = summary.deck },
                        onAddWord = onNavigateToAdd
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("create_deck_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Tạo bộ thẻ mới")
        }
    }

    if (showCreateDialog) {
        DeckEditorDialog(
            initialDeck = null,
            defaultNewLimit = settings.dailyNewLimit,
            defaultReviewLimit = settings.dailyReviewLimit,
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, newLimit, reviewLimit ->
                onCreateDeck(name, desc, newLimit, reviewLimit)
                showCreateDialog = false
            }
        )
    }

    editingDeck?.let { deck ->
        DeckEditorDialog(
            initialDeck = deck,
            defaultNewLimit = deck.newLimitPerDay,
            defaultReviewLimit = deck.reviewLimitPerDay,
            onDismiss = { editingDeck = null },
            onSave = { name, desc, newLimit, reviewLimit ->
                onUpdateDeck(
                    deck.copy(
                        name = name,
                        description = desc,
                        newLimitPerDay = newLimit,
                        reviewLimitPerDay = reviewLimit
                    )
                )
                editingDeck = null
            }
        )
    }

    deletingDeck?.let { deck ->
        AlertDialog(
            onDismissRequest = { deletingDeck = null },
            title = { Text("Xóa bộ thẻ \"${deck.name}\"?") },
            text = {
                Text("Toàn bộ thẻ và lịch sử ôn tập trong bộ thẻ này sẽ bị xóa vĩnh viễn.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDeck(deck)
                        deletingDeck = null
                    },
                    modifier = Modifier.testTag("confirm_delete_deck_button")
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDeck = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun StudyProgressHeroCard(
    overview: StudyOverview,
    dailyGoal: Int
) {
    val suomiColors = LocalSuomiColors.current
    val progress = (overview.reviewsToday.toFloat() / dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.84f)
        )
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SuomiKortti",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Luyện từ vựng tiếng Phần Lan theo FSRS",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = "Chuỗi ngày học",
                            tint = suomiColors.streakAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${overview.streakDays} ngày",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mục tiêu hôm nay",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Text(
                        text = "${overview.reviewsToday} / $dailyGoal lượt ôn",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.onPrimary,
                    trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyModeSelectorCard(
    selectedMode: StudyMode,
    onSelectMode: (StudyMode) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("study_mode_selector_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Chế độ ôn tập",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StudyMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.labelVi) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("study_mode_chip_${mode.code.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyBackupReminderBanner(
    onBackupNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_backup_reminder_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Backup,
                    contentDescription = "Nhắc sao lưu hằng tuần",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Nhắc sao lưu hằng tuần",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Xuất file JSON để bảo vệ toàn bộ thẻ và lịch sử ôn FSRS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            TextButton(
                onClick = onBackupNow,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("backup_reminder_go_button")
            ) {
                Text("Sao lưu")
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Ẩn nhắc sao lưu",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun LeechPracticeBanner(
    leechCount: Int,
    onStartLeechReview: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = suomiColors.leechBadgeBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = "Từ hay quên",
                    tint = suomiColors.leechBadgeFg
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "$leechCount từ hay quên (quên ≥ 3 lần)",
                        style = MaterialTheme.typography.titleSmall,
                        color = suomiColors.leechBadgeFg
                    )
                    Text(
                        text = "Ôn tập riêng để củng cố và thêm mẹo nhớ mới",
                        style = MaterialTheme.typography.bodySmall,
                        color = suomiColors.leechBadgeFg.copy(alpha = 0.85f)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onStartLeechReview,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("start_leech_practice_button")
            ) {
                Text("Luyện ngay")
            }
        }
    }
}

@Composable
private fun DeckSummaryCard(
    summary: DeckSummary,
    onStartReview: () -> Unit,
    onEditDeck: () -> Unit,
    onDeleteDeck: () -> Unit,
    onAddWord: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deck_card_${summary.deck.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.deck.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary.deck.description.isNotBlank()) {
                        Text(
                            text = summary.deck.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tổng ${summary.totalCards} thẻ" +
                            if (summary.leechCount > 0) " · ${summary.leechCount} hay quên" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("deck_menu_${summary.deck.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Tùy chọn bộ thẻ ${summary.deck.name}"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Đổi tên & giới hạn") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEditDeck()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Xóa bộ thẻ") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDeleteDeck()
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = "Mới: ${summary.newAvailable}",
                    containerColor = suomiColors.newBadgeBg,
                    contentColor = suomiColors.newBadgeFg
                )
                StatusPill(
                    text = "Đang học: ${summary.learningDue}",
                    containerColor = suomiColors.learningBadgeBg,
                    contentColor = suomiColors.learningBadgeFg
                )
                StatusPill(
                    text = "Cần ôn: ${summary.reviewDue}",
                    containerColor = suomiColors.reviewBadgeBg,
                    contentColor = suomiColors.reviewBadgeFg
                )
            }

            if (summary.totalCards == 0) {
                OutlinedButton(
                    onClick = onAddWord,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("deck_add_first_card_${summary.deck.id}")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Thêm thẻ đầu tiên vào bộ này")
                }
            } else if (summary.totalDue > 0) {
                Button(
                    onClick = onStartReview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("start_review_deck_${summary.deck.id}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Học ngay (${summary.totalDue} thẻ)")
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Đã hoàn thành mục tiêu hôm nay cho bộ này!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStudyGuideCard(
    onCreateDeck: () -> Unit,
    onNavigateToAdd: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_nordic_study_1798794783301)
    } else null

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = R.drawable.img_nordic_study_1798794783301,
                contentDescription = "Minh họa học tiếng Phần Lan bên hồ Bắc Âu",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Chưa có bộ thẻ nào",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Bước 1: Tạo bộ thẻ đầu tiên (ví dụ: Giao tiếp A1, Động từ thường gặp).\nBước 2: Sang mục Thêm để tạo thẻ tiếng Phần kèm biến cách, ví dụ và bắt đầu ôn theo FSRS.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onCreateDeck,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("empty_create_deck_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tạo bộ thẻ đầu tiên")
                }
                OutlinedButton(
                    onClick = onNavigateToAdd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("empty_go_add_button")
                ) {
                    Icon(Icons.Outlined.AutoStories, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đi tới màn hình Thêm từ")
                }
            }
        }
    }
}

@Composable
fun DeckEditorDialog(
    initialDeck: DeckEntity?,
    defaultNewLimit: Int,
    defaultReviewLimit: Int,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, newLimit: Int, reviewLimit: Int) -> Unit
) {
    var name by remember { mutableStateOf(initialDeck?.name.orEmpty()) }
    var description by remember { mutableStateOf(initialDeck?.description.orEmpty()) }
    var newLimitText by remember { mutableStateOf(defaultNewLimit.toString()) }
    var reviewLimitText by remember { mutableStateOf(defaultReviewLimit.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialDeck == null) "Tạo bộ thẻ mới" else "Sửa bộ thẻ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên bộ thẻ *") },
                    placeholder = { Text("VD: Tiếng Phần A1 — Đời sống") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deck_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Mô tả ngắn") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newLimitText,
                        onValueChange = { newLimitText = it.filter(Char::isDigit) },
                        label = { Text("Thẻ mới/ngày") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = reviewLimitText,
                        onValueChange = { reviewLimitText = it.filter(Char::isDigit) },
                        label = { Text("Thẻ ôn/ngày") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newLim = newLimitText.toIntOrNull() ?: defaultNewLimit
                    val revLim = reviewLimitText.toIntOrNull() ?: defaultReviewLimit
                    onSave(name.trim(), description.trim(), newLim.coerceIn(1, 200), revLim.coerceIn(5, 1000))
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_deck_button")
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
fun OnboardingDialog(
    onDismiss: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_nordic_study_1798794783301)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    model = R.drawable.img_nordic_study_1798794783301,
                    contentDescription = "Hướng dẫn bắt đầu SuomiKortti",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.medium)
                )
                Text(
                    text = "Chào mừng đến với SuomiKortti",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GuideStepItem(
                    step = "1",
                    title = "Tạo bộ thẻ & thêm từ tiếng Phần",
                    body = "Lưu dạng gốc, biến cách danh/tính từ, chia động từ, ví dụ, văn nói — văn viết và mẹo nhớ."
                )
                GuideStepItem(
                    step = "2",
                    title = "Ôn thông minh theo thuật toán FSRS",
                    body = "4 mức Quên / Khó / Nhớ / Dễ tự động tính lịch ôn tối ưu, có hoàn tác, sửa thẻ và phát âm fi-FI."
                )
                GuideStepItem(
                    step = "3",
                    title = "Luyện riêng từ hay quên",
                    body = "Thẻ quên từ 3 lần trở lên được gắn nhãn \"Hay quên\" để bạn tập trung ôn sâu hơn."
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_start_button")
            ) {
                Text("Bắt đầu học ngay")
            }
        }
    )
}

@Composable
private fun GuideStepItem(step: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StudyCloudSyncStrip(
    signedInUser: SignedInUser?,
    syncState: CloudSyncUiState,
    isOnline: Boolean,
    onSyncNow: () -> Unit,
    onOpenAccountSettings: () -> Unit
) {
    val suomiColors = LocalSuomiColors.current
    val timeText = remember(syncState.lastSyncedAtMs) {
        if (syncState.lastSyncedAtMs <= 0L) ""
        else SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(syncState.lastSyncedAtMs))
    }

    if (signedInUser == null) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("study_google_signin_prompt")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Filled.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chế độ ngoại tuyến cục bộ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Đăng nhập Google để đồng bộ dữ liệu lên mây",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = onOpenAccountSettings,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("study_connect_google_button")
                ) {
                    Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đăng nhập")
                }
            }
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("study_cloud_sync_strip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (syncState.status) {
                    CloudSyncStatus.SYNCING -> CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    CloudSyncStatus.OFFLINE_LOCAL -> Icon(
                        Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = suomiColors.learningBadgeFg
                    )
                    CloudSyncStatus.ERROR -> Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    else -> Icon(
                        Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = suomiColors.reviewBadgeFg
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = signedInUser.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val statusLine = when (syncState.status) {
                        CloudSyncStatus.SYNCING -> "Đang đồng bộ đám mây..."
                        CloudSyncStatus.OFFLINE_LOCAL -> "Ngoại tuyến · tự đồng bộ khi có mạng"
                        CloudSyncStatus.ERROR -> syncState.errorMessage ?: "Chưa đồng bộ được"
                        else -> if (timeText.isNotEmpty()) "Đã đồng bộ đám mây · $timeText" else "Sẵn sàng đồng bộ Google"
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncState.status == CloudSyncStatus.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                TextButton(
                    onClick = onSyncNow,
                    enabled = isOnline && syncState.status != CloudSyncStatus.SYNCING,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("study_sync_now_button")
                ) {
                    Text("Đồng bộ")
                }
            }
        }
    }
}

