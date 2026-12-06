package com.belal.superai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ScreenReaderService : AccessibilityService() {

    companion object {
        var instance: ScreenReaderService? = null
        var lastScreenText: String = ""

        fun captureCurrentScreen(): String {
            val service = instance ?: return ""
            val sb = StringBuilder()
            try {
                for (win in service.windows) {
                    val root = win.root ?: continue
                    val pkg = root.packageName?.toString() ?: ""
                    if (pkg != "com.belal.superai" && pkg != "com.android.systemui") {
                        extractText(root, sb)
                    }
                }
            } catch (_: Exception) {}
            if (sb.isEmpty()) {
                extractText(service.rootInActiveWindow, sb)
            }
            val result = sb.toString().trim()
            if (result.isNotEmpty()) lastScreenText = result
            return lastScreenText
        }

        private fun extractText(node: AccessibilityNodeInfo?, sb: StringBuilder) {
            if (node == null) return
            val pkg = node.packageName?.toString() ?: ""
            if (pkg == "com.belal.superai") return
            val t = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()
            if (!t.isNullOrEmpty() && t.length > 1) {
                sb.append(t).append("\n")
            } else if (!desc.isNullOrEmpty() && desc.length > 2) {
                sb.append(desc).append("\n")
            }
            for (i in 0 until node.childCount) {
                extractText(node.getChild(i), sb)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.belal.superai" && pkg != "com.android.systemui") {
            captureCurrentScreen()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
