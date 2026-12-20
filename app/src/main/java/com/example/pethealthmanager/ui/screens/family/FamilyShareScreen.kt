package com.example.pethealthmanager.ui.screens.family

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pethealthmanager.data.BackupManager
import com.example.pethealthmanager.data.ImportMode
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.i18n.actionLabel
import com.example.pethealthmanager.i18n.l
import com.example.pethealthmanager.i18n.lf
import com.example.pethealthmanager.ui.components.FormScreen
import com.example.pethealthmanager.ui.components.GradientButton
import com.example.pethealthmanager.ui.components.HintNote
import com.example.pethealthmanager.ui.components.PetAvatar
import com.example.pethealthmanager.ui.components.PetTextField
import com.example.pethealthmanager.ui.components.PillChip
import com.example.pethealthmanager.ui.components.SectionCard
import com.example.pethealthmanager.ui.components.SoftButton
import com.example.pethealthmanager.ui.theme.Coral
import com.example.pethealthmanager.ui.theme.CreamDeep
import com.example.pethealthmanager.ui.theme.ErrorInk
import com.example.pethealthmanager.ui.theme.Ink
import com.example.pethealthmanager.ui.theme.InkSoft
import com.example.pethealthmanager.ui.theme.Mango
import com.example.pethealthmanager.ui.theme.Paper
import com.example.pethealthmanager.util.Dates
import com.example.pethealthmanager.viewmodel.FamilyViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyShareScreen(
    viewModel: FamilyViewModel,
    onBack: () -> Unit
) {
    val pet by viewModel.selectedPet.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val autoBackup by viewModel.autoBackup.collectAsStateWithLifecycle()
    val lastBackupAt by viewModel.lastBackupAt.collectAsStateWithLifecycle()
    val busy = viewModel.busy
    val exportResult = viewModel.exportResult
    val exportMessage = viewModel.exportMessage
    val importDialog = viewModel.importDialog

    var newMemberName by rememberSaveable { mutableStateOf("") }
    var newMemberRole by rememberSaveable { mutableStateOf(FamilyRole.EDITOR) }
    var backupPassword by rememberSaveable { mutableStateOf("") }

    val openDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.onPickImportFile(uri)
    }

    LaunchedEffect(pet?.uid, members) {
        viewModel.ensureOwner(pet)
    }

    FormScreen(
        title = l("Family sharing & backup"),
        kicker = l("FAMILY & BACKUP"),
        onBack = onBack
    ) {
        val currentPet = pet
        if (currentPet == null) {
            SectionCard(padding = 18.dp) {
                Text(l("No pet profile yet"), style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    l("Create a pet profile in the Pets tab first, then come back to share it with your family."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
            Spacer(Modifier.height(14.dp))
        } else {
            val isOwner = currentPet.localRole == FamilyRole.OWNER

            // ---- Local role ----
            SectionCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PetAvatar(pet = currentPet, size = 52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(currentPet.name, style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(
                            l("Local role on this device") + ": " + currentPet.localRole.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSoft
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(l("THIS DEVICE'S ROLE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FamilyRole.entries.forEach { role ->
                        PillChip(
                            text = role.label,
                            selected = currentPet.localRole == role,
                            onClick = { viewModel.changeLocalRole(role) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    l("Owner: manage members and edit everything. Editor: add and edit records and reminders. Viewer: read only."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
                Spacer(Modifier.height(10.dp))
                HintNote(l("For demonstration you can switch this device's role to see how each permission behaves."))
            }

            Spacer(Modifier.height(14.dp))

            // ---- Members ----
            SectionCard(padding = 18.dp) {
                Text(l("Family members"), style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(6.dp))
                if (members.isEmpty()) {
                    Text(l("No members yet."), style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                }
                members.forEachIndexed { index, member ->
                    if (index > 0) HorizontalDivider(color = CreamDeep, modifier = Modifier.padding(vertical = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                member.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink
                            )
                            Text(
                                lf("Joined %s", Dates.formatDate(member.addedAt)) + " · " + member.role.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSoft
                            )
                        }
                        if (isOwner) {
                            SoftButton(
                                text = l("REMOVE"),
                                onClick = { viewModel.removeMember(member) },
                                accent = ErrorInk
                            )
                        }
                    }
                    if (isOwner) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FamilyRole.entries.forEach { role ->
                                PillChip(
                                    text = role.label,
                                    selected = member.role == role,
                                    onClick = { viewModel.changeMemberRole(member, role) }
                                )
                            }
                        }
                    }
                }

                if (isOwner) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = CreamDeep)
                    Spacer(Modifier.height(12.dp))
                    PetTextField(
                        label = l("MEMBER NAME"),
                        value = newMemberName,
                        onValueChange = { newMemberName = it },
                        placeholder = l("e.g. Mum"),
                        imeAction = ImeAction.Done,
                        onDone = {
                            viewModel.addMember(newMemberName, newMemberRole)
                            newMemberName = ""
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(l("PERMISSION"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FamilyRole.entries.forEach { role ->
                            PillChip(
                                text = role.label,
                                selected = newMemberRole == role,
                                onClick = { newMemberRole = role }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SoftButton(
                        text = l("Add member"),
                        onClick = {
                            viewModel.addMember(newMemberName, newMemberRole)
                            newMemberName = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                    HintNote(l("Only the owner can manage family members."))
                }
            }

            Spacer(Modifier.height(14.dp))

            // ---- Invite & sync ----
            SectionCard(padding = 18.dp) {
                Text(l("Invite family & sync"), style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(10.dp))
                Text(l("INVITE CODE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                Text(
                    text = BackupManager.inviteCode(currentPet.uid),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Coral
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    l("Share the family pack with a family member. They import the file in their own copy of the app, choose a role, and can then view or edit this pet. When they send a shared pack back and you import it here, new records, reminders and members are merged without duplicates."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
                Spacer(Modifier.height(12.dp))
                GradientButton(
                    text = if (busy) l("PLEASE WAIT…") else l("SHARE FAMILY PACK"),
                    onClick = viewModel::shareFamilyPack,
                    enabled = !busy,
                    height = 50.dp
                )
                Spacer(Modifier.height(10.dp))
                HintNote(l("The pack is saved to Download/PetHealthManager and opened in the share sheet. Photos stay on this device."))
            }

            Spacer(Modifier.height(14.dp))

            // ---- Activity log ----
            SectionCard(padding = 18.dp) {
                Text(l("Activity log"), style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(6.dp))
                if (activity.isEmpty()) {
                    Text(l("No activity recorded yet."), style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                }
                activity.take(15).forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = CreamDeep, modifier = Modifier.padding(vertical = 6.dp))
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            item.actor + " · " + actionLabel(item.action),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )
                        if (item.detail.isNotBlank()) {
                            Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                        }
                        Text(Dates.formatDateTime(item.at), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }

        // ---- Export result ----
        if (exportResult != null && exportMessage != null) {
            SectionCard(padding = 18.dp) {
                val result = exportResult!!
                Text(
                    if (result.familyPack) l("Family pack ready") else l("Backup ready"),
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink
                )
                Spacer(Modifier.height(6.dp))
                Text(exportMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                Text(
                    lf("Pets: %d · Records: %d · Reminders: %d", result.petCount, result.entryCount, result.reminderCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink
                )
                if (result.encrypted) {
                    Text(l("Encrypted with AES-256-GCM"), style = MaterialTheme.typography.labelSmall, color = Coral)
                }
                if (result.inviteCode != null) {
                    Text(lf("Invite code: %s", result.inviteCode), style = MaterialTheme.typography.labelSmall, color = Coral)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(text = l("SHARE FILE"), onClick = viewModel::shareLastExport, modifier = Modifier.weight(1f))
                    SoftButton(text = l("DONE"), onClick = viewModel::dismissExportResult, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // ---- Backup & restore ----
        SectionCard(padding = 18.dp) {
            Text(l("Backup & restore"), style = MaterialTheme.typography.titleMedium, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text(
                l("A backup file contains all pets, health records, reminders, family members and the activity log. Set a password to encrypt it with AES-256-GCM; leave it blank for a plain JSON file."),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
            Spacer(Modifier.height(12.dp))
            PetTextField(
                label = l("ENCRYPTION PASSWORD (OPTIONAL)"),
                value = backupPassword,
                onValueChange = { backupPassword = it },
                placeholder = l("Leave blank for an unencrypted backup"),
                isPassword = true,
                imeAction = ImeAction.Done
            )
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = if (busy) l("PLEASE WAIT…") else l("CREATE BACKUP"),
                onClick = { viewModel.createFullBackup(backupPassword) },
                enabled = !busy,
                height = 50.dp
            )
            Spacer(Modifier.height(10.dp))
            SoftButton(
                text = l("RESTORE FROM FILE"),
                onClick = { openDocument.launch(arrayOf("*/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            HintNote(l("Restoring merges by default: pets and records already on this device are kept and only new or newer items are added. Choose Replace in the dialog to overwrite local data."))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l("Daily automatic backup"), style = MaterialTheme.typography.bodyLarge, color = Ink)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        l("Saves an unencrypted copy to the app's backup folder once a day."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = autoBackup,
                    onCheckedChange = viewModel::setAutoBackup,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Coral,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = CreamDeep,
                        uncheckedBorderColor = Mango
                    )
                )
            }
            lastBackupAt?.let { at ->
                Spacer(Modifier.height(8.dp))
                Text(
                    lf("Last backup: %s", Dates.formatDateTime(at)),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSoft
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (importDialog != null) {
        val dialog = importDialog!!
        AlertDialog(
            onDismissRequest = viewModel::dismissImportDialog,
            containerColor = Paper,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    if (dialog.familyPack) l("Join family sharing") else l("Restore backup"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(dialog.fileName, style = MaterialTheme.typography.bodyMedium, color = InkSoft)
                    if (dialog.exportedAt > 0) {
                        Text(lf("Created %s", Dates.formatDateTime(dialog.exportedAt)), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                    }
                    if (dialog.petNames.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(lf("Pets in this file: %s", dialog.petNames.joinToString(", ")), style = MaterialTheme.typography.bodyMedium, color = Ink)
                    }
                    if (dialog.familyPack && dialog.inviteCode != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(lf("Invite code: %s", dialog.inviteCode), style = MaterialTheme.typography.bodyMedium, color = Coral)
                    }
                    if (dialog.encrypted) {
                        Spacer(Modifier.height(10.dp))
                        PetTextField(
                            label = l("BACKUP PASSWORD"),
                            value = dialog.password,
                            onValueChange = { value -> viewModel.updateImportDialog { it.copy(password = value, error = null) } },
                            isPassword = true,
                            imeAction = ImeAction.Done
                        )
                    }
                    if (dialog.familyPack) {
                        Spacer(Modifier.height(10.dp))
                        PetTextField(
                            label = l("YOUR NAME IN THE FAMILY"),
                            value = dialog.joinName,
                            onValueChange = { value -> viewModel.updateImportDialog { it.copy(joinName = value, error = null) } }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(l("MY ROLE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(FamilyRole.EDITOR, FamilyRole.VIEWER).forEach { role ->
                                PillChip(
                                    text = role.label,
                                    selected = dialog.joinRole == role,
                                    onClick = { viewModel.updateImportDialog { it.copy(joinRole = role, error = null) } }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            l("Editor can add and edit records and reminders. Viewer can only read."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSoft
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(l("IMPORT MODE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip(
                            text = l("Merge"),
                            selected = dialog.mode == ImportMode.MERGE,
                            onClick = { viewModel.updateImportDialog { it.copy(mode = ImportMode.MERGE) } }
                        )
                        PillChip(
                            text = l("Replace all"),
                            selected = dialog.mode == ImportMode.REPLACE,
                            onClick = { viewModel.updateImportDialog { it.copy(mode = ImportMode.REPLACE) } }
                        )
                    }
                    if (dialog.mode == ImportMode.REPLACE) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            l("Replace removes the pets currently on this device before importing. This cannot be undone."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErrorInk
                        )
                    }
                    dialog.error?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        Text(error, style = MaterialTheme.typography.bodyMedium, color = ErrorInk)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmImport, enabled = !busy) {
                    Text(
                        if (busy) l("PLEASE WAIT…") else if (dialog.familyPack) l("JOIN") else l("RESTORE"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissImportDialog, enabled = !busy) {
                    Text(l("CANCEL"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                }
            }
        )
    }
}
