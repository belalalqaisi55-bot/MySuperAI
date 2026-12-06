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
import android.text.Html
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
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
    private lateinit var personaSpinner: Spinner
    private lateinit var statusText: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var selectedImageBase64: String? = null
    private val prefs by lazy { getSharedPreferences("MySuperAI_Prefs", Context.MODE_PRIVATE) }

    private val personas = arrayOf(
        "🧠 خبير شامل",
        "💻 مبرمج محترف",
        "🌐 مترجم فوري",
        "✍️ كاتب ومحلل"
    )

    private val systemPrompts = arrayOf(
        "أنت مساعد ذكاء اصطناعي خبير فائق الذكاء. أجب بدقة، وضوح، وتنظيم احترافي باللغة العربية مع أمثلة عملية.",
        "أنت كبير مهندسي البرمجيات. اكتب أكواداً نظيفة، آمنة، ومشروحة باختصار، واكتشف الأخطاء البرمجية بدقة عالية.",
        "أنت مترجم محترف. ترجم النصوص بدقة وسلاسة طبيعية بين العربية والإنجليزية مع الحفاظ على المعنى والسياق.",
        "أنت كاتب ومحلل محتوى محترف. صُغ النصوص والمقالات والملخصات بأسلوب جذاب ومنظم في نقاط واضحة."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            val msg = android.util.Log.getStackTraceString(e)
            runOnUiThread {
                val tv = TextView(this).apply { text = msg; setTextColor(Color.WHITE); setBackgroundColor(Color.RED); setPadding(24,48,24,24); setTextIsSelectable(true) }
                setContentView(ScrollView(this).apply { addView(tv) })
            }
        }
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#0B0D14")
        window.navigationBarColor = Color.parseColor("#0B0D14")

        try {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("ar")
                    ttsReady = true
                }
            }
        } catch (_: Exception) {}

        buildUI()
        try { loadHistory() } catch (_: Exception) { prefs.edit().remove("history").apply() }
    }

    private fun roundedBg(colorHex: String, radius: Float, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = radius
            setColor(Color.parseColor(colorHex))
            if (strokeHex != null) setStroke(2, Color.parseColor(strokeHex))
        }
    }
    private fun buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D14"))
            setPadding(28, 48, 28, 28)
            setOnApplyWindowInsetsListener { v, insets ->
                v.setPadding(28, insets.systemWindowInsetTop + 20, 28, insets.systemWindowInsetBottom + 20)
                insets
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 14)
        }

        val title = TextView(this).apply {
            text = "⚡ MySuperAI Pro"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7AA2F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnSettings = makePillBtn("⚙️ المفاتيح") { showApiDialog() }
        val btnClear = makePillBtn("🗑️ مسح") {
            prefs.edit().remove("history").apply()
            chatContainer.removeAllViews()
            addBubble("تم مسح الذاكرة وبدء محادثة جديدة ✨", false)
        }

        topRow.addView(title)
        topRow.addView(btnSettings)
        topRow.addView(btnClear)
        root.addView(topRow)

        val subRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg("#161926", 26f, "#292E42")
            setPadding(16, 10, 16, 10)
        }

        modelSpinner = Spinner(this).apply {
            val models = arrayOf("Gemini 3.5 Flash", "Groq Llama", "توليد صورة 🎨")
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, models)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f)
        }

        personaSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, personas)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        statusText = TextView(this).apply {
            text = "●"
            textSize = 16f
            setTextColor(Color.parseColor("#9ECE6A"))
            setPadding(10, 0, 6, 0)
        }

        subRow.addView(modelSpinner)
        subRow.addView(personaSpinner)
        subRow.addView(statusText)
        root.addView(subRow)

        scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                setMargins(0, 16, 0, 16)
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
            background = roundedBg("#161926", 48f, "#292E42")
            setPadding(14, 8, 14, 8)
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

    }
    private fun makePillBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12.5f
            setTextColor(Color.parseColor("#C0CAF5"))
            background = roundedBg("#1F2335", 28f, "#292E42")
            setPadding(20, 12, 20, 12)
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
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(82, 82)
            setOnClickListener { onClick() }
        }
    }

    private fun showApiDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }
        val geminiInput = EditText(this).apply {
            hint = "مفتاح Google Gemini API (AIza...)"
            setText(prefs.getString("gemini_key", ""))
        }
        val groqInput = EditText(this).apply {
            hint = "مفتاح Groq API (gsk_...)"
            setText(prefs.getString("groq_key", ""))
        }
        layout.addView(geminiInput)
        layout.addView(groqInput)

        AlertDialog.Builder(this)
            .setTitle("إعدادات مفاتيح الذكاء الاصطناعي")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                prefs.edit()
                    .putString("gemini_key", geminiInput.text.toString().trim())
                    .putString("groq_key", groqInput.text.toString().trim())
                    .apply()
                Toast.makeText(this, "تم حفظ المفاتيح بنجاح ✅", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun sendMessage() {
        val prompt = inputEdit.text.toString().trim()
        if (prompt.isEmpty() && selectedImageBase64 == null) return
        val displayMsg = if (selectedImageBase64 != null) "🖼️ [صورة مرفقة]\n$prompt" else prompt
        addBubble(displayMsg, true)
        saveMessage(displayMsg, true)
        inputEdit.setText("")

        val imgData = selectedImageBase64
        selectedImageBase64 = null
        val mode = modelSpinner.selectedItemPosition
        val sysPrompt = systemPrompts[personaSpinner.selectedItemPosition]
        statusText.setTextColor(Color.parseColor("#E0AF68"))

        thread {
            try {
                when (mode) {
                    0 -> callGemini(prompt, imgData, sysPrompt)
                    1 -> callGroq(prompt, sysPrompt)
                    2 -> generateImage(prompt)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.setTextColor(Color.parseColor("#F7768E"))
                    addBubble("حدث خطأ: ${e.message}", false)
                }
            }
        }
    }

    private fun decodeUrl(encoded: String): String = URLDecoder.decode(encoded, "UTF-8")
    private fun callGemini(prompt: String, imgBase64: String?, sysPrompt: String) {
        val key = prefs.getString("gemini_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.setTextColor(Color.parseColor("#F7768E"))
                addBubble("اضغط على (⚙️ المفاتيح) في الأعلى وأدخل مفتاح Google Gemini أولاً.", false)
            }
            return
        }

        val base = decodeUrl("https%3A%2F%2Fgenerativelanguage%2Egoogleapis%2Ecom%2Fv1beta%2Fmodels%2Fgemini-3.5-flash-lite%3AgenerateContent%3Fkey%3D")
        val contents = JSONArray()
        val hist = JSONArray(prefs.getString("history", "[]"))
        val start = maxOf(0, hist.length() - 8)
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

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
            .put("contents", contents)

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

        val reply = JSONObject(responseStr)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
            .getJSONObject(0).getString("text")

        runOnUiThread {
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }

    private fun callGroq(prompt: String, sysPrompt: String) {
        val key = prefs.getString("groq_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.setTextColor(Color.parseColor("#F7768E"))
                addBubble("اضغط على (⚙️ المفاتيح) في الأعلى وأدخل مفتاح Groq API أولاً.", false)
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
            if (id.contains("llama") || id.contains("qwen") || id.contains("gemma") || id.contains("mixtral")) {
                if (!id.contains("guard") && !id.contains("vision")) {
                    activeModel = mJson.getJSONObject(i).getString("id")
                    break
                }
            }
        }

        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", sysPrompt))
        val hist = JSONArray(prefs.getString("history", "[]"))
        val start = maxOf(0, hist.length() - 8)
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

        val reply = JSONObject(responseStr)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")

        runOnUiThread {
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
    private fun formatMarkdown(raw: String): CharSequence { try {
        val escaped = Html.escapeHtml(raw)
            .replace(Regex("\\*\\*(.*?)\\*\\*"), "<b><font color='#7AA2F7'>$1</font></b>")
            .replace(Regex("`([^`]+)`"), "<font color='#9ECE6A'><b>$1</b></font>")
            .replace("\n", "<br/>")
        return Html.fromHtml(escaped, Html.FROM_HTML_MODE_COMPACT) } catch (_: Exception) { return raw }
    }

    private fun addBubble(text: String, isUser: Boolean) {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = if (isUser) roundedBg("#2E4A8F", 30f) else roundedBg("#1A1E2E", 30f, "#292E42")
            setPadding(28, 22, 28, 18)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                setMargins(if (isUser) 60 else 8, 10, if (isUser) 8 else 60, 10)
            }
        }

        val tv = TextView(this).apply {
            this.text = if (isUser) text else formatMarkdown(text)
            textSize = 15.5f
            setLineSpacing(6f, 1.18f)
            setTextColor(Color.WHITE)
            setTextIsSelectable(true)
        }
        wrapper.addView(tv)

        if (!isUser) {
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, 12, 0, 0)
            }
            val copyBtn = TextView(this).apply {
                this.text = "📋 نسخ"
                textSize = 12f
                setTextColor(Color.parseColor("#7AA2F7"))
                setPadding(12, 4, 12, 4)
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("AI", text))
                    Toast.makeText(this@MainActivity, "تم النسخ ✅", Toast.LENGTH_SHORT).show()
                }
            }
            val speakBtn = TextView(this).apply {
                this.text = "🔊 استماع"
                textSize = 12f
                setTextColor(Color.parseColor("#9ECE6A"))
                setPadding(12, 4, 4, 4)
                setOnClickListener {
                    if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
                }
            }
            actions.addView(copyBtn)
            actions.addView(speakBtn)
            wrapper.addView(actions)
        }

        chatContainer.addView(wrapper)
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun saveMessage(text: String, isUser: Boolean) {
        val arr = JSONArray(prefs.getString("history", "[]"))
        arr.put(JSONObject().put("t", text).put("u", isUser))
        prefs.edit().putString("history", arr.toString()).apply()
    }

    private fun try { loadHistory() } catch (_: Exception) { prefs.edit().remove("history").apply() } {
        val arr = JSONArray(prefs.getString("history", "[]"))
        if (arr.length() == 0) {
            addBubble("أهلاً بك في **MySuperAI Pro** ⚡\nاختر النموذج والشخصية من الأعلى، وأدخل مفتاحك من **⚙️ المفاتيح** لتبدأ!", false)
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
            Toast.makeText(this, "تم إرفاق الصورة ✅", Toast.LENGTH_SHORT).show()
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
