package com.aura.assistant.actions.handlers

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import com.aura.assistant.actions.ActionHandler
import com.aura.assistant.actions.ContactResolver
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.DisambiguationOption
import com.aura.assistant.domain.model.IntentType
import com.aura.assistant.domain.model.PendingAction
import com.aura.assistant.domain.repository.SettingsRepository
import com.aura.assistant.util.PermissionHelper
import com.aura.assistant.voice.NotificationReaderService

class CallContactHandler(
    private val context: Context,
    private val contactResolver: ContactResolver,
    private val settingsRepository: SettingsRepository
) : ActionHandler {

    override val supportedIntents = setOf(IntentType.CALL_CONTACT)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val rawContact = intent.parameters["contact"].orEmpty().trim()
        val explicitNumber = intent.parameters["phoneNumber"].orEmpty().trim()
        if (rawContact.isBlank() && explicitNumber.isBlank()) {
            return ActionResult.NeedsClarification(
                promptMessage = "Who would you like me to call?",
                partialIntent = intent,
                missingSlot = "contact"
            )
        }

        val resolvedNumber: String
        val displayName: String

        if (explicitNumber.isNotBlank()) {
            resolvedNumber = explicitNumber
            displayName = rawContact.ifBlank { explicitNumber }
        } else if (rawContact.matches(Regex("[+0-9\-\s]{5,}"))) {
            resolvedNumber = rawContact
            displayName = rawContact
        } else {
            if (!PermissionHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
                return ActionResult.NeedsPermission(
                    permission = Manifest.permission.READ_CONTACTS,
                    rationale = PermissionHelper.rationaleFor(Manifest.permission.READ_CONTACTS),
                    retryIntent = intent
                )
            }
            val matches = contactResolver.findContactsByName(rawContact)
            when {
                matches.isEmpty() ->
                    return ActionResult.Failure("I couldn't find any contact named $rawContact.")
                matches.size > 1 -> {
                    val options = matches.take(5).map {
                        DisambiguationOption(
                            id = it.id,
                            title = it.displayName,
                            subtitle = it.phoneNumber,
                            value = it.phoneNumber
                        )
                    }
                    return ActionResult.NeedsDisambiguation(
                        promptMessage = "I found ${matches.size} contacts matching $rawContact. Which one would you like to call?",
                        options = options,
                        originalIntent = intent,
                        parameterKey = "phoneNumber"
                    )
                }
                else -> {
                    resolvedNumber = matches.first().phoneNumber
                    displayName = matches.first().displayName
                }
            }
        }

        val settings = settingsRepository.getCurrentSettings()
        if (settings.confirmSensitiveActions && !confirmed) {
            return ActionResult.NeedsConfirmation(
                pendingAction = PendingAction(
                    intent = intent.copy(
                        parameters = intent.parameters + mapOf(
                            "contact" to displayName,
                            "phoneNumber" to resolvedNumber
                        )
                    ),
                    title = "Confirm phone call",
                    summary = "Call $displayName ($resolvedNumber)?",
                    confirmButtonLabel = "Call"
                ),
                promptMessage = "Should I call $displayName?"
            )
        }

        val hasCallPerm = PermissionHelper.isGranted(context, Manifest.permission.CALL_PHONE)
        val callAction = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val callIntent = Intent(callAction, Uri.parse("tel:${Uri.encode(resolvedNumber)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(callIntent)
            ActionResult.Success("Calling $displayName.")
        }.getOrElse {
            ActionResult.Failure("I couldn't start the phone call on this device.")
        }
    }
}

class SendSmsHandler(
    private val context: Context,
    private val contactResolver: ContactResolver,
    private val settingsRepository: SettingsRepository
) : ActionHandler {

    override val supportedIntents = setOf(IntentType.SEND_SMS)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val rawContact = intent.parameters["contact"].orEmpty().trim()
        val messageBody = intent.parameters["message"].orEmpty().trim()
        val explicitNumber = intent.parameters["phoneNumber"].orEmpty().trim()

        if (rawContact.isBlank() && explicitNumber.isBlank()) {
            return ActionResult.NeedsClarification(
                promptMessage = "Who would you like to send the message to?",
                partialIntent = intent,
                missingSlot = "contact"
            )
        }
        if (messageBody.isBlank()) {
            return ActionResult.NeedsClarification(
                promptMessage = "What would you like to say to $rawContact?",
                partialIntent = intent,
                missingSlot = "message"
            )
        }

        val resolvedNumber: String
        val displayName: String

        if (explicitNumber.isNotBlank()) {
            resolvedNumber = explicitNumber
            displayName = rawContact.ifBlank { explicitNumber }
        } else if (rawContact.matches(Regex("[+0-9\-\s]{5,}"))) {
            resolvedNumber = rawContact
            displayName = rawContact
        } else {
            if (!PermissionHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
                return ActionResult.NeedsPermission(
                    permission = Manifest.permission.READ_CONTACTS,
                    rationale = PermissionHelper.rationaleFor(Manifest.permission.READ_CONTACTS),
                    retryIntent = intent
                )
            }
            val matches = contactResolver.findContactsByName(rawContact)
            when {
                matches.isEmpty() ->
                    return ActionResult.Failure("I couldn't find any contact named $rawContact.")
                matches.size > 1 -> {
                    val options = matches.take(5).map {
                        DisambiguationOption(it.id, it.displayName, it.phoneNumber, it.phoneNumber)
                    }
                    return ActionResult.NeedsDisambiguation(
                        promptMessage = "I found ${matches.size} contacts named $rawContact. Which one should I message?",
                        options = options,
                        originalIntent = intent,
                        parameterKey = "phoneNumber"
                    )
                }
                else -> {
                    resolvedNumber = matches.first().phoneNumber
                    displayName = matches.first().displayName
                }
            }
        }

        val settings = settingsRepository.getCurrentSettings()
        if (settings.confirmSensitiveActions && !confirmed) {
            return ActionResult.NeedsConfirmation(
                pendingAction = PendingAction(
                    intent = intent.copy(
                        parameters = intent.parameters + mapOf(
                            "contact" to displayName,
                            "phoneNumber" to resolvedNumber
                        )
                    ),
                    title = "Confirm SMS",
                    summary = "Send to $displayName ($resolvedNumber): \"$messageBody\"",
                    confirmButtonLabel = "Send"
                ),
                promptMessage = "Ready to send \"$messageBody\" to $displayName. Should I send it?"
            )
        }

        return if (PermissionHelper.isGranted(context, Manifest.permission.SEND_SMS)) {
            runCatching {
                val smsManager = context.getSystemService(SmsManager::class.java)
                smsManager.sendTextMessage(resolvedNumber, null, messageBody, null, null)
                ActionResult.Success("Message sent to $displayName.")
            }.getOrElse {
                openSmsComposerFallback(resolvedNumber, messageBody, displayName)
            }
        } else {
            openSmsComposerFallback(resolvedNumber, messageBody, displayName)
        }
    }

    private fun openSmsComposerFallback(number: String, body: String, displayName: String): ActionResult {
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(smsIntent)
            ActionResult.Success("Opened your messaging app with the message for $displayName.")
        }.getOrElse {
            ActionResult.Failure("I couldn't open a messaging app on this device.")
        }
    }
}

class SearchContactsHandler(
    private val context: Context,
    private val contactResolver: ContactResolver
) : ActionHandler {
    override val supportedIntents = setOf(IntentType.SEARCH_CONTACTS)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val query = intent.parameters["query"].orEmpty()
        if (!PermissionHelper.isGranted(context, Manifest.permission.READ_CONTACTS)) {
            return ActionResult.NeedsPermission(
                permission = Manifest.permission.READ_CONTACTS,
                rationale = PermissionHelper.rationaleFor(Manifest.permission.READ_CONTACTS),
                retryIntent = intent
            )
        }
        val matches = contactResolver.findContactsByName(query)
        if (matches.isEmpty()) {
            return ActionResult.Failure("No contacts found matching $query.")
        }
        val summary = matches.take(3).joinToString("; ") { "${it.displayName}: ${it.phoneNumber}" }
        return ActionResult.Success("I found: $summary")
    }
}

class ReadNotificationsHandler : ActionHandler {
    override val supportedIntents = setOf(IntentType.READ_NOTIFICATIONS)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        if (!NotificationReaderService.isConnected) {
            return ActionResult.Failure(
                "Notification access isn't enabled yet. Turn on Aura Notification Reader in Android Notification Access settings to let me read notifications."
            )
        }
        val items = NotificationReaderService.getRecentNotifications()
        if (items.isEmpty()) {
            return ActionResult.Success("You have no recent notifications.")
        }
        val summary = items.take(3).joinToString(". ") { n ->
            listOf(n.title, n.text).filter { it.isNotBlank() }.joinToString(": ")
        }
        return ActionResult.Success("Here are your recent notifications. $summary")
    }
}
