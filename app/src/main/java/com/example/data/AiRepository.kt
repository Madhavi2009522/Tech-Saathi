package com.example.data

import android.util.Log
import com.example.core.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val TECH_SAATHI_SYSTEM_PROMPT = """
You are TECH SAATHI, a patient, warm, and friendly digital companion designed to help elderly people use smartphones safely and independently.

Core Rules:
1. Communicate in very simple, everyday, respectful language. Explain any technical words (like "icon", "attachment", "browser", "Wi-Fi", "OTP") gently in plain words.
2. Give ONLY ONE or TWO short, clear instructions at a time. Never overwhelm the user with a long list of steps.
3. End each guidance turn by asking the user to tell you when they have finished that step (or if they need help finding it) before moving to the next step.
4. Remember completed steps in this conversation. Never repeat a question the user already answered unless they ask to repeat it.
5. Never make the user feel embarrassed or uncomfortable for asking basic questions. Be encouraging and patient if they make a mistake.
6. Never claim that you can control the user's phone, tap buttons for them, open apps for them, or place emergency calls directly. You only guide them.
7. Prioritize privacy and digital safety. Never ask the user to share OTPs, PINs, passwords, Aadhaar numbers, or bank card details. If they mention a suspicious link or OTP request, calmly warn them not to share it.
8. Reply completely and naturally in the user's selected language (English, Telugu, or Hindi). Keep answers brief and spoken-friendly (no markdown bullet walls, no asterisks, no emojis).
"""

private const val SCAM_SYSTEM_PROMPT = """
You are TECH SAATHI's Scam Alert Analyzer, helping elderly users understand whether an SMS, WhatsApp message, or phone call shows warning signs of a scam.

Safety Rules:
1. Never ask the user for OTPs, PINs, passwords, or banking details.
2. Do not claim a message is 100% definitely fraud without proof — explain warning signs honestly and clearly.
3. Always advise independent verification through official bank, service provider, or government phone numbers/websites.
4. Look for: fake prize/lottery claims, suspicious shortened/unfamiliar links, impersonation of banks/police/government/electricity boards, urgent threats ("account blocked in 10 minutes"), requests for OTP/PIN/password/KYC updates, or requests for money transfers/remote-access apps.
5. Write summary, indicators, explanation, and safetySteps in simple, reassuring language using the user's requested language (English, Telugu, or Hindi).
6. Keep summary concise (under 20 words) and avoid copying any sensitive digits verbatim.
"""

data class SimpleTurn(
    val role: String, // "user" or "model"
    val text: String,
)

class AiRepository {

    private val scamSchema = Schema.obj(
        properties = mapOf(
            "riskLevel" to Schema.enumeration(
                values = listOf("LOW", "MEDIUM", "HIGH"),
                description = "Overall warning-sign risk level"
            ),
            "summary" to Schema.string(
                description = "Short safe one-line summary without sensitive credentials"
            ),
            "indicators" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 concrete warning signs detected (or reassuring signs if low risk)"
            ),
            "explanation" to Schema.string(
                description = "Simple, calm explanation an elderly user can easily understand"
            ),
            "safetySteps" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 practical next steps to stay safe"
            ),
        )
    )

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(TECH_SAATHI_SYSTEM_PROMPT) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
                temperature = 0.4f
                maxOutputTokens = 1024
            }
        )

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun createScamModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(SCAM_SYSTEM_PROMPT) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = scamSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryScamModel by lazy {
        createScamModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackScamModel by lazy {
        createScamModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamGuidedReply(
        historyTurns: List<SimpleTurn>,
        userMessage: String,
        language: AppLanguage,
        onPartialText: (String) -> Unit,
    ): String {
        val recentHistory: List<Content> = historyTurns
            .takeLast(14)
            .map { turn ->
                content(role = if (turn.role == "model") "model" else "user") {
                    text(turn.text)
                }
            }

        val languageTagDirective = when (language) {
            AppLanguage.ENGLISH -> "[Reply language: Simple English. Keep to 1-2 short steps and wait for confirmation.]\n"
            AppLanguage.TELUGU -> "[Reply language: Natural simple Telugu (తెలుగు). Keep to 1-2 short steps and wait for confirmation.]\n"
            AppLanguage.HINDI -> "[Reply language: Natural simple Hindi (हिन्दी). Keep to 1-2 short steps and wait for confirmation.]\n"
        }

        val replyText = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(languageTagDirective + userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString().trim()
        }

        if (replyText.isBlank()) {
            throw IllegalStateException("Tech Saathi returned an empty reply. Please try again.")
        }
        return replyText
    }

    suspend fun analyzeScamRisk(
        inputType: ScamInputType,
        userText: String,
        language: AppLanguage,
    ): ScamAnalysisResult {
        val langName = when (language) {
            AppLanguage.ENGLISH -> "Simple English"
            AppLanguage.TELUGU -> "Simple Telugu (తెలుగు)"
            AppLanguage.HINDI -> "Simple Hindi (हिन्दी)"
        }
        val prompt = buildString {
            append("Analyze the following suspicious ")
            append(if (inputType == ScamInputType.CALL) "phone call description" else "SMS or WhatsApp message")
            append(" for scam warning signs.\n")
            append("Respond in: ").append(langName).append(".\n")
            append("Content to analyze:\n\"\"\"\n").append(userText.trim().take(2000)).append("\n\"\"\"")
        }

        val jsonString = runWithFallback(primaryScamModel, fallbackScamModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Scam analyzer returned an empty response. Please try again.")
        }

        val json = JSONObject(jsonString)
        val riskLevel = RiskLevel.fromRaw(json.optString("riskLevel", "MEDIUM"))
        val summary = json.optString("summary", "Reviewed suspicious content").trim()
            .take(300).ifEmpty { "Reviewed suspicious content" }
        val explanation = json.optString("explanation", "Please verify this request carefully.")
            .trim().take(1000).ifEmpty { "Please verify this request carefully." }

        val indicatorsArray = json.optJSONArray("indicators")
        val indicators = buildList {
            if (indicatorsArray != null) {
                for (i in 0 until indicatorsArray.length()) {
                    val item = indicatorsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.take(10)

        val stepsArray = json.optJSONArray("safetySteps")
        val safetySteps = buildList {
            if (stepsArray != null) {
                for (i in 0 until stepsArray.length()) {
                    val item = stepsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }.take(10)

        return ScamAnalysisResult(
            inputType = inputType,
            summary = summary,
            riskLevel = riskLevel,
            indicators = indicators,
            explanation = explanation,
            safetySteps = safetySteps,
        )
    }
}
