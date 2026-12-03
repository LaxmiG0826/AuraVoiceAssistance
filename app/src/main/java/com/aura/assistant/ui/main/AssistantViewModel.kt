package com.aura.assistant.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.AuraApplication
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.AssistantPhase
import com.aura.assistant.domain.model.AssistantSettings
import com.aura.assistant.domain.model.ConversationMessage
import com.aura.assistant.domain.model.DisambiguationOption
import com.aura.assistant.domain.model.IntentType
import com.aura.assistant.domain.model.MessageSender
import com.aura.assistant.domain.model.PendingAction
import com.aura.assistant.util.PermissionHelper
import com.aura.assistant.voice.AudioFocusManager
import com.aura.assistant.voice.SpeechEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionPromptState(
    val permission: String,
    val rationale: String,
    val retryIntent: AssistantIntent? = null,
    val startListeningAfterGrant: Boolean = false
)

data class DisambiguationPromptState(
    val prompt: String,
    val options: List<DisambiguationOption>,
    val originalIntent: AssistantIntent,
    val parameterKey: String
)

data class AssistantUiState(
    val phase: AssistantPhase = AssistantPhase.IDLE,
    val liveTranscript: String = "",
    val lastAssistantReply: String = "",
    val audioLevel: Float = 0f,
    val isOnline: Boolean = true,
    val messages: List<ConversationMessage> = emptyList(),
    val settings: AssistantSettings = AssistantSettings(),
    val pendingAction: PendingAction? = null,
    val disambiguation: DisambiguationPromptState? = null,
    val permissionPrompt: PermissionPromptState? = null
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as AuraApplication).container
    private val stt = container.speechToTextManager
    private val tts = container.textToSpeechManager
    private val aiService = container.aiService
    private val contextManager = container.contextManager
    private val actionRegistry = container.actionRegistry
    private val conversationRepo = container.conversationRepository
    private val settingsRepo = container.settingsRepository

    private val audioFocusManager = AudioFocusManager(application) {
        // Interruption (incoming call / other audio app): stop mic and TTS immediately
        stopAllVoiceActivity()
    }

    private val _phase = MutableStateFlow(AssistantPhase.IDLE)
    private val _liveTranscript = MutableStateFlow("")
    private val _lastAssistantReply = MutableStateFlow("")
    private val _pendingAction = MutableStateFlow<PendingAction?>(null)
    private val _disambiguation = MutableStateFlow<DisambiguationPromptState?>(null)
    private val _permissionPrompt = MutableStateFlow<PermissionPromptState?>(null)

    private val messagesFlow = conversationRepo.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val settingsFlow = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantSettings())

    private val onlineFlow = container.connectivityObserver.observeOnlineStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), container.connectivityObserver.isOnline())

    val uiState: StateFlow<AssistantUiState> = combine(
        combine(_phase, _liveTranscript, _lastAssistantReply, stt.audioLevel, onlineFlow) { p, t, r, lvl, online ->
            Tuple5(p, t, r, lvl, online)
        },
        combine(messagesFlow, settingsFlow, _pendingAction, _disambiguation, _permissionPrompt) { msgs, set, pend, dis, perm ->
            Tuple5(msgs, set, pend, dis, perm)
        }
    ) { left, right ->
        AssistantUiState(
            phase = left.a,
            liveTranscript = left.b,
            lastAssistantReply = left.c,
            audioLevel = left.d,
            isOnline = left.e,
            messages = right.a,
            settings = right.b,
            pendingAction = right.c,
            disambiguation = right.d,
            permissionPrompt = right.e
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantUiState())

    init {
        observeSpeechEvents()
        observeTtsState()
        observeSettingsForTts()
    }

    private fun observeSettingsForTts() {
        viewModelScope.launch {
            settingsFlow.collect { settings ->
                tts.configure(settings.languageTag, settings.ttsVoiceName, settings.speechRate)
            }
        }
    }

    private fun observeTtsState() {
        viewModelScope.launch {
            tts.isSpeaking.collect { speaking ->
                if (speaking) {
                    _phase.value = AssistantPhase.SPEAKING
                } else if (_phase.value == AssistantPhase.SPEAKING) {
                    audioFocusManager.abandonFocus()
                    _phase.value = AssistantPhase.IDLE
                }
            }
        }
    }

    private fun observeSpeechEvents() {
        viewModelScope.launch {
            stt.events.collect { event ->
                when (event) {
                    is SpeechEvent.Idle -> Unit
                    is SpeechEvent.Ready -> {
                        _phase.value = AssistantPhase.LISTENING
                    }
                    is SpeechEvent.PartialResult -> {
                        _liveTranscript.value = event.text
                    }
                    is SpeechEvent.FinalResult -> {
                        _liveTranscript.value = ""
                        stt.resetEvent()
                        submitCommand(event.text)
                    }
                    is SpeechEvent.Error -> {
                        _liveTranscript.value = ""
                        stt.resetEvent()
                        audioFocusManager.abandonFocus()
                        _phase.value = AssistantPhase.IDLE
                        respond(event.message, speak = false)
                    }
                }
            }
        }
    }

    fun onMicButtonPressed() {
        // Barge-in: if currently speaking or listening, interrupt cleanly
        if (_phase.value == AssistantPhase.SPEAKING) {
            tts.stop()
            audioFocusManager.abandonFocus()
            _phase.value = AssistantPhase.IDLE
            return
        }
        if (_phase.value == AssistantPhase.LISTENING) {
            stt.stopListening()
            audioFocusManager.abandonFocus()
            _phase.value = AssistantPhase.IDLE
            return
        }
        startVoiceListening()
    }

    fun startVoiceListening() {
        val context = getApplication<Application>()
        if (!PermissionHelper.hasMicrophonePermission(context)) {
            _permissionPrompt.value = PermissionPromptState(
                permission = android.Manifest.permission.RECORD_AUDIO,
                rationale = PermissionHelper.rationaleFor(android.Manifest.permission.RECORD_AUDIO),
                startListeningAfterGrant = true
            )
            return
        }
        tts.stop()
        audioFocusManager.requestAssistantFocus()
        _liveTranscript.value = ""
        _phase.value = AssistantPhase.LISTENING
        stt.startListening(settingsFlow.value.languageTag)
    }

    fun submitCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        viewModelScope.launch {
            tts.stop()
            _phase.value = AssistantPhase.THINKING

            val settings = settingsFlow.value
            val history = if (settings.conversationMemoryEnabled) {
                conversationRepo.getRecentMessages(12)
            } else {
                emptyList()
            }

            if (settings.conversationMemoryEnabled) {
                conversationRepo.addMessage(
                    ConversationMessage(sender = MessageSender.USER, text = text)
                )
            }

            val intent = aiService.processCommand(text, history)
            if (intent.type == IntentType.STOP || intent.type == IntentType.CANCEL) {
                contextManager.clearPendingSlot()
                _pendingAction.value = null
                _disambiguation.value = null
                stopAllVoiceActivity()
                respond(intent.directReply ?: "Okay.", speak = true)
                return@launch
            }

            executeIntent(intent, confirmed = false, userText = text, history = history)
        }
    }

    private suspend fun executeIntent(
        intent: AssistantIntent,
        confirmed: Boolean,
        userText: String,
        history: List<ConversationMessage>
    ) {
        when (val result = actionRegistry.dispatch(intent, confirmed)) {
            is ActionResult.Success -> {
                if (settingsFlow.value.conversationMemoryEnabled) {
                    aiService.maintainConversationContext(history, userText, result.displayMessage)
                }
                respond(result.displayMessage, spokenText = result.spokenMessage, speak = true)
            }
            is ActionResult.NeedsConfirmation -> {
                _pendingAction.value = result.pendingAction
                _phase.value = AssistantPhase.AWAITING_CONFIRMATION
                respond(result.promptMessage, speak = true)
            }
            is ActionResult.NeedsDisambiguation -> {
                _disambiguation.value = DisambiguationPromptState(
                    prompt = result.promptMessage,
                    options = result.options,
                    originalIntent = result.originalIntent,
                    parameterKey = result.parameterKey
                )
                _phase.value = AssistantPhase.AWAITING_CONFIRMATION
                respond(result.promptMessage, speak = true)
            }
            is ActionResult.NeedsPermission -> {
                _permissionPrompt.value = PermissionPromptState(
                    permission = result.permission,
                    rationale = result.rationale,
                    retryIntent = result.retryIntent
                )
                _phase.value = AssistantPhase.IDLE
            }
            is ActionResult.NeedsClarification -> {
                contextManager.setPendingSlot(result.partialIntent, result.missingSlot)
                respond(result.promptMessage, speak = true)
            }
            is ActionResult.Failure -> {
                respond(result.displayMessage, spokenText = result.spokenMessage, speak = true)
            }
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingAction.value ?: return
        _pendingAction.value = null
        viewModelScope.launch {
            _phase.value = AssistantPhase.THINKING
            executeIntent(
                intent = pending.intent,
                confirmed = true,
                userText = pending.intent.rawText,
                history = emptyList()
            )
        }
    }

    fun cancelPendingAction() {
        _pendingAction.value = null
        _phase.value = AssistantPhase.IDLE
        viewModelScope.launch {
            respond("Cancelled.", speak = true)
        }
    }

    fun selectDisambiguationOption(option: DisambiguationOption) {
        val state = _disambiguation.value ?: return
        _disambiguation.value = null
        val updatedIntent = state.originalIntent.copy(
            parameters = state.originalIntent.parameters + mapOf(
                state.parameterKey to option.value,
                "contact" to option.title
            )
        )
        viewModelScope.launch {
            _phase.value = AssistantPhase.THINKING
            executeIntent(updatedIntent, confirmed = false, userText = updatedIntent.rawText, history = emptyList())
        }
    }

    fun dismissDisambiguation() {
        _disambiguation.value = null
        _phase.value = AssistantPhase.IDLE
    }

    fun onPermissionResult(granted: Boolean) {
        val prompt = _permissionPrompt.value
        _permissionPrompt.value = null
        if (!granted || prompt == null) {
            viewModelScope.launch {
                respond("Permission was denied, so I couldn't complete that action.", speak = true)
            }
            return
        }
        if (prompt.startListeningAfterGrant) {
            startVoiceListening()
        } else if (prompt.retryIntent != null) {
            viewModelScope.launch {
                _phase.value = AssistantPhase.THINKING
                executeIntent(prompt.retryIntent, confirmed = false, userText = prompt.retryIntent.rawText, history = emptyList())
            }
        }
    }

    fun dismissPermissionPrompt() {
        _permissionPrompt.value = null
    }

    fun clearConversation() {
        viewModelScope.launch {
            conversationRepo.clearAll()
            contextManager.clearAll()
            _lastAssistantReply.value = ""
        }
    }

    fun stopAllVoiceActivity() {
        stt.stopListening()
        tts.stop()
        audioFocusManager.abandonFocus()
        _phase.value = AssistantPhase.IDLE
    }

    private suspend fun respond(displayText: String, spokenText: String = displayText, speak: Boolean) {
        _lastAssistantReply.value = displayText
        if (settingsFlow.value.conversationMemoryEnabled) {
            conversationRepo.addMessage(
                ConversationMessage(sender = MessageSender.ASSISTANT, text = displayText)
            )
        }
        if (speak) {
            audioFocusManager.requestAssistantFocus()
            tts.speak(spokenText)
        } else {
            _phase.value = AssistantPhase.IDLE
        }
    }

    override fun onCleared() {
        stopAllVoiceActivity()
        super.onCleared()
    }
}

private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
