package com.example.pethealthmanager.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.ExportManager
import com.example.pethealthmanager.data.ImageStorage
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.model.HealthEntry
import com.example.pethealthmanager.data.model.HealthEntryDraft
import com.example.pethealthmanager.data.model.HealthEntryType
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.Reminder
import com.example.pethealthmanager.data.repository.FamilyRepository
import com.example.pethealthmanager.data.repository.HealthRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.domain.CareInsights
import com.example.pethealthmanager.domain.HealthInsights
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.notifications.ReminderScheduler
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HealthViewModel(
    private val petRepository: PetRepository,
    private val healthRepository: HealthRepository,
    private val reminderRepository: ReminderRepository,
    private val familyRepository: FamilyRepository,
    private val scheduler: ReminderScheduler,
    private val imageStorage: ImageStorage,
    private val exportManager: ExportManager,
    private val settings: SettingsStore,
    private val messages: MessageBus
) : ViewModel() {

    private val selectedPetId = petRepository.selectedPetId

    val selectedPet: StateFlow<Pet?> = combine(petRepository.pets, selectedPetId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<HealthEntry>> = selectedPetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else healthRepository.observeEntries(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val reminders: StateFlow<List<Reminder>> = selectedPetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else reminderRepository.observeReminders(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val insights: StateFlow<CareInsights?> = combine(selectedPet, entries, reminders) { pet, petEntries, petReminders ->
        pet?.let { HealthInsights.compute(it, petEntries, petReminders) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addEntry(draft: HealthEntryDraft) {
        val petId = selectedPetId.value ?: return
        val pet = petRepository.pet(petId)
        if (pet != null && !pet.localRole.canEdit) {
            messages.show(AppLocale.l(PetsViewModel.VIEW_ONLY_MESSAGE))
            return
        }
        viewModelScope.launch {
            healthRepository.addEntry(petId, draft)

            if (draft.type == HealthEntryType.WEIGHT && draft.amount != null && draft.amount > 0) {
                petRepository.updateWeight(petId, draft.amount)
            }

            if (draft.type == HealthEntryType.VACCINE || draft.type == HealthEntryType.DEWORMING) {
                val petName = pet?.name.orEmpty()
                reminderRepository
                    .applyMedicalRecord(petId, draft.type, draft.occurredAt, draft.note)
                    .forEach { scheduler.schedule(it, petName) }
            }

            log(pet, "record_added", AppLocale.f("Added %s record", draft.type.label))
        }
    }

    fun deleteEntry(entry: HealthEntry) {
        val pet = petRepository.pet(entry.petId)
        if (pet != null && !pet.localRole.canEdit) {
            messages.show(AppLocale.l(PetsViewModel.VIEW_ONLY_MESSAGE))
            return
        }
        viewModelScope.launch {
            imageStorage.delete(entry.imagePath)
            healthRepository.deleteEntry(entry.id)
            log(pet, "record_deleted", AppLocale.f("Deleted %s record", entry.type.label))
        }
    }

    private fun log(pet: Pet?, action: String, detail: String) {
        val uid = pet?.uid ?: return
        val actor = settings.currentUser.value ?: AppLocale.l("Local user")
        viewModelScope.launch { familyRepository.logActivity(uid, actor, action, detail) }
    }

    fun importImage(uri: Uri, onReady: (String?) -> Unit) {
        viewModelScope.launch {
            onReady(imageStorage.import(uri))
        }
    }

    fun exportPdf(onReady: (File?) -> Unit) {
        viewModelScope.launch {
            val pet = selectedPet.value ?: return@launch onReady(null)
            val petEntries = entries.value
            val petReminders = reminders.value
            val summary = HealthInsights.compute(pet, petEntries, petReminders)
            val file = try {
                exportManager.exportPdf(pet, petEntries, petReminders, summary)
            } catch (_: Exception) {
                null
            }
            onReady(file)
        }
    }

    fun exportCsv(onReady: (File?) -> Unit) {
        viewModelScope.launch {
            val pet = selectedPet.value ?: return@launch onReady(null)
            val file = try {
                exportManager.exportCsv(pet, entries.value)
            } catch (_: Exception) {
                null
            }
            onReady(file)
        }
    }
}
