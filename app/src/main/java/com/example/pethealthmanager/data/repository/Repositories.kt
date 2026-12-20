package com.example.pethealthmanager.data.repository

import com.example.pethealthmanager.data.model.ActivityItem
import com.example.pethealthmanager.data.model.ChatMessage
import com.example.pethealthmanager.data.model.FamilyMember
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryDraft
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.PetDraft
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface AuthResult {
    data object Success : AuthResult
    data object UserExists : AuthResult
    data object UnknownUser : AuthResult
    data object WrongPassword : AuthResult
}

interface AccountRepository {
    val currentUser: StateFlow<String?>

    suspend fun register(username: String, password: String): AuthResult
    suspend fun authenticate(username: String, password: String): AuthResult
    suspend fun logout()
}

interface PetRepository {
    val pets: StateFlow<List<Pet>>
    val selectedPetId: StateFlow<Long?>

    fun pet(id: Long): Pet?
    suspend fun petByUid(uid: String): Pet?
    fun selectPet(id: Long)
    suspend fun addPet(draft: PetDraft): Pet
    suspend fun updatePet(pet: Pet)
    suspend fun deletePet(id: Long)
    suspend fun updateWeight(petId: Long, weightKg: Double)
}

interface HealthRepository {
    fun observeEntries(petId: Long): Flow<List<HealthEntry>>
    suspend fun addEntry(petId: Long, draft: HealthEntryDraft): HealthEntry
    suspend fun deleteEntry(id: Long)
}

interface ReminderRepository {
    fun observeReminders(petId: Long): Flow<List<Reminder>>
    fun reminder(id: Long): Reminder?
    suspend fun addReminder(petId: Long, draft: ReminderDraft): Reminder
    suspend fun updateReminder(id: Long, draft: ReminderDraft): Reminder?
    suspend fun deleteReminder(id: Long)
    suspend fun markDone(id: Long, doneAt: Long): Reminder?
    suspend fun setEnabled(id: Long, enabled: Boolean): Reminder?
    suspend fun snooze(id: Long, until: Long): Reminder?
    suspend fun skip(id: Long, now: Long): Reminder?
    suspend fun applyMedicalRecord(
        petId: Long,
        type: HealthEntryType,
        occurredAt: Long,
        note: String = ""
    ): List<Reminder>

    /** Creates the missing vaccine, deworming and check-up reminders for a pet. */
    suspend fun generateCarePlan(petId: Long): List<Reminder>
}

/** Family members and the shared activity log, all kept on this device. */
interface FamilyRepository {
    fun observeMembers(petUid: String): Flow<List<FamilyMember>>
    fun observeActivity(petUid: String, limit: Int = 40): Flow<List<ActivityItem>>
    suspend fun listMembers(petUid: String): List<FamilyMember>
    suspend fun addMember(petUid: String, name: String, role: FamilyRole): FamilyMember
    suspend fun removeMember(id: Long)
    suspend fun updateMemberRole(id: Long, role: FamilyRole)
    suspend fun setLocalRole(petUid: String, role: FamilyRole)
    suspend fun logActivity(petUid: String, actor: String, action: String, detail: String, at: Long = System.currentTimeMillis())
}

interface ChatRepository {
    fun observeMessages(): Flow<List<ChatMessage>>
    suspend fun addMessage(fromUser: Boolean, text: String, at: Long = System.currentTimeMillis()): ChatMessage
    suspend fun clear()
}
