package com.belal.superai

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var etPrompt: EditText
    private lateinit var spinnerMode: Spinner
    private lateinit var tvAttachedImg: TextView
    private var selectedImageBase64: String? = null
    private var tts: TextToSpeech? = null
    private val historyArray = JSONArray()

    private val modes = listOf(
        "Google Gemini (الذكي + تحليل الصور)",
        "Groq Llama 3.3 (الأسرع في الرد والبرمجة)",
        "توليد صور بالذكاء الاصطناعي (مجاني)"
    )

    private val imagePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            try {
                contentResolver.openInputStream(it)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    val scaled = Bitmap.createScaledBitmap(bmp, 800, (bmp.height * 800f / bmp.width).toInt(), true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    selectedImageBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    tvAttachedImg.visibility = View.VISIBLE
                    tvAttachedImg.text = "📎 صورة مرفقة جاهزة للتحليل (اضغط للإلغاء)"
                    spinnerMode.setSelection(0)
                }
            } catch (e: Exception) {
                Toast.makeText(this, "تعذر تحميل الصورة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!matches.isNullOrEmpty()) {
            etPrompt.setText(matches[0])
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ar")
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0E14"))
        }

        // الشريط العلوي
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(32, 40, 32, 28)
        }

        val title = TextView(this).apply {
            text = "MySuperAI ⚡"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
        }
        topBar.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val btnClear = Button(this).apply {
            text = "مسح"
            setTextColor(Color.parseColor("#F87171"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                chatContainer.removeAllViews()
                while (historyArray.length() > 0) historyArray.remove(0)
                getSharedPreferences("ai_prefs", Context.MODE_PRIVATE).edit().remove("saved_chat").apply()
            }
        }
        topBar.addView(btnClear)

        val btnKeys = Button(this).apply {
            text = "🔑 المفاتيح"
            setTextColor(Color.parseColor("#818CF8"))
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { showApiKeysDialog() }
        }
        topBar.addView(btnKeys)
        root.addView(topBar)

        // قائمة اختيار المحرك
        spinnerMode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, modes)
            setBackgroundColor(Color.parseColor("#1E2433"))
            setPadding(24, 16, 24, 16)
        }
        root.addView(spinnerMode)

        // منطقة المحادثة
        scrollView = ScrollView(this).apply {
            setPadding(28, 20, 28, 20)
        }
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(chatContainer)
        root.addView(scrollView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // مؤشر الصورة المرفقة
        tvAttachedImg = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#34D399"))
            setBackgroundColor(Color.parseColor("#064E3B"))
            setPadding(28, 14, 28, 14)
            setOnClickListener {
                selectedImageBase64 = null
                visibility = View.GONE
            }
        }
        root.addView(tvAttachedImg)

        // شريط الإدخال السفلي
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#131722"))
            setPadding(16, 16, 16, 24)
        }

        val btnImg = Button(this).apply {
            text = "📷"
            textSize = 18f
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { imagePicker.launch(arrayOf("image/*")) }
        }
        bottomBar.addView(btnImg, LinearLayout.LayoutParams(120, 120))

        val btnMic = Button(this).apply {
            text = "🎤"
            textSize = 18f
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                }
                try { voiceLauncher.launch(intent) } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "الميكروفون غير مدعوم", Toast.LENGTH_SHORT).show()
                }
            }
        }
        bottomBar.addView(btnMic, LinearLayout.LayoutParams(120, 120))

        etPrompt = EditText(this).apply {
            hint = "اكتب سؤالك أو وصف الصورة..."
            setHintTextColor(Color.parseColor("#6B7280"))
            setTextColor(Color.WHITE)
            background = createBoxDrawable("#1E2433", 24f)
            setPadding(32, 24, 32, 24)
            maxLines = 4
        }
        bottomBar.addView(etPrompt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val btnSend = Button(this).apply {
            text = "إرسال"
            setTextColor(Color.WHITE)
            background = createBoxDrawable("#6366F1", 24f)
            setOnClickListener { handleSend() }
        }
        val sendParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(14, 0, 0, 0)
        }
        bottomBar.addView(btnSend, sendParams)

        root.addView(bottomBar)
        setContentView(root)
        loadSavedChat()
    }

    private fun handleSend() {
        val prompt = etPrompt.text.toString().trim()
        if (prompt.isEmpty() && selectedImageBase64 == null) return

        val mode = spinnerMode.selectedItemPosition
        val imgData = selectedImageBase64
        etPrompt.setText("")
        selectedImageBase64 = null
        tvAttachedImg.visibility = View.GONE

        addMessageBubble(if (imgData != null) "📷 [صورة مرفقة]\n$prompt" else prompt, isUser = true)
        val loadingView = addMessageBubble("⏳ جاري التفكير...", isUser = false)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                if (mode == 2) {
                    val encoded = URLEncoder.encode(prompt, "UTF-8")
                    val imgUrl = "https://image.pollinations.ai/prompt/$encoded?width=768&height=768&nologo=true"
                    val stream = URL(imgUrl).openStream()
                    val bmp = BitmapFactory.decodeStream(stream)
                    withContext(Dispatchers.Main) {
                        chatContainer.removeView(loadingView)
                        addImageBubble(bmp, prompt)
                    }
                } else if (mode == 0) {
                    val key = getPref("gemini_key")
                    if (key.isEmpty()) throw Exception("يرجى إضافة مفتاح Gemini API من زر (🔑 المفاتيح) بالأعلى")
                    val reply = callGemini(key, prompt, imgData)
                    withContext(Dispatchers.Main) {
                        chatContainer.removeView(loadingView)
                        addMessageBubble(reply, isUser = false)
                    }
                } else {
                    val key = getPref("groq_key")
                    if (key.isEmpty()) throw Exception("يرجى إضافة مفتاح Groq API من زر (🔑 المفاتيح) بالأعلى")
                    val reply = callGroq(key, prompt)
                    withContext(Dispatchers.Main) {
                        chatContainer.removeView(loadingView)
                        addMessageBubble(reply, isUser = false)
                    }
                }
            } catch (e: Throwable) {
                withContext(Dispatchers.Main) {
                    chatContainer.removeView(loadingView)
                    addMessageBubble("❌ خطأ: ${e.message}", isUser = false)
                }
            }
        }
    }

    private fun callGemini(apiKey: String, prompt: String, imageBase64: String?): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
        val parts = JSONArray()
        if (prompt.isNotEmpty()) {
            parts.put(JSONObject().put("text", prompt))
        }
        if (imageBase64 != null) {
            val inlineData = JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)
            parts.put(JSONObject().put("inline_data", inlineData))
        }
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val respText = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
        if (code !in 200..299) throw Exception("Gemini ($code): $respText")

        val json = JSONObject(respText)
        return json.getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun callGroq(apiKey: String, prompt: String): String {
        val url = URL("https://api.groq.com/openai/v1/chat/completions")
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
        val body = JSONObject().put("model", "llama-3.3-70b-versatile").put("messages", messages)

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
            doOutput = true
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val code = conn.responseCode
        val respText = (if (code in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
        if (code !in 200..299) throw Exception("Groq ($code): $respText")

        val json = JSONObject(respText)
        return json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }

    private fun addMessageBubble(text: String, isUser: Boolean, save: Boolean = true): View {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            setPadding(0, 10, 0, 10)
        }

        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 15f
            setTextIsSelectable(true)
            background = createBoxDrawable(if (isUser) "#4F46E5" else "#1E2433", 28f)
            setPadding(34, 24, 34, 24)
        }
        wrapper.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        if (!isUser && !text.startsWith("⏳")) {
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val btnCopy = Button(this).apply {
                this.text = "📋 نسخ"
                textSize = 12f
                setTextColor(Color.parseColor("#9CA3AF"))
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("AI", text))
                    Toast.makeText(this@MainActivity, "تم النسخ", Toast.LENGTH_SHORT).show()
                }
            }
            val btnSpeak = Button(this).apply {
                this.text = "🔊 استماع"
                textSize = 12f
                setTextColor(Color.parseColor("#9CA3AF"))
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null) }
            }
            actions.addView(btnCopy)
            actions.addView(btnSpeak)
            wrapper.addView(actions)
        }

        chatContainer.addView(wrapper)
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }

        if (save && !text.startsWith("⏳")) {
            historyArray.put(JSONObject().put("text", text).put("isUser", isUser))
            getSharedPreferences("ai_prefs", Context.MODE_PRIVATE).edit().putString("saved_chat", historyArray.toString()).apply()
        }
        return wrapper
    }

    private fun addImageBubble(bmp: Bitmap, prompt: String) {
        val iv = ImageView(this).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            setPadding(0, 16, 0, 16)
        }
        chatContainer.addView(iv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun showApiKeysDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 30, 50, 10)
        }
        val etGemini = EditText(this).apply {
            hint = "مفتاح Google Gemini API (مجاني)"
            setText(getPref("gemini_key"))
        }
        val etGroq = EditText(this).apply {
            hint = "مفتاح Groq API (مجاني)"
            setText(getPref("groq_key"))
        }
        layout.addView(etGemini)
        layout.addView(etGroq)

        AlertDialog.Builder(this)
            .setTitle("إعداد مفاتيح الذكاء الاصطناعي")
            .setMessage("احصل عليها مجاناً بدون فيزا من:\https://google.com\https://groq.com")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                getSharedPreferences("ai_prefs", Context.MODE_PRIVATE).edit()
                    .putString("gemini_key", etGemini.text.toString().trim())
                    .putString("groq_key", etGroq.text.toString().trim())
                    .apply()
                Toast.makeText(this, "تم حفظ المفاتيح بنجاح", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun getPref(key: String): String =
        getSharedPreferences("ai_prefs", Context.MODE_PRIVATE).getString(key, "") ?: ""

    private fun loadSavedChat() {
        val raw = getPref("saved_chat")
        if (raw.isNotEmpty()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    historyArray.put(obj)
                    addMessageBubble(obj.getString("text"), obj.getBoolean("isUser"), save = false)
                }
            } catch (_: Exception) {}
        }
    }

    private fun createBoxDrawable(hex: String, radius: Float): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = radius
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
