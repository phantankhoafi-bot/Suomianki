package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.VocabCard
import com.example.domain.model.NounAdjInflection
import com.example.domain.model.VerbConjugation
import com.example.ui.theme.LocalSuomiColors

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ExpandableSection(
    title: String,
    initiallyExpanded: Boolean = false,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Thu gọn $title" else "Mở rộng $title",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
fun NounAdjInflectionView(inflection: NounAdjInflection) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        KeyValueRow("Loại biến cách", inflection.wordType)
        KeyValueRow("Biến đổi K-P-T", inflection.kptGradation)
        if (listOf(inflection.sgGenetiivi, inflection.sgPartitiivi, inflection.sgInessiivi, inflection.sgIllatiivi).any { it.isNotBlank() }) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Số ít (Yksikkö)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KeyValueRow("Genetiivi (-n)", inflection.sgGenetiivi)
            KeyValueRow("Partitiivi (-a/-ä/-ta)", inflection.sgPartitiivi)
            KeyValueRow("Inessiivi (-ssa/-ssä)", inflection.sgInessiivi)
            KeyValueRow("Illatiivi (-Vn/-hVn/-seen)", inflection.sgIllatiivi)
        }
        if (listOf(inflection.plNominatiivi, inflection.plGenetiivi, inflection.plPartitiivi, inflection.plIllatiivi).any { it.isNotBlank() }) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Số nhiều (Monikko)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KeyValueRow("Nominatiivi (-t)", inflection.plNominatiivi)
            KeyValueRow("Genetiivi", inflection.plGenetiivi)
            KeyValueRow("Partitiivi", inflection.plPartitiivi)
            KeyValueRow("Illatiivi", inflection.plIllatiivi)
        }
        if (inflection.comparative.isNotBlank() || inflection.superlative.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "So sánh tính từ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KeyValueRow("So sánh hơn (Komparatiivi)", inflection.comparative)
            KeyValueRow("So sánh nhất (Superlatiivi)", inflection.superlative)
        }
    }
}

@Composable
fun VerbConjugationView(verb: VerbConjugation) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        KeyValueRow("Verbityyppi", verb.verbType)
        KeyValueRow("Biến đổi K-P-T", verb.kptGradation)
        if (listOf(
                verb.presentMina, verb.presentSina, verb.presentHan,
                verb.presentMe, verb.presentTe, verb.presentHe
            ).any { it.isNotBlank() }
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Hiện tại (Preesens)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KeyValueRow("minä", verb.presentMina)
            KeyValueRow("sinä", verb.presentSina)
            KeyValueRow("hän", verb.presentHan)
            KeyValueRow("me", verb.presentMe)
            KeyValueRow("te", verb.presentTe)
            KeyValueRow("he", verb.presentHe)
            KeyValueRow("Phủ định (en ...)", verb.presentNegative)
        }
        if (listOf(verb.imperfekti, verb.perfekti, verb.konditionaali, verb.imperatiivi, verb.passiivi).any { it.isNotBlank() }) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Các thì & thể khác",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KeyValueRow("Imperfekti", verb.imperfekti)
            KeyValueRow("Perfekti", verb.perfekti)
            KeyValueRow("Konditionaali", verb.konditionaali)
            KeyValueRow("Imperatiivi", verb.imperatiivi)
            KeyValueRow("Passiivi", verb.passiivi)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardLinguisticsBody(
    card: VocabCard,
    onSpeakText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suomiColors = LocalSuomiColors.current
    val ling = card.linguistics

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Meanings card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Nghĩa tiếng Việt",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (card.meanings.isEmpty()) {
                    Text(
                        text = "(Chưa nhập nghĩa)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    card.meanings.forEachIndexed { idx, meaning ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "${idx + 1}. ",
                                style = if (idx == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = meaning,
                                style = if (idx == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (card.inputForm.isNotBlank() || card.inputFormExplanation.isNotBlank()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    if (card.inputForm.isNotBlank()) {
                        Text(
                            text = "Dạng đã nhập: ${card.inputForm}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (card.inputFormExplanation.isNotBlank()) {
                        Text(
                            text = card.inputFormExplanation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (card.sourceSentence.isNotBlank()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Câu gốc",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = card.sourceSentence,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onSpeakText(card.sourceSentence) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Nghe câu gốc",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (card.needsCheck) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(suomiColors.learningBadgeBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Cần kiểm tra lại",
                            tint = suomiColors.learningBadgeFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Thẻ được đánh dấu cần kiểm tra lại độ chính xác.",
                            style = MaterialTheme.typography.bodySmall,
                            color = suomiColors.learningBadgeFg
                        )
                    }
                }
            }
        }

        // Inflection / Conjugation
        val nounAdj = ling.nounAdj
        if (nounAdj != null && nounAdj.hasContent()) {
            ExpandableSection(
                title = "Biến cách danh / tính từ",
                subtitle = nounAdj.wordType.ifBlank { "Genetiivi, Partitiivi, Inessiivi, Illatiivi, Số nhiều" },
                initiallyExpanded = true
            ) {
                NounAdjInflectionView(nounAdj)
            }
        }

        val verb = ling.verb
        if (verb != null && verb.hasContent()) {
            ExpandableSection(
                title = "Chia động từ",
                subtitle = verb.verbType.ifBlank { "6 ngôi hiện tại, phủ định, imperfekti, perfekti..." },
                initiallyExpanded = true
            ) {
                VerbConjugationView(verb)
            }
        }

        // Examples
        if (ling.examples.isNotEmpty()) {
            ExpandableSection(
                title = "Ví dụ theo độ khó (${ling.examples.size})",
                subtitle = "Chạm biểu tượng loa để nghe câu tiếng Phần",
                initiallyExpanded = true
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ling.examples.forEachIndexed { idx, ex ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (ex.level.isNotBlank()) {
                                    Text(
                                        text = ex.level,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = ex.finnish,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (ex.vietnamese.isNotBlank()) {
                                    Text(
                                        text = ex.vietnamese,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onSpeakText(ex.finnish) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Nghe ví dụ ${idx + 1}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Rektio, Compound Parts & Collocations
        if (ling.rektio.isNotEmpty() || ling.compoundParts.isNotEmpty() || ling.collocations.isNotEmpty()) {
            ExpandableSection(
                title = "Rektio, từ ghép & cụm từ hay gặp",
                initiallyExpanded = false
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (ling.rektio.isNotEmpty()) {
                        Text(
                            text = "Rektio",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        ling.rektio.forEach { item ->
                            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                Text(
                                    text = item.pattern,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (item.explanation.isNotBlank()) {
                                    Text(
                                        text = item.explanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.example.isNotBlank()) {
                                    Text(
                                        text = "VD: ${item.example}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                    if (ling.compoundParts.isNotEmpty()) {
                        Text(
                            text = "Tách từ ghép",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ling.compoundParts.forEach { cp ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (cp.meaning.isNotBlank()) "${cp.part} (${cp.meaning})" else cp.part,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (ling.collocations.isNotEmpty()) {
                        Text(
                            text = "Cụm từ hay đi cùng",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        ling.collocations.forEach { col ->
                            Text(
                                text = "• $col",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Kirjakieli vs Puhekieli & Memory Tip
        if (ling.kirjakieliVsPuhekieli.isNotBlank() || ling.memoryTip.isNotBlank()) {
            ExpandableSection(
                title = "Văn viết / Văn nói & Mẹo nhớ",
                initiallyExpanded = false
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (ling.kirjakieliVsPuhekieli.isNotBlank()) {
                        Text(
                            text = "Kirjakieli (văn viết) vs Puhekieli (văn nói)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = ling.kirjakieliVsPuhekieli,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (ling.memoryTip.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
                                .padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = "Mẹo nhớ",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = ling.memoryTip,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Tags
        if (card.tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                card.tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
