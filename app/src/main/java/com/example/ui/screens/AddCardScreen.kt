package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.domain.model.CardLinguistics
import com.example.domain.model.CefrLevel
import com.example.domain.model.CompoundPart
import com.example.domain.model.DuplicateAction
import com.example.domain.model.ExampleSentence
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.PartOfSpeech
import com.example.domain.model.RektioItem
import com.example.domain.model.VerbConjugation
import com.example.ui.DuplicatePromptState
import com.example.ui.components.CardLinguisticsBody
import com.example.ui.components.ExpandableSection
import com.example.ui.theme.HeadwordSerifFamily

private data class CardFormState(
    val deckId: Long = 0L,
    val lemma: String = "",
    val inputForm: String = "",
    val inputFormExplanation: String = "",
    val meaningsText: String = "",
    val partOfSpeech: PartOfSpeech = PartOfSpeech.NOUN,
    val cefrLevel: CefrLevel = CefrLevel.A1,
    val sourceSentence: String = "",
    val tagsText: String = "",
    val needsCheck: Boolean = false,
    val nounAdj: NounAdjInflection = NounAdjInflection(),
    val verb: VerbConjugation = VerbConjugation(),
    val ex1Fi: String = "",
    val ex1Vi: String = "",
    val ex2Fi: String = "",
    val ex2Vi: String = "",
    val ex3Fi: String = "",
    val ex3Vi: String = "",
    val rektioText: String = "",
    val compoundText: String = "",
    val collocationsText: String = "",
    val kirjakieliVsPuhekieli: String = "",
    val memoryTip: String = ""
) {
    val canSave: Boolean
        get() = deckId != 0L && lemma.isNotBlank() && meaningsText.isNotBlank()

    fun toVocabCard(editingCard: VocabCard?): VocabCard {
        val meanings = meaningsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val tags = tagsText.split(",", ";").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }

        val examples = buildList {
            if (ex1Fi.isNotBlank()) add(ExampleSentence(ex1Fi.trim(), ex1Vi.trim(), "Dễ"))
            if (ex2Fi.isNotBlank()) add(ExampleSentence(ex2Fi.trim(), ex2Vi.trim(), "Trung bình"))
            if (ex3Fi.isNotBlank()) add(ExampleSentence(ex3Fi.trim(), ex3Vi.trim(), "Khó"))
        }

        val rektio = rektioText.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split("|").map { it.trim() }
            RektioItem(
                pattern = parts.getOrNull(0).orEmpty(),
                explanation = parts.getOrNull(1).orEmpty(),
                example = parts.getOrNull(2).orEmpty()
            )
        }

        val compounds = compoundText.split(",", "+").map { it.trim() }.filter { it.isNotEmpty() }.map { token ->
            val parts = token.split("=").map { it.trim() }
            CompoundPart(
                part = parts.getOrNull(0).orEmpty(),
                meaning = parts.getOrNull(1).orEmpty()
            )
        }

        val collocations = collocationsText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val linguistics = CardLinguistics(
            nounAdj = nounAdj.takeIf { it.hasContent() },
            verb = verb.takeIf { it.hasContent() },
            rektio = rektio,
            compoundParts = compounds,
            examples = examples,
            collocations = collocations,
            kirjakieliVsPuhekieli = kirjakieliVsPuhekieli.trim(),
            memoryTip = memoryTip.trim()
        )

        return (editingCard ?: VocabCard(deckId = deckId, lemma = lemma.trim())).copy(
            deckId = deckId,
            lemma = lemma.trim(),
            inputForm = inputForm.trim(),
            inputFormExplanation = inputFormExplanation.trim(),
            meanings = meanings,
            partOfSpeech = partOfSpeech,
            cefrLevel = cefrLevel,
            sourceSentence = sourceSentence.trim(),
            tags = tags,
            linguistics = linguistics,
            needsCheck = needsCheck
        )
    }

    companion object {
        fun from(card: VocabCard?, defaultDeckId: Long): CardFormState {
            if (card == null) return CardFormState(deckId = defaultDeckId)
            val ex = card.linguistics.examples
            return CardFormState(
                deckId = card.deckId,
                lemma = card.lemma,
                inputForm = card.inputForm,
                inputFormExplanation = card.inputFormExplanation,
                meaningsText = card.meanings.joinToString("\n"),
                partOfSpeech = card.partOfSpeech,
                cefrLevel = card.cefrLevel,
                sourceSentence = card.sourceSentence,
                tagsText = card.tags.joinToString(", "),
                needsCheck = card.needsCheck,
                nounAdj = card.linguistics.nounAdj ?: NounAdjInflection(),
                verb = card.linguistics.verb ?: VerbConjugation(),
                ex1Fi = ex.getOrNull(0)?.finnish.orEmpty(),
                ex1Vi = ex.getOrNull(0)?.vietnamese.orEmpty(),
                ex2Fi = ex.getOrNull(1)?.finnish.orEmpty(),
                ex2Vi = ex.getOrNull(1)?.vietnamese.orEmpty(),
                ex3Fi = ex.getOrNull(2)?.finnish.orEmpty(),
                ex3Vi = ex.getOrNull(2)?.vietnamese.orEmpty(),
                rektioText = card.linguistics.rektio.joinToString("\n") { r ->
                    listOf(r.pattern, r.explanation, r.example).filter { it.isNotBlank() }.joinToString(" | ")
                },
                compoundText = card.linguistics.compoundParts.joinToString(", ") { cp ->
                    if (cp.meaning.isNotBlank()) "${cp.part}=${cp.meaning}" else cp.part
                },
                collocationsText = card.linguistics.collocations.joinToString("\n"),
                kirjakieliVsPuhekieli = card.linguistics.kirjakieliVsPuhekieli,
                memoryTip = card.linguistics.memoryTip
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEditorScreen(
    decks: List<DeckEntity>,
    editingCard: VocabCard?,
    isFullScreenModal: Boolean,
    onCloseModal: (() -> Unit)?,
    onCreateDeckQuick: (String) -> Unit,
    onSaveCard: (VocabCard, onSaved: () -> Unit) -> Unit,
    onSpeakText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isFullScreenModal && onCloseModal != null) {
        BackHandler { onCloseModal() }
    }

    var form by remember(editingCard?.id) {
        mutableStateOf(CardFormState.from(editingCard, decks.firstOrNull()?.id ?: 0L))
    }

    LaunchedEffect(decks) {
        if (form.deckId == 0L && decks.isNotEmpty()) {
            form = form.copy(deckId = decks.first().id)
        }
    }

    var showPreviewSheet by remember { mutableStateOf(false) }
    var showQuickDeckDialog by remember { mutableStateOf(false) }

    val handleSave: () -> Unit = {
        val draft = form.toVocabCard(editingCard)
        onSaveCard(draft) {
            if (editingCard == null) {
                form = CardFormState(
                    deckId = form.deckId,
                    partOfSpeech = form.partOfSpeech,
                    cefrLevel = form.cefrLevel
                )
            }
        }
    }

    if (isFullScreenModal) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("Chỉnh sửa thẻ") },
                    navigationIcon = {
                        IconButton(onClick = { onCloseModal?.invoke() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Đóng chỉnh sửa")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                CardEditorFormContent(
                    form = form,
                    onFormChange = { form = it },
                    decks = decks,
                    isEditing = editingCard != null,
                    isFullScreenModal = true,
                    onOpenQuickDeck = { showQuickDeckDialog = true },
                    onPreview = { showPreviewSheet = true },
                    onSave = handleSave
                )
            }
        }
    } else {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            CardEditorFormContent(
                form = form,
                onFormChange = { form = it },
                decks = decks,
                isEditing = editingCard != null,
                isFullScreenModal = false,
                onOpenQuickDeck = { showQuickDeckDialog = true },
                onPreview = { showPreviewSheet = true },
                onSave = handleSave
            )
        }
    }

    if (showPreviewSheet) {
        val draft = form.toVocabCard(editingCard)
        ModalBottomSheet(
            onDismissRequest = { showPreviewSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Xem trước thẻ",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = draft.lemma,
                    fontFamily = HeadwordSerifFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                CardLinguisticsBody(card = draft, onSpeakText = onSpeakText)
                Spacer(modifier = Modifier.height(24.dp))
            }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CardEditorFormContent(
    form: CardFormState,
    onFormChange: (CardFormState) -> Unit,
    decks: List<DeckEntity>,
    isEditing: Boolean,
    isFullScreenModal: Boolean,
    onOpenQuickDeck: () -> Unit,
    onPreview: () -> Unit,
    onSave: () -> Unit
) {
    var deckMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isFullScreenModal) {
            Text(
                text = "Thêm thẻ từ vựng mới",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Nhập dạng gốc, nghĩa tiếng Việt và các bảng ngữ pháp tiếng Phần Lan. Chạm \"Xem trước\" trước khi lưu.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (decks.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Cần tạo ít nhất 1 bộ thẻ trước khi lưu từ.",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(
                        onClick = onOpenQuickDeck,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_screen_create_deck_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tạo bộ thẻ ngay")
                    }
                }
            }
        } else {
            val currentDeckName = decks.firstOrNull { it.id == form.deckId }?.name ?: decks.first().name
            ExposedDropdownMenuBox(
                expanded = deckMenuExpanded,
                onExpandedChange = { deckMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = currentDeckName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Bộ thẻ") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deckMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("deck_selector_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = deckMenuExpanded,
                    onDismissRequest = { deckMenuExpanded = false }
                ) {
                    decks.forEach { deck ->
                        DropdownMenuItem(
                            text = { Text(deck.name) },
                            onClick = {
                                onFormChange(form.copy(deckId = deck.id))
                                deckMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        CoreFieldsCard(form = form, onFormChange = onFormChange)

        if (form.partOfSpeech == PartOfSpeech.VERB) {
            VerbFieldsSection(
                verb = form.verb,
                initiallyExpanded = isEditing,
                onVerbChange = { onFormChange(form.copy(verb = it)) }
            )
        } else {
            NounAdjFieldsSection(
                nounAdj = form.nounAdj,
                showComparison = form.partOfSpeech == PartOfSpeech.ADJECTIVE,
                initiallyExpanded = isEditing,
                onNounAdjChange = { onFormChange(form.copy(nounAdj = it)) }
            )
        }

        ExamplesFieldsSection(form = form, onFormChange = onFormChange)
        ExtraLinguisticsSection(form = form, onFormChange = onFormChange)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onPreview,
                enabled = form.lemma.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("card_preview_button")
            ) {
                Icon(Icons.Filled.Visibility, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Xem trước")
            }
            Button(
                onClick = onSave,
                enabled = form.canSave,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("card_save_button")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isEditing) "Cập nhật" else "Lưu thẻ")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoreFieldsCard(
    form: CardFormState,
    onFormChange: (CardFormState) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Thông tin chính",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                value = form.lemma,
                onValueChange = { onFormChange(form.copy(lemma = it)) },
                label = { Text("Dạng gốc tiếng Phần (Lemma) *") },
                placeholder = { Text("VD: kauppa, mennä, käsi, vesi") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_lemma_input")
            )

            OutlinedTextField(
                value = form.meaningsText,
                onValueChange = { onFormChange(form.copy(meaningsText = it)) },
                label = { Text("Nghĩa tiếng Việt (mỗi dòng 1 nghĩa, phổ biến trước) *") },
                placeholder = { Text("cửa hàng\nmua bán") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_meanings_input")
            )

            Text("Loại từ", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PartOfSpeech.entries.forEach { pos ->
                    FilterChip(
                        selected = form.partOfSpeech == pos,
                        onClick = { onFormChange(form.copy(partOfSpeech = pos)) },
                        label = { Text(pos.labelVi) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Text("Cấp độ CEFR", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CefrLevel.entries.forEach { level ->
                    FilterChip(
                        selected = form.cefrLevel == level,
                        onClick = { onFormChange(form.copy(cefrLevel = level)) },
                        label = { Text(level.code) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            OutlinedTextField(
                value = form.inputForm,
                onValueChange = { onFormChange(form.copy(inputForm = it)) },
                label = { Text("Dạng đã gặp / đã nhập (tùy chọn)") },
                placeholder = { Text("VD: kaupassa, menin, söisin, oon") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_input_form_field")
            )

            OutlinedTextField(
                value = form.inputFormExplanation,
                onValueChange = { onFormChange(form.copy(inputFormExplanation = it)) },
                label = { Text("Giải thích dạng đã nhập") },
                placeholder = { Text("VD: Inessiivi số ít của kauppa (trong cửa hàng)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = form.sourceSentence,
                onValueChange = { onFormChange(form.copy(sourceSentence = it)) },
                label = { Text("Câu gốc (nếu lấy từ đoạn văn)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = form.tagsText,
                onValueChange = { onFormChange(form.copy(tagsText = it)) },
                label = { Text("Thẻ tag (ngăn cách bằng dấu phẩy)") },
                placeholder = { Text("mua-sắm, YKI, văn-nói") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Đánh dấu cần kiểm tra lại (needsCheck)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = form.needsCheck,
                    onCheckedChange = { onFormChange(form.copy(needsCheck = it)) }
                )
            }
        }
    }
}

@Composable
private fun VerbFieldsSection(
    verb: VerbConjugation,
    initiallyExpanded: Boolean,
    onVerbChange: (VerbConjugation) -> Unit
) {
    ExpandableSection(
        title = "Chia động từ (Verbityyppi 1–6)",
        subtitle = "6 ngôi hiện tại, phủ định, imperfekti, perfekti, konditionaali...",
        initiallyExpanded = initiallyExpanded
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.verbType, { onVerbChange(verb.copy(verbType = it)) }, label = { Text("Verbityyppi") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.kptGradation, { onVerbChange(verb.copy(kptGradation = it)) }, label = { Text("K-P-T") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.presentMina, { onVerbChange(verb.copy(presentMina = it)) }, label = { Text("minä") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.presentSina, { onVerbChange(verb.copy(presentSina = it)) }, label = { Text("sinä") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.presentHan, { onVerbChange(verb.copy(presentHan = it)) }, label = { Text("hän") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.presentMe, { onVerbChange(verb.copy(presentMe = it)) }, label = { Text("me") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.presentTe, { onVerbChange(verb.copy(presentTe = it)) }, label = { Text("te") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.presentHe, { onVerbChange(verb.copy(presentHe = it)) }, label = { Text("he") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(verb.presentNegative, { onVerbChange(verb.copy(presentNegative = it)) }, label = { Text("Phủ định (en ...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.imperfekti, { onVerbChange(verb.copy(imperfekti = it)) }, label = { Text("Imperfekti") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.perfekti, { onVerbChange(verb.copy(perfekti = it)) }, label = { Text("Perfekti") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(verb.konditionaali, { onVerbChange(verb.copy(konditionaali = it)) }, label = { Text("Konditionaali") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(verb.imperatiivi, { onVerbChange(verb.copy(imperatiivi = it)) }, label = { Text("Imperatiivi") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(verb.passiivi, { onVerbChange(verb.copy(passiivi = it)) }, label = { Text("Passiivi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun NounAdjFieldsSection(
    nounAdj: NounAdjInflection,
    showComparison: Boolean,
    initiallyExpanded: Boolean,
    onNounAdjChange: (NounAdjInflection) -> Unit
) {
    ExpandableSection(
        title = "Biến cách danh từ / tính từ",
        subtitle = "Loại biến cách, K-P-T, số ít, số nhiều, so sánh hơn/nhất",
        initiallyExpanded = initiallyExpanded
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nounAdj.wordType, { onNounAdjChange(nounAdj.copy(wordType = it)) }, label = { Text("Loại biến cách") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(nounAdj.kptGradation, { onNounAdjChange(nounAdj.copy(kptGradation = it)) }, label = { Text("K-P-T") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nounAdj.sgGenetiivi, { onNounAdjChange(nounAdj.copy(sgGenetiivi = it)) }, label = { Text("Genetiivi (ít)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(nounAdj.sgPartitiivi, { onNounAdjChange(nounAdj.copy(sgPartitiivi = it)) }, label = { Text("Partitiivi (ít)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nounAdj.sgInessiivi, { onNounAdjChange(nounAdj.copy(sgInessiivi = it)) }, label = { Text("Inessiivi (ít)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(nounAdj.sgIllatiivi, { onNounAdjChange(nounAdj.copy(sgIllatiivi = it)) }, label = { Text("Illatiivi (ít)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nounAdj.plNominatiivi, { onNounAdjChange(nounAdj.copy(plNominatiivi = it)) }, label = { Text("Nominatiivi (nhiều)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(nounAdj.plGenetiivi, { onNounAdjChange(nounAdj.copy(plGenetiivi = it)) }, label = { Text("Genetiivi (nhiều)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nounAdj.plPartitiivi, { onNounAdjChange(nounAdj.copy(plPartitiivi = it)) }, label = { Text("Partitiivi (nhiều)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(nounAdj.plIllatiivi, { onNounAdjChange(nounAdj.copy(plIllatiivi = it)) }, label = { Text("Illatiivi (nhiều)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (showComparison) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(nounAdj.comparative, { onNounAdjChange(nounAdj.copy(comparative = it)) }, label = { Text("So sánh hơn") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(nounAdj.superlative, { onNounAdjChange(nounAdj.copy(superlative = it)) }, label = { Text("So sánh nhất") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExamplesFieldsSection(
    form: CardFormState,
    onFormChange: (CardFormState) -> Unit
) {
    ExpandableSection(
        title = "3 ví dụ từ dễ đến khó",
        initiallyExpanded = false
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ví dụ 1 (Dễ)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(form.ex1Fi, { onFormChange(form.copy(ex1Fi = it)) }, label = { Text("Câu tiếng Phần") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.ex1Vi, { onFormChange(form.copy(ex1Vi = it)) }, label = { Text("Dịch tiếng Việt") }, modifier = Modifier.fillMaxWidth())

            Text("Ví dụ 2 (Trung bình)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(form.ex2Fi, { onFormChange(form.copy(ex2Fi = it)) }, label = { Text("Câu tiếng Phần") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.ex2Vi, { onFormChange(form.copy(ex2Vi = it)) }, label = { Text("Dịch tiếng Việt") }, modifier = Modifier.fillMaxWidth())

            Text("Ví dụ 3 (Khó)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(form.ex3Fi, { onFormChange(form.copy(ex3Fi = it)) }, label = { Text("Câu tiếng Phần") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.ex3Vi, { onFormChange(form.copy(ex3Vi = it)) }, label = { Text("Dịch tiếng Việt") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ExtraLinguisticsSection(
    form: CardFormState,
    onFormChange: (CardFormState) -> Unit
) {
    ExpandableSection(
        title = "Rektio, từ ghép, cụm từ & mẹo nhớ",
        initiallyExpanded = false
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = form.rektioText,
                onValueChange = { onFormChange(form.copy(rektioText = it)) },
                label = { Text("Rektio (mỗi dòng: mẫu | giải thích | ví dụ)") },
                placeholder = { Text("tykätä + elatiivi (-sta) | thích cái gì | Tykkään kahvista.") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.compoundText,
                onValueChange = { onFormChange(form.copy(compoundText = it)) },
                label = { Text("Tách từ ghép (dạng: thành_phần=nghĩa, ...)") },
                placeholder = { Text("tieto=thông tin, kone=máy") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.collocationsText,
                onValueChange = { onFormChange(form.copy(collocationsText = it)) },
                label = { Text("Cụm từ hay đi cùng (mỗi dòng 1 cụm)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.kirjakieliVsPuhekieli,
                onValueChange = { onFormChange(form.copy(kirjakieliVsPuhekieli = it)) },
                label = { Text("Khác nhau văn viết (kirjakieli) vs văn nói (puhekieli)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.memoryTip,
                onValueChange = { onFormChange(form.copy(memoryTip = it)) },
                label = { Text("Mẹo nhớ") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun DuplicateResolutionDialog(
    prompt: DuplicatePromptState,
    onResolve: (DuplicateAction) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Từ \"${prompt.existingCard.lemma}\" đã tồn tại") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bộ thẻ này đã có thẻ \"${prompt.existingCard.lemma}\" với nghĩa:")
                Text(
                    text = prompt.existingCard.meanings.joinToString("; "),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text("Bạn muốn xử lý thế nào?")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onResolve(DuplicateAction.SKIP) },
                    modifier = Modifier.testTag("duplicate_skip_button")
                ) {
                    Text("Bỏ qua")
                }
                TextButton(
                    onClick = { onResolve(DuplicateAction.OVERWRITE) },
                    modifier = Modifier.testTag("duplicate_overwrite_button")
                ) {
                    Text("Ghi đè")
                }
                Button(
                    onClick = { onResolve(DuplicateAction.MERGE) },
                    modifier = Modifier.testTag("duplicate_merge_button")
                ) {
                    Text("Gộp nghĩa")
                }
            }
        }
    )
}
