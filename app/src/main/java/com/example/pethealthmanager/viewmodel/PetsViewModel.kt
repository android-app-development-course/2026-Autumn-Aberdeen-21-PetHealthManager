package com.example.pethealthmanager.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.ImageStorage
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.model.PetDraft
import com.example.pethealthmanager.data.repository.FamilyRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.notifications.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PetsViewModel(
    private val petRepository: PetRepository,
    private val reminderRepository: ReminderRepository,
    private val familyRepository: FamilyRepository,
    private val imageStorage: ImageStorage,
    private val scheduler: ReminderScheduler,
    private val settings: SettingsStore,
    private val messages: MessageBus
) : ViewModel() {

    val pets = petRepository.pets
    val selectedPetId = petRepository.selectedPetId

    val selectedPet: StateFlow<Pet?> = combine(pets, selectedPetId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectPet(id: Long) = petRepository.selectPet(id)

    fun pet(id: Long): Pet? = petRepository.pet(id)

    /** Saves the profile, then builds the species/age based care plan for it. */
    fun addPet(draft: PetDraft) {
        viewModelScope.launch {
            val pet = petRepository.addPet(draft)
            val plan = reminderRepository.generateCarePlan(pet.id)
            plan.forEach { scheduler.schedule(it, pet.name) }
            familyRepository.addMember(pet.uid, actor(), FamilyRole.OWNER)
            familyRepository.logActivity(
                pet.uid,
                actor(),
                "pet_added",
                AppLocale.f("Added pet %s", pet.name)
            )
        }
    }

    fun updatePet(pet: Pet) {
        if (!pet.localRole.canEdit) {
            messages.show(AppLocale.l(VIEW_ONLY_MESSAGE))
            return
        }
        viewModelScope.launch {
            val previousAvatar = petRepository.pet(pet.id)?.avatarPath
            petRepository.updatePet(pet)
            if (previousAvatar != null && previousAvatar != pet.avatarPath) {
                imageStorage.delete(previousAvatar)
            }
            familyRepository.logActivity(
                pet.uid,
                actor(),
                "pet_updated",
                AppLocale.f("Updated %s's profile", pet.name)
            )
        }
    }

    fun deletePet(pet: Pet) {
        if (!pet.localRole.canEdit) {
            messages.show(AppLocale.l(VIEW_ONLY_MESSAGE))
            return
        }
        viewModelScope.launch {
            scheduler.cancelForPet(pet.id)
            imageStorage.delete(pet.avatarPath)
            petRepository.deletePet(pet.id)
        }
    }

    fun importImage(uri: Uri, onReady: (String?) -> Unit) {
        viewModelScope.launch {
            onReady(imageStorage.import(uri))
        }
    }

    private fun actor(): String = settings.currentUser.value ?: AppLocale.l("Local user")

    companion object {
        const val VIEW_ONLY_MESSAGE = "View-only access: this family member cannot make changes."
    }
}
