package com.example.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceManager"

data class VoiceUiState(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val speechAvailable: Boolean = true,
    val ttsReady: Boolean = false,
    val ttsLanguageSupported: Boolean = true,
    val statusNotice: String? = null,
    val activeUtteranceId: String? = null,
)

class VoiceManager(private val appContext: Context) {

    private val _state = MutableStateFlow(
        VoiceUiState(speechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var currentLanguage: AppLanguage = AppLanguage.ENGLISH
    private var slowSpeech: Boolean = true
    private var onFinalResultCallback: ((String) -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    applyTtsLanguage(currentLanguage)
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true, activeUtteranceId = utteranceId) }
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false, activeUtteranceId = null) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false, activeUtteranceId = null) }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _state.update { it.copy(isSpeaking = false, activeUtteranceId = null) }
                        }
                    })
                    _state.update { it.copy(ttsReady = true) }
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    _state.update { it.copy(ttsReady = false) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun updateLanguage(language: AppLanguage) {
        currentLanguage = language
        if (_state.value.ttsReady) {
            applyTtsLanguage(language)
        }
    }

    fun updateSlowSpeech(enabled: Boolean) {
        slowSpeech = enabled
        textToSpeech?.setSpeechRate(if (enabled) 0.78f else 0.96f)
    }

    private fun applyTtsLanguage(language: AppLanguage) {
        val tts = textToSpeech ?: return
        val locale = Locale.forLanguageTag(language.localeTag)
        val result = tts.setLanguage(locale)
        val supported = result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        tts.setSpeechRate(if (slowSpeech) 0.78f else 0.96f)
        tts.setPitch(1.0f)
        if (!supported) {
            val fallbackNotice = when (language) {
                AppLanguage.TELUGU -> "Telugu voice pack is not installed on this device; showing text replies."
                AppLanguage.HINDI -> "Hindi voice pack is not installed on this device; showing text replies."
                AppLanguage.ENGLISH -> "Voice playback is unavailable on this device."
            }
            _state.update {
                it.copy(ttsLanguageSupported = false, statusNotice = fallbackNotice)
            }
        } else {
            _state.update { it.copy(ttsLanguageSupported = true, statusNotice = null) }
        }
    }

    fun startListening(language: AppLanguage, onFinalTranscript: (String) -> Unit) {
        stopSpeaking()
        currentLanguage = language
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.update {
                it.copy(
                    speechAvailable = false,
                    isListening = false,
                    statusNotice = stringsFor(language).speechUnavailable
                )
            }
            return
        }

        onFinalResultCallback = onFinalTranscript
        destroyRecognizer()

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update {
                        it.copy(isListening = true, partialTranscript = "", statusNotice = null)
                    }
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _state.update { it.copy(rmsLevel = normalized) }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.update { it.copy(isListening = false, rmsLevel = 0f) }
                }

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that clearly. Please tap the mic and try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Tap the mic when you are ready."
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone recording error. You can type below."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stringsFor(currentLanguage).micPermissionNeeded
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Voice recognition needs internet on this device. You can also type below."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice helper is busy. Please wait a second and try again."
                        else -> "Could not hear voice input. Please try again or type below."
                    }
                    Log.w(TAG, "SpeechRecognizer error=$error ($message)")
                    _state.update {
                        it.copy(isListening = false, rmsLevel = 0f, statusNotice = message)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    _state.update {
                        it.copy(isListening = false, rmsLevel = 0f, partialTranscript = text)
                    }
                    if (text.isNotEmpty()) {
                        onFinalResultCallback?.invoke(text)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _state.update { it.copy(partialTranscript = partial) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechLangTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.speechLangTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error starting SpeechRecognizer", e)
            _state.update {
                it.copy(
                    isListening = false,
                    rmsLevel = 0f,
                    statusNotice = stringsFor(language).speechUnavailable
                )
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isListening = false, rmsLevel = 0f) }
    }

    fun speak(text: String, language: AppLanguage) {
        if (text.isBlank()) return
        val tts = textToSpeech ?: return
        if (!_state.value.ttsReady) return
        applyTtsLanguage(language)
        if (!_state.value.ttsLanguageSupported) {
            // Try English fallback only if current language pack is missing, while keeping notice visible
            return
        }
        val cleanText = text
            .replace(Regex("[*_#`]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val id = UUID.randomUUID().toString()
        tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stopSpeaking() {
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isSpeaking = false, activeUtteranceId = null) }
    }

    fun clearNotice() {
        _state.update { it.copy(statusNotice = null) }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun release() {
        destroyRecognizer()
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }
        textToSpeech = null
    }
}
