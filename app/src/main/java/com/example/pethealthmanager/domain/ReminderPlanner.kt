package com.example.pethealthmanager.domain

import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderDraft
import com.example.pethealthmanager.data.model.ReminderKind
import com.example.pethealthmanager.data.model.Species
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.util.Dates

/**
 * Rule-based care plan: derives vaccine, deworming and check-up reminders
 * from species, age and the latest matching health records.
 */
object ReminderPlanner {

    private const val DAY_MS = 86_400_000L
    private const val YOUNG_PET_WINDOW_MS = 112L * DAY_MS   // under 16 weeks
    private const val SENIOR_AGE_MS = 7L * 365 * DAY_MS     // 7 years and older

    fun coreVaccineNames(species: Species): List<String> = when (species) {
        Species.DOG -> listOf("Rabies", "DHPP")
        Species.CAT -> listOf("Rabies", "FVRCP")
        Species.OTHER -> listOf("Rabies")
    }

    fun buildCarePlan(
        pet: Pet,
        existing: List<Reminder>,
        entries: List<HealthEntry>,
        now: Long = System.currentTimeMillis()
    ): List<ReminderDraft> {
        val existingKeys = existing.map { it.kind to it.title.trim().lowercase() }.toSet()
        val drafts = mutableListOf<ReminderDraft>()

        fun addOnce(draft: ReminderDraft) {
            val key = draft.kind to draft.title.trim().lowercase()
            if (key in existingKeys) return
            if (drafts.any { it.kind == draft.kind && it.title.trim().equals(draft.title.trim(), ignoreCase = true) }) return
            drafts += draft
        }

        // Vaccines: the latest vaccine record naming the vaccine is treated as the last dose.
        coreVaccineNames(pet.species).forEach { name ->
            val lastRecord = entries
                .filter { it.type == HealthEntryType.VACCINE && it.note.contains(name, ignoreCase = true) }
                .maxOfOrNull { it.occurredAt }
            addOnce(
                ReminderDraft(
                    kind = ReminderKind.VACCINE,
                    title = name,
                    lastDoneAt = lastRecord?.let(Dates::startOfDay),
                    intervalDays = 365
                )
            )
        }

        // Puppies and kittens under 16 weeks get a booster three weeks out.
        val birth = pet.birthDate
        if (birth != null && now - birth in 0 until YOUNG_PET_WINDOW_MS) {
            addOnce(
                ReminderDraft(
                    kind = ReminderKind.VACCINE,
                    title = AppLocale.l("Booster"),
                    lastDoneAt = null,
                    intervalDays = 21
                )
            )
        }

        // Deworming: cycle restarts from the latest deworming record when one exists.
        val lastDeworm = entries
            .filter { it.type == HealthEntryType.DEWORMING }
            .maxOfOrNull { it.occurredAt }
            ?.let(Dates::startOfDay)
        addOnce(
            ReminderDraft(
                kind = ReminderKind.DEWORMING_INTERNAL,
                title = AppLocale.l("Internal deworming"),
                lastDoneAt = lastDeworm,
                intervalDays = 90
            )
        )
        addOnce(
            ReminderDraft(
                kind = ReminderKind.DEWORMING_EXTERNAL,
                title = AppLocale.l("External deworming"),
                lastDoneAt = lastDeworm,
                intervalDays = 30
            )
        )

        // Routine follow-up check-up; senior pets are checked more often.
        val senior = birth != null && now - birth >= SENIOR_AGE_MS
        addOnce(
            ReminderDraft(
                kind = ReminderKind.FOLLOW_UP,
                title = AppLocale.l(if (senior) "Senior check-up" else "Routine check-up"),
                lastDoneAt = null,
                intervalDays = if (senior) 180 else 180
            )
        )

        return drafts
    }
}
