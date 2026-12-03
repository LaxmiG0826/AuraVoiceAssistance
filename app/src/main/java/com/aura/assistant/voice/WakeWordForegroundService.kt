package com.aura.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.aura.assistant.MainActivity
import com.aura.assistant.R

/**
 * Opt-in foreground service for configurable wake-word detection ("Hey Assistant").
 * Always displays a persistent notification when the microphone is active so recording
 * is 100% transparent and compliant with Android 14+ foreground service rules.
 */
class WakeWordForegroundService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var wakePhrase: String = "hey assistant"
    private var languageTag: String = "en-IN"
    private var isRunning = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        wakePhrase = intent?.getStringExtra(EXTRA_WAKE_PHRASE)?.lowercase()?.trim()
            ?.ifEmpty { "hey assistant" } ?: "hey assistant"
        languageTag = intent?.getStringExtra(EXTRA_LANGUAGE_TAG) ?: "en-IN"

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        isRunning = true
        scheduleListeningCycle(0L)
        return START_STICKY
    }

    private fun scheduleListeningCycle(delayMs: Long) {
        if (!isRunning) return
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startPassiveListen() }, delayMs)
    }

    private fun startPassiveListen() {
        if (!isRunning || !SpeechRecognizer.isRecognitionAvailable(this)) return

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500L else 600L
                    scheduleListeningCycle(backoff)
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    handleRecognizedPhrase(spoken)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.lowercase()
                        .orEmpty()
                    if (partial.contains(wakePhrase)) {
                        // Wait briefly for trailing command or trigger on final result
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun handleRecognizedPhrase(spoken: String) {
        val lower = spoken.lowercase()
        val index = lower.indexOf(wakePhrase)
        if (index >= 0) {
            val trailingCommand = spoken.substring(index + wakePhrase.length)
                .trim()
                .trimStart(',', '.', ' ')
            launchAssistant(trailingCommand)
            scheduleListeningCycle(4000L)
        } else {
            scheduleListeningCycle(500L)
        }
    }

    private fun launchAssistant(trailingCommand: String) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_START_LISTENING, trailingCommand.isEmpty())
            if (trailingCommand.isNotEmpty()) {
                putExtra(MainActivity.EXTRA_INITIAL_COMMAND, trailingCommand)
            }
        }
        startActivity(launchIntent)
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.wake_word_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when Aura is listening for your wake phrase."
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_START_LISTENING, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic_tile)
            .setContentTitle("Aura wake word active")
            .setContentText("Say \"$wakePhrase\" or tap to speak")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Speak now", openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "aura_wake_word_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.aura.assistant.ACTION_STOP_WAKE_WORD"
        const val EXTRA_WAKE_PHRASE = "extra_wake_phrase"
        const val EXTRA_LANGUAGE_TAG = "extra_language_tag"

        fun start(context: Context, wakePhrase: String, languageTag: String) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                putExtra(EXTRA_WAKE_PHRASE, wakePhrase)
                putExtra(EXTRA_LANGUAGE_TAG, languageTag)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordForegroundService::class.java))
        }
    }
}
