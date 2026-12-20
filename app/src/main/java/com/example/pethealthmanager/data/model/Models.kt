package com.example.pethealthmanager.data.model

import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.util.Dates

enum class Species(private val labelKey: String) {
    DOG("Dog"),
    CAT("Cat"),
    OTHER("Other");

    val label: String get() = AppLocale.l(labelKey)
}

enum class Gender(private val labelKey: String) {
    MALE("Male"),
    FEMALE("Female"),
    UNKNOWN("Unknown");

    val label: String get() = AppLocale.l(labelKey)
}

/** Role of a household member for one pet. The viewer role is read-only. */
enum class FamilyRole(private val labelKey: String) {
    OWNER("Owner"),
    EDITOR("Editor"),
    VIEWER("Viewer");

    val label: String get() = AppLocale.l(labelKey)
    val canEdit: Boolean get() = this != VIEWER
}

data class FamilyMember(
    val id: Long,
    val petUid: String,
    val name: String,
    val role: FamilyRole,
    val addedAt: Long
)

data class ActivityItem(
    val id: Long,
    val petUid: String,
    val actor: String,
    val action: String,
    val detail: String,
    val at: Long
)

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val at: Long
)

data class Pet(
    val id: Long,
    val name: String,
    val species: Species,
    val breed: String = "",
    val gender: Gender = Gender.UNKNOWN,
    val birthDate: Long? = null,
    val weightKg: Double? = null,
    val avatarPath: String? = null,
    val adoptionDate: Long? = null,
    val notes: String = "",
    val neutered: Boolean? = null,
    val coatColor: String = "",
    val microchip: String = "",
    val allergies: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Stable identifier used to match the same pet across backup files and devices. */
    val uid: String = "",
    /** What the person using this device is allowed to do with this pet. */
    val localRole: FamilyRole = FamilyRole.OWNER
)

data class PetDraft(
    val name: String,
    val species: Species,
    val breed: String = "",
    val gender: Gender = Gender.UNKNOWN,
    val birthDate: Long? = null,
    val weightKg: Double? = null,
    val avatarPath: String? = null,
    val adoptionDate: Long? = null,
    val notes: String = "",
    val neutered: Boolean? = null,
    val coatColor: String = "",
    val microchip: String = "",
    val allergies: String = ""
)

enum class HealthCategory(private val labelKey: String) {
    DAILY("Daily"),
    MEDICAL("Medical");

    val label: String get() = AppLocale.l(labelKey)
}

enum class HealthEntryType(
    private val labelKey: String,
    val category: HealthCategory,
    private val unitRaw: String? = null,
    val supportsAbnormal: Boolean = false
) {
    MEAL("Meal", HealthCategory.DAILY, "g"),
    WATER("Water", HealthCategory.DAILY, "ml"),
    STOOL("Stool", HealthCategory.DAILY, supportsAbnormal = true),
    URINE("Urine", HealthCategory.DAILY, supportsAbnormal = true),
    VOMIT("Vomit", HealthCategory.DAILY, supportsAbnormal = true),
    WEIGHT("Weight", HealthCategory.DAILY, "kg"),
    VET_VISIT("Vet visit", HealthCategory.MEDICAL),
    VACCINE("Vaccine", HealthCategory.MEDICAL),
    DEWORMING("Deworming", HealthCategory.MEDICAL),
    MEDICATION("Medication", HealthCategory.MEDICAL),
    SURGERY("Surgery", HealthCategory.MEDICAL),
    CHECKUP("Check-up", HealthCategory.MEDICAL),
    ALLERGY("Allergy", HealthCategory.MEDICAL),
    LAB_REPORT("Lab report", HealthCategory.MEDICAL);

    val label: String get() = AppLocale.l(labelKey)
    val unit: String? get() = when (unitRaw) {
        "g" -> AppLocale.l("g")
        "ml" -> AppLocale.l("ml")
        else -> unitRaw
    }

    val isDaily: Boolean get() = category == HealthCategory.DAILY

    /** Vomit always counts; stool/urine only when the entry is marked abnormal. */
    val isSymptomType: Boolean
        get() = this == VOMIT || supportsAbnormal
}

data class HealthEntry(
    val id: Long,
    val petId: Long,
    val type: HealthEntryType,
    val occurredAt: Long,
    val amount: Double? = null,
    val note: String = "",
    val imagePath: String? = null,
    val isAbnormal: Boolean = false,
    val uid: String = ""
)

data class HealthEntryDraft(
    val type: HealthEntryType,
    val occurredAt: Long,
    val amount: Double? = null,
    val note: String = "",
    val imagePath: String? = null,
    val isAbnormal: Boolean = false
)

enum class ReminderKind(private val labelKey: String) {
    VACCINE("Vaccine"),
    DEWORMING_INTERNAL("Deworming · internal"),
    DEWORMING_EXTERNAL("Deworming · external"),
    DEWORMING_BOTH("Deworming · both"),
    MEDICATION("Medication"),
    FOLLOW_UP("Follow-up"),
    CUSTOM("Custom");

    val label: String get() = AppLocale.l(labelKey)
}

val DEWORMING_KINDS = setOf(
    ReminderKind.DEWORMING_INTERNAL,
    ReminderKind.DEWORMING_EXTERNAL,
    ReminderKind.DEWORMING_BOTH
)

data class Reminder(
    val id: Long,
    val petId: Long,
    val kind: ReminderKind,
    val title: String,
    val lastDoneAt: Long? = null,
    val intervalDays: Int? = null,
    val intervalHours: Int? = null,
    val dose: String = "",
    val nextDueAt: Long,
    val enabled: Boolean = true,
    val note: String = "",
    val uid: String = ""
) {
    /** Due today still counts as on time; overdue starts the day after the due date. */
    fun isOverdue(now: Long = System.currentTimeMillis()): Boolean =
        enabled && nextDueAt < Dates.startOfDay(now)

    fun intervalText(): String = when {
        intervalHours != null && intervalHours == 24 -> AppLocale.l("Once a day")
        intervalHours != null && intervalHours % 24 == 0 -> AppLocale.f("Every %d days", intervalHours / 24)
        intervalHours != null -> AppLocale.f("Every %d h", intervalHours)
        intervalDays != null -> AppLocale.f("Every %d days", intervalDays)
        else -> AppLocale.l("No repeat")
    }
}

data class ReminderDraft(
    val kind: ReminderKind,
    val title: String,
    val lastDoneAt: Long? = null,
    val intervalDays: Int? = null,
    val intervalHours: Int? = null,
    val dose: String = "",
    val note: String = "",
    val enabled: Boolean = true
)

data class VaccinePreset(val label: String, val days: Int)

/** Vaccine template per species; "Custom" lets the owner type any name. */
fun vaccinePresets(species: Species): List<VaccinePreset> = when (species) {
    Species.DOG -> listOf(
        VaccinePreset("Rabies", 365),
        VaccinePreset("DHPP", 365),
        VaccinePreset("Bordetella", 365),
        VaccinePreset("Booster", 21),
        VaccinePreset("Custom", 365)
    )
    Species.CAT -> listOf(
        VaccinePreset("Rabies", 365),
        VaccinePreset("FVRCP", 365),
        VaccinePreset("FeLV", 365),
        VaccinePreset("Booster", 21),
        VaccinePreset("Custom", 365)
    )
    Species.OTHER -> listOf(
        VaccinePreset("Rabies", 365),
        VaccinePreset("Booster", 21),
        VaccinePreset("Custom", 365)
    )
}

/** Backwards-compatible default list (dog template). */
val VACCINE_PRESETS = vaccinePresets(Species.DOG)

val CUSTOM_INTERVAL_PRESETS = listOf(7, 14, 30, 90, 180, 365)

val FOLLOW_UP_INTERVAL_PRESETS = listOf(7, 14, 30, 90)

data class SymptomCount(val type: HealthEntryType, val count: Int)
