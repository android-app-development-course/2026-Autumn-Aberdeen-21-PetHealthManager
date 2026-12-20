package com.example.pethealthmanager.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.example.pethealthmanager.data.PasswordHasher
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.local.AccountEntity
import com.example.pethealthmanager.data.local.ActivityEntity
import com.example.pethealthmanager.data.local.ChatMessageEntity
import com.example.pethealthmanager.data.local.FamilyMemberEntity
import com.example.pethealthmanager.data.local.PetHealthDatabase
import com.example.pethealthmanager.data.local.toEntity
import com.example.pethealthmanager.data.local.toModel
import com.example.pethealthmanager.data.model.ActivityItem
import com.example.pethealthmanager.data.model.ChatMessage
import com.example.pethealthmanager.data.model.DEWORMING_KINDS
import com.example.pethealthmanager.data.model.FamilyMember
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryDraft
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.PetDraft
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderDraft
import com.example.pethealthmanager.data.model.ReminderKind
import com.example.pethealthmanager.domain.ReminderPlanner
import com.example.pethealthmanager.util.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Room + DataStore implementation of every repository interface.
 * Flows exposed as StateFlow are collected eagerly for the lifetime of the
 * process, so synchronous lookups such as pet(id) and reminder(id) always see
 * the latest database state.
 */
class RoomRepository(
    private val database: PetHealthDatabase,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    private val passwordHasher: PasswordHasher = PasswordHasher()
) : AccountRepository, PetRepository, HealthRepository, ReminderRepository, FamilyRepository, ChatRepository {

    private val accountDao = database.accountDao()
    private val petDao = database.petDao()
    private val healthDao = database.healthDao()
    private val reminderDao = database.reminderDao()
    private val familyDao = database.familyDao()
    private val chatDao = database.chatDao()

    // ---- Accounts ----

    override val currentUser: StateFlow<String?> = settings.currentUser

    override suspend fun register(username: String, password: String): AuthResult {
        if (accountDao.find(username) != null) return AuthResult.UserExists
        val hashed = withContext(Dispatchers.Default) { passwordHasher.hash(password) }
        val account = AccountEntity(
            username = username,
            passwordHash = hashed.hash,
            salt = hashed.salt,
            iterations = hashed.iterations,
            algorithm = hashed.algorithm,
            createdAt = System.currentTimeMillis()
        )
        return try {
            accountDao.insert(account)
            AuthResult.Success
        } catch (_: SQLiteConstraintException) {
            AuthResult.UserExists
        }
    }

    override suspend fun authenticate(username: String, password: String): AuthResult {
        val account = accountDao.find(username) ?: return AuthResult.UnknownUser
        val matches = withContext(Dispatchers.Default) {
            passwordHasher.verify(
                password = password,
                expectedHash = account.passwordHash,
                salt = account.salt,
                iterations = account.iterations,
                algorithm = account.algorithm
            )
        }
        if (!matches) return AuthResult.WrongPassword
        settings.setCurrentUser(username)
        return AuthResult.Success
    }

    override suspend fun logout() {
        settings.setCurrentUser(null)
    }

    // ---- Pets ----

    private val _pets: StateFlow<List<Pet>> = petDao.observeAll()
        .map { rows -> rows.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val pets: StateFlow<List<Pet>> = _pets

    override val selectedPetId: StateFlow<Long?> = settings.selectedPetId

    override fun pet(id: Long): Pet? = _pets.value.firstOrNull { it.id == id }

    override suspend fun petByUid(uid: String): Pet? = petDao.findByUid(uid)?.toModel()

    override fun selectPet(id: Long) {
        if (_pets.value.any { it.id == id }) {
            scope.launch { settings.setSelectedPetId(id) }
        }
    }

    override suspend fun addPet(draft: PetDraft): Pet {
        val now = System.currentTimeMillis()
        val entity = Pet(
            id = 0,
            name = draft.name,
            species = draft.species,
            breed = draft.breed,
            gender = draft.gender,
            birthDate = draft.birthDate,
            weightKg = draft.weightKg,
            avatarPath = draft.avatarPath,
            adoptionDate = draft.adoptionDate,
            notes = draft.notes,
            neutered = draft.neutered,
            coatColor = draft.coatColor,
            microchip = draft.microchip,
            allergies = draft.allergies,
            createdAt = now,
            uid = newUid()
        ).toEntity()
        val newId = petDao.insert(entity)
        settings.setSelectedPetId(newId)
        return petDao.find(newId)?.toModel() ?: entity.copy(id = newId).toModel()
    }

    override suspend fun updatePet(pet: Pet) {
        petDao.update(pet.toEntity())
    }

    override suspend fun deletePet(id: Long) {
        val uid = petDao.find(id)?.uid
        // Health entries and reminders are removed by the foreign key cascade.
        petDao.delete(id)
        if (uid != null) {
            familyDao.deleteMembersForPet(uid)
            familyDao.deleteActivityForPet(uid)
        }
        if (settings.selectedPetId.value == id) {
            settings.setSelectedPetId(null)
        }
    }

    override suspend fun updateWeight(petId: Long, weightKg: Double) {
        petDao.updateWeight(petId, weightKg)
    }

    // ---- Health entries ----

    override fun observeEntries(petId: Long): Flow<List<HealthEntry>> =
        healthDao.observeForPet(petId).map { rows -> rows.map { it.toModel() } }

    override suspend fun addEntry(petId: Long, draft: HealthEntryDraft): HealthEntry {
        val entity = HealthEntry(
            id = 0,
            petId = petId,
            type = draft.type,
            occurredAt = draft.occurredAt,
            amount = draft.amount,
            note = draft.note,
            imagePath = draft.imagePath,
            isAbnormal = draft.isAbnormal,
            uid = newUid()
        ).toEntity()
        val newId = healthDao.insert(entity)
        return entity.copy(id = newId).toModel()
    }

    override suspend fun deleteEntry(id: Long) {
        healthDao.delete(id)
    }

    // ---- Reminders ----

    private val _reminders: StateFlow<List<Reminder>> = reminderDao.observeAll()
        .map { rows -> rows.map { it.toModel() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun observeReminders(petId: Long): Flow<List<Reminder>> =
        reminderDao.observeForPet(petId).map { rows -> rows.map { it.toModel() } }

    override fun reminder(id: Long): Reminder? = _reminders.value.firstOrNull { it.id == id }

    override suspend fun addReminder(petId: Long, draft: ReminderDraft): Reminder {
        val entity = Reminder(
            id = 0,
            petId = petId,
            kind = draft.kind,
            title = draft.title,
            lastDoneAt = draft.lastDoneAt,
            intervalDays = draft.intervalDays,
            intervalHours = draft.intervalHours,
            dose = draft.dose,
            nextDueAt = nextDue(draft.lastDoneAt, draft.intervalDays, draft.intervalHours),
            enabled = draft.enabled,
            note = draft.note,
            uid = newUid()
        ).toEntity()
        val newId = reminderDao.insert(entity)
        return entity.copy(id = newId).toModel()
    }

    override suspend fun updateReminder(id: Long, draft: ReminderDraft): Reminder? {
        val current = reminderDao.find(id)?.toModel() ?: return null
        val updated = current.copy(
            kind = draft.kind,
            title = draft.title,
            lastDoneAt = draft.lastDoneAt,
            intervalDays = draft.intervalDays,
            intervalHours = draft.intervalHours,
            dose = draft.dose,
            nextDueAt = nextDue(draft.lastDoneAt, draft.intervalDays, draft.intervalHours),
            enabled = draft.enabled,
            note = draft.note
        )
        reminderDao.update(updated.toEntity())
        return updated
    }

    override suspend fun deleteReminder(id: Long) {
        reminderDao.delete(id)
    }

    override suspend fun markDone(id: Long, doneAt: Long): Reminder? {
        val current = reminderDao.find(id)?.toModel() ?: return null
        val updated = current.copy(
            lastDoneAt = doneAt,
            nextDueAt = nextDue(doneAt, current.intervalDays, current.intervalHours)
        )
        reminderDao.update(updated.toEntity())
        return updated
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean): Reminder? {
        val current = reminderDao.find(id)?.toModel() ?: return null
        val updated = current.copy(enabled = enabled)
        reminderDao.update(updated.toEntity())
        return updated
    }

    override suspend fun snooze(id: Long, until: Long): Reminder? {
        val current = reminderDao.find(id)?.toModel() ?: return null
        val updated = current.copy(nextDueAt = until)
        reminderDao.update(updated.toEntity())
        return updated
    }

    override suspend fun skip(id: Long, now: Long): Reminder? {
        val current = reminderDao.find(id)?.toModel() ?: return null
        val step = intervalMillis(current.intervalDays, current.intervalHours)
        val updated = if (step <= 0L) {
            // A one-off reminder has no next occurrence, so it is paused instead.
            current.copy(enabled = false)
        } else {
            val base = maxOf(current.nextDueAt, now)
            current.copy(nextDueAt = base + step)
        }
        reminderDao.update(updated.toEntity())
        return updated
    }

    override suspend fun applyMedicalRecord(
        petId: Long,
        type: HealthEntryType,
        occurredAt: Long,
        note: String
    ): List<Reminder> {
        val matches: (Reminder) -> Boolean = when (type) {
            HealthEntryType.VACCINE -> { reminder ->
                reminder.kind == ReminderKind.VACCINE &&
                    (note.isBlank() || note.contains(reminder.title.trim(), ignoreCase = true))
            }
            HealthEntryType.DEWORMING -> { reminder -> reminder.kind in DEWORMING_KINDS }
            else -> return emptyList()
        }
        val changed = mutableListOf<Reminder>()
        reminderDao.listForPet(petId)
            .map { it.toModel() }
            .filter { matches(it) }
            .forEach { current ->
                val updated = current.copy(
                    lastDoneAt = occurredAt,
                    nextDueAt = nextDue(occurredAt, current.intervalDays, current.intervalHours)
                )
                reminderDao.update(updated.toEntity())
                changed += updated
            }
        return changed
    }

    override suspend fun generateCarePlan(petId: Long): List<Reminder> {
        val pet = petDao.find(petId)?.toModel() ?: return emptyList()
        val existing = reminderDao.listForPet(petId).map { it.toModel() }
        val entries = healthDao.listForPet(petId).map { it.toModel() }
        val drafts = ReminderPlanner.buildCarePlan(pet, existing, entries)
        val created = mutableListOf<Reminder>()
        drafts.forEach { draft ->
            val entity = Reminder(
                id = 0,
                petId = petId,
                kind = draft.kind,
                title = draft.title,
                lastDoneAt = draft.lastDoneAt,
                intervalDays = draft.intervalDays,
                intervalHours = draft.intervalHours,
                dose = draft.dose,
                nextDueAt = nextDue(draft.lastDoneAt, draft.intervalDays, draft.intervalHours),
                enabled = draft.enabled,
                note = draft.note,
                uid = newUid()
            ).toEntity()
            val newId = reminderDao.insert(entity)
            created += entity.copy(id = newId).toModel()
        }
        return created
    }

    // ---- Family sharing ----

    override fun observeMembers(petUid: String): Flow<List<FamilyMember>> =
        familyDao.observeMembers(petUid).map { rows -> rows.map { it.toModel() } }

    override fun observeActivity(petUid: String, limit: Int): Flow<List<ActivityItem>> =
        familyDao.observeActivity(petUid, limit).map { rows -> rows.map { it.toModel() } }

    override suspend fun listMembers(petUid: String): List<FamilyMember> =
        familyDao.listMembers(petUid).map { it.toModel() }

    override suspend fun addMember(petUid: String, name: String, role: FamilyRole): FamilyMember {
        val entity = FamilyMemberEntity(
            petUid = petUid,
            name = name,
            role = role.name,
            addedAt = System.currentTimeMillis()
        )
        val newId = familyDao.insertMember(entity)
        return entity.copy(id = newId).toModel()
    }

    override suspend fun removeMember(id: Long) {
        familyDao.deleteMember(id)
    }

    override suspend fun updateMemberRole(id: Long, role: FamilyRole) {
        familyDao.updateMemberRole(id, role.name)
    }

    override suspend fun setLocalRole(petUid: String, role: FamilyRole) {
        petDao.updateLocalRole(petUid, role.name)
    }

    override suspend fun logActivity(petUid: String, actor: String, action: String, detail: String, at: Long) {
        if (petUid.isBlank()) return
        familyDao.insertActivity(
            ActivityEntity(petUid = petUid, actor = actor, action = action, detail = detail, at = at)
        )
    }

    // ---- AI chat ----

    override fun observeMessages(): Flow<List<ChatMessage>> =
        chatDao.observeAll().map { rows -> rows.map { it.toModel() } }

    override suspend fun addMessage(fromUser: Boolean, text: String, at: Long): ChatMessage {
        val entity = ChatMessageEntity(fromUser = fromUser, text = text, at = at)
        val newId = chatDao.insert(entity)
        return entity.copy(id = newId).toModel()
    }

    override suspend fun clear() {
        chatDao.clear()
    }

    private fun newUid(): String = UUID.randomUUID().toString().replace("-", "")

    private fun intervalMillis(intervalDays: Int?, intervalHours: Int?): Long = when {
        intervalHours != null -> intervalHours * 3_600_000L
        intervalDays != null -> intervalDays * 86_400_000L
        else -> 0L
    }

    private fun nextDue(lastDoneAt: Long?, intervalDays: Int?, intervalHours: Int?): Long =
        if (lastDoneAt == null) {
            // No previous dose recorded: the reminder is due right away so the owner can confirm it.
            Dates.startOfDay(System.currentTimeMillis())
        } else {
            lastDoneAt + intervalMillis(intervalDays, intervalHours)
        }
}
