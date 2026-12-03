package com.aura.assistant.actions.handlers

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.aura.assistant.actions.ActionHandler
import com.aura.assistant.actions.AppLauncherResolver
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

class OpenAppHandler(
    private val context: Context,
    private val appResolver: AppLauncherResolver
) : ActionHandler {
    override val supportedIntents = setOf(IntentType.OPEN_APP)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val appName = intent.parameters["appName"].orEmpty().trim()
        val resolved = appResolver.findApp(appName)
            ?: return ActionResult.Failure("I couldn't find an installed app named $appName.")

        val launchIntent = context.packageManager.getLaunchIntentForPackage(resolved.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ActionResult.Failure("I couldn't launch ${resolved.label}.")

        return runCatching {
            context.startActivity(launchIntent)
            ActionResult.Success("Opening ${resolved.label}.")
        }.getOrElse {
            ActionResult.Failure("Unable to open ${resolved.label}.")
        }
    }
}

class OpenCameraHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.OPEN_CAMERA)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val cameraIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(cameraIntent)
            ActionResult.Success("Opening camera.")
        }.getOrElse {
            ActionResult.Failure("I couldn't find a camera app on this device.")
        }
    }
}

class MediaControlHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.MEDIA_CONTROL)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val command = intent.parameters["command"].orEmpty()
        val query = intent.parameters["query"].orEmpty()

        if (command == "play" && query.isNotBlank() && query.lowercase() != "music") {
            val searchPlayIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(android.app.SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(searchPlayIntent) }.isSuccess) {
                return ActionResult.Success("Sure, playing $query.")
            }
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (command) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))

        val reply = when (command) {
            "play" -> "Playing music."
            "pause" -> "Paused media playback."
            "next" -> "Skipped to the next track."
            "previous" -> "Going back to the previous track."
            else -> "Done."
        }
        return ActionResult.Success(reply)
    }
}

class AdjustVolumeHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.ADJUST_VOLUME)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = intent.parameters["direction"].orEmpty()

        val adjustFlag = when (direction) {
            "up" -> AudioManager.ADJUST_RAISE
            "down" -> AudioManager.ADJUST_LOWER
            "mute" -> AudioManager.ADJUST_MUTE
            "unmute" -> AudioManager.ADJUST_UNMUTE
            else -> AudioManager.ADJUST_SAME
        }
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            adjustFlag,
            AudioManager.FLAG_SHOW_UI
        )
        val reply = when (direction) {
            "up" -> "Turned the volume up."
            "down" -> "Turned the volume down."
            "mute" -> "Muted media volume."
            "unmute" -> "Unmuted media volume."
            else -> "Adjusted the volume."
        }
        return ActionResult.Success(reply)
    }
}

class OpenSettingsHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.OPEN_SETTINGS)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val target = intent.parameters["target"].orEmpty()
        val (action, label) = when (target) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS to "Wi-Fi settings"
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth settings"
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Location settings"
            else -> Settings.ACTION_SETTINGS to "system settings"
        }
        val settingsIntent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(settingsIntent)
            ActionResult.Success("Opening $label.")
        }.getOrElse {
            ActionResult.Failure("I couldn't open $label.")
        }
    }
}
