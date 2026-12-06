package com.belal.superai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.net.URLEncoder

object PhoneController {

    private val arabicAliases = mapOf(
        "واتساب" to listOf("whatsapp", "com.whatsapp"),
        "واتس" to listOf("whatsapp", "com.whatsapp"),
        "يوتيوب" to listOf("youtube", "com.google.android.youtube"),
        "فيسبوك" to listOf("facebook", "com.facebook.katana"),
        "فيس" to listOf("facebook", "com.facebook.katana"),
        "تليجرام" to listOf("telegram", "org.telegram.messenger"),
        "تلجرام" to listOf("telegram", "org.telegram.messenger"),
        "انستقرام" to listOf("instagram", "com.instagram.android"),
        "انستغرام" to listOf("instagram", "com.instagram.android"),
        "تيك توك" to listOf("tiktok", "com.zhiliaoapp.musically"),
        "سناب" to listOf("snapchat", "com.snapchat.android"),
        "تويتر" to listOf("twitter", "x", "com.twitter.android"),
        "اكس" to listOf("x", "twitter", "com.twitter.android"),
        "جوجل" to listOf("google", "chrome", "com.android.chrome"),
        "كروم" to listOf("chrome", "com.android.chrome"),
        "خرائط" to listOf("maps", "com.google.android.apps.maps"),
        "معرض" to listOf("gallery", "photos"),
        "استوديو" to listOf("gallery", "photos"),
        "متجر" to listOf("play store", "com.android.vending")
    )

    fun tryExecuteCommand(context: Context, prompt: String): String? {
        val p = prompt.trim()
            .replace("إفتح", "افتح")
            .replace("أفتح", "افتح")
            .replace("أرسل", "ارسل")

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

        if (p.startsWith("واتساب ") || p.contains("ارسل واتساب")) {
            val num = p.replace(Regex("[^0-9]"), "")
            val msg = p.replace(Regex("(واتساب|ارسل|الى|إلى|[0-9+])"), "").trim()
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
            val rawName = p.removePrefix("افتح ").trim().lowercase()
            val cleanName = if (rawName.startsWith("ال") && rawName.length > 3) rawName.removePrefix("ال") else rawName

            if (cleanName.contains("واي فاي") || cleanName.contains("wifi")) {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "📶 تم فتح إعدادات الواي فاي"
            }
            if (cleanName.contains("بلوتوث") || cleanName.contains("bluetooth")) {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "🔵 تم فتح إعدادات البلوتوث"
            }
            if (cleanName.contains("اعدادات") || cleanName.contains("إعدادات") || cleanName.contains("settings")) {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "⚙️ تم فتح إعدادات الهاتف"
            }
            if (cleanName.contains("كاميرا") || cleanName.contains("camera")) {
                context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "📷 تم فتح الكاميرا"
            }

            val targets = mutableListOf(rawName, cleanName)
            for ((arKey, enList) in arabicAliases) {
                if (cleanName.contains(arKey)) targets.addAll(enList)
            }

            val pm = context.packageManager
            val apps = pm.getInstalledApplications(0)
            for (target in targets) {
                for (app in apps) {
                    val label = pm.getApplicationLabel(app).toString().lowercase()
                    val pkg = app.packageName.lowercase()
                    if (label.contains(target) || pkg.contains(target)) {
                        val launch = pm.getLaunchIntentForPackage(app.packageName)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launch)
                            return "🚀 تم فتح تطبيق: ${pm.getApplicationLabel(app)}"
                        }
                    }
                }
            }
            return "⚠️ لم أجد تطبيقاً باسم \"$rawName\" مثبتاً على هاتفك."
        }

        return null
    }
}
