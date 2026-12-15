package com.mrluma.maya.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** User-enabled AccessibilityService. Never reads password fields. Clicks are only triggered after UI confirmation. */
class MayaAccessibilityService : AccessibilityService() {
    companion object { @Volatile var instance: MayaAccessibilityService? = null }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun walk(n: AccessibilityNodeInfo, f: (AccessibilityNodeInfo) -> Unit) {
        f(n)
        for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, f) }
    }

    fun visibleButtons(): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val out = linkedSetOf<String>()
        walk(root) { n ->
            if (!n.isPassword && n.isVisibleToUser && n.isClickable) {
                val t = (n.text ?: n.contentDescription)?.toString()
                if (!t.isNullOrBlank()) out += t.take(60)
            }
        }
        return out.take(60)
    }

    fun screenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        walk(root) { n -> if (!n.isPassword && n.isVisibleToUser) n.text?.toString()?.takeIf { it.isNotBlank() }?.let { sb.appendLine(it) } }
        return sb.toString().take(6000)
    }

    fun clickByText(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        for (node in root.findAccessibilityNodeInfosByText(label)) {
            if (node.isPassword) continue
            var cur: AccessibilityNodeInfo? = node
            while (cur != null && !cur.isClickable) cur = cur.parent
            if (cur != null && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        return false
    }

    fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        var done = false
        walk(root) { n ->
            if (!done && n.isScrollable)
                done = n.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
        }
        return done
    }
}
