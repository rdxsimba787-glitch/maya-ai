package com.mrluma.maya.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mrluma.maya.app
import com.mrluma.maya.data.Incoming
import com.mrluma.maya.data.g
import com.mrluma.maya.data.gb
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** Reads message notifications only after the user enabled Notification Access. Never sends anything. */
class MayaNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    companion object {
        val WATCHED = mapOf(
            "com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business",
            "com.facebook.orca" to "Messenger", "org.telegram.messenger" to "Telegram"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val label = WATCHED[sbn.packageName] ?: return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (text.isBlank() || Regex("^\\d+ (new )?messages?$", RegexOption.IGNORE_CASE).matches(text)) return
        val app = applicationContext.app
        scope.launch {
            val p = app.settings.flow.first()
            if (!p.gb("msg_master", true) || p.g("msg_paused", "0") == "1" || !p.gb("cap_${sbn.packageName}", true)) return@launch
            app.db.dao().addIncoming(Incoming(pkg = sbn.packageName, appName = label, sender = title, text = text))
            app.db.dao().trimIncoming()
            if (p.gb("announce", false)) withContext(Dispatchers.Main) {
                val msg = "New $label message from $title" + if (p.gb("announce_text", false)) ". $text" else ""
                app.voice.speak(msg, p.g("lang", "bn"), p.g("speed", "1.0").toFloat(), p.g("pitch", "1.1").toFloat(), p.g("voice_name", ""))
            }
        }
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
