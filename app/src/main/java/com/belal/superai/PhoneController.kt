package com.belal.superai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import java.net.URLEncoder

object PhoneController {

    fun tryExecuteCommand(context: Context, prompt: String): String? {
        val p = prompt.trim()

        if (p.startsWith("اتصل") || p.startsWith("مكالمة")) {
            val num = p.replace(Regex("[^0-9+]"), "")
            if (num.length >= 3) {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return "📞 تم فتح شاشة الاتصال بالرقم: $num"
            }
        }

        if (p.startsWith("واتساب") || p.contains("ارسل واتساب") || p.contains("أرسل واتساب")) {
            val num = p.replace(Regex("[^0-9]"), "")
            val msg = p.replace(Regex("(واتساب|ارسل|أرسل|الى|إلى|[0-9+])"), "").trim()
            val url = if (num.length >= 7) {
                java.net.URLDecoder.decode("https%3A%2F%2Fapi%2Ewhatsapp%2Ecom%2Fsend%3Fphone%3D", "UTF-8") + num + "&text=" + URLEncoder.encode(msg, "UTF-8")
            } else {
                java.net.URLDecoder.decode("https%3A%2F%2Fapi%2Ewhatsapp%2Ecom%2Fsend%3Ftext%3D", "UTF-8") + URLEncoder.encode(msg, "UTF-8")
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return "💬 تم فتح واتساب بالرسالة: \"$msg\""
        }

        if (p.startsWith("منبه") || p.contains("اضبط منبه")) {
            val nums = Regex("\\d+").findAll(p).map { it.value.toInt() }.toList()
            if (nums.isNotEmpty()) {
                val hour = nums[0].coerceIn(0, 23)
                val min = if (nums.size > 1) nums[1].coerceIn(0, 59) else 0
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, min)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "منبه MySuperAI")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return "⏰ تم ضبط المنبه على الساعة $hour:${min.toString().padStart(2, '0')}"
            }
        }

        if (p.startsWith("افتح ")) {
            val appName = p.removePrefix("افتح ").trim().lowercase()
            if (appName.contains("واي فاي") || appName.contains("wifi")) {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "📶 تم فتح إعدادات الواي فاي"
            }
            if (appName.contains("بلوتوث") || appName.contains("bluetooth")) {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "🔵 تم فتح إعدادات البلوتوث"
            }
            val pm = context.packageManager
            val apps = pm.getInstalledApplications(0)
            for (app in apps) {
                val label = pm.getApplicationLabel(app).toString().lowercase()
                if (label.contains(appName)) {
                    val launch = pm.getLaunchIntentForPackage(app.packageName)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                        return "🚀 تم فتح تطبيق: ${pm.getApplicationLabel(app)}"
                    }
                }
            }
        }

        return null
    }
}
