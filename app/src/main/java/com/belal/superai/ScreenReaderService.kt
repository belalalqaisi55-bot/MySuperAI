package com.belal.superai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ScreenReaderService : AccessibilityService() {

    companion object {
        var instance: ScreenReaderService? = null
        var lastScreenText: String = ""
        var lastPackageName: String = ""

        fun captureCurrentScreen(): String {
            val service = instance ?: return lastScreenText
            val sb = StringBuilder()

            try {
                for (win in service.windows) {
                    val root = win.root ?: continue
                    val pkg = root.packageName?.toString() ?: ""
                    if (pkg.isNotEmpty() && pkg != "com.belal.superai" && pkg != "com.android.systemui") {
                        extractText(root, sb, mutableSetOf())
                    }
                }
            } catch (_: Exception) {}

            if (sb.isEmpty()) {
                try {
                    val activeRoot = service.rootInActiveWindow
                    val pkg = activeRoot?.packageName?.toString() ?: ""
                    if (pkg.isNotEmpty() && pkg != "com.belal.superai" && pkg != "com.android.systemui") {
                        extractText(activeRoot, sb, mutableSetOf())
                    }
                } catch (_: Exception) {}
            }

            val result = sb.toString().trim()
            if (result.length > 5) {
                lastScreenText = result.take(3500)
            }
            return lastScreenText
        }

        private fun extractText(node: AccessibilityNodeInfo?, sb: StringBuilder, visited: MutableSet<String>) {
            if (node == null || sb.length > 3500) return
            val pkg = node.packageName?.toString() ?: ""
            if (pkg == "com.belal.superai" || pkg == "com.android.systemui") return

            val t = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()

            if (!t.isNullOrEmpty() && t.length > 1 && visited.add(t)) {
                sb.append(t).append("\n")
            } else if (!desc.isNullOrEmpty() && desc.length > 2 && visited.add(desc)) {
                sb.append(desc).append("\n")
            }

            for (i in 0 until node.childCount) {
                try {
                    extractText(node.getChild(i), sb, visited)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.belal.superai" || pkg == "com.android.systemui") return

        val sb = StringBuilder()
        val visited = mutableSetOf<String>()

        try {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null && activeRoot.packageName?.toString() == pkg) {
                extractText(activeRoot, sb, visited)
            }
        } catch (_: Exception) {}

        if (sb.isEmpty()) {
            try {
                var src = event.source
                while (src?.parent != null) {
                    src = src.parent
                }
                extractText(src, sb, visited)
            } catch (_: Exception) {}
        }

        val captured = sb.toString().trim()
        if (captured.length > 5) {
            lastPackageName = pkg
            lastScreenText = captured.take(3500)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }
}
