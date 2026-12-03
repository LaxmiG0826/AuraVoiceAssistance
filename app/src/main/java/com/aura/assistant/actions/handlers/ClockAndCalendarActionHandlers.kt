package com.aura.assistant.actions.handlers

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.aura.assistant.actions.ActionHandler
import com.aura.assistant.actions.ReminderWorker
import com.aura.assistant.data.local.ReminderDao
import com.aura.assistant.data.local.ReminderEntity
import com.aura.assistant.domain.model.ActionResult
import com.aura.assistant.domain.model.AssistantIntent
import com.aura.assistant.domain.model.IntentType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class SetAlarmHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.SET_ALARM)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val rawTime = intent.parameters["time"]
        val (hour24, minute) = if (rawTime != null) {
            parseTimeTo24Hour(rawTime) ?: return ActionResult.Failure("I couldn't understand the alarm time.")
        } else {
            val h = intent.parameters["hour"]?.toIntOrNull()
                ?: return ActionResult.NeedsClarification("What time should I set the alarm for?", intent, "time")
            val m = intent.parameters["minute"]?.toIntOrNull() ?: 0
            val meridiem = intent.parameters["meridiem"].orEmpty()
            convertTo24Hour(h, m, meridiem)
        }

        val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(alarmIntent)
            val formatted = format12Hour(hour24, minute)
            ActionResult.Success("Alarm set for $formatted.")
        }.getOrElse {
            ActionResult.Failure("I couldn't find a clock app to set the alarm.")
        }
    }
}

class SetTimerHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.SET_TIMER)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val seconds = intent.parameters["seconds"]?.toIntOrNull()
            ?: parseDurationToSeconds(intent.parameters["duration"].orEmpty())
            ?: return ActionResult.NeedsClarification("How long should I set the timer for?", intent, "duration")

        val label = intent.parameters["label"] ?: "$seconds seconds"
        val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Aura Timer")
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(timerIntent)
            ActionResult.Success("Timer set for $label.")
        }.getOrElse {
            ActionResult.Failure("I couldn't start a timer on this device.")
        }
    }

    private fun parseDurationToSeconds(text: String): Int? {
        val match = Regex("(\d+)\s*(second|sec|minute|min|hour|hr)", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        val n = match.groupValues[1].toIntOrNull() ?: return null
        return when {
            match.groupValues[2].lowercase().startsWith("h") -> n * 3600
            match.groupValues[2].lowercase().startsWith("m") -> n * 60
            else -> n
        }
    }
}

class CreateReminderHandler(
    private val context: Context,
    private val reminderDao: ReminderDao
) : ActionHandler {
    override val supportedIntents = setOf(IntentType.CREATE_REMINDER)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val task = intent.parameters["task"].orEmpty().trim()
        val timeText = intent.parameters["time"].orEmpty().trim()
        val dateText = intent.parameters["date"].orEmpty().trim()

        if (task.isBlank()) {
            return ActionResult.NeedsClarification("What would you like me to remind you about?", intent, "task")
        }
        if (timeText.isBlank()) {
            return ActionResult.NeedsClarification("What time would you like me to remind you?", intent, "time")
        }

        val (hour24, minute) = parseTimeTo24Hour(timeText)
            ?: return ActionResult.NeedsClarification("I didn't catch the time. For example, say 10 AM or 5:30 PM.", intent, "time")

        val cal = Calendar.getInstance().apply {
            if (dateText.equals("tomorrow", ignoreCase = true)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val delayMillis = (cal.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1000L)
        val reminderId = reminderDao.insert(
            ReminderEntity(title = task, triggerAtMillis = cal.timeInMillis)
        )

        val workData = Data.Builder()
            .putLong(ReminderWorker.KEY_REMINDER_ID, reminderId)
            .putString(ReminderWorker.KEY_TITLE, task)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workData)
            .build()

        WorkManager.getInstance(context).enqueue(workRequest)

        val whenLabel = if (dateText.equals("tomorrow", ignoreCase = true)) {
            "tomorrow at ${format12Hour(hour24, minute)}"
        } else {
            "at ${format12Hour(hour24, minute)}"
        }
        return ActionResult.Success("Okay, I'll remind you to $task $whenLabel.")
    }
}

class CreateCalendarEventHandler(private val context: Context) : ActionHandler {
    override val supportedIntents = setOf(IntentType.CREATE_CALENDAR_EVENT)

    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val title = intent.parameters["title"]?.ifBlank { "New Event" } ?: "New Event"
        val dateText = intent.parameters["date"].orEmpty()
        val timeText = intent.parameters["time"].orEmpty()

        val cal = Calendar.getInstance().apply {
            if (dateText.equals("tomorrow", ignoreCase = true)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
            val parsed = parseTimeTo24Hour(timeText)
            if (parsed != null) {
                set(Calendar.HOUR_OF_DAY, parsed.first)
                set(Calendar.MINUTE, parsed.second)
                set(Calendar.SECOND, 0)
            }
        }

        val startMillis = cal.timeInMillis
        val endMillis = startMillis + TimeUnit.HOURS.toMillis(1)

        val calIntent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(calIntent)
            ActionResult.Success("Opened your calendar to create \"$title\".")
        }.getOrElse {
            ActionResult.Failure("I couldn't find a calendar app on this device.")
        }
    }
}

class GetTimeHandler : ActionHandler {
    override val supportedIntents = setOf(IntentType.GET_TIME)
    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val formatted = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        return ActionResult.Success("It's $formatted.")
    }
}

class GetDateHandler : ActionHandler {
    override val supportedIntents = setOf(IntentType.GET_DATE)
    override suspend fun execute(intent: AssistantIntent, confirmed: Boolean): ActionResult {
        val formatted = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
        return ActionResult.Success("Today is $formatted.")
    }
}

private fun parseTimeTo24Hour(raw: String): Pair<Int, Int>? {
    val match = Regex("(\d{1,2})(?::(\d{2}))?\s*(a\.?m\.?|p\.?m\.?)?", RegexOption.IGNORE_CASE)
        .find(raw.trim()) ?: return null
    val h = match.groupValues[1].toIntOrNull() ?: return null
    val m = match.groupValues[2].toIntOrNull() ?: 0
    val mer = match.groupValues[3].replace(".", "").lowercase()
    return convertTo24Hour(h, m, mer)
}

private fun convertTo24Hour(hour: Int, minute: Int, meridiem: String): Pair<Int, Int> {
    val safeMin = minute.coerceIn(0, 59)
    val h24 = when {
        meridiem == "pm" && hour in 1..11 -> hour + 12
        meridiem == "am" && hour == 12 -> 0
        else -> hour.coerceIn(0, 23)
    }
    return h24 to safeMin
}

private fun format12Hour(hour24: Int, minute: Int): String {
    val amPm = if (hour24 >= 12) "PM" else "AM"
    val h12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return if (minute == 0) "$h12 $amPm" else String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
}
