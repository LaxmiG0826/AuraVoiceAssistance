package com.aura.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aura.assistant.ui.main.AssistantScreen
import com.aura.assistant.ui.main.AssistantViewModel
import com.aura.assistant.ui.settings.SettingsScreen
import com.aura.assistant.ui.settings.SettingsViewModel
import com.aura.assistant.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {

    private val assistantViewModel: AssistantViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleTriggerIntent(intent)

        setContent {
            val state by assistantViewModel.uiState.collectAsState()
            val navController = rememberNavController()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                assistantViewModel.onPermissionResult(granted)
            }

            AuraTheme(themeMode = state.settings.themeMode) {
                NavHost(navController = navController, startDestination = "assistant") {
                    composable("assistant") {
                        AssistantScreen(
                            state = state,
                            onMicClick = assistantViewModel::onMicButtonPressed,
                            onSubmitText = assistantViewModel::submitCommand,
                            onClearConversation = assistantViewModel::clearConversation,
                            onOpenSettings = { navController.navigate("settings") },
                            onConfirmAction = assistantViewModel::confirmPendingAction,
                            onCancelAction = assistantViewModel::cancelPendingAction,
                            onSelectDisambiguation = assistantViewModel::selectDisambiguationOption,
                            onDismissDisambiguation = assistantViewModel::dismissDisambiguation,
                            onRequestPermission = { perm -> permissionLauncher.launch(perm) },
                            onDismissPermission = assistantViewModel::dismissPermissionPrompt
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTriggerIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        // Avoid leaving the microphone open when the user locks the screen or backgrounds the app
        assistantViewModel.stopAllVoiceActivity()
    }

    private fun handleTriggerIntent(intent: Intent?) {
        if (intent == null) return
        val initialCommand = intent.getStringExtra(EXTRA_INITIAL_COMMAND)
        if (!initialCommand.isNullOrBlank()) {
            assistantViewModel.submitCommand(initialCommand)
            return
        }
        val shouldListen = intent.getBooleanExtra(EXTRA_START_LISTENING, false) ||
            intent.action == Intent.ACTION_ASSIST
        if (shouldListen) {
            assistantViewModel.startVoiceListening()
        }
    }

    companion object {
        const val EXTRA_START_LISTENING = "com.aura.assistant.EXTRA_START_LISTENING"
        const val EXTRA_INITIAL_COMMAND = "com.aura.assistant.EXTRA_INITIAL_COMMAND"
    }
}
