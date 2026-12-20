package com.example.pethealthmanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pethealthmanager.data.AiClient
import com.example.pethealthmanager.data.AiProvider
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.model.ChatMessage
import com.example.pethealthmanager.data.model.Pet
import com.example.pethealthmanager.data.repository.ChatRepository
import com.example.pethealthmanager.data.repository.HealthRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.domain.AssistantContext
import com.example.pethealthmanager.domain.AssistantPrompt
import com.example.pethealthmanager.domain.HealthInsights
import com.example.pethealthmanager.domain.PetAssistant
import com.example.pethealthmanager.i18n.AppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow as MutableFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An online request waiting for the user's explicit consent before anything is sent. */
data class PendingOnline(
    val question: String,
    val provider: AiProvider,
    val systemPrompt: String,
    val userPrompt: String
)

class AssistantViewModel(
    private val chatRepository: ChatRepository,
    private val settings: SettingsStore,
    private val aiClient: AiClient,
    private val petRepository: PetRepository,
    private val healthRepository: HealthRepository,
    private val reminderRepository: ReminderRepository
) : ViewModel() {

    val messages: StateFlow<List<ChatMessage>> = chatRepository.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pets = petRepository.pets
    private val selectedPetId = petRepository.selectedPetId

    val selectedPet: StateFlow<Pet?> = combine(pets, selectedPetId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val entries = selectedPetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else healthRepository.observeEntries(id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val reminders = selectedPetId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else reminderRepository.observeReminders(id)
    }

    val provider: StateFlow<AiProvider> = settings.aiProvider
        .map { AiProvider.fromName(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AiProvider.LOCAL)
    val apiKey: StateFlow<String> = settings.aiApiKey
    val model: StateFlow<String> = settings.aiModel
    val baseUrl: StateFlow<String> = settings.aiBaseUrl

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending

    private val _pending = MutableFlow<PendingOnline?>(null)
    val pending: StateFlow<PendingOnline?> = _pending

    fun send(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isEmpty() || _sending.value || _pending.value != null) return
        viewModelScope.launch {
            chatRepository.addMessage(true, question)
            val chosen = provider.value
            val key = apiKey.value.trim()
            if (!chosen.isOnline || key.isBlank()) {
                val prefix = if (chosen.isOnline) {
                    AppLocale.l("Online AI is not configured (missing API key). Here is the offline answer:")
                } else {
                    null
                }
                answerLocally(question, prefix)
            } else {
                _pending.value = PendingOnline(
                    question = question,
                    provider = chosen,
                    systemPrompt = AssistantPrompt.system(),
                    userPrompt = AssistantPrompt.user(question, currentContext())
                )
            }
        }
    }

    private suspend fun currentContext(): AssistantContext {
        val pet = selectedPet.value
        val petEntries = entries.first()
        val petReminders = reminders.first()
        val insights = pet?.let { HealthInsights.compute(it, petEntries, petReminders) }
        return AssistantContext(pet = pet, entries = petEntries, reminders = petReminders, insights = insights)
    }

    private suspend fun answerLocally(question: String, prefix: String?) {
        _sending.value = true
        try {
            val ctx = currentContext()
            val body = withContext(Dispatchers.Default) { PetAssistant.answer(question, ctx) }
            chatRepository.addMessage(false, if (prefix == null) body else "$prefix\n\n$body")
        } finally {
            _sending.value = false
        }
    }

    /** The user agreed to send the de-identified request to the online provider. */
    fun confirmPending() {
        val request = _pending.value ?: return
        _pending.value = null
        viewModelScope.launch {
            _sending.value = true
            try {
                val result = aiClient.ask(
                    provider = request.provider,
                    apiKey = apiKey.value.trim(),
                    model = model.value.trim(),
                    baseUrl = baseUrl.value.trim(),
                    systemPrompt = request.systemPrompt,
                    userPrompt = request.userPrompt
                )
                val answer = result.getOrNull()
                if (answer != null) {
                    chatRepository.addMessage(false, withOnlineDisclaimer(answer))
                } else {
                    val reason = result.exceptionOrNull()?.message?.take(120)
                        ?.takeIf { it.isNotBlank() } ?: AppLocale.l("network or server error")
                    val ctx = currentContext()
                    val local = withContext(Dispatchers.Default) { PetAssistant.answer(request.question, ctx) }
                    val prefix = AppLocale.f("Online AI request failed (%s). Here is the offline answer:", reason)
                    chatRepository.addMessage(false, "$prefix\n\n$local")
                }
            } finally {
                _sending.value = false
            }
        }
    }

    fun cancelPending() {
        val request = _pending.value ?: return
        _pending.value = null
        viewModelScope.launch {
            answerLocally(request.question, AppLocale.l("Online sending was cancelled. Here is the offline answer:"))
        }
    }

    fun clearChat() {
        viewModelScope.launch { chatRepository.clear() }
    }

    fun saveAiSettings(newProvider: AiProvider, newKey: String, newModel: String, newBaseUrl: String) {
        viewModelScope.launch {
            settings.setAiProvider(newProvider.name)
            settings.setAiApiKey(newKey.trim())
            settings.setAiModel(newModel.trim())
            settings.setAiBaseUrl(newBaseUrl.trim())
        }
    }

    private fun withOnlineDisclaimer(answer: String): String {
        val clean = answer.trim()
        return if (AppLocale.chinese) {
            if (clean.contains("不能替代兽医诊断")) {
                clean
            } else {
                "$clean\n\n———\n以上内容仅供参考，不能替代兽医诊断。"
            }
        } else {
            if (clean.contains("not a substitute", ignoreCase = true)) {
                clean
            } else {
                "$clean\n\n———\nFor reference only — this does not replace a veterinary diagnosis."
            }
        }
    }
}
