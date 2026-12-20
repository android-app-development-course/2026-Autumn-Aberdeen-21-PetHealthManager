package com.example.pethealthmanager.ui.screens.health

import com.example.pethealthmanager.i18n.lf
import com.example.pethealthmanager.i18n.l
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.shareExport
import com.example.pethealthmanager.domain.CareInsights
import com.example.pethealthmanager.ui.components.ConfirmDialog
import com.example.pethealthmanager.ui.components.EmptyState
import com.example.pethealthmanager.ui.components.LocalImage
import com.example.pethealthmanager.ui.components.MessageBanner
import com.example.pethealthmanager.ui.components.ScreenHeader
import com.example.pethealthmanager.ui.components.SectionCard
import com.example.pethealthmanager.ui.components.SegmentedControl
import com.example.pethealthmanager.ui.components.SoftButton
import com.example.pethealthmanager.ui.components.StatTile
import com.example.pethealthmanager.ui.components.SymptomBar
import com.example.pethealthmanager.ui.components.WeightChart
import com.example.pethealthmanager.ui.theme.Blush
import com.example.pethealthmanager.ui.theme.Coral
import com.example.pethealthmanager.ui.theme.CoralDeep
import com.example.pethealthmanager.ui.theme.CreamDeep
import com.example.pethealthmanager.ui.theme.ErrorInk
import com.example.pethealthmanager.ui.theme.ErrorSoft
import com.example.pethealthmanager.ui.theme.FurTanDeep
import com.example.pethealthmanager.ui.theme.Ink
import com.example.pethealthmanager.ui.theme.InkSoft
import com.example.pethealthmanager.ui.theme.Lavender
import com.example.pethealthmanager.ui.theme.Mango
import com.example.pethealthmanager.ui.theme.Mint
import com.example.pethealthmanager.ui.theme.Paper
import com.example.pethealthmanager.ui.theme.Sky
import com.example.pethealthmanager.util.Dates
import com.example.pethealthmanager.viewmodel.HealthViewModel

@Composable
fun HealthScreen(
    viewModel: HealthViewModel,
    pets: List<Pet>,
    selectedPetId: Long?,
    onSelectPet: (Long) -> Unit,
    onAddPet: () -> Unit,
    onAddRecord: (HealthEntryType?) -> Unit,
    onOpenPets: () -> Unit
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val pet by viewModel.selectedPet.collectAsStateWithLifecycle()
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<HealthEntry?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            kicker = l("PET WELLNESS"),
            title = l("Health log"),
            subtitle = l("Daily care and medical history in one place."),
            pets = pets,
            selectedPetId = selectedPetId,
            onSelectPet = onSelectPet,
            onAddPet = onAddPet
        )

        if (pets.isEmpty()) {
            EmptyState(
                title = l("No pet profile yet"),
                message = l("Create a pet profile before logging meals, symptoms or vet visits."),
                actionLabel = l("CREATE PET PROFILE"),
                onAction = onAddPet
            )
            return@Column
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            SegmentedControl(
                options = listOf(l("Daily"), l("Medical"), l("Trends")),
                selectedIndex = tab,
                onSelect = { tab = it }
            )
        }

        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> RecordList(
                entries = entries.filter { it.type.isDaily },
                emptyTitle = l("No daily records yet"),
                emptyMessage = l("Log meals, water, stool, urine, vomit or weight."),
                onAdd = { onAddRecord(null) },
                onDelete = { pendingDelete = it }
            )

            1 -> RecordList(
                entries = entries.filter { !it.type.isDaily },
                emptyTitle = l("No medical records yet"),
                emptyMessage = l("Keep track of vet visits, vaccines, deworming, medication, allergies, lab reports and check-ups."),
                onAdd = { onAddRecord(null) },
                onDelete = { pendingDelete = it }
            )

            else -> TrendsSection(
                pet = pet,
                entries = entries,
                insights = insights,
                onLogWeight = { onAddRecord(HealthEntryType.WEIGHT) },
                onExportPdf = {
                    exportError = null
                    viewModel.exportPdf { file ->
                        if (file == null) {
                            exportError = l("Could not create the PDF summary. Please try again.")
                        } else {
                            runCatching { shareExport(context, file, "application/pdf") }
                                .onFailure { exportError = l("No app is available to share the file.") }
                        }
                    }
                },
                onExportCsv = {
                    exportError = null
                    viewModel.exportCsv { file ->
                        if (file == null) {
                            exportError = l("Could not create the CSV file. Please try again.")
                        } else {
                            runCatching { shareExport(context, file, "text/csv") }
                                .onFailure { exportError = l("No app is available to share the file.") }
                        }
                    }
                },
                exportError = exportError,
                modifier = Modifier.weight(1f)
            )
        }
    }

    pendingDelete?.let { entry ->
        ConfirmDialog(
            title = lf("Delete %s record?", entry.type.label.lowercase()),
            message = l("This health record will be removed."),
            confirmLabel = l("DELETE RECORD"),
            onConfirm = {
                viewModel.deleteEntry(entry)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordList(
    entries: List<HealthEntry>,
    emptyTitle: String,
    emptyMessage: String,
    onAdd: () -> Unit,
    onDelete: (HealthEntry) -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                EmptyState(
                    title = emptyTitle,
                    message = emptyMessage,
                    actionLabel = l("ADD RECORD"),
                    onAction = onAdd
                )
            }
        } else {
            val sorted = entries.sortedByDescending { it.occurredAt }
            val grouped = sorted.groupBy { Dates.startOfDay(it.occurredAt) }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                grouped.forEach { (day, dayEntries) ->
                    item(key = "day_$day") {
                        Text(
                            text = dayLabel(day),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSoft,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                        )
                    }
                    items(dayEntries, key = { it.id }) { entry ->
                        RecordCard(entry = entry, onDelete = { onDelete(entry) })
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 18.dp)
                .size(58.dp)
                .shadow(14.dp, CircleShape, ambientColor = Coral, spotColor = Coral)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(CoralDeep, Coral, Color(0xFFFF9A3C))))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = Color.White),
                    onClick = onAdd
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = l("Add record"),
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun RecordCard(entry: HealthEntry, onDelete: () -> Unit) {
    val accent = entry.type.accent()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Paper,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.type.label.take(1),
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontWeight = FontWeight.Black
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.type.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink
                    )
                    if (entry.isAbnormal && entry.type != HealthEntryType.VOMIT) {
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ErrorSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = l("ABNORMAL"),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                color = ErrorInk
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = Dates.formatTime(entry.occurredAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSoft
                    )
                }

                if (entry.amount != null && entry.type.unit != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${Dates.amountText(entry.amount)} ${entry.type.unit}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = accent
                    )
                }

                if (entry.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (entry.imagePath != null) {
                Spacer(Modifier.width(10.dp))
                LocalImage(
                    path = entry.imagePath,
                    contentDescription = l("Record photo"),
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = l("Delete record"),
                    tint = InkSoft.copy(alpha = 0.65f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun TrendsSection(
    pet: Pet?,
    entries: List<HealthEntry>,
    insights: CareInsights?,
    onLogWeight: () -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    exportError: String?,
    modifier: Modifier = Modifier
) {
    val weights = entries
        .filter { it.type == HealthEntryType.WEIGHT && it.amount != null }
        .sortedBy { it.occurredAt }
        .map { it.occurredAt to (it.amount ?: 0.0) }
        .takeLast(20)

    val monthStart = System.currentTimeMillis() - 30L * 86_400_000L
    val recent = entries.filter { it.occurredAt >= monthStart }
    val vomit = recent.count { it.type == HealthEntryType.VOMIT }
    val looseStool = recent.count { it.type == HealthEntryType.STOOL && it.isAbnormal }
    val urineIssue = recent.count { it.type == HealthEntryType.URINE && it.isAbnormal }
    val symptoms = listOf(
        Triple(l("Vomit"), vomit, ErrorInk),
        Triple(l("Loose stool"), looseStool, FurTanDeep),
        Triple(l("Urine issue"), urineIssue, Sky)
    )
    val maxSymptom = symptoms.maxOfOrNull { it.second } ?: 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        // ---- Export ----
        SectionCard {
            Text(
                text = l("Visit summary & export"),
                style = MaterialTheme.typography.titleMedium,
                color = Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = lf("Export %s's profile, vaccine status, health score, reminders and records for a vet visit or a phone change.", pet?.name ?: l("this pet")),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(
                    text = l("EXPORT PDF"),
                    onClick = onExportPdf,
                    modifier = Modifier.weight(1f)
                )
                SoftButton(
                    text = l("EXPORT CSV"),
                    onClick = onExportCsv,
                    modifier = Modifier.weight(1f)
                )
            }
            MessageBanner(message = exportError, isError = true)
        }

        Spacer(Modifier.height(14.dp))

        // ---- Health score ----
        insights?.let { data ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = l("Health score"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink
                        )
                        Text(
                            text = l("Vaccines, reminders, symptoms and logging"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSoft
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = data.score.score.toString(),
                            style = MaterialTheme.typography.displaySmall,
                            color = Coral
                        )
                        Text(
                            text = lf("of 100 · %s", data.score.band),
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSoft
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                data.score.parts.forEach { part ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = part.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Ink,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${part.points}/${part.max}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (part.points == part.max) Mint else Coral
                        )
                    }
                    Text(
                        text = part.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // ---- Vaccine completion ----
            SectionCard {
                Text(
                    text = l("Vaccine status"),
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = lf("%d of %d core vaccines up to date", data.vaccines.completed, data.vaccines.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(CreamDeep)
                ) {
                    if (data.vaccines.percent > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(data.vaccines.percent / 100f)
                                .clip(RoundedCornerShape(50))
                                .background(Mint)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                data.vaccines.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        item.upToDate -> Mint
                                        item.status == l("Overdue") -> ErrorInk
                                        else -> InkSoft.copy(alpha = 0.5f)
                                    }
                                )
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Ink
                            )
                            Text(
                                text = "${item.status} · ${item.detail}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSoft
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ---- Deworming and visits ----
            SectionCard {
                Text(
                    text = l("Deworming & vet visits"),
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink
                )
                Spacer(Modifier.height(8.dp))
                val deworm = data.deworming
                InfoLine(
                    label = l("Next deworming"),
                    value = if (deworm == null) {
                        l("No active deworming reminder")
                    } else {
                        "${deworm.title} · ${Dates.formatDate(deworm.nextDueAt)} (${Dates.dueText(deworm.nextDueAt)})"
                    },
                    accent = when {
                        deworm == null -> InkSoft
                        deworm.overdue -> ErrorInk
                        else -> Mint
                    }
                )
                InfoLine(
                    label = l("Last vet visit"),
                    value = data.lastVisitAt?.let { Dates.formatDate(it) } ?: l("None recorded")
                )
                InfoLine(
                    label = l("Visits · 12 months"),
                    value = data.visitsLastYear.toString()
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = l("Weight trend"),
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink
                    )
                    Text(
                        text = lf("Last %d readings", weights.size.coerceAtLeast(0)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft
                    )
                }
                SoftButton(text = l("LOG WEIGHT"), onClick = onLogWeight)
            }

            Spacer(Modifier.height(12.dp))

            if (weights.isEmpty()) {
                Text(
                    text = l("No weight entries yet. Log a weight record to draw the curve."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        value = Dates.weightText(weights.last().second),
                        label = l("LATEST"),
                        accent = Mint,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        value = "${weights.size}",
                        label = l("READINGS"),
                        accent = Coral,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                WeightChart(points = weights)
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard {
            Text(
                text = l("Symptoms · last 30 days"),
                style = MaterialTheme.typography.titleMedium,
                color = Ink
            )
            Spacer(Modifier.height(12.dp))
            symptoms.forEach { (label, count, accent) ->
                SymptomBar(
                    label = label,
                    count = count,
                    maxCount = maxSymptom,
                    accent = accent
                )
                Spacer(Modifier.height(9.dp))
            }
            if (maxSymptom == 0) {
                Text(
                    text = l("No symptoms logged in the last 30 days."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        SectionCard {
            Text(
                text = l("At a glance"),
                style = MaterialTheme.typography.titleMedium,
                color = Ink
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    value = recent.size.toString(),
                    label = l("RECORDS · 30D"),
                    accent = Lavender,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = (vomit + looseStool + urineIssue).toString(),
                    label = l("SYMPTOM EVENTS"),
                    accent = Mango,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String, accent: Color = Ink) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = InkSoft,
            modifier = Modifier.width(128.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = accent,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun dayLabel(dayStart: Long): String {
    val relative = Dates.relativeDay(dayStart)
    val today = com.example.pethealthmanager.i18n.AppLocale.l("Today")
    val yesterday = com.example.pethealthmanager.i18n.AppLocale.l("Yesterday")
    return if (relative == today || relative == yesterday) {
        relative.uppercase()
    } else {
        Dates.formatDate(dayStart).uppercase()
    }
}

@Composable
private fun HealthEntryType.accent(): Color = when (this) {
    HealthEntryType.MEAL -> Mango
    HealthEntryType.WATER -> Sky
    HealthEntryType.STOOL -> FurTanDeep
    HealthEntryType.URINE -> Lavender
    HealthEntryType.VOMIT -> ErrorInk
    HealthEntryType.WEIGHT -> Mint
    HealthEntryType.VET_VISIT -> Coral
    HealthEntryType.VACCINE -> Mint
    HealthEntryType.DEWORMING -> FurTanDeep
    HealthEntryType.MEDICATION -> Lavender
    HealthEntryType.SURGERY -> ErrorInk
    HealthEntryType.CHECKUP -> Mango
    HealthEntryType.ALLERGY -> Blush
    HealthEntryType.LAB_REPORT -> Sky
}
