package com.example.pethealthmanager.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.domain.CareInsights
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.util.Dates
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds shareable files without external libraries:
 * PDF through android.graphics.pdf.PdfDocument, CSV as plain UTF-8 text.
 */
class ExportManager(private val context: Context) {

    private val directory: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun exportCsv(pet: Pet, entries: List<HealthEntry>): File = withContext(Dispatchers.IO) {
        val file = File(directory, "${safeName(pet.name)}_health_records_${stamp()}.csv")
        val csv = StringBuilder("﻿")
        csv.append(AppLocale.l("Date,Time,Type,Category,Amount,Unit,Abnormal,Notes")).append('\n')
        entries.sortedByDescending { it.occurredAt }.forEach { entry ->
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(entry.occurredAt))
            val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(entry.occurredAt))
            csv.append(csvCell(date)).append(',')
                .append(csvCell(time)).append(',')
                .append(csvCell(entry.type.label)).append(',')
                .append(csvCell(entry.type.category.label)).append(',')
                .append(csvCell(entry.amount?.let { Dates.amountText(it) }.orEmpty())).append(',')
                .append(csvCell(entry.type.unit.orEmpty())).append(',')
                .append(csvCell(if (entry.isAbnormal) AppLocale.l("Yes") else AppLocale.l("No"))).append(',')
                .append(csvCell(entry.note)).append('\n')
        }
        file.writeText(csv.toString(), Charsets.UTF_8)
        file
    }

    suspend fun exportPdf(
        pet: Pet,
        entries: List<HealthEntry>,
        reminders: List<Reminder>,
        insights: CareInsights,
        now: Long = System.currentTimeMillis()
    ): File = withContext(Dispatchers.IO) {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42f
        val contentWidth = pageWidth - margin * 2
        val ink = Color.rgb(59, 42, 34)
        val soft = Color.rgb(120, 94, 82)
        val titlePaint = textPaint(20f, true, ink)
        val headingPaint = textPaint(12f, true, Color.rgb(232, 80, 47))
        val bodyPaint = textPaint(10f, false, ink)
        val labelPaint = textPaint(8.5f, true, soft)
        val smallPaint = textPaint(8.5f, false, soft)
        val linePaint = Paint().apply {
            color = Color.rgb(255, 214, 176)
            strokeWidth = 0.8f
        }

        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        )
        var canvas = page.canvas
        var y = margin + 8f

        fun newPage() {
            document.finishPage(page)
            pageNumber++
            page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            )
            canvas = page.canvas
            y = margin + 8f
        }

        fun ensure(space: Float) {
            if (y + space > pageHeight - margin - 10f) newPage()
        }

        fun drawWrapped(
            text: String,
            paint: Paint,
            x: Float = margin,
            width: Float = contentWidth,
            lineHeight: Float = paint.textSize * 1.4f
        ) {
            text.split('\n').forEach { paragraph ->
                val clean = paragraph.trimEnd()
                if (clean.isBlank()) {
                    y += lineHeight * 0.5f
                    return@forEach
                }
                var remaining = clean
                while (remaining.isNotEmpty()) {
                    val count = paint.breakText(remaining, true, width, null).coerceAtLeast(1)
                    ensure(lineHeight)
                    canvas.drawText(remaining.substring(0, count), x, y, paint)
                    y += lineHeight
                    remaining = remaining.substring(count)
                }
            }
        }

        fun heading(title: String) {
            y += 10f
            ensure(28f)
            canvas.drawText(title.uppercase(Locale.US), margin, y, headingPaint)
            y += 6f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 14f
        }

        fun keyValue(label: String, value: String) {
            ensure(15f)
            val startY = y
            canvas.drawText(label, margin, startY, labelPaint)
            y = startY
            drawWrapped(value.ifBlank { "—" }, bodyPaint, x = margin + 118f, width = contentWidth - 118f, lineHeight = 14f)
            y += 3f
        }

        fun bullet(text: String) {
            drawWrapped("• $text", bodyPaint, lineHeight = 14f)
            y += 2f
        }

        // ---- Header ----
        canvas.drawText(AppLocale.l("Pet Health Summary"), margin, y + 10f, titlePaint)
        y += 30f
        drawWrapped(
            AppLocale.f("Generated %s · Pet Health Manager · local data only", Dates.formatDateTime(now)),
            smallPaint,
            lineHeight = 13f
        )

        // ---- Profile ----
        heading(AppLocale.l("Pet profile"))
        keyValue(AppLocale.l("Name"), pet.name)
        keyValue(
            AppLocale.l("Species / breed"),
            listOf(pet.species.label, pet.breed).filter { it.isNotBlank() }.joinToString(" · ")
        )
        keyValue(AppLocale.l("Gender"), pet.gender.label)
        keyValue(
            AppLocale.l("Birthday / age"),
            pet.birthDate?.let { "${Dates.formatDate(it)} (${Dates.ageText(it)})" } ?: AppLocale.l("Not recorded")
        )
        keyValue(AppLocale.l("Homecoming"), pet.adoptionDate?.let { Dates.formatDate(it) } ?: AppLocale.l("Not recorded"))
        keyValue(AppLocale.l("Current weight"), pet.weightKg?.let { Dates.weightText(it) } ?: AppLocale.l("Not recorded"))
        keyValue(
            AppLocale.l("Neutered"),
            when (pet.neutered) {
                true -> AppLocale.l("Yes")
                false -> AppLocale.l("No")
                null -> AppLocale.l("Not recorded")
            }
        )
        keyValue(AppLocale.l("Coat colour"), pet.coatColor)
        keyValue(AppLocale.l("Microchip"), pet.microchip)
        keyValue(AppLocale.l("Allergies"), pet.allergies)
        if (pet.notes.isNotBlank()) keyValue(AppLocale.l("Notes"), pet.notes)

        // ---- Score ----
        heading(AppLocale.l("Health score"))
        ensure(30f)
        canvas.drawText("${insights.score.score} / 100  ·  ${insights.score.band}", margin, y + 4f, textPaint(15f, true, ink))
        y += 26f
        insights.score.parts.forEach { part ->
            bullet("${part.label}: ${part.points}/${part.max} — ${part.detail}")
        }

        // ---- Vaccines ----
        heading(AppLocale.l("Vaccination status"))
        bullet(AppLocale.f("%d of %d core vaccines up to date (%d%%)", insights.vaccines.completed, insights.vaccines.total, insights.vaccines.percent))
        insights.vaccines.items.forEach { item ->
            bullet("${item.name}: ${item.status} — ${item.detail}")
        }

        // ---- Deworming and visits ----
        heading(AppLocale.l("Deworming and visits"))
        val deworm = insights.deworming
        bullet(
            if (deworm == null) {
                AppLocale.l("Deworming: no active deworming reminder")
            } else {
                AppLocale.f("Next deworming: %s · %s (%s)", deworm.title, Dates.formatDate(deworm.nextDueAt), Dates.dueText(deworm.nextDueAt))
            }
        )
        bullet(AppLocale.f("Last vet visit: %s", insights.lastVisitAt?.let { Dates.formatDate(it) } ?: AppLocale.l("None recorded")))
        bullet(AppLocale.f("Vet visits in the last 12 months: %d", insights.visitsLastYear))

        // ---- Reminders ----
        heading(AppLocale.l("Reminders"))
        if (reminders.isEmpty()) {
            bullet(AppLocale.l("No reminders yet"))
        } else {
            reminders.sortedBy { it.nextDueAt }.forEach { reminder ->
                val status = when {
                    !reminder.enabled -> AppLocale.l("Paused")
                    else -> Dates.dueText(reminder.nextDueAt)
                }
                val detail = buildString {
                    append("${reminder.title} (${reminder.kind.label}): $status · ${Dates.formatDate(reminder.nextDueAt)}")
                    append(" · ${reminder.intervalText()}")
                    if (reminder.dose.isNotBlank()) append(" · ${reminder.dose}")
                    reminder.lastDoneAt?.let { append(AppLocale.f(" · last done %s", Dates.formatDate(it))) }
                    if (reminder.note.isNotBlank()) append(" · ${reminder.note}")
                }
                bullet(detail)
            }
        }

        // ---- Records ----
        heading(AppLocale.l("Health records"))
        val sortedEntries = entries.sortedByDescending { it.occurredAt }
        if (sortedEntries.isEmpty()) {
            bullet(AppLocale.l("No health records yet"))
        } else {
            sortedEntries.take(60).forEach { entry ->
                val line = buildString {
                    append("${Dates.formatDateTime(entry.occurredAt)} · ${entry.type.label}")
                    if (entry.amount != null && entry.type.unit != null) {
                        append(" · ${Dates.amountText(entry.amount)} ${entry.type.unit}")
                    }
                    if (entry.isAbnormal) append(" · " + AppLocale.l("ABNORMAL"))
                }
                bullet(line)
                if (entry.note.isNotBlank()) {
                    drawWrapped(entry.note, smallPaint, x = margin + 14f, width = contentWidth - 14f, lineHeight = 12.5f)
                    y += 2f
                }
            }
            if (sortedEntries.size > 60) {
                y += 2f
                drawWrapped(AppLocale.l("Only the latest 60 records are included in this summary."), smallPaint)
            }
        }

        // ---- Footer ----
        y += 8f
        drawWrapped(
            AppLocale.l("This summary is generated from records stored on the device. It supports communication with a veterinarian and is not a medical diagnosis."),
            smallPaint,
            lineHeight = 12.5f
        )
        canvas.drawText(
            AppLocale.f("Page %d", pageNumber),
            pageWidth - margin - 44f,
            pageHeight - 20f,
            smallPaint
        )

        document.finishPage(page)
        val file = File(directory, "${safeName(pet.name)}_visit_summary_${stamp()}.pdf")
        file.outputStream().use { output -> document.writeTo(output) }
        document.close()
        file
    }

    private fun textPaint(size: Float, bold: Boolean, color: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
        }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"$escaped\""
        } else {
            escaped
        }
    }

    private fun safeName(name: String): String =
        name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "pet" }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
}

/** Opens the system share sheet for an exported file. */
fun shareExport(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, AppLocale.f("Share %s", file.name)).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
