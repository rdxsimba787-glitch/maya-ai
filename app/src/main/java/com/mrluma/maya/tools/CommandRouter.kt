package com.mrluma.maya.tools

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.mrluma.maya.MayaApp
import com.mrluma.maya.data.Memory
import com.mrluma.maya.data.Reminder
import com.mrluma.maya.service.MayaAccessibilityService

object CommandRouter {
    /** Returns a reply when the text is a supported phone command, otherwise null (→ ask the AI). */
    suspend fun tryHandle(app: MayaApp, raw: String): String? {
        val t = raw.trim()
        val low = t.lowercase()

        Regex("^(remember that|remember|মনে রাখো|মনে রাখ)\\s+(.+)$", RegexOption.IGNORE_CASE).find(t)?.let {
            app.db.dao().addMemory(Memory(text = it.groupValues[2])); return "Saved to memory: ${it.groupValues[2]}"
        }

        Regex("remind me (?:to )?(.+?) in (\\d+)\\s*(minutes?|mins?|hours?|hrs?)", RegexOption.IGNORE_CASE).find(t)?.let {
            return makeReminder(app, it.groupValues[1], it.groupValues[2].toLong(), it.groupValues[3].startsWith("h", true))
        }
        Regex("(\\d+)\\s*(মিনিট|ঘণ্টা|ঘন্টা)\\s*পর(?:ে)?\\s*(.+?)\\s*মনে করিয়ে").find(t)?.let {
            return makeReminder(app, it.groupValues[3], it.groupValues[1].toLong(), it.groupValues[2] != "মিনিট")
        }

        if (low in listOf("go home", "home screen", "go to home", "হোমে যাও", "হোম স্ক্রিনে যাও")) return global(AccessibilityService.GLOBAL_ACTION_HOME, "Going to the home screen.")
        if (low in listOf("go back", "back", "পেছনে যাও")) return global(AccessibilityService.GLOBAL_ACTION_BACK, "Going back.")
        if (low.startsWith("scroll down") || low.startsWith("নিচে স্ক্রল")) return scroll(true)
        if (low.startsWith("scroll up") || low.startsWith("উপরে স্ক্রল")) return scroll(false)
        if (low.contains("what buttons") || low.contains("visible buttons") || low.contains("কী কী বাটন")) {
            val s = MayaAccessibilityService.instance ?: return "Please enable MAYA in Settings → Accessibility first."
            val b = s.visibleButtons(); return if (b.isEmpty()) "I can't see any labelled buttons right now." else "Buttons on screen: " + b.take(15).joinToString(", ")
        }
        if (low == "open settings" || low == "সেটিংস খোলো") { start(app, Intent(Settings.ACTION_SETTINGS)); return "Opening Android Settings." }

        val name = Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
            ?: Regex("^(.+?)\\s+(?:খোলো|খোল|ওপেন করো|চালু করো)$").find(t)?.groupValues?.get(1)
        if (name != null) {
            val hits = AppLauncher.search(app, name.trim())
            if (hits.isEmpty()) return "I couldn't find an installed app named \"$name\"."
            return if (AppLauncher.open(app, hits.first().pkg)) "Opening ${hits.first().label}." else "I couldn't open ${hits.first().label}."
        }
        return null
    }

    private suspend fun makeReminder(app: MayaApp, title: String, n: Long, hours: Boolean): String {
        val time = System.currentTimeMillis() + n * (if (hours) 3_600_000L else 60_000L)
        val r = Reminder(title = title.trim(), time = time)
        val id = app.db.dao().addReminder(r)
        Reminders.schedule(app, r.copy(id = id))
        return "Okay, I'll remind you to ${title.trim()} in $n ${if (hours) "hour(s)" else "minute(s)"}."
    }
    private fun global(action: Int, ok: String): String {
        val s = MayaAccessibilityService.instance ?: return "Please enable MAYA in Settings → Accessibility first."
        return if (s.performGlobalAction(action)) ok else "Android refused that action."
    }
    private fun scroll(fwd: Boolean): String {
        val s = MayaAccessibilityService.instance ?: return "Please enable MAYA in Settings → Accessibility first."
        return if (s.scroll(fwd)) "Scrolling ${if (fwd) "down" else "up"}." else "I couldn't find anything to scroll."
    }
    private fun start(ctx: Context, i: Intent) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i) }
}
