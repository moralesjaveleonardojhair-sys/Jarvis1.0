package com.leonardo.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class JarvisNotifications : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val e = sbn.notification.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE) ?: ""
        val text = e.getCharSequence(Notification.EXTRA_TEXT) ?: ""
        if (title.isEmpty() && text.isEmpty()) return
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (ex: Exception) { sbn.packageName }
        synchronized(recent) {
            recent.add(0, "$app: $title. $text")
            while (recent.size > 10) recent.removeAt(recent.size - 1)
        }
    }

    companion object {
        val recent = mutableListOf<String>()
    }
}
