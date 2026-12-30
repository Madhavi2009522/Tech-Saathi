package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AppLanguage
import com.example.core.SaathiStrings
import com.example.core.VoiceManager
import com.example.core.VoiceUiState
import com.example.data.RiskLevel
import com.example.data.ScamAnalysisResult
import com.example.data.ScamCheckRecord
import com.example.data.ScamInputType
import com.example.data.UiState
import com.example.ui.ScamUiState
import com.example.ui.theme.SaathiAmber
import com.example.ui.theme.SaathiAmberSoft
import com.example.ui.theme.SaathiGreen
import com.example.ui.theme.SaathiGreenSoft
import com.example.ui.theme.SaathiOnAmberSoft
import com.example.ui.theme.SaathiOnGreenSoft
import com.example.ui.theme.SaathiOnRedSoft
import com.example.ui.theme.SaathiRed
import com.example.ui.theme.SaathiRedSoft
import com.example.ui.theme.SaathiTeal

@Composable
fun ScamAlertScreen(
    strings: SaathiStrings,
    selectedLanguage: AppLanguage,
    scamState: ScamUiState,
    historyState: UiState<List<ScamCheckRecord>>,
    voiceState: VoiceUiState,
    voiceManager: VoiceManager,
    onSelectInputType: (ScamInputType) -> Unit,
    onInputTextChanged: (String) -> Unit,
    onCheckScam: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewShield = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_scam_shield_1798586078967)
    } else null

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceManager.startListening(selectedLanguage) { transcript ->
                val combined = if (scamState.inputText.isBlank()) transcript
                else "${scamState.inputText.trim()} $transcript"
                onInputTextChanged(combined)
            }
        }
    }

    val startVoiceInput: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceManager.startListening(selectedLanguage) { transcript ->
                val combined = if (scamState.inputText.isBlank()) transcript
                else "${scamState.inputText.trim()} $transcript"
                onInputTextChanged(combined)
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header with shield illustration
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AsyncImage(
                            model = R.drawable.img_scam_shield_1798586078967,
                            contentDescription = "Scam Alert Shield illustration",
                            placeholder = previewShield,
                            error = previewShield,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.scamTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = strings.scamSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Input card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Message / Call selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ScamTypePill(
                                icon = Icons.Default.Sms,
                                label = strings.scamTabMessage,
                                selected = scamState.selectedType == ScamInputType.MESSAGE,
                                onClick = { onSelectInputType(ScamInputType.MESSAGE) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scam_tab_message"),
                            )
                            ScamTypePill(
                                icon = Icons.Default.Call,
                                label = strings.scamTabCall,
                                selected = scamState.selectedType == ScamInputType.CALL,
                                onClick = { onSelectInputType(ScamInputType.CALL) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scam_tab_call"),
                            )
                        }

                        // Privacy warning banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SaathiAmberSoft,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = SaathiAmber,
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = strings.scamPrivacyNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SaathiOnAmberSoft,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = scamState.inputText,
                            onValueChange = onInputTextChanged,
                            placeholder = {
                                Text(
                                    if (scamState.selectedType == ScamInputType.MESSAGE) strings.scamMessageHint
                                    else strings.scamCallHint
                                )
                            },
                            minLines = 4,
                            maxLines = 7,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scam_input_field"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val sample = if (scamState.selectedType == ScamInputType.MESSAGE) {
                                        strings.scamSampleMessage
                                    } else {
                                        strings.scamSampleCall
                                    }
                                    onInputTextChanged(sample)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scam_sample_button"),
                            ) {
                                Text(strings.scamSampleLabel, style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (voiceState.isListening) voiceManager.stopListening()
                                    else startVoiceInput()
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (voiceState.isListening) SaathiRed else SaathiTeal
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (voiceState.isListening) SaathiRed else SaathiTeal
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("scam_voice_input_button"),
                            ) {
                                Icon(
                                    imageVector = if (voiceState.isListening) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = strings.scamSpeakHint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (voiceState.isListening) strings.stopSpeakingLabel else "Mic",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }

                        if (scamState.errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = scamState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        Button(
                            onClick = onCheckScam,
                            enabled = scamState.inputText.isNotBlank() && !scamState.isAnalyzing,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("scam_analyze_button"),
                        ) {
                            if (scamState.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.5.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(strings.scamCheckingLabel, style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    strings.scamCheckButton,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // Live structured AI result
            scamState.latestResult?.let { result ->
                item {
                    ScamResultCard(
                        result = result,
                        strings = strings,
                        onReadAloud = {
                            val spoken = buildString {
                                append(
                                    when (result.riskLevel) {
                                        RiskLevel.HIGH -> strings.scamRiskHigh
                                        RiskLevel.MEDIUM -> strings.scamRiskMedium
                                        RiskLevel.LOW -> strings.scamRiskLow
                                    }
                                )
                                append(". ")
                                append(result.explanation)
                                if (result.safetySteps.isNotEmpty()) {
                                    append(" ")
                                    append(strings.scamStepsTitle)
                                    append(": ")
                                    append(result.safetySteps.joinToString(". "))
                                }
                            }
                            voiceManager.speak(spoken, selectedLanguage)
                        },
                    )
                }
            }

            // Past saved scam check history
            item {
                Text(
                    text = strings.scamHistoryTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                )
            }

            when (historyState) {
                UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = historyState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    val checks = historyState.data
                    if (checks.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = strings.scamEmptyHistory,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        }
                    } else {
                        items(checks, key = { it.id }) { record ->
                            ScamHistoryRow(
                                record = record,
                                strings = strings,
                                onDelete = { onDeleteHistory(record.id) },
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ScamTypePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) SaathiTeal else MaterialTheme.colorScheme.outline,
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun ScamResultCard(
    result: ScamAnalysisResult,
    strings: SaathiStrings,
    onReadAloud: () -> Unit,
) {
    val (bgColor, fgColor, accentColor, label, icon) = when (result.riskLevel) {
        RiskLevel.HIGH -> RiskStyle(SaathiRedSoft, SaathiOnRedSoft, SaathiRed, strings.scamRiskHigh, Icons.Default.Error)
        RiskLevel.MEDIUM -> RiskStyle(SaathiAmberSoft, SaathiOnAmberSoft, SaathiAmber, strings.scamRiskMedium, Icons.Default.Warning)
        RiskLevel.LOW -> RiskStyle(SaathiGreenSoft, SaathiOnGreenSoft, SaathiGreen, strings.scamRiskLow, Icons.Default.CheckCircle)
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, accentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scam_result_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Large risk header banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bgColor)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                    )
                    Text(
                        text = result.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgColor,
                    )
                }
                IconButton(onClick = onReadAloud) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = strings.repeatLabel,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (result.indicators.isNotEmpty()) {
                    Text(
                        text = strings.scamIndicatorsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    result.indicators.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Text(
                    text = strings.scamExplanationTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = result.explanation,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (result.safetySteps.isNotEmpty()) {
                    Text(
                        text = strings.scamStepsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    result.safetySteps.forEachIndexed { index, step ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SaathiTeal,
                                )
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = strings.scamDisclaimer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

private data class RiskStyle(
    val bg: Color,
    val fg: Color,
    val accent: Color,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
private fun ScamHistoryRow(
    record: ScamCheckRecord,
    strings: SaathiStrings,
    onDelete: () -> Unit,
) {
    val risk = RiskLevel.fromRaw(record.riskLevel)
    val badgeColor = when (risk) {
        RiskLevel.HIGH -> SaathiRed
        RiskLevel.MEDIUM -> SaathiAmber
        RiskLevel.LOW -> SaathiGreen
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeColor.copy(alpha = 0.14f),
            ) {
                Text(
                    text = risk.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.summary,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = record.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete check",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
