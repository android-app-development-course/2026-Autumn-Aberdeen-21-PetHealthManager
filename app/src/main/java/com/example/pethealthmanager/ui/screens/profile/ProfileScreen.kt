package com.example.pethealthmanager.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pethealthmanager.AuthViewModel
import com.example.pethealthmanager.data.TextSizeOption
import com.example.pethealthmanager.data.ThemeMode
import com.example.pethealthmanager.i18n.AppLanguage
import com.example.pethealthmanager.i18n.l
import com.example.pethealthmanager.ui.components.FooterNote
import com.example.pethealthmanager.ui.components.GradientButton
import com.example.pethealthmanager.ui.components.HintNote
import com.example.pethealthmanager.ui.components.PawBadge
import com.example.pethealthmanager.ui.components.PillChip
import com.example.pethealthmanager.ui.components.ScreenHeader
import com.example.pethealthmanager.ui.components.SectionCard
import com.example.pethealthmanager.ui.components.SoftButton
import com.example.pethealthmanager.ui.theme.Coral
import com.example.pethealthmanager.ui.theme.CreamDeep
import com.example.pethealthmanager.ui.theme.ErrorInk
import com.example.pethealthmanager.ui.theme.Ink
import com.example.pethealthmanager.ui.theme.InkSoft
import com.example.pethealthmanager.ui.theme.Mango
import com.example.pethealthmanager.ui.theme.Paper
import com.example.pethealthmanager.viewmodel.SettingsViewModel

@Composable
fun ProfileScreen(
    authViewModel: AuthViewModel,
    settingsViewModel: SettingsViewModel,
    onOpenFamily: () -> Unit = {},
    onOpenAssistant: () -> Unit = {}
) {
    val user by authViewModel.currentUser.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ScreenHeader(
            kicker = l("ACCOUNT"),
            title = l("Profile"),
            subtitle = l("Sign in when you want, or keep browsing as a guest."),
            pets = emptyList(),
            selectedPetId = null,
            onSelectPet = {},
            onAddPet = {}
        )

        if (user == null) {
            GuestCard(
                onLogin = authViewModel::startLogin,
                onRegister = authViewModel::startRegister
            )
        } else {
            SignedInCard(
                username = user.orEmpty(),
                onLogout = authViewModel::logout
            )
        }

        Spacer(Modifier.height(14.dp))
        ToolsCard(onOpenFamily = onOpenFamily, onOpenAssistant = onOpenAssistant)
        Spacer(Modifier.height(14.dp))
        PreferencesCard(settingsViewModel)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = l("Pet Health Manager") + " · v1.2",
                style = MaterialTheme.typography.labelSmall,
                color = InkSoft,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Paper.copy(alpha = 0.88f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GuestCard(
    onLogin: () -> Unit,
    onRegister: () -> Unit
) {
    SectionCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        padding = 20.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PawBadge(size = 52.dp, background = CreamDeep)
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = l("Guest mode"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink
                )
                Text(
                    text = l("All pet features are available without an account."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        GradientButton(text = l("LOG IN"), onClick = onLogin, height = 52.dp)
        Spacer(Modifier.height(10.dp))
        SoftButton(
            text = l("CREATE ACCOUNT"),
            onClick = onRegister,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))
        HintNote(l("Accounts, pet profiles and records are saved in a private local database on this device."))
    }
}

@Composable
private fun SignedInCard(
    username: String,
    onLogout: () -> Unit
) {
    SectionCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        padding = 20.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Coral, Mango))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = username.take(1).uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = username,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink
                )
                Text(
                    text = l("Signed in on this device"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SoftButton(
            text = l("LOG OUT"),
            onClick = onLogout,
            accent = ErrorInk,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))
        HintNote(l("Logging out does not delete your pets. They are shared across guest and signed-in sessions."))
    }
}

@Composable
private fun ToolsCard(
    onOpenFamily: () -> Unit,
    onOpenAssistant: () -> Unit
) {
    SectionCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        padding = 20.dp
    ) {
        Text(
            text = l("Family & AI"),
            style = MaterialTheme.typography.titleMedium,
            color = Ink
        )
        Spacer(Modifier.height(12.dp))
        ToolRow(
            title = l("Family sharing & backup"),
            subtitle = l("Invite family members, sync records, encrypted backup and restore"),
            onClick = onOpenFamily
        )
        Spacer(Modifier.height(10.dp))
        ToolRow(
            title = l("AI health assistant"),
            subtitle = l("Symptom triage, care Q&A and a health summary from your records"),
            onClick = onOpenAssistant
        )
    }
}

@Composable
private fun ToolRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CreamDeep)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Ink
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = "›",
            style = MaterialTheme.typography.titleLarge,
            color = Coral
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesCard(settingsViewModel: SettingsViewModel) {
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    val textSize by settingsViewModel.textSize.collectAsStateWithLifecycle()
    val language by settingsViewModel.language.collectAsStateWithLifecycle()

    SectionCard(
        modifier = Modifier.padding(horizontal = 20.dp),
        padding = 20.dp
    ) {
        Text(
            text = l("Appearance & text"),
            style = MaterialTheme.typography.titleMedium,
            color = Ink
        )
        Spacer(Modifier.height(12.dp))

        Text(l("LANGUAGE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppLanguage.entries.forEach { option ->
                PillChip(
                    text = l(option.label),
                    selected = language == option,
                    onClick = { settingsViewModel.setLanguage(option) }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(l("THEME"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeMode.entries.forEach { mode ->
                PillChip(
                    text = l(mode.label),
                    selected = themeMode == mode,
                    onClick = { settingsViewModel.setThemeMode(mode) }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(l("TEXT SIZE"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextSizeOption.entries.forEach { option ->
                PillChip(
                    text = l(option.label),
                    selected = textSize == option,
                    onClick = { settingsViewModel.setTextSize(option) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = l("Text size is applied on top of the system font size setting."),
            style = MaterialTheme.typography.bodyMedium,
            color = InkSoft
        )
    }
}
