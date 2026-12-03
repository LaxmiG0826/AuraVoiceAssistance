package com.aura.assistant.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aura.assistant.domain.model.ResponseMode
import com.aura.assistant.domain.model.ThemeMode
import com.aura.assistant.util.PermissionHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val voices by viewModel.availableVoices.collectAsState()
    val authToken by viewModel.authToken.collectAsState()

    var nameInput by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
    var wakePhraseInput by remember(settings.wakeWordPhrase) { mutableStateOf(settings.wakeWordPhrase) }
    var backendUrlInput by remember(settings.backendBaseUrl) { mutableStateOf(settings.backendBaseUrl) }
    var tokenInput by remember(authToken) { mutableStateOf(authToken) }
    var smartHomeInput by remember(settings.smartHomeWebhookUrl) { mutableStateOf(settings.smartHomeWebhookUrl) }

    var langMenuExpanded by remember { mutableStateOf(false) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    val supportedLanguages = listOf(
        "en-IN" to "English (India)",
        "en-US" to "English (US)",
        "te-IN" to "Telugu (తెలుగు)",
        "hi-IN" to "Hindi (हिन्दी)"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Privacy") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionHeader("Assistant Identity & Activation")
            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    viewModel.updateAssistantName(it)
                },
                label = { Text("Assistant Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            SwitchRow(
                title = "Wake Word Listening",
                subtitle = "Runs a visible foreground notification while listening for your wake phrase",
                checked = settings.wakeWordEnabled,
                onCheckedChange = viewModel::toggleWakeWord
            )
            OutlinedTextField(
                value = wakePhraseInput,
                onValueChange = {
                    wakePhraseInput = it
                    viewModel.updateWakeWordPhrase(it)
                },
                label = { Text("Wake Word Phrase") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()
            SectionHeader("Voice & Language")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Language", style = MaterialTheme.typography.bodyLarge)
                Column {
                    OutlinedButton(onClick = { langMenuExpanded = true }) {
                        val currentLabel = supportedLanguages.firstOrNull { it.first == settings.languageTag }?.second
                            ?: settings.languageTag
                        Text(currentLabel)
                    }
                    DropdownMenu(expanded = langMenuExpanded, onDismissRequest = { langMenuExpanded = false }) {
                        supportedLanguages.forEach { (tag, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.updateLanguage(tag)
                                    langMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (voices.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TTS Voice", style = MaterialTheme.typography.bodyLarge)
                    Column {
                        OutlinedButton(onClick = { voiceMenuExpanded = true }) {
                            Text(settings.ttsVoiceName.ifBlank { "System Default" }.take(20))
                        }
                        DropdownMenu(expanded = voiceMenuExpanded, onDismissRequest = { voiceMenuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("System Default") },
                                onClick = {
                                    viewModel.updateVoice("")
                                    voiceMenuExpanded = false
                                }
                            )
                            voices.take(12).forEach { voice ->
                                DropdownMenuItem(
                                    text = { Text(voice) },
                                    onClick = {
                                        viewModel.updateVoice(voice)
                                        voiceMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Text("Speech Speed: ${String.format("%.1fx", settings.speechRate)}")
            Slider(
                value = settings.speechRate,
                onValueChange = viewModel::updateSpeechRate,
                valueRange = 0.5f..2.0f,
                steps = 14
            )

            SwitchRow(
                title = "Voice-Only Response Mode",
                subtitle = "Hide conversation log on the main screen and respond primarily by voice",
                checked = settings.responseMode == ResponseMode.VOICE_ONLY,
                onCheckedChange = { voiceOnly ->
                    viewModel.updateResponseMode(
                        if (voiceOnly) ResponseMode.VOICE_ONLY else ResponseMode.VOICE_AND_TEXT
                    )
                }
            )

            HorizontalDivider()
            SectionHeader("AI Backend & Smart Home")
            OutlinedTextField(
                value = backendUrlInput,
                onValueChange = {
                    backendUrlInput = it
                    viewModel.updateBackendUrl(it)
                },
                label = { Text("Backend Proxy Base URL") },
                supportingText = { Text("Never store raw LLM keys in the app; point to your secure proxy.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tokenInput,
                onValueChange = {
                    tokenInput = it
                    viewModel.updateAuthToken(it)
                },
                label = { Text("Backend Client Bearer Token (Encrypted)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = smartHomeInput,
                onValueChange = {
                    smartHomeInput = it
                    viewModel.updateSmartHomeUrl(it)
                },
                label = { Text("Smart-Home Webhook URL (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()
            SectionHeader("Privacy, Memory & Permissions")
            SwitchRow(
                title = "Conversation Memory",
                subtitle = "Remember session context and save conversation history locally on device",
                checked = settings.conversationMemoryEnabled,
                onCheckedChange = viewModel::updateConversationMemory
            )
            SwitchRow(
                title = "Confirm Sensitive Actions",
                subtitle = "Ask for confirmation before placing phone calls or sending SMS",
                checked = settings.confirmSensitiveActions,
                onCheckedChange = viewModel::updateConfirmSensitive
            )

            Text(
                text = "Microphone Permission: " +
                    if (PermissionHelper.hasMicrophonePermission(context)) "Granted" else "Not granted",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Notification Permission: " +
                    if (PermissionHelper.hasNotificationPermission(context)) "Granted" else "Not granted",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Android Notification Access Settings")
            }

            HorizontalDivider()
            SectionHeader("Appearance")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    if (selected) {
                        Button(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    } else {
                        OutlinedButton(
                            onClick = { viewModel.updateThemeMode(mode) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = viewModel::clearHistory,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear Conversation History")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
