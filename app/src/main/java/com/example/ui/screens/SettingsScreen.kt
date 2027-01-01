package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.GeminiModelConfig
import com.example.data.backup.BackupExportManager
import com.example.data.backup.RestoreMode
import com.example.data.cloud.CloudSyncStatus
import com.example.data.cloud.CloudSyncUiState
import com.example.data.cloud.SignedInUser
import com.example.data.cloud.getAppSigningSha1
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.preferences.AppSettings
import com.example.domain.model.ThemePreference
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSuomiColors
import com.example.util.TtsStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: AppSettings,
    ttsStatus: TtsStatus,
    totalCardsCount: Int,
    isBackupBusy: Boolean,
    isOnline: Boolean,
    signedInUser: SignedInUser?,
    cloudSyncState: CloudSyncUiState,
    onGoogleAuthSuccess: () -> Unit,
    onGoogleAuthError: (String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onSaveDailyLimits: (newLimit: Int, reviewLimit: Int, goalReviews: Int) -> Unit,
    onSetTtsRate: (Float) -> Unit,
    onSpeakSample: (String) -> Unit,
    onSetGeminiModel: (String) -> Unit,
    onSetCustomGeminiApiKey: (String) -> Unit,
    onExportJsonBackup: (ContentResolver, Uri) -> Unit,
    onRestoreJsonBackup: (ContentResolver, Uri, RestoreMode) -> Unit,
    onExportAnkiTsv: (ContentResolver, Uri) -> Unit,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val suomiColors = LocalSuomiColors.current
    val sampleSentence = stringResource(R.string.tts_sample_sentence)

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportJsonBackup(context.contentResolver, uri)
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    val exportTsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/tab-separated-values")
    ) { uri ->
        if (uri != null) {
            onExportAnkiTsv(context.contentResolver, uri)
        }
    }

    var newLimitText by remember { mutableStateOf(settings.dailyNewLimit.toString()) }
    var reviewLimitText by remember { mutableStateOf(settings.dailyReviewLimit.toString()) }
    var goalText by remember { mutableStateOf(settings.dailyGoalReviews.toString()) }
    var apiKeyInput by remember { mutableStateOf(settings.customGeminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    LaunchedEffect(settings.dailyNewLimit, settings.dailyReviewLimit, settings.dailyGoalReviews) {
        newLimitText = settings.dailyNewLimit.toString()
        reviewLimitText = settings.dailyReviewLimit.toString()
        goalText = settings.dailyGoalReviews.toString()
    }

    LaunchedEffect(settings.customGeminiApiKey) {
        apiKeyInput = settings.customGeminiApiKey
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Cài đặt",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Google Account & Cloud Sync card
            item {
                GoogleAccountSyncCard(
                    signedInUser = signedInUser,
                    syncState = cloudSyncState,
                    isOnline = isOnline,
                    onAuthSuccess = onGoogleAuthSuccess,
                    onAuthError = onGoogleAuthError,
                    onSyncNow = onSyncNow,
                    onSignOut = onSignOut
                )
            }

            // Gemini AI configuration card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Từ điển Gemini AI", style = MaterialTheme.typography.titleMedium)
                        }

                        Text(
                            text = "Chọn model Gemini:",
                            style = MaterialTheme.typography.labelLarge
                        )

                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GeminiModelConfig.SUPPORTED_MODELS.forEach { model ->
                                FilterChip(
                                    selected = settings.geminiModel == model,
                                    onClick = { onSetGeminiModel(model) },
                                    label = {
                                        Text(
                                            text = if (model == GeminiModelConfig.DEFAULT_MODEL) {
                                                "$model (Mặc định)"
                                            } else {
                                                model
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("gemini_model_chip_$model")
                                )
                            }
                        }

                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (settings.customGeminiApiKey.isBlank()) {
                                    "Đang dùng Firebase AI Logic tích hợp sẵn (không cần API key)."
                                } else {
                                    "Đang dùng API key Gemini riêng bạn đã dán bên dưới."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("API key Gemini riêng (tùy chọn)") },
                            placeholder = { Text("Để trống để dùng Firebase AI Logic mặc định") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showApiKey) "Ẩn API key" else "Hiện API key"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_custom_api_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onSetCustomGeminiApiKey(apiKeyInput) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_save_api_key_button")
                            ) {
                                Text("Lưu API key")
                            }
                            if (settings.customGeminiApiKey.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        apiKeyInput = ""
                                        onSetCustomGeminiApiKey("")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_clear_api_key_button")
                                ) {
                                    Text("Xóa key riêng")
                                }
                            }
                        }
                    }
                }
            }

            // Theme card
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
                            Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Giao diện sáng / tối", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemePreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = settings.themePreference == pref,
                                    onClick = { onSetTheme(pref) },
                                    label = { Text(pref.labelVi) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("theme_chip_${pref.code}")
                                )
                            }
                        }
                    }
                }
            }

            // Daily limits card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Giới hạn & mục tiêu hằng ngày", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = newLimitText,
                                onValueChange = { newLimitText = it.filter(Char::isDigit) },
                                label = { Text("Thẻ mới/ngày") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_new_limit_input")
                            )
                            OutlinedTextField(
                                value = reviewLimitText,
                                onValueChange = { reviewLimitText = it.filter(Char::isDigit) },
                                label = { Text("Thẻ ôn/ngày") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_review_limit_input")
                            )
                        }
                        OutlinedTextField(
                            value = goalText,
                            onValueChange = { goalText = it.filter(Char::isDigit) },
                            label = { Text("Mục tiêu lượt ôn mỗi ngày") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_daily_goal_input")
                        )
                        Button(
                            onClick = {
                                val newLim = newLimitText.toIntOrNull() ?: settings.dailyNewLimit
                                val revLim = reviewLimitText.toIntOrNull() ?: settings.dailyReviewLimit
                                val goal = goalText.toIntOrNull() ?: settings.dailyGoalReviews
                                onSaveDailyLimits(newLim, revLim, goal)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_save_limits_button")
                        ) {
                            Text("Lưu giới hạn học")
                        }
                    }
                }
            }

            // Finnish TTS card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Phát âm tiếng Phần (fi-FI)", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = String.format(Locale.US, "%.2fx", settings.ttsSpeechRate),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Slider(
                            value = settings.ttsSpeechRate,
                            onValueChange = { onSetTtsRate(it) },
                            valueRange = 0.5f..1.5f,
                            steps = 9,
                            modifier = Modifier.testTag("settings_tts_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Chậm (0.5x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Chuẩn (1.0x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Nhanh (1.5x)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        if (!ttsStatus.warningMessage.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = suomiColors.learningBadgeBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ttsStatus.warningMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = suomiColors.learningBadgeFg,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onSpeakSample(sampleSentence) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_tts_test_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Nghe thử: \"Hyvää päivää!\"")
                        }
                    }
                }
            }

            // Backup & Export card
            item {
                val backupDue = BackupExportManager.isWeeklyBackupDue(
                    lastBackupAt = settings.lastBackupAt,
                    totalCards = totalCardsCount
                )
                val dateStamp = remember {
                    SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                }
                val lastBackupLabel = remember(settings.lastBackupAt) {
                    if (settings.lastBackupAt <= 0L) {
                        "Chưa sao lưu lần nào"
                    } else {
                        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                        "Sao lưu gần nhất: ${fmt.format(Date(settings.lastBackupAt))}"
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_backup_card")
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
                                Icon(Icons.Outlined.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sao lưu & xuất dữ liệu", style = MaterialTheme.typography.titleMedium)
                            }
                            if (backupDue) {
                                StatusPill(
                                    text = "Nên sao lưu",
                                    containerColor = suomiColors.learningBadgeBg,
                                    contentColor = suomiColors.learningBadgeFg
                                )
                            }
                        }

                        Text(
                            text = "$lastBackupLabel · Tự động nhắc sao lưu mỗi 7 ngày.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isBackupBusy) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Text("Đang xử lý file dữ liệu...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Button(
                            onClick = { exportJsonLauncher.launch("suomikortti_backup_$dateStamp.json") },
                            enabled = !isBackupBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_export_json_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Xuất sao lưu JSON (toàn bộ thẻ + lịch sử ôn)")
                        }

                        FilledTonalButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            enabled = !isBackupBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_import_json_button")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Khôi phục từ file sao lưu JSON")
                        }

                        OutlinedButton(
                            onClick = { exportTsvLauncher.launch("suomikortti_anki_$dateStamp.tsv") },
                            enabled = !isBackupBusy && totalCardsCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_export_anki_tsv_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Xuất file TSV cho Anki / AnkiDroid")
                        }
                    }
                }
            }

            // Onboarding guide button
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
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hướng dẫn sử dụng", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = onOpenGuide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_open_guide_button")
                        ) {
                            Text("Xem lại hướng dẫn nhanh")
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Chọn cách khôi phục dữ liệu") },
            text = {
                Text(
                    "• Gộp dữ liệu: giữ nguyên các bộ thẻ hiện có và chỉ thêm thẻ/lịch sử chưa trùng.\n" +
                        "• Thay thế toàn bộ: xóa dữ liệu hiện tại và khôi phục chính xác 100% theo file sao lưu."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreJsonBackup(context.contentResolver, uri, RestoreMode.MERGE)
                        pendingRestoreUri = null
                    },
                    modifier = Modifier.testTag("restore_merge_button")
                ) {
                    Text("Gộp dữ liệu")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { pendingRestoreUri = null }) {
                        Text("Hủy")
                    }
                    OutlinedButton(
                        onClick = {
                            onRestoreJsonBackup(context.contentResolver, uri, RestoreMode.REPLACE_ALL)
                            pendingRestoreUri = null
                        },
                        modifier = Modifier.testTag("restore_replace_button")
                    ) {
                        Text("Thay thế hết")
                    }
                }
            }
        )
    }
}

@Composable
private fun GoogleAccountSyncCard(
    signedInUser: SignedInUser?,
    syncState: CloudSyncUiState,
    isOnline: Boolean,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val suomiColors = LocalSuomiColors.current

    var isSigningIn by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var localAuthError by remember { mutableStateOf<String?>(null) }
    var showSha1Helper by remember { mutableStateOf(false) }
    val apkSha1 = remember(context) { getAppSigningSha1(context) }

    val lastSyncLabel = remember(syncState.lastSyncedAtMs) {
        if (syncState.lastSyncedAtMs <= 0L) {
            "Chưa đồng bộ lần nào"
        } else {
            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            "Đồng bộ gần nhất: ${fmt.format(Date(syncState.lastSyncedAtMs))}"
        }
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_google_account_card")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (signedInUser != null) Icons.Filled.CloudDone else Icons.Filled.CloudSync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tài khoản Google & Đồng bộ", style = MaterialTheme.typography.titleMedium)
                }

                val pillText = when {
                    signedInUser == null -> "Ngoại tuyến"
                    syncState.status == CloudSyncStatus.SYNCING -> "Đang đồng bộ"
                    !isOnline || syncState.status == CloudSyncStatus.OFFLINE_LOCAL -> "Chờ mạng"
                    syncState.status == CloudSyncStatus.ERROR -> "Lỗi đồng bộ"
                    else -> "Đã đồng bộ"
                }
                val (pillBg, pillFg) = when {
                    signedInUser == null || !isOnline || syncState.status == CloudSyncStatus.OFFLINE_LOCAL ->
                        suomiColors.learningBadgeBg to suomiColors.learningBadgeFg
                    syncState.status == CloudSyncStatus.ERROR ->
                        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    else ->
                        suomiColors.reviewBadgeBg to suomiColors.reviewBadgeFg
                }
                StatusPill(text = pillText, containerColor = pillBg, contentColor = pillFg)
            }

            if (signedInUser == null) {
                Text(
                    text = "Bạn đang dùng ở chế độ ngoại tuyến cục bộ. Đăng nhập Google để tự động lưu bộ thẻ, lịch sử ôn FSRS và đồng bộ qua nhiều thiết bị (vẫn học mượt khi không có mạng).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                localAuthError?.let { err ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        localAuthError = null
                        isSigningIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isSigningIn = false
                                localAuthError = null
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                localAuthError = msg
                                showSha1Helper = true
                                onAuthError(msg)
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isSigningIn = false
                            }
                        )
                    },
                    enabled = !isSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang đăng nhập Google...")
                    } else {
                        Icon(Icons.Filled.Login, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đăng nhập bằng Google để đồng bộ")
                    }
                }

                if (!apkSha1.isNullOrBlank()) {
                    TextButton(
                        onClick = { showSha1Helper = !showSha1Helper },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            if (showSha1Helper) "Ẩn mã SHA-1 bản cài" else "Chọn tài khoản không vào được? Xem mã SHA-1"
                        )
                    }

                    if (showSha1Helper) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Mã SHA-1 của bản APK này (dán vào Firebase Console → Project Settings → Add fingerprint):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = apkSha1,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("SuomiKortti SHA-1", apkSha1))
                                        onAuthError("Đã sao chép mã SHA-1! Dán vào Firebase Console → Add fingerprint.")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("copy_apk_sha1_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sao chép mã SHA-1")
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!signedInUser.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = signedInUser.photoUrl,
                            contentDescription = "Ảnh đại diện Google",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = signedInUser.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (signedInUser.email.isNotBlank()) {
                            Text(
                                text = signedInUser.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = lastSyncLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isOnline) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Đang ngoại tuyến — mọi thẻ và lượt ôn vẫn lưu an toàn trên máy và sẽ tự đồng bộ khi có mạng.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                syncState.errorMessage?.let { err ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSyncNow,
                        enabled = isOnline && syncState.status != CloudSyncStatus.SYNCING,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_sync_now_button")
                    ) {
                        if (syncState.status == CloudSyncStatus.SYNCING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Đang đồng bộ...")
                        } else {
                            Icon(Icons.Filled.CloudSync, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Đồng bộ ngay")
                        }
                    }

                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đăng xuất")
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Đăng xuất tài khoản Google?") },
            text = {
                Text("Dữ liệu học ngoại tuyến trên máy vẫn được giữ nguyên. Bạn sẽ dừng đồng bộ đám mây cho đến khi đăng nhập lại.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Đăng xuất")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

