package com.example.pethealthmanager.domain

import com.example.pethealthmanager.data.model.DEWORMING_KINDS
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderKind
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.util.Dates
import kotlin.math.roundToInt

data class VaccineItem(
    val name: String,
    val status: String,
    val detail: String,
    val upToDate: Boolean
)

data class VaccineCompletion(
    val items: List<VaccineItem>,
    val completed: Int,
    val total: Int
) {
    val percent: Int get() = if (total == 0) 100 else (completed * 100 / total)
}

data class ScorePart(
    val label: String,
    val points: Int,
    val max: Int,
    val detail: String
)

data class HealthScore(
    val score: Int,
    val band: String,
    val parts: List<ScorePart>
)

data class DewormingStatus(
    val title: String,
    val nextDueAt: Long,
    val overdue: Boolean
)

data class CareInsights(
    val score: HealthScore,
    val vaccines: VaccineCompletion,
    val deworming: DewormingStatus?,
    val visitsLastYear: Int,
    val lastVisitAt: Long?
)

/**
 * Pure calculations shown on the Trends tab and in the exported summary.
 * No Android dependencies, so the numbers are easy to reason about.
 */
object HealthInsights {

    private const val DAY_MS = 86_400_000L

    fun compute(
        pet: Pet,
        entries: List<HealthEntry>,
        reminders: List<Reminder>,
        now: Long = System.currentTimeMillis()
    ): CareInsights {
        val vaccines = vaccineCompletion(pet, entries, reminders, now)
        val deworming = dewormingStatus(reminders, now)
        val visits = entries.filter { it.type == HealthEntryType.VET_VISIT }
        val visitsLastYear = visits.count { it.occurredAt >= now - 365L * DAY_MS }
        val lastVisitAt = visits.maxOfOrNull { it.occurredAt }
        val score = healthScore(pet, entries, reminders, vaccines, now)
        return CareInsights(
            score = score,
            vaccines = vaccines,
            deworming = deworming,
            visitsLastYear = visitsLastYear,
            lastVisitAt = lastVisitAt
        )
    }

    fun vaccineCompletion(
        pet: Pet,
        entries: List<HealthEntry>,
        reminders: List<Reminder>,
        now: Long
    ): VaccineCompletion {
        val names = ReminderPlanner.coreVaccineNames(pet.species)
        val items = names.map { name ->
            val reminder = reminders.firstOrNull {
                it.kind == ReminderKind.VACCINE && it.title.trim().equals(name, ignoreCase = true)
            }
            val record = entries
                .filter { it.type == HealthEntryType.VACCINE && it.note.contains(name, ignoreCase = true) }
                .maxOfOrNull { it.occurredAt }
            val lastDone = listOfNotNull(reminder?.lastDoneAt, record).maxOrNull()
            val cycleMs = (reminder?.intervalDays ?: 365) * DAY_MS
            when {
                lastDone != null && lastDone + cycleMs >= now -> VaccineItem(
                    name = name,
                    status = AppLocale.l("Up to date"),
                    detail = AppLocale.f("Last %s", Dates.formatDate(lastDone)),
                    upToDate = true
                )
                lastDone != null -> VaccineItem(
                    name = name,
                    status = AppLocale.l("Overdue"),
                    detail = AppLocale.f("Last %s", Dates.formatDate(lastDone)),
                    upToDate = false
                )
                reminder != null && reminder.enabled && reminder.nextDueAt <= now -> VaccineItem(
                    name = name,
                    status = AppLocale.l("Due now"),
                    detail = AppLocale.l("No dose recorded yet"),
                    upToDate = false
                )
                else -> VaccineItem(
                    name = name,
                    status = AppLocale.l("Not recorded"),
                    detail = AppLocale.l("No vaccine entry yet"),
                    upToDate = false
                )
            }
        }
        return VaccineCompletion(
            items = items,
            completed = items.count { it.upToDate },
            total = items.size
        )
    }

    fun dewormingStatus(reminders: List<Reminder>, now: Long): DewormingStatus? {
        val next = reminders
            .filter { it.enabled && it.kind in DEWORMING_KINDS }
            .minByOrNull { it.nextDueAt }
            ?: return null
        return DewormingStatus(
            title = next.title,
            nextDueAt = next.nextDueAt,
            overdue = next.nextDueAt < Dates.startOfDay(now)
        )
    }

    fun healthScore(
        pet: Pet,
        entries: List<HealthEntry>,
        reminders: List<Reminder>,
        vaccines: VaccineCompletion,
        now: Long
    ): HealthScore {
        val parts = mutableListOf<ScorePart>()

        // 1. Vaccination coverage, 30 points.
        val vaccinePoints = if (vaccines.total == 0) 30 else (vaccines.percent * 30 / 100.0).roundToInt()
        parts += ScorePart(
            label = AppLocale.l("Vaccination"),
            points = vaccinePoints,
            max = 30,
            detail = AppLocale.f("%d of %d core vaccines up to date", vaccines.completed, vaccines.total)
        )

        // 2. Reminder punctuality, 25 points, 8 points off per overdue reminder.
        // Reminders due today are not counted as overdue yet.
        val todayStart = Dates.startOfDay(now)
        val overdue = reminders.count { it.enabled && it.nextDueAt < todayStart }
        val reminderPoints = (25 - overdue * 8).coerceAtLeast(0)
        parts += ScorePart(
            label = AppLocale.l("Reminders"),
            points = reminderPoints,
            max = 25,
            detail = if (overdue == 0) {
                AppLocale.l("No overdue reminders")
            } else {
                AppLocale.f(if (overdue == 1) "%d overdue reminder" else "%d overdue reminders", overdue)
            }
        )

        // 3. Symptom control in the last 30 days, 25 points.
        val monthStart = now - 30L * DAY_MS
        val symptomEvents = entries.count {
            it.occurredAt >= monthStart && it.type.isSymptomType && (it.isAbnormal || it.type == HealthEntryType.VOMIT)
        }
        val symptomPoints = when {
            symptomEvents == 0 -> 25
            symptomEvents <= 2 -> 20
            symptomEvents <= 5 -> 12
            symptomEvents <= 10 -> 5
            else -> 0
        }
        parts += ScorePart(
            label = AppLocale.l("Symptoms"),
            points = symptomPoints,
            max = 25,
            detail = if (symptomEvents == 0) {
                AppLocale.l("No symptom events in 30 days")
            } else {
                AppLocale.f(if (symptomEvents == 1) "%d symptom event in 30 days" else "%d symptom events in 30 days", symptomEvents)
            }
        )

        // 4. Regular logging, 10 points when something was logged in the last 14 days.
        val recentLog = entries.any { it.occurredAt >= now - 14L * DAY_MS }
        val logPoints = if (recentLog) 10 else 0
        parts += ScorePart(
            label = AppLocale.l("Logging"),
            points = logPoints,
            max = 10,
            detail = if (recentLog) AppLocale.l("Recorded in the last 14 days") else AppLocale.l("No records in the last 14 days")
        )

        // 5. Weight tracking, 10 points for a recent weight entry.
        val recentWeight = entries.any { it.type == HealthEntryType.WEIGHT && it.occurredAt >= now - 60L * DAY_MS }
        val weightPoints = when {
            recentWeight -> 10
            pet.weightKg != null -> 5
            else -> 0
        }
        parts += ScorePart(
            label = AppLocale.l("Weight tracking"),
            points = weightPoints,
            max = 10,
            detail = when {
                recentWeight -> AppLocale.l("Weighed in the last 60 days")
                pet.weightKg != null -> AppLocale.l("Profile weight only")
                else -> AppLocale.l("No weight recorded")
            }
        )

        val total = parts.sumOf { it.points }.coerceIn(0, 100)
        val band = AppLocale.l(
            when {
                total >= 85 -> "Excellent"
                total >= 70 -> "Good"
                total >= 50 -> "Fair"
                else -> "Needs attention"
            }
        )
        return HealthScore(score = total, band = band, parts = parts)
    }
}
