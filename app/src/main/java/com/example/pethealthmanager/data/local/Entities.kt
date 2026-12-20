package com.example.pethealthmanager.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.pethealthmanager.data.model.ActivityItem
import com.example.pethealthmanager.data.model.ChatMessage
import com.example.pethealthmanager.data.model.FamilyMember
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.data.model.Gender
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderKind
import com.example.pethealthmanager.data.model.Species

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val username: String,
    val passwordHash: String,
    val salt: String,
    val iterations: Int,
    val algorithm: String,
    val createdAt: Long
)

@Entity(tableName = "pets")
data class PetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val species: String,
    val breed: String,
    val gender: String,
    val birthDate: Long?,
    val weightKg: Double?,
    val avatarPath: String?,
    val adoptionDate: Long?,
    val notes: String,
    val neutered: Boolean?,
    val coatColor: String,
    val microchip: String,
    val allergies: String,
    @ColumnInfo(defaultValue = "''") val uid: String = "",
    @ColumnInfo(defaultValue = "'OWNER'") val localRole: String = "OWNER",
    val createdAt: Long
)

@Entity(
    tableName = "health_entries",
    foreignKeys = [
        ForeignKey(
            entity = PetEntity::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("petId")]
)
data class HealthEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val petId: Long,
    val type: String,
    val occurredAt: Long,
    val amount: Double?,
    val note: String,
    val imagePath: String?,
    val isAbnormal: Boolean,
    @ColumnInfo(defaultValue = "''") val uid: String = ""
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = PetEntity::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("petId")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val petId: Long,
    val kind: String,
    val title: String,
    val lastDoneAt: Long?,
    val intervalDays: Int?,
    val intervalHours: Int?,
    val dose: String,
    val nextDueAt: Long,
    val enabled: Boolean,
    val note: String,
    @ColumnInfo(defaultValue = "''") val uid: String = ""
)

@Entity(tableName = "family_members")
data class FamilyMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val petUid: String,
    val name: String,
    val role: String,
    val addedAt: Long
)

@Entity(tableName = "activity_log")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val petUid: String,
    val actor: String,
    val action: String,
    val detail: String,
    val at: Long
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromUser: Boolean,
    val text: String,
    val at: Long
)

fun PetEntity.toModel() = Pet(
    id = id,
    name = name,
    species = enumOrDefault(species, Species.DOG),
    breed = breed,
    gender = enumOrDefault(gender, Gender.UNKNOWN),
    birthDate = birthDate,
    weightKg = weightKg,
    avatarPath = avatarPath,
    adoptionDate = adoptionDate,
    notes = notes,
    neutered = neutered,
    coatColor = coatColor,
    microchip = microchip,
    allergies = allergies,
    uid = uid,
    localRole = enumOrDefault(localRole, FamilyRole.OWNER),
    createdAt = createdAt
)

fun Pet.toEntity() = PetEntity(
    id = id,
    name = name,
    species = species.name,
    breed = breed,
    gender = gender.name,
    birthDate = birthDate,
    weightKg = weightKg,
    avatarPath = avatarPath,
    adoptionDate = adoptionDate,
    notes = notes,
    neutered = neutered,
    coatColor = coatColor,
    microchip = microchip,
    allergies = allergies,
    uid = uid,
    localRole = localRole.name,
    createdAt = createdAt
)

fun HealthEntryEntity.toModel() = HealthEntry(
    id = id,
    petId = petId,
    type = enumOrDefault(type, HealthEntryType.MEAL),
    occurredAt = occurredAt,
    amount = amount,
    note = note,
    imagePath = imagePath,
    isAbnormal = isAbnormal,
    uid = uid
)

fun HealthEntry.toEntity() = HealthEntryEntity(
    id = id,
    petId = petId,
    type = type.name,
    occurredAt = occurredAt,
    amount = amount,
    note = note,
    imagePath = imagePath,
    isAbnormal = isAbnormal,
    uid = uid
)

fun ReminderEntity.toModel() = Reminder(
    id = id,
    petId = petId,
    kind = enumOrDefault(kind, ReminderKind.CUSTOM),
    title = title,
    lastDoneAt = lastDoneAt,
    intervalDays = intervalDays,
    intervalHours = intervalHours,
    dose = dose,
    nextDueAt = nextDueAt,
    enabled = enabled,
    note = note,
    uid = uid
)

fun Reminder.toEntity() = ReminderEntity(
    id = id,
    petId = petId,
    kind = kind.name,
    title = title,
    lastDoneAt = lastDoneAt,
    intervalDays = intervalDays,
    intervalHours = intervalHours,
    dose = dose,
    nextDueAt = nextDueAt,
    enabled = enabled,
    note = note,
    uid = uid
)

fun FamilyMemberEntity.toModel() = FamilyMember(
    id = id,
    petUid = petUid,
    name = name,
    role = enumOrDefault(role, FamilyRole.EDITOR),
    addedAt = addedAt
)

fun FamilyMember.toEntity() = FamilyMemberEntity(
    id = id,
    petUid = petUid,
    name = name,
    role = role.name,
    addedAt = addedAt
)

fun ActivityEntity.toModel() = ActivityItem(
    id = id,
    petUid = petUid,
    actor = actor,
    action = action,
    detail = detail,
    at = at
)

fun ChatMessageEntity.toModel() = ChatMessage(
    id = id,
    fromUser = fromUser,
    text = text,
    at = at
)

fun ChatMessage.toEntity() = ChatMessageEntity(
    id = id,
    fromUser = fromUser,
    text = text,
    at = at
)

private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback
