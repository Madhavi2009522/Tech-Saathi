package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.AppLanguage
import com.example.core.SaathiStrings
import com.example.core.VoiceManager
import com.example.core.VoiceUiState
import com.example.ui.AssistantUiState
import com.example.ui.ChatBubble
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.theme.SaathiGreen
import com.example.ui.theme.SaathiRed
import com.example.ui.theme.SaathiTeal
import kotlin.math.sin

@Composable
fun VoiceAssistantScreen(
    strings: SaathiStrings,
    selectedLanguage: AppLanguage,
    assistantState: AssistantUiState,
    voiceState: VoiceUiState,
    voiceManager: VoiceManager,
    onLanguageSelected: (AppLanguage) -> Unit,
    onSendMessage: (String, Boolean) -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onSpeakConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    var micPermissionError by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = false
            voiceManager.startListening(selectedLanguage) { transcript ->
                onSendMessage(transcript, true)
            }
        } else {
            micPermissionError = true
        }
    }

    LaunchedEffect(assistantState.speakNonce) {
        if (assistantState.shouldSpeakLatest && !assistantState.latestAssistantText.isNullOrBlank()) {
            voiceManager.speak(assistantState.latestAssistantText, selectedLanguage)
            onSpeakConsumed()
        }
    }

    LaunchedEffect(assistantState.messages.size, assistantState.isThinking) {
        if (assistantState.messages.isNotEmpty()) {
            listState.animateScrollToItem(assistantState.messages.size)
        }
    }

    val startVoiceCapture: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionError = false
            voiceManager.startListening(selectedLanguage) { transcript ->
                onSendMessage(transcript, true)
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 14.dp),
        ) {
            // Compact Top Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = strings.assistantTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (voiceState.isSpeaking) {
                        OutlinedButton(
                            onClick = { voiceManager.stopSpeaking() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SaathiRed),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SaathiRed),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("stop_speaking_button"),
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.stopSpeakingLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (assistantState.messages.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_chat_button"),
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.clearChatLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            LanguageSelectorRow(
                selected = selectedLanguage,
                onSelect = onLanguageSelected,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            // Conversation list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Welcome card
                item {
                    AssistantWelcomeBubble(
                        text = strings.assistantWelcome,
                        repeatLabel = strings.repeatLabel,
                        onSpeak = { voiceManager.speak(strings.assistantWelcome, selectedLanguage) },
                    )
                }

                // Quick smartphone guidance chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.quickHelpTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            strings.quickTasks.forEach { task ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !assistantState.isThinking) {
                                            onSendMessage(task.prompt, true)
                                        }
                                        .testTag("quick_task_${task.id}"),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(assistantState.messages, key = { it.id }) { bubble ->
                    ChatMessageCard(
                        bubble = bubble,
                        strings = strings,
                        onSpeak = { voiceManager.speak(bubble.text, selectedLanguage) },
                    )
                }

                // "I did it — Next step" confirmation shortcut when assistant answered
                if (!assistantState.isThinking && !assistantState.latestAssistantText.isNullOrBlank()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    val donePhrase = when (selectedLanguage) {
                                        AppLanguage.ENGLISH -> "Done, I did that. What is the next step?"
                                        AppLanguage.TELUGU -> "నేను చేసాను. తర్వాతి అడుగు ఏమిటి?"
                                        AppLanguage.HINDI -> "हो गया, मैंने कर लिया। अगला कदम क्या है?"
                                    }
                                    onSendMessage(donePhrase, true)
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SaathiGreen,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("done_next_step_button"),
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.doneNextStepLabel, style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = {
                                    voiceManager.speak(assistantState.latestAssistantText, selectedLanguage)
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("repeat_last_button"),
                            ) {
                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.repeatLabel, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Notices / errors
            AnimatedVisibility(
                visible = micPermissionError || voiceState.statusNotice != null || assistantState.errorMessage != null
            ) {
                val noticeText = when {
                    assistantState.errorMessage != null -> assistantState.errorMessage
                    micPermissionError -> strings.micPermissionNeeded
                    else -> voiceState.statusNotice.orEmpty()
                }
                val isError = assistantState.errorMessage != null || micPermissionError
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = noticeText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                micPermissionError = false
                                voiceManager.clearNotice()
                                onDismissError()
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("OK")
                        }
                    }
                }
            }

            // Voice Control Dock + Sound-wave Visualizer + Text Fallback
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Status + waveform row
                    val statusText = when {
                        voiceState.isListening -> voiceState.partialTranscript.ifBlank { strings.listeningLabel }
                        assistantState.isThinking -> strings.thinkingLabel
                        voiceState.isSpeaking -> strings.speakingLabel
                        else -> strings.tapToSpeak
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        color = when {
                            voiceState.isListening -> SaathiTeal
                            assistantState.isThinking -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AnimatedSoundWave(
                            active = voiceState.isListening || voiceState.isSpeaking || assistantState.isThinking,
                            amplitude = when {
                                voiceState.isListening -> voiceState.rmsLevel.coerceAtLeast(0.28f)
                                voiceState.isSpeaking -> 0.6f
                                assistantState.isThinking -> 0.35f
                                else -> 0.08f
                            },
                            barColor = if (voiceState.isListening) SaathiTeal else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                        )

                        PulsingMicButton(
                            isListening = voiceState.isListening,
                            isThinking = assistantState.isThinking,
                            onClick = {
                                if (voiceState.isListening) {
                                    voiceManager.stopListening()
                                } else {
                                    startVoiceCapture()
                                }
                            },
                        )

                        AnimatedSoundWave(
                            active = voiceState.isListening || voiceState.isSpeaking || assistantState.isThinking,
                            amplitude = when {
                                voiceState.isListening -> voiceState.rmsLevel.coerceAtLeast(0.28f)
                                voiceState.isSpeaking -> 0.6f
                                assistantState.isThinking -> 0.35f
                                else -> 0.08f
                            },
                            barColor = if (voiceState.isListening) SaathiTeal else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                        )
                    }

                    // Text fallback input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = {
                                Text(
                                    strings.typePlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (textInput.isNotBlank() && !assistantState.isThinking) {
                                        onSendMessage(textInput, true)
                                        textInput = ""
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assistant_text_input"),
                        )
                        Button(
                            onClick = {
                                if (textInput.isNotBlank() && !assistantState.isThinking) {
                                    onSendMessage(textInput, true)
                                    textInput = ""
                                }
                            },
                            enabled = textInput.isNotBlank() && !assistantState.isThinking,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .heightIn(min = 54.dp)
                                .testTag("assistant_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.sendLabel,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(strings.clearChatLabel, style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Do you want to clear this conversation?",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        voiceManager.stopSpeaking()
                        onClearConversation()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(strings.clearChatLabel)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(strings.cancelLabel)
                }
            },
        )
    }
}

@Composable
private fun AssistantWelcomeBubble(
    text: String,
    repeatLabel: String,
    onSpeak: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedButton(
                onClick = onSpeak,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("welcome_listen_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(repeatLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ChatMessageCard(
    bubble: ChatBubble,
    strings: SaathiStrings,
    onSpeak: () -> Unit,
) {
    val isUser = bubble.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = if (isUser) {
                RoundedCornerShape(topStart = 22.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
            } else {
                RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
            },
            color = if (isUser) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surface,
            contentColor = if (isUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = if (isUser) 0.dp else 1.dp,
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bubble.text.isEmpty() && bubble.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(strings.thinkingLabel, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text(
                        text = bubble.text,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (!isUser && !bubble.isStreaming && bubble.text.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.testTag("speak_bubble_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = strings.repeatLabel,
                                tint = SaathiTeal,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingMicButton(
    isListening: Boolean,
    isThinking: Boolean,
    onClick: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "micPulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.14f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )

    Box(contentAlignment = Alignment.Center) {
        if (isListening) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(SaathiTeal.copy(alpha = 0.22f))
            )
        }
        Surface(
            onClick = onClick,
            enabled = !isThinking,
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = if (isListening) 8.dp else 4.dp,
            modifier = Modifier
                .size(72.dp)
                .testTag("assistant_mic_button"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = if (isListening) {
                                listOf(SaathiRed, Color(0xFFE11D48))
                            } else {
                                listOf(SaathiTeal, Color(0xFF0F766E))
                            }
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Start speaking",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedSoundWave(
    active: Boolean,
    amplitude: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    Canvas(modifier = modifier) {
        val barCount = 7
        val spacing = size.width / (barCount * 1.9f)
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val wave = if (active) {
                0.35f + 0.65f * ((sin(phase + i * 0.85f) + 1f) / 2f)
            } else {
                0.18f
            }
            val heightRatio = (wave * amplitude).coerceIn(0.14f, 0.96f)
            val barHeight = size.height * heightRatio
            val left = i * (barWidth + spacing)
            drawRoundRect(
                color = barColor.copy(alpha = if (active) 0.9f else 0.25f),
                topLeft = Offset(left, centerY - barHeight / 2f),
                size = Size(barWidth.coerceAtLeast(4f), barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
