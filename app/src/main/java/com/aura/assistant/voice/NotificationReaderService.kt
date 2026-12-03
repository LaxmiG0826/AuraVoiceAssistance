package com.aura.assistant.voice

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class CapturedNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val postedAt: Long
)

class NotificationReaderService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        refreshActive()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActive()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActive()
    }

    private fun refreshActive() {
        val list = activeNotifications
            ?.filter { !it.isOngoing && it.packageName != packageName }
            ?.mapNotNull { sbn ->
                val extras = sbn.notification.extras
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                if (title.isBlank() && text.isBlank()) null
                else CapturedNotification(sbn.packageName, title, text, sbn.postTime)
            }
            ?.sortedByDescending { it.postedAt }
            ?.take(5)
            .orEmpty()

        recentNotifications.clear()
        recentNotifications.addAll(list)
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        private val recentNotifications = CopyOnWriteArrayList<CapturedNotification>()

        fun getRecentNotifications(): List<CapturedNotification> = recentNotifications.toList()
    }
}
