package com.example.pethealthmanager.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.BackupManager
import com.example.pethealthmanager.data.ExportOutcome
import com.example.pethealthmanager.data.ImportMode
import com.example.pethealthmanager.data.ImportOutcome
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.model.ActivityItem
import com.example.pethealthmanager.data.model.FamilyMember
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.repository.FamilyRepository
import com.example.pethealthmanager.data.repository.HealthRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.data.shareBackupFile
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.notifications.ReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the "restore from file" dialog while the user reviews a picked backup. */
data class ImportDialogState(
    val fileName: String,
    val content: String,
    val encrypted: Boolean,
    val familyPack: Boolean,
    val inviteCode: String?,
    val petNames: List<String>,
    val exportedAt: Long,
    val password: String = "",
    val mode: ImportMode = ImportMode.MERGE,
    val joinName: String = "",
    val joinRole: FamilyRole = FamilyRole.EDITOR,
    val error: String? = null
)

class FamilyViewModel(
    private val appContext: Context,
    private val petRepository: PetRepository,
    private val healthRepository: HealthRepository,
    private val reminderRepository: ReminderRepository,
    private val familyRepository: FamilyRepository,
    private val backupManager: BackupManager,
    private val scheduler: ReminderScheduler,
    private val settings: SettingsStore,
    private val messages: MessageBus
) : ViewModel() {

    val pets = petRepository.pets
    val selectedPetId = petRepository.selectedPetId

    val selectedPet: StateFlow<Pet?> = combine(pets, selectedPetId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val members: StateFlow<List<FamilyMember>> = selectedPet.flatMapLatest { pet ->
        if (pet == null) flowOf(emptyList()) else familyRepository.observeMembers(pet.uid)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activity: StateFlow<List<ActivityItem>> = selectedPet.flatMapLatest { pet ->
        if (pet == null) flowOf(emptyList()) else familyRepository.observeActivity(pet.uid, 40)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val autoBackup: StateFlow<Boolean> = settings.autoBackup
    val lastBackupAt: StateFlow<Long?> = settings.lastBackupAt

    var exportResult by mutableStateOf<ExportOutcome?>(null)
        private set
    var exportMessage by mutableStateOf<String?>(null)
        private set
    var importDialog by mutableStateOf<ImportDialogState?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private var ownerEnsuredFor: String? = null

    /** Makes sure the first owner of a pet appears in its family list. */
    fun ensureOwner(pet: Pet?) {
        if (pet == null || pet.localRole != FamilyRole.OWNER) return
        if (ownerEnsuredFor == pet.uid) return
        ownerEnsuredFor = pet.uid
        val uid = pet.uid
        viewModelScope.launch {
            if (familyRepository.listMembers(uid).isEmpty()) {
                familyRepository.addMember(uid, actor(), FamilyRole.OWNER)
            }
        }
    }

    // ---- Members ----

    fun addMember(name: String, role: FamilyRole) {
        val pet = selectedPet.value ?: return
        if (!requireOwner(pet)) return
        val clean = name.trim()
        if (clean.isEmpty()) {
            messages.show(AppLocale.l("Please enter the member's name."))
            return
        }
        viewModelScope.launch {
            if (familyRepository.listMembers(pet.uid).any { it.name.equals(clean, ignoreCase = true) }) {
                messages.show(AppLocale.f("%s is already a member.", clean))
                return@launch
            }
            familyRepository.addMember(pet.uid, clean, role)
            familyRepository.logActivity(pet.uid, actor(), "member_added", AppLocale.f("Added %s as %s", clean, role.label))
        }
    }

    fun removeMember(member: FamilyMember) {
        val pet = selectedPet.value ?: return
        if (!requireOwner(pet)) return
        viewModelScope.launch {
            familyRepository.removeMember(member.id)
            familyRepository.logActivity(pet.uid, actor(), "member_removed", AppLocale.f("Removed %s", member.name))
        }
    }

    fun changeMemberRole(member: FamilyMember, role: FamilyRole) {
        val pet = selectedPet.value ?: return
        if (!requireOwner(pet)) return
        if (member.role == role) return
        viewModelScope.launch {
            familyRepository.updateMemberRole(member.id, role)
            familyRepository.logActivity(pet.uid, actor(), "member_role_changed", AppLocale.f("%s is now %s", member.name, role.label))
        }
    }

    /** Switches what this device is allowed to do, to try out each family role. */
    fun changeLocalRole(role: FamilyRole) {
        val pet = selectedPet.value ?: return
        if (pet.localRole == role) return
        viewModelScope.launch {
            familyRepository.setLocalRole(pet.uid, role)
            familyRepository.logActivity(pet.uid, actor(), "local_role_changed", AppLocale.f("This device now acts as %s", role.label))
        }
    }

    private fun requireOwner(pet: Pet): Boolean {
        if (pet.localRole == FamilyRole.OWNER) return true
        messages.show(AppLocale.l("Only the owner can manage family members."))
        return false
    }

    // ---- Sharing and backup ----

    fun shareFamilyPack() {
        val pet = selectedPet.value ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val outcome = backupManager.exportFamilyPack(pet.uid, actor())
                if (outcome == null) {
                    messages.show(AppLocale.l("Could not create the family pack. Please try again."))
                } else {
                    exportResult = outcome
                    exportMessage = AppLocale.f("Family pack saved to %s", outcome.location)
                    familyRepository.logActivity(
                        pet.uid,
                        actor(),
                        "family_pack_exported",
                        AppLocale.f("Shared the family pack (invite code %s)", outcome.inviteCode.orEmpty())
                    )
                    shareBackupFile(appContext, outcome.uri, outcome.fileName)
                }
            } catch (_: Exception) {
                messages.show(AppLocale.l("Could not create the family pack. Please try again."))
            } finally {
                busy = false
            }
        }
    }

    fun createFullBackup(password: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val outcome = backupManager.exportFullBackup(password.ifBlank { null }, actor())
                exportResult = outcome
                exportMessage = AppLocale.f("Backup saved to %s", outcome.location)
                val kind = if (outcome.encrypted) AppLocale.l("encrypted") else AppLocale.l("unencrypted")
                selectedPet.value?.let { pet ->
                    familyRepository.logActivity(pet.uid, actor(), "backup_exported", AppLocale.f("Exported an %s backup", kind))
                }
            } catch (_: Exception) {
                messages.show(AppLocale.l("Could not create the backup. Please try again."))
            } finally {
                busy = false
            }
        }
    }

    fun shareLastExport() {
        val outcome = exportResult ?: return
        shareBackupFile(appContext, outcome.uri, outcome.fileName)
    }

    fun dismissExportResult() {
        exportResult = null
        exportMessage = null
    }

    fun onPickImportFile(uri: Uri) {
        viewModelScope.launch {
            val text = backupManager.readText(uri)
            if (text == null) {
                messages.show(AppLocale.l("Could not read the selected file."))
                return@launch
            }
            val preview = backupManager.preview(text)
            if (preview == null) {
                messages.show(AppLocale.l("This file is not a valid Pet Health Manager backup."))
                return@launch
            }
            val fileName = backupManager.displayName(uri)?.takeIf { it.isNotBlank() }
                ?: AppLocale.l("Backup file")
            importDialog = ImportDialogState(
                fileName = fileName,
                content = text,
                encrypted = preview.encrypted,
                familyPack = preview.familyPack,
                inviteCode = preview.inviteCode,
                petNames = preview.petNames,
                exportedAt = preview.exportedAt,
                joinName = actor(),
                joinRole = FamilyRole.EDITOR
            )
        }
    }

    fun updateImportDialog(transform: (ImportDialogState) -> ImportDialogState) {
        importDialog = importDialog?.let(transform)
    }

    fun dismissImportDialog() {
        if (!busy) importDialog = null
    }

    fun confirmImport() {
        val dialog = importDialog ?: return
        if (busy) return
        if (dialog.encrypted && dialog.password.isBlank()) {
            importDialog = dialog.copy(error = AppLocale.l("Please enter the backup password."))
            return
        }
        val joinRole = if (dialog.familyPack) dialog.joinRole else FamilyRole.OWNER
        busy = true
        viewModelScope.launch {
            when (val outcome = backupManager.importBackup(
                text = dialog.content,
                password = dialog.password.ifBlank { null },
                mode = dialog.mode,
                joinRole = joinRole
            )) {
                is ImportOutcome.Success -> {
                    val summary = outcome.summary
                    finishImport(dialog, summary, joinRole)
                }
                ImportOutcome.WrongPassword ->
                    importDialog = dialog.copy(error = AppLocale.l("Wrong password. Please try again."))
                is ImportOutcome.Failure ->
                    importDialog = dialog.copy(error = AppLocale.l("This file is not a valid Pet Health Manager backup."))
            }
            busy = false
        }
    }

    private suspend fun finishImport(dialog: ImportDialogState, summary: com.example.pethealthmanager.data.ImportSummary, joinRole: FamilyRole) {
        // Re-schedule reminders that came with the imported pets.
        summary.importedPetUids.forEach { uid ->
            val pet = petRepository.petByUid(uid) ?: return@forEach
            reminderRepository.observeReminders(pet.id).first().forEach { reminder ->
                scheduler.schedule(reminder, pet.name)
            }
        }
        // If the previously selected pet no longer exists, pick the first imported one.
        val current = selectedPet.value
        if (current == null || current.uid !in summary.importedPetUids) {
            summary.importedPetIds.firstOrNull()?.let { petRepository.selectPet(it) }
        }

        if (summary.familyPack) {
            val firstUid = summary.importedPetUids.firstOrNull()
            if (firstUid != null) {
                val joinName = dialog.joinName.trim().ifBlank { actor() }
                val syncedExisting = summary.petsUpdated > 0
                if (!syncedExisting && joinRole != FamilyRole.OWNER) {
                    val already = familyRepository.listMembers(firstUid).any { it.name.equals(joinName, ignoreCase = true) }
                    if (!already) familyRepository.addMember(firstUid, joinName, joinRole)
                }
                familyRepository.logActivity(
                    firstUid,
                    joinName,
                    if (syncedExisting) "family_synced" else "family_joined",
                    if (syncedExisting) {
                        AppLocale.f("Merged family changes from the shared pack (%d new records, %d new reminders)", summary.entriesAdded, summary.remindersAdded)
                    } else {
                        AppLocale.f("Joined the family as %s (%d records, %d reminders imported)", joinRole.label, summary.entriesAdded, summary.remindersAdded)
                    }
                )
            }
        } else {
            summary.importedPetUids.forEach { uid ->
                familyRepository.logActivity(
                    uid,
                    actor(),
                    "backup_imported",
                    AppLocale.f("Restored from backup (%d pets, %d records, %d reminders)", summary.petsAdded + summary.petsUpdated, summary.entriesAdded, summary.remindersAdded)
                )
            }
        }

        importDialog = null
        messages.show(
            AppLocale.f(
                "Import complete: %d pets, %d records, %d reminders.",
                summary.petsAdded + summary.petsUpdated,
                summary.entriesAdded,
                summary.remindersAdded
            )
        )
    }

    fun setAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            settings.setAutoBackup(enabled)
            BackupManager.setAutoBackupScheduled(appContext, enabled)
            if (enabled) {
                try {
                    backupManager.runAutoBackup(actor())
                    messages.show(AppLocale.l("Automatic backup is on. A backup was saved to the app's backup folder."))
                } catch (_: Exception) {
                    messages.show(AppLocale.l("Automatic backup is on, but the first backup failed."))
                }
            }
        }
    }

    private fun actor(): String = settings.currentUser.value ?: AppLocale.l("Local user")
}
