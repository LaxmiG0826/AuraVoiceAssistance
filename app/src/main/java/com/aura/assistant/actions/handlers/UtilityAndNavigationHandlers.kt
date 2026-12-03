package com.aura.assistant.actions.handlers

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aura.assistant.actions.ActionHandler
import com.aura.assistant.ai.SafeMathEvaluator
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType

class WebSearchHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.WEB_SEARCH)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val query = intent.parameters["query"].orEmpty().ifBlank { intent.rawText }
        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackBrowser = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return runCatching {
            context.startActivity(searchIntent)
            ActionResult.Success("Searching the web for $query.")
        }.recoverCatching {
            context.startActivity(fallbackBrowser)
            ActionResult.Success("Searching the web for $query.")
        }.getOrElse {
            ActionResult.Failure("I couldn't open a browser to search the web.")
        }
    }
}

class CalculateHandler : ActionHandler {
    override val supportedIntents = setOf(IntentType.CALCULATE)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val cached = intent.parameters["result"]
        if (!cached.isNullOrBlank()) {
            return ActionResult.Success("The answer is $cached.")
        }
        val expr = intent.parameters["expression"].orEmpty().ifBlank { intent.rawText }
        val value = SafeMathEvaluator.evaluate(expr)
            ?: return ActionResult.Failure("I couldn't evaluate that calculation.")
        return ActionResult.Success("The answer is ${SafeMathEvaluator.formatNumber(value)}.")
    }
}

class NavigateHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.NAVIGATE)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val destination = intent.parameters["destination"].orEmpty().trim()
        if (destination.isBlank()) {
            return ActionResult.NeedsClarification("Where would you like to navigate to?", intent, "destination")
        }
        val navIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("google.navigation:q=${Uri.encode(destination)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val geoFallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            context.startActivity(navIntent)
            ActionResult.Success("Starting navigation to $destination.")
        }.recoverCatching {
            context.startActivity(geoFallback)
            ActionResult.Success("Opening maps for $destination.")
        }.getOrElse {
            ActionResult.Failure("I couldn't find a maps application on this device.")
        }
    }
}

class StopCancelHandler : ActionHandler {
    override val supportedIntents = setOf(IntentType.STOP, IntentType.CANCEL)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val msg = if (intent.type == IntentType.CANCEL) "Cancelled." else "Stopped."
        return ActionResult.Success(msg)
    }
}
