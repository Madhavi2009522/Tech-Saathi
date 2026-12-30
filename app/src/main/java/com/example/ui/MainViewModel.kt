package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.data.AiRepository
import com.example.data.ChatMessageRecord
import com.example.data.ContactCategory
import com.example.data.SaathiRepository
import com.example.data.ScamAnalysisResult
import com.example.data.ScamCheckRecord
import com.example.data.ScamInputType
import com.example.data.SimpleTurn
import com.example.data.TrustedContact
import com.example.data.UiState
import com.example.data.UserPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "MainViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

data class ChatBubble(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" or "model"
    val text: String,
    val isStreaming: Boolean = false,
)

data class AssistantUiState(
    val messages: List<ChatBubble> = emptyList(),
    val isThinking: Boolean = false,
    val errorMessage: String? = null,
    val latestAssistantText: String? = null,
    val shouldSpeakLatest: Boolean = false,
    val speakNonce: Long = 0L,
)

data class ScamUiState(
    val selectedType: ScamInputType = ScamInputType.MESSAGE,
    val inputText: String = "",
    val isAnalyzing: Boolean = false,
    val latestResult: ScamAnalysisResult? = null,
    val errorMessage: String? = null,
)

class MainViewModel(
    private val repository: SaathiRepository,
    private val aiRepository: AiRepository,
    private val currentUserId: String,
) : ViewModel() {

    private var preferencesDocExists = false
    private var syncedHistoryIntoChat = false

    private val _preferences = MutableStateFlow(UserPreferences(userId = currentUserId))
    val preferences: StateFlow<UserPreferences> = _preferences.asStateFlow()

    val selectedLanguage: AppLanguage
        get() = AppLanguage.fromCode(_preferences.value.preferredLanguage)

    val contactsState: StateFlow<UiState<List<TrustedContact>>> = repository.observeContacts(currentUserId)
        .map<List<TrustedContact>, UiState<List<TrustedContact>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing contacts", rootError)
            emit(UiState.Error(rootError.message ?: "Could not load trusted contacts."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val scamHistoryState: StateFlow<UiState<List<ScamCheckRecord>>> = repository.observeScamChecks(currentUserId)
        .map<List<ScamCheckRecord>, UiState<List<ScamCheckRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing scam checks", rootError)
            emit(UiState.Error(rootError.message ?: "Could not load scam history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    private val _assistantState = MutableStateFlow(AssistantUiState())
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val _scamState = MutableStateFlow(ScamUiState())
    val scamState: StateFlow<ScamUiState> = _scamState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensurePreferencesDocument(currentUserId).onSuccess { prefs ->
                preferencesDocExists = true
                _preferences.value = prefs
            }.onFailure { err ->
                Log.w(TAG, "Could not ensure preferences doc", err)
            }
        }
        viewModelScope.launch {
            repository.observePreferences(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing preferences", firestoreError ?: error)
                }
                .collect { prefs ->
                    if (prefs != null) {
                        preferencesDocExists = true
                        _preferences.value = prefs
                    }
                }
        }
        viewModelScope.launch {
            repository.observeMessages(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing saved messages", firestoreError ?: error)
                }
                .collect { savedRecords: List<ChatMessageRecord> ->
                    if (!syncedHistoryIntoChat &&
                        _preferences.value.saveChatHistory &&
                        _assistantState.value.messages.isEmpty() &&
                        savedRecords.isNotEmpty()
                    ) {
                        syncedHistoryIntoChat = true
                        _assistantState.update {
                            it.copy(
                                messages = savedRecords.map { rec ->
                                    ChatBubble(
                                        id = rec.id.ifBlank { UUID.randomUUID().toString() },
                                        role = rec.role,
                                        text = rec.text,
                                    )
                                },
                                latestAssistantText = savedRecords.lastOrNull { r -> r.role == "model" }?.text,
                            )
                        }
                    }
                }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun consumeSpeakSignal() {
        _assistantState.update { it.copy(shouldSpeakLatest = false) }
    }

    fun setLanguage(language: AppLanguage) {
        val prev = _preferences.value
        val updated = prev.copy(preferredLanguage = language.code)
        _preferences.value = updated
        persistPreferences(updated)
    }

    fun setLargeText(enabled: Boolean) {
        val updated = _preferences.value.copy(largeTextEnabled = enabled)
        _preferences.value = updated
        persistPreferences(updated)
    }

    fun setSlowSpeech(enabled: Boolean) {
        val updated = _preferences.value.copy(speechSlowMode = enabled)
        _preferences.value = updated
        persistPreferences(updated)
    }

    fun setSaveChatHistory(enabled: Boolean) {
        val updated = _preferences.value.copy(saveChatHistory = enabled)
        _preferences.value = updated
        persistPreferences(updated)
    }

    private fun persistPreferences(prefs: UserPreferences) {
        viewModelScope.launch {
            val res = repository.savePreferences(
                userId = currentUserId,
                preferredLanguage = prefs.preferredLanguage,
                saveChatHistory = prefs.saveChatHistory,
                largeTextEnabled = prefs.largeTextEnabled,
                speechSlowMode = prefs.speechSlowMode,
                existsAlready = preferencesDocExists,
            )
            if (res.isSuccess) {
                preferencesDocExists = true
            } else {
                _snackbarMessage.value = "Could not save your settings right now."
            }
        }
    }

    fun sendUserMessage(rawText: String, speakReply: Boolean = true) {
        val messageText = rawText.trim()
        if (messageText.isEmpty() || _assistantState.value.isThinking) return

        val language = selectedLanguage
        val priorHistory = _assistantState.value.messages
            .filter { !it.isStreaming }
            .map { SimpleTurn(role = it.role, text = it.text) }

        val userBubble = ChatBubble(role = "user", text = messageText)
        val streamingId = UUID.randomUUID().toString()
        val placeholderBubble = ChatBubble(id = streamingId, role = "model", text = "", isStreaming = true)

        _assistantState.update {
            it.copy(
                messages = it.messages + userBubble + placeholderBubble,
                isThinking = true,
                errorMessage = null,
            )
        }

        if (_preferences.value.saveChatHistory) {
            viewModelScope.launch {
                repository.saveMessage(currentUserId, "user", messageText, language.code)
            }
        }

        viewModelScope.launch {
            try {
                val reply = aiRepository.streamGuidedReply(
                    historyTurns = priorHistory,
                    userMessage = messageText,
                    language = language,
                    onPartialText = { partial ->
                        _assistantState.update { state ->
                            state.copy(
                                messages = state.messages.map { bubble ->
                                    if (bubble.id == streamingId) bubble.copy(text = partial, isStreaming = true)
                                    else bubble
                                }
                            )
                        }
                    },
                )
                _assistantState.update { state ->
                    state.copy(
                        messages = state.messages.map { bubble ->
                            if (bubble.id == streamingId) bubble.copy(text = reply, isStreaming = false)
                            else bubble
                        },
                        isThinking = false,
                        latestAssistantText = reply,
                        shouldSpeakLatest = speakReply,
                        speakNonce = state.speakNonce + 1L,
                    )
                }
                if (_preferences.value.saveChatHistory) {
                    repository.saveMessage(currentUserId, "model", reply, language.code)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                failAssistantTurn(streamingId, "Tech Saathi took too long to answer. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                failAssistantTurn(
                    streamingId,
                    e.localizedMessage ?: "Could not reach Tech Saathi AI right now. Please try again."
                )
            }
        }
    }

    private fun failAssistantTurn(streamingId: String, message: String) {
        _assistantState.update { state ->
            state.copy(
                messages = state.messages.filterNot { it.id == streamingId },
                isThinking = false,
                errorMessage = message,
            )
        }
    }

    fun dismissAssistantError() {
        _assistantState.update { it.copy(errorMessage = null) }
    }

    fun clearConversation() {
        _assistantState.value = AssistantUiState()
        syncedHistoryIntoChat = true
        viewModelScope.launch {
            repository.clearAllMessages(currentUserId)
        }
    }

    fun setScamInputType(type: ScamInputType) {
        _scamState.update { it.copy(selectedType = type, errorMessage = null) }
    }

    fun setScamInputText(text: String) {
        _scamState.update { it.copy(inputText = text, errorMessage = null) }
    }

    fun checkScam() {
        val state = _scamState.value
        val cleanText = state.inputText.trim()
        if (cleanText.isEmpty() || state.isAnalyzing) return

        val language = selectedLanguage
        _scamState.update { it.copy(isAnalyzing = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val result = aiRepository.analyzeScamRisk(
                    inputType = state.selectedType,
                    userText = cleanText,
                    language = language,
                )
                _scamState.update {
                    it.copy(
                        isAnalyzing = false,
                        latestResult = result,
                        errorMessage = null,
                    )
                }
                repository.saveScamCheck(currentUserId, result, language.code)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Scam check timed out", e)
                _scamState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = "Checking took too long. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Scam check failed", e)
                _scamState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = e.localizedMessage ?: "Could not analyze right now. Please try again."
                    )
                }
            }
        }
    }

    fun deleteScamCheck(checkId: String) {
        viewModelScope.launch {
            repository.deleteScamCheck(currentUserId, checkId).onFailure {
                _snackbarMessage.value = "Could not delete check summary."
            }
        }
    }

    fun addContact(
        name: String,
        relationship: String,
        phoneNumber: String,
        category: ContactCategory,
        onResult: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val res = repository.addContact(currentUserId, name, relationship, phoneNumber, category)
            if (res.isSuccess) {
                _snackbarMessage.value = "Trusted contact saved."
                onResult(true, null)
            } else {
                onResult(false, res.exceptionOrNull()?.message ?: "Could not save contact.")
            }
        }
    }

    fun updateContact(
        contactId: String,
        name: String,
        relationship: String,
        phoneNumber: String,
        category: ContactCategory,
        onResult: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val res = repository.updateContact(
                currentUserId, contactId, name, relationship, phoneNumber, category
            )
            if (res.isSuccess) {
                _snackbarMessage.value = "Contact updated."
                onResult(true, null)
            } else {
                onResult(false, res.exceptionOrNull()?.message ?: "Could not update contact.")
            }
        }
    }

    fun deleteContact(contactId: String) {
        viewModelScope.launch {
            repository.deleteContact(currentUserId, contactId).onFailure {
                _snackbarMessage.value = "Could not delete contact."
            }
        }
    }
}
