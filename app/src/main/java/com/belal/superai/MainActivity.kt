package com.belal.superai

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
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
    private lateinit var statusText: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var selectedImageBase64: String? = null
    private val prefs by lazy { getSharedPreferences("MySuperAI_Prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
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
        loadHistory()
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
            setPadding(32, 48, 32, 32)
            setOnApplyWindowInsetsListener { v, insets ->
                val sys = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                v.setPadding(32, sys.top + 24, 32, sys.bottom + 24)
                insets
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }

        val title = TextView(this).apply {
            text = "✨ MySuperAI"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7AA2F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnSettings = makePillBtn("⚙️ المفاتيح") { showApiDialog() }
        val btnClear = makePillBtn("🗑️ مسح") {
            prefs.edit().remove("history").apply()
            chatContainer.removeAllViews()
            addBubble("تم مسح سجل المحادثة.", false)
        }

        topRow.addView(title)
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
            val models = arrayOf("Gemini 3.5 Flash Lite", "Groq Llama 3.3", "توليد صورة (AI)")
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
                setMargins(0, 20, 0, 20)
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
            setPadding(16, 10, 16, 10)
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

        inputEdit = EditText(this).apply {
            hint = "اكتب رسالتك هنا..."
            setHintTextColor(Color.parseColor("#565F89"))
            setTextColor(Color.WHITE)
            background = null
            maxLines = 4
            setPadding(20, 16, 20, 16)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnSend = TextView(this).apply {
            text = "➤"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = roundedBg("#3D59A1", 45f)
            layoutParams = LinearLayout.LayoutParams(96, 96)
            setOnClickListener { sendMessage() }
        }

        bottomBar.addView(btnImg)
        bottomBar.addView(btnMic)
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
            setPadding(24, 14, 24, 14)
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
            layoutParams = LinearLayout.LayoutParams(88, 88)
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
        statusText.text = "⏳ جاري التفكير..."
        statusText.setTextColor(Color.parseColor("#E0AF68"))

        thread {
            try {
                when (mode) {
                    0 -> callGemini(prompt, imgData)
                    1 -> callGroq(prompt)
                    2 -> generateImage(prompt)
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

    private fun decodeUrl(encoded: String): String = URLDecoder.decode(encoded, "UTF-8")

    private fun callGemini(prompt: String, imgBase64: String?) {
        val key = prefs.getString("gemini_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "⚠️ المفتاح مفقود"
                addBubble("اضغط على زر (⚙️ المفاتيح) في الأعلى وأدخل مفتاح Google Gemini أولاً.", false)
            }
            return
        }

        val base = decodeUrl("https%3A%2F%2Fgenerativelanguage%2Egoogleapis%2Ecom%2Fv1beta%2Fmodels%2Fgemini-3.5-flash-lite%3AgenerateContent%3Fkey%3D")
        val parts = JSONArray()
        if (prompt.isNotEmpty()) parts.put(JSONObject().put("text", prompt))
        if (imgBase64 != null) {
            parts.put(JSONObject().put("inline_data", JSONObject().apply {
                put("mime_type", "image/jpeg")
                put("data", imgBase64)
            }))
        }

        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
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
            statusText.text = "● متصل"
            statusText.setTextColor(Color.parseColor("#9ECE6A"))
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }
    private fun callGroq(prompt: String) {
        val key = prefs.getString("groq_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "⚠️ المفتاح مفقود"
                addBubble("اضغط على زر (⚙️ المفاتيح) في الأعلى وأدخل مفتاح Groq API أولاً.", false)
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
            val id = mJson.getJSONObject(i).getString("id")
            if (!id.contains("whisper") && !id.contains("guard") && !id.contains("tts")) {
                activeModel = id
                break
            }
        }
        val host = decodeUrl("https%3A%2F%2Fapi%2Egroq%2Ecom%2Fopenai%2Fv1%2Fchat%2Fcompletions")
        val msgObj = JSONObject().put("role", "user").put("content", prompt)
        val body = JSONObject()
            .put("model", activeModel)
            .put("messages", JSONArray().put(msgObj))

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
        val tv = TextView(this).apply {
            this.text = text
            textSize = 15.5f
            setLineSpacing(6f, 1.15f)
            setTextColor(Color.WHITE)
            setPadding(32, 24, 32, 24)
            setTextIsSelectable(true)
            background = if (isUser) {
                roundedBg("#2E4A8F", 32f)
            } else {
                roundedBg("#1A1E2E", 32f, "#292E42")
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                setMargins(if (isUser) 64 else 8, 10, if (isUser) 8 else 64, 10)
            }
            layoutParams = lp
            setOnLongClickListener {
                if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
                true
            }
        }
        chatContainer.addView(tv)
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
            addBubble("أهلاً بك في MySuperAI! 👋\nاضغط على زر (⚙️ المفاتيح) في الأعلى لإدخال مفتاح Gemini أو Groq ثم ابدأ الدردشة.", false)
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
