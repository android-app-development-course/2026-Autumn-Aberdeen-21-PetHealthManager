package com.example.pethealthmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.model.ReminderDraft
import com.example.pethealthmanager.data.repository.FamilyRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.notifications.ReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RemindersViewModel(
    private val petRepository: PetRepository,
    private val reminderRepository: ReminderRepository,
    private val familyRepository: FamilyRepository,
    private val scheduler: ReminderScheduler,
    private val settings: SettingsStore,
    private val messages: MessageBus
) : ViewModel() {

    private val selectedPetId = petRepository.selectedPetId

    val selectedPet: StateFlow<Pet?> = combine(petRepository.pets, selectedPetId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val reminders: StateFlow<List<Reminder>> = selectedPetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else reminderRepository.observeReminders(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun reminder(id: Long): Reminder? = reminderRepository.reminder(id)

    fun addReminder(draft: ReminderDraft) {
        val petId = selectedPetId.value ?: return
        if (!canEdit(petId)) return
        viewModelScope.launch {
            val pet = petRepository.pet(petId)
            val petName = pet?.name.orEmpty()
            val reminder = reminderRepository.addReminder(petId, draft)
            scheduler.schedule(reminder, petName)
            log(pet, "reminder_added", AppLocale.f("Added reminder %s", reminder.title))
        }
    }

    fun updateReminder(id: Long, draft: ReminderDraft) {
        val current = reminderRepository.reminder(id) ?: return
        if (!canEdit(current.petId)) return
        viewModelScope.launch {
            val updated = reminderRepository.updateReminder(id, draft) ?: return@launch
            val pet = petRepository.pet(updated.petId)
            val petName = pet?.name.orEmpty()
            if (updated.enabled) scheduler.schedule(updated, petName) else scheduler.cancel(updated.id)
            log(pet, "reminder_updated", AppLocale.f("Updated reminder %s", updated.title))
        }
    }

    fun deleteReminder(reminder: Reminder) {
        if (!canEdit(reminder.petId)) return
        viewModelScope.launch {
            val pet = petRepository.pet(reminder.petId)
            scheduler.cancel(reminder.id)
            reminderRepository.deleteReminder(reminder.id)
            log(pet, "reminder_deleted", AppLocale.f("Deleted reminder %s", reminder.title))
        }
    }

    fun markDone(reminder: Reminder) {
        if (!canEdit(reminder.petId)) return
        viewModelScope.launch {
            val updated = reminderRepository.markDone(reminder.id, System.currentTimeMillis()) ?: return@launch
            val pet = petRepository.pet(updated.petId)
            val petName = pet?.name.orEmpty()
            scheduler.schedule(updated, petName)
            log(pet, "reminder_done", AppLocale.f("Completed %s", updated.title))
        }
    }

    fun setEnabled(reminder: Reminder, enabled: Boolean) {
        if (!canEdit(reminder.petId)) return
        viewModelScope.launch {
            val updated = reminderRepository.setEnabled(reminder.id, enabled) ?: return@launch
            val pet = petRepository.pet(updated.petId)
            val petName = pet?.name.orEmpty()
            if (enabled) scheduler.schedule(updated, petName) else scheduler.cancel(reminder.id)
            log(
                pet,
                if (enabled) "reminder_resumed" else "reminder_paused",
                AppLocale.f(if (enabled) "Resumed %s" else "Paused %s", updated.title)
            )
        }
    }

    /** Pushes the reminder one more day away from now (or from its due date). */
    fun snooze(reminder: Reminder) {
        if (!canEdit(reminder.petId)) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val until = maxOf(reminder.nextDueAt, now) + SNOOZE_MS
            val updated = reminderRepository.snooze(reminder.id, until) ?: return@launch
            val pet = petRepository.pet(updated.petId)
            val petName = pet?.name.orEmpty()
            scheduler.schedule(updated, petName)
            log(pet, "reminder_snoozed", AppLocale.f("Snoozed %s by 1 day", updated.title))
        }
    }

    /** Skips the current occurrence and moves a recurring reminder to its next cycle. */
    fun skip(reminder: Reminder) {
        if (!canEdit(reminder.petId)) return
        viewModelScope.launch {
            val updated = reminderRepository.skip(reminder.id, System.currentTimeMillis()) ?: return@launch
            val pet = petRepository.pet(updated.petId)
            val petName = pet?.name.orEmpty()
            if (updated.enabled) scheduler.schedule(updated, petName) else scheduler.cancel(updated.id)
            log(pet, "reminder_skipped", AppLocale.f("Skipped %s", updated.title))
        }
    }

    fun generateCarePlan(onCreated: (Int) -> Unit = {}) {
        val petId = selectedPetId.value ?: return
        if (!canEdit(petId)) return
        viewModelScope.launch {
            val pet = petRepository.pet(petId)
            val petName = pet?.name.orEmpty()
            val created = reminderRepository.generateCarePlan(petId)
            created.forEach { scheduler.schedule(it, petName) }
            if (created.isNotEmpty()) {
                log(pet, "plan_generated", AppLocale.f("Generated %d care reminders", created.size))
            }
            onCreated(created.size)
        }
    }

    private fun canEdit(petId: Long): Boolean {
        val pet = petRepository.pet(petId) ?: return true
        if (pet.localRole.canEdit) return true
        messages.show(AppLocale.l(PetsViewModel.VIEW_ONLY_MESSAGE))
        return false
    }

    private fun log(pet: Pet?, action: String, detail: String) {
        val uid = pet?.uid ?: return
        val actor = settings.currentUser.value ?: AppLocale.l("Local user")
        viewModelScope.launch { familyRepository.logActivity(uid, actor, action, detail) }
    }

    private companion object {
        const val SNOOZE_MS = 24L * 3_600_000L
    }
}
