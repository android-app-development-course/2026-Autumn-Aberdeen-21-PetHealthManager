package com.example.pethealthmanager.ui.screens.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pethealthmanager.data.AiProvider
import com.example.pethealthmanager.data.model.ChatMessage
import com.example.pethealthmanager.i18n.l
import com.example.pethealthmanager.i18n.lf
import com.example.pethealthmanager.ui.components.GradientButton
import com.example.pethealthmanager.ui.components.HintNote
import com.example.pethealthmanager.ui.components.PetTextField
import com.example.pethealthmanager.ui.components.PillChip
import com.example.pethealthmanager.ui.components.SectionCard
import com.example.pethealthmanager.ui.components.SoftButton
import com.example.pethealthmanager.ui.theme.Apricot
import com.example.pethealthmanager.ui.theme.Coral
import com.example.pethealthmanager.ui.theme.Cream
import com.example.pethealthmanager.ui.theme.CreamDeep
import com.example.pethealthmanager.ui.theme.Ink
import com.example.pethealthmanager.ui.theme.InkSoft
import com.example.pethealthmanager.ui.theme.Mango
import com.example.pethealthmanager.ui.theme.Paper
import com.example.pethealthmanager.util.Dates
import com.example.pethealthmanager.viewmodel.AssistantViewModel
import com.example.pethealthmanager.viewmodel.PendingOnline

@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    onBack: () -> Unit
) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val pet by viewModel.selectedPet.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val provider by viewModel.provider.collectAsStateWithLifecycle()
    val apiKey by viewModel.apiKey.collectAsStateWithLifecycle()
    val model by viewModel.model.collectAsStateWithLifecycle()
    val baseUrl by viewModel.baseUrl.collectAsStateWithLifecycle()

    var input by rememberSaveable { mutableStateOf("") }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, sending) {
        if (messages.isNotEmpty()) {
            val lastIndex = messages.size - 1 + if (sending) 1 else 0
            listState.animateScrollToItem(lastIndex)
        }
    }

    Scaffold(
        containerColor = Cream,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = l("Back"),
                        tint = Ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = l("AI health assistant"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Ink
                    )
                    Text(
                        text = l("SMART Q&A"),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSoft
                    )
                }
                SoftButton(text = l("Settings"), onClick = { showSettings = true })
            }
        },
        bottomBar = {
            Surface(color = Paper, shadowElevation = 10.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = l("Ask about your pet..."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSoft.copy(alpha = 0.72f)
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Coral,
                            unfocusedBorderColor = Apricot,
                            focusedContainerColor = Paper,
                            unfocusedContainerColor = Paper,
                            cursorColor = Coral,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    GradientButton(
                        text = l("SEND"),
                        onClick = {
                            val question = input
                            if (question.isNotBlank()) {
                                input = ""
                                viewModel.send(question)
                            }
                        },
                        enabled = input.isNotBlank() && !sending && pending == null,
                        modifier = Modifier.width(96.dp),
                        height = 52.dp
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                HintNote(l("Answers are for reference only and cannot replace a veterinary diagnosis."), accent = Mango)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lf("Context pet: %s", pet?.name ?: l("None")),
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSoft,
                        modifier = Modifier.weight(1f)
                    )
                    if (messages.isNotEmpty()) {
                        Text(
                            text = l("CLEAR"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Coral,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { viewModel.clearChat() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "welcome") {
                        WelcomeCard(petName = pet?.name, onAsk = viewModel::send)
                    }
                }
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message)
                }
                if (sending) {
                    item(key = "typing") {
                        TypingBubble()
                    }
                }
            }
        }
    }

    if (showSettings) {
        AiSettingsDialog(
            initialProvider = provider,
            initialKey = apiKey,
            initialModel = model,
            initialBaseUrl = baseUrl,
            onDismiss = { showSettings = false },
            onSave = { newProvider, newKey, newModel, newBaseUrl ->
                viewModel.saveAiSettings(newProvider, newKey, newModel, newBaseUrl)
                showSettings = false
            }
        )
    }

    if (pending != null) {
        OnlineConsentDialog(
            request = pending!!,
            onAllow = viewModel::confirmPending,
            onCancel = viewModel::cancelPending
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeCard(
    petName: String?,
    onAsk: (String) -> Unit
) {
    SectionCard(padding = 18.dp) {
        Text(
            text = l("Hi, I'm your pet health assistant"),
            style = MaterialTheme.typography.titleMedium,
            color = Ink
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (petName != null) {
                lf("I can answer questions about %s's symptoms, vaccines, deworming, weight and records. Offline answers work without a network; online AI is optional.", petName)
            } else {
                l("Ask about symptoms, vaccines, deworming, feeding or your pet's records. Offline answers work without a network; online AI is optional.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = InkSoft
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val suggestions = listOf(
                l("How healthy is my pet?"),
                l("What should I do about vomiting?"),
                l("When is the next vaccine?"),
                l("How often should I deworm?"),
                l("What is my pet's weight trend?"),
                l("What should I do about diarrhoea?")
            )
            suggestions.forEach { suggestion ->
                SoftButton(text = suggestion, onClick = { onAsk(suggestion) })
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.fromUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.88f),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                            bottomStart = if (isUser) 20.dp else 6.dp,
                            bottomEnd = if (isUser) 6.dp else 20.dp
                        )
                    )
                    .background(if (isUser) Coral else Paper)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) Color.White else Ink
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = Dates.formatTime(message.at),
                style = MaterialTheme.typography.labelSmall,
                color = InkSoft
            )
        }
    }
}

@Composable
private fun TypingBubble() {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp))
                .background(Paper)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = l("Thinking…"),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlineConsentDialog(
    request: PendingOnline,
    onAllow: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Paper,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = l("Send to online AI?"),
                style = MaterialTheme.typography.headlineSmall,
                color = Ink
            )
        },
        text = {
            Column {
                Text(
                    text = lf("Provider: %s", request.provider.label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = l("Personal details (pet name, accounts, phone numbers, ID numbers, long numbers) are removed. The text below is exactly what will be sent:"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CreamDeep)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = request.userPrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = l("Permission is asked for every request. The answer is for reference only."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text(l("ALLOW & SEND"), style = MaterialTheme.typography.labelSmall, color = Coral)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(l("CANCEL"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiSettingsDialog(
    initialProvider: AiProvider,
    initialKey: String,
    initialModel: String,
    initialBaseUrl: String,
    onDismiss: () -> Unit,
    onSave: (AiProvider, String, String, String) -> Unit
) {
    var provider by remember { mutableStateOf(initialProvider) }
    var key by remember { mutableStateOf(initialKey) }
    var model by remember { mutableStateOf(initialModel) }
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(l("AI settings"), style = MaterialTheme.typography.headlineSmall, color = Ink)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(l("PROVIDER"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProvider.entries.forEach { option ->
                        PillChip(
                            text = option.label,
                            selected = provider == option,
                            onClick = { provider = option }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    l("The offline knowledge base works without a network and never sends data. Online providers need your own API key and your consent for every request."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSoft
                )
                if (provider.isOnline) {
                    Spacer(Modifier.height(12.dp))
                    PetTextField(
                        label = l("API KEY"),
                        value = key,
                        onValueChange = { key = it },
                        placeholder = l("Paste your API key"),
                        isPassword = true
                    )
                    Spacer(Modifier.height(10.dp))
                    PetTextField(
                        label = l("MODEL"),
                        value = model,
                        onValueChange = { model = it },
                        placeholder = provider.defaultModel.ifBlank { "gpt-4o-mini" }
                    )
                    if (provider == AiProvider.CUSTOM) {
                        Spacer(Modifier.height(10.dp))
                        PetTextField(
                            label = l("BASE URL"),
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            placeholder = "https://api.openai.com/v1"
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        l("The API key is stored only on this device. Requests are de-identified and shown to you for approval before sending."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(provider, key, model, baseUrl) }) {
                Text(l("SAVE"), style = MaterialTheme.typography.labelSmall, color = Coral)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(l("CANCEL"), style = MaterialTheme.typography.labelSmall, color = InkSoft)
            }
        }
    )
}
