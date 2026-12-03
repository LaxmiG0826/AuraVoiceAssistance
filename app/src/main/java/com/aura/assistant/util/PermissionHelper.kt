package com.aura.assistant.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object PermissionHelper {

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasMicrophonePermission(context: Context): Boolean =
        isGranted(context, Manifest.permission.RECORD_AUDIO)

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun rationaleFor(permission: String): String = when (permission) {
        Manifest.permission.RECORD_AUDIO ->
            "Microphone access is needed so Aura can listen to your voice commands when you activate it."
        Manifest.permission.CALL_PHONE ->
            "Phone call permission allows Aura to place calls directly after you confirm."
        Manifest.permission.READ_CONTACTS ->
            "Contacts permission lets Aura look up the phone numbers of people you ask to call or message."
        Manifest.permission.SEND_SMS ->
            "SMS permission allows Aura to send text messages on your behalf after you confirm."
        Manifest.permission.POST_NOTIFICATIONS ->
            "Notification permission is required to alert you for reminders and show when wake-word listening is active."
        else ->
            "This permission is required to complete the device action you requested."
    }
}
