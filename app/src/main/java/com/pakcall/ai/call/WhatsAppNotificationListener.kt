package com.pakcall.ai.call

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class WhatsAppNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val category = notification.category

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        val isCallNotification = category == Notification.CATEGORY_CALL ||
            text.contains("incoming", ignoreCase = true) && text.contains("call", ignoreCase = true) ||
            text.contains("voice call", ignoreCase = true) ||
            text.contains("video call", ignoreCase = true)

        if (isCallNotification && title.isNotBlank()) {
            CallOverlayService.show(
                context = this,
                number = if (pkg == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp",
                displayName = title,
                mode = CallOverlayService.MODE_CALLER_ID,
                status = text.ifBlank { "Incoming WhatsApp Call" }
            )
        }
    }
}
