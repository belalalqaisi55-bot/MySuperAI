package com.belal.superai

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var inputEdit: EditText
    private lateinit var modelSpinner: Spinner
    private lateinit var statusText: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var selectedImageBase64: String? = null
    private val prefs by lazy { getSharedPreferences("MySuperAI_Prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#0B0D14")
        window.navigationBarColor = Color.parseColor("#0B0D14")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        try {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("ar")
                    ttsReady = true
                }
            }
        } catch (_: Exception) {}

        val km = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (km.isKeyguardSecure && prefs.getBoolean("lock_enabled", false)) {
            val authIntent = km.createConfirmDeviceCredentialIntent("قفل الحارس الإلكتروني", "تحقق من هويتك لفتح MySuperAI")
            if (authIntent != null) startActivityForResult(authIntent, 303)
        }
        buildUI()
        try { loadHistory() } catch (_: Exception) { prefs.edit().remove("history").apply() }
        inputEdit.requestFocus()
    }

    private fun roundedBg(colorHex: String, radius: Float, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.parseColor(colorHex))
            if (strokeHex != null) setStroke(2, Color.parseColor(strokeHex))
        }
    }

    private fun val km = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (km.isKeyguardSecure && prefs.getBoolean("lock_enabled", false)) {
            val authIntent = km.createConfirmDeviceCredentialIntent("قفل الحارس الإلكتروني", "تحقق من هويتك لفتح MySuperAI")
            if (authIntent != null) startActivityForResult(authIntent, 303)
        }
        buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D14"))
            setPadding(32, 48, 32, 32)
            setOnApplyWindowInsetsListener { v, insets ->
                v.setPadding(32, insets.systemWindowInsetTop + 20, 32, insets.systemWindowInsetBottom + 20)
                insets
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }

        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            alpha = 0.85f
            layoutParams = LinearLayout.LayoutParams(72, 72).apply { setMargins(0, 0, 10, 0) }
        }
        val title = TextView(this).apply {
            text = "SuperAI"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7AA2F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnScreen = makePillBtn("👁️ الشاشة") {
            if (ScreenReaderService.instance == null) {
                AlertDialog.Builder(this)
                    .setTitle("تفعيل قارئ الشاشة")
                    .setMessage("لقراءة محتوى أي تطبيق عند فتح MySuperAI في نافذة منبثقة، فعّل خدمة (MySuperAI) من إعدادات إمكانية الوصول.")
                    .setPositiveButton("فتح الإعدادات") { _, _ ->
                        startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            } else {
                val screenTxt = ScreenReaderService.captureCurrentScreen()
                if (screenTxt.isEmpty()) {
                    Toast.makeText(this, "افتح التطبيق المراد قراءته خلف النافذة المنبثقة أولاً", Toast.LENGTH_LONG).show()
                } else {
                    inputEdit.setText("لخّص محتوى هذه الشاشة واقترح رداً مناسباً عليها:\n\n$screenTxt")
                    sendMessage()
                }
            }
        }
        val btnSettings = makePillBtn("⚙️ المفاتيح") { showApiDialog() }
        val btnGuard = makePillBtn("🛡️ فحص") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            val target = inputEdit.text.toString().trim().ifEmpty { clip }
            if (target.isEmpty()) {
                Toast.makeText(this, "انسخ رابطاً أو رسالة مشبوهة أو اكتبها ثم اضغط 🛡️ فحص", Toast.LENGTH_LONG).show()
            } else {
                inputEdit.setText("أنت خبير أمن سيبراني (الحارس الإلكتروني). افحص هذا الرابط أو الرسالة بدقة، وحدد هل هو آمن أم احتيال/تصيد إلكتروني (Phishing) مع ذكر السبب ونصيحة الحماية:\n\n$target")
                sendMessage()
            }
        }
        val btnClear = makePillBtn("🗑️") {
            prefs.edit().remove("history").apply()
            chatContainer.removeAllViews()
            addBubble("تم مسح سجل المحادثة وبدء جلسة جديدة.", false)
        }

        topRow.addView(logoView)
        topRow.addView(title)
        topRow.addView(btnScreen)
        topRow.addView(btnGuard)
        topRow.addView(btnSettings)
        topRow.addView(btnClear)
        root.addView(topRow)

        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#161926", 28f, "#292E42")
            setPadding(24, 12, 24, 12)
        }

        modelSpinner = Spinner(this).apply {
            val models = arrayOf(
                "Gemini 3.5 Flash Lite",
                "Groq Llama",
                "OpenRouter (DeepSeek/GPT)",
                "🏛️ المجلس (Gemini + Groq)",
                "🎨 توليد صورة (AI)"
            )
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, models)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        statusText = TextView(this).apply {
            text = "● متصل"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#9ECE6A"))
            setPadding(16, 0, 8, 0)
        }

        subRow.addView(modelSpinner)
        subRow.addView(statusText)
        root.addView(subRow)

        scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                setMargins(0, 18, 0, 18)
            }
        }
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 8, 4, 8)
        }
        scrollView.addView(chatContainer)
        root.addView(scrollView)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#161926", 50f, "#292E42")
            setPadding(12, 8, 12, 8)
        }

        val btnImg = makeCircleBtn("🖼️") {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(intent, 101)
        }

        val btnMic = makeCircleBtn("🎤") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 201)
            } else {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                }
                try { startActivityForResult(intent, 102) } catch (_: Exception) {
                    Toast.makeText(this, "الميكروفون غير مدعوم", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val btnPaste = makeCircleBtn("📥") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipText = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            if (clipText.isNotEmpty()) {
                inputEdit.append(clipText)
                inputEdit.requestFocus()
            }
        }

        inputEdit = EditText(this).apply {
            hint = "اسأل أي نموذج أو استشر المجلس..."
            setHintTextColor(Color.parseColor("#565F89"))
            setTextColor(Color.WHITE)
            background = null
            maxLines = 4
            isFocusableInTouchMode = true
            setPadding(14, 14, 14, 14)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnSend = TextView(this).apply {
            text = "➤"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBg("#3D59A1", 45f)
            layoutParams = LinearLayout.LayoutParams(92, 92)
            setOnClickListener { sendMessage() }
        }

        bottomBar.addView(btnImg)
        bottomBar.addView(btnMic)
        bottomBar.addView(btnPaste)
        bottomBar.addView(inputEdit)
        bottomBar.addView(btnSend)
        root.addView(bottomBar)

        setContentView(root)
    }
    private fun makePillBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(Color.parseColor("#C0CAF5"))
            background = roundedBg("#1F2335", 30f, "#292E42")
            setPadding(22, 12, 22, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(8, 0, 0, 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeCircleBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(76, 76)
            setOnClickListener { onClick() }
        }
    }

    private fun showApiDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }
        val geminiInput = EditText(this).apply {
            hint = "مفتاح Google Gemini (AIza...)"
            setText(prefs.getString("gemini_key", ""))
        }
        val groqInput = EditText(this).apply {
            hint = "مفتاح Groq API (gsk_...)"
            setText(prefs.getString("groq_key", ""))
        }
        val orInput = EditText(this).apply {
            hint = "مفتاح OpenRouter (sk-or-...)"
            setText(prefs.getString("or_key", ""))
        }
        val lockSwitch = Switch(this).apply {
            text = "🔒 تفعيل قفل التطبيق بالبصمة / رمز الهاتف"
            isChecked = prefs.getBoolean("lock_enabled", false)
            setPadding(0, 16, 0, 16)
        }
        val orModelInput = EditText(this).apply {
            hint = "نموذج OpenRouter (افتراضي: deepseek/deepseek-r1:free)"
            setText(prefs.getString("or_model", "deepseek/deepseek-r1:free"))
        }
        layout.addView(geminiInput)
        layout.addView(groqInput)
        layout.addView(orInput)
        layout.addView(orModelInput)
        layout.addView(lockSwitch)

        AlertDialog.Builder(this)
            .setTitle("إعدادات مفاتيح الذكاء الاصطناعي")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                prefs.edit()
                    .putString("gemini_key", geminiInput.text.toString().trim())
                    .putString("groq_key", groqInput.text.toString().trim())
                    .putString("or_key", orInput.text.toString().trim())
                    .putString("or_model", orModelInput.text.toString().trim().ifEmpty { "deepseek/deepseek-r1:free" })
                    .putBoolean("lock_enabled", lockSwitch.isChecked)
                    .apply()
                Toast.makeText(this, "تم حفظ جميع المفاتيح بنجاح ✅", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun sendMessage() {
        val prompt = inputEdit.text.toString().trim()
        if (prompt.isEmpty() && selectedImageBase64 == null) return
        val phoneAction = PhoneController.tryExecuteCommand(this, prompt)
        if (phoneAction != null) {
            addBubble(prompt, true)
            addBubble(phoneAction, false)
            inputEdit.setText("")
            return
        }
        val displayMsg = if (selectedImageBase64 != null) "🖼️ [صورة مرفقة]\n$prompt" else prompt
        addBubble(displayMsg, true)
        saveMessage(displayMsg, true)
        inputEdit.setText("")
        inputEdit.requestFocus()

        val imgData = selectedImageBase64
        selectedImageBase64 = null
        val mode = modelSpinner.selectedItemPosition
        statusText.text = "⏳ جاري المعالجة..."
        statusText.setTextColor(Color.parseColor("#E0AF68"))

        thread {
            try {
                when (mode) {
                    0 -> callGemini(prompt, imgData, "")
                    1 -> callGroq(prompt, "")
                    2 -> callOpenRouter(prompt)
                    3 -> runCouncil(prompt, imgData)
                    4 -> generateImage(prompt)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "⚠️ خطأ"
                    statusText.setTextColor(Color.parseColor("#F7768E"))
                    addBubble("حدث خطأ: ${e.message}", false)
                }
            }
        }
    }

    private fun runCouncil(prompt: String, imgData: String?) {
        runOnUiThread { statusText.text = "🏛️ المجلس يناقش..." }
        thread {
            try { callGemini(prompt, imgData, "🔷 [رأي Gemini]:\n") } catch (e: Exception) {
                runOnUiThread { addBubble("🔷 [Gemini تعذر]: ${e.message}", false) }
            }
        }
        thread {
            try { callGroq(prompt, "🔶 [رأي Groq]:\n") } catch (e: Exception) {
                runOnUiThread { addBubble("🔶 [Groq تعذر]: ${e.message}", false) }
            }
        }
    }

    private fun decodeUrl(encoded: String): String = URLDecoder.decode(encoded, "UTF-8")

    private fun callGemini(prompt: String, imgBase64: String?, prefix: String) {
        val key = prefs.getString("gemini_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "⚠️ المفتاح مفقود"
                addBubble("اضغط على (⚙️ المفاتيح) وأدخل مفتاح Google Gemini أولاً.", false)
            }
            return
        }

        val base = decodeUrl("https%3A%2F%2Fgenerativelanguage%2Egoogleapis%2Ecom%2Fv1beta%2Fmodels%2Fgemini-3.5-flash-lite%3AgenerateContent%3Fkey%3D")
        val contents = JSONArray()
        val hist = JSONArray(prefs.getString("history", "[]"))
        val start = maxOf(0, hist.length() - 10)
        for (i in start until hist.length() - 1) {
            val item = hist.getJSONObject(i)
            val role = if (item.getBoolean("u")) "user" else "model"
            contents.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", item.getString("t")))))
        }

        val parts = JSONArray()
        if (prompt.isNotEmpty()) parts.put(JSONObject().put("text", prompt))
        if (imgBase64 != null) {
            parts.put(JSONObject().put("inline_data", JSONObject().apply {
                put("mime_type", "image/jpeg")
                put("data", imgBase64)
            }))
        }
        contents.put(JSONObject().put("role", "user").put("parts", parts))

        val body = JSONObject().put("contents", contents)
        val conn = (URL(base + key).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

        val responseStr = if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().readText()
        } else {
            throw Exception(conn.errorStream?.bufferedReader()?.readText() ?: "HTTP ${conn.responseCode}")
        }

        val reply = prefix + JSONObject(responseStr)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
            .getJSONObject(0).getString("text")

        runOnUiThread {
            statusText.text = "● متصل"
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }
    private fun callGroq(prompt: String, prefix: String) {
        val key = prefs.getString("groq_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "⚠️ المفتاح مفقود"
                addBubble("اضغط على (⚙️ المفاتيح) وأدخل مفتاح Groq API أولاً.", false)
            }
            return
        }

        val modelsUrl = decodeUrl("https%3A%2F%2Fapi%2Egroq%2Ecom%2Fopenai%2Fv1%2Fmodels")
        val mConn = (URL(modelsUrl).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $key")
        }
        val mJson = JSONObject(mConn.inputStream.bufferedReader().readText()).getJSONArray("data")
        var activeModel = "llama-3.1-8b-instant"
        for (i in 0 until mJson.length()) {
            val id = mJson.getJSONObject(i).getString("id").lowercase()
            if ((id.contains("llama") || id.contains("qwen") || id.contains("gemma") || id.contains("mixtral")) && !id.contains("guard") && !id.contains("vision")) {
                activeModel = mJson.getJSONObject(i).getString("id")
                break
            }
        }

        val messages = JSONArray()
        val hist = JSONArray(prefs.getString("history", "[]"))
        val start = maxOf(0, hist.length() - 10)
        for (i in start until hist.length()) {
            val item = hist.getJSONObject(i)
            val role = if (item.getBoolean("u")) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", item.getString("t")))
        }

        val host = decodeUrl("https%3A%2F%2Fapi%2Egroq%2Ecom%2Fopenai%2Fv1%2Fchat%2Fcompletions")
        val body = JSONObject().put("model", activeModel).put("messages", messages)

        val conn = (URL(host).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
            doOutput = true
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

        val responseStr = if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().readText()
        } else {
            throw Exception(conn.errorStream?.bufferedReader()?.readText() ?: "HTTP ${conn.responseCode}")
        }

        val reply = prefix + JSONObject(responseStr)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")

        runOnUiThread {
            statusText.text = "● متصل"
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }

    private fun callOpenRouter(prompt: String) {
        val key = prefs.getString("or_key", "") ?: ""
        val modelName = prefs.getString("or_model", "deepseek/deepseek-r1:free") ?: "deepseek/deepseek-r1:free"
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "⚠️ المفتاح مفقود"
                addBubble("اضغط على (⚙️ المفاتيح) وأدخل مفتاح OpenRouter (sk-or-...) أولاً.", false)
            }
            return
        }

        val messages = JSONArray()
        val hist = JSONArray(prefs.getString("history", "[]"))
        val start = maxOf(0, hist.length() - 10)
        for (i in start until hist.length()) {
            val item = hist.getJSONObject(i)
            val role = if (item.getBoolean("u")) "user" else "assistant"
            messages.put(JSONObject().put("role", role).put("content", item.getString("t")))
        }

        val host = decodeUrl("https%3A%2F%2Fopenrouter%2Eai%2Fapi%2Fv1%2Fchat%2Fcompletions")
        val body = JSONObject().put("model", modelName).put("messages", messages)

        val conn = (URL(host).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
            doOutput = true
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

        val responseStr = if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().readText()
        } else {
            throw Exception(conn.errorStream?.bufferedReader()?.readText() ?: "HTTP ${conn.responseCode}")
        }

        val reply = JSONObject(responseStr)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")

        runOnUiThread {
            statusText.text = "● متصل"
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }
    private fun generateImage(prompt: String) {
        val encoded = URLEncoder.encode(prompt, "UTF-8")
        val base = decodeUrl("https%3A%2F%2Fimage%2Epollinations%2Eai%2Fprompt%2F")
        val conn = URL("$base$encoded?nologo=true").openConnection() as HttpURLConnection
        val bmp = BitmapFactory.decodeStream(conn.inputStream)

        runOnUiThread {
            statusText.text = "● تم التوليد"
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            val iv = ImageView(this).apply {
                setImageBitmap(bmp)
                adjustViewBounds = true
                setPadding(8, 12, 8, 12)
            }
            chatContainer.addView(iv)
            scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun addBubble(text: String, isUser: Boolean) {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = if (isUser) roundedBg("#2E4A8F", 30f) else roundedBg("#1A1E2E", 30f, "#292E42")
            setPadding(28, 22, 28, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                setMargins(if (isUser) 60 else 8, 10, if (isUser) 8 else 60, 10)
            }
        }

        val tv = TextView(this).apply {
            this.text = text
            textSize = 15.5f
            setLineSpacing(6f, 1.15f)
            setTextColor(Color.WHITE)
            setTextIsSelectable(true)
        }
        wrapper.addView(tv)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 10, 0, 0)
        }
        val copyBtn = TextView(this).apply {
            this.text = "📋 نسخ"
            textSize = 12f
            setTextColor(Color.parseColor("#7AA2F7"))
            setPadding(12, 4, 8, 4)
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("AI", text))
                Toast.makeText(this@MainActivity, "تم النسخ ✅", Toast.LENGTH_SHORT).show()
            }
        }
        actions.addView(copyBtn)

        if (!isUser) {
            val speakBtn = TextView(this).apply {
                this.text = "🔊 استماع"
                textSize = 12f
                setTextColor(Color.parseColor("#9ECE6A"))
                setPadding(12, 4, 4, 4)
                setOnClickListener {
                    if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
                }
            }
            actions.addView(speakBtn)
        }

        wrapper.addView(actions)
        chatContainer.addView(wrapper)
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun saveMessage(text: String, isUser: Boolean) {
        val arr = JSONArray(prefs.getString("history", "[]"))
        arr.put(JSONObject().put("t", text).put("u", isUser))
        prefs.edit().putString("history", arr.toString()).apply()
    }

    private fun loadHistory() {
        val arr = JSONArray(prefs.getString("history", "[]"))
        if (arr.length() == 0) {
            addBubble("أهلاً بك في MySuperAI Hub! ⚡\nاختر Gemini أو Groq أو OpenRouter أو وضع المجلس، وابدأ الحديث.", false)
            return
        }
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            addBubble(obj.getString("t"), obj.getBoolean("u"))
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return

        if (requestCode == 101) {
            val uri: Uri = data.data ?: return
            val stream = contentResolver.openInputStream(uri)
            val bmp = BitmapFactory.decodeStream(stream)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 70, out)
            selectedImageBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            statusText.text = "🖼️ صورة جاهزة"
        } else if (requestCode == 102) {
            val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!matches.isNullOrEmpty()) inputEdit.setText(matches[0])
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
