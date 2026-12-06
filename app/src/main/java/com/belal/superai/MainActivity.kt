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
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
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
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            val err = android.util.Log.getStackTraceString(throwable)
            runOnUiThread {
                val tv = TextView(this).apply {
                    text = "حدث خطأ غير متوقع:\n\n$err"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.parseColor("#8B0000"))
                    setPadding(32, 32, 32, 32)
                    setTextIsSelectable(true)
                }
                setContentView(ScrollView(this).apply { addView(tv) })
            }
        }

        super.onCreate(savedInstanceState)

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

    private fun buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F111A"))
            setPadding(24, 36, 24, 24)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }

        val title = TextView(this).apply {
            text = "MySuperAI"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7AA2F7"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        modelSpinner = Spinner(this).apply {
            val models = arrayOf("Gemini 2.5 Flash", "Groq Llama 3.3", "توليد صورة (Pollinations)")
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, models)
            setBackgroundColor(Color.parseColor("#1F2335"))
        }

        val btnSettings = makeIconBtn("⚙️") { showApiDialog() }
        val btnClear = makeIconBtn("🗑️") {
            prefs.edit().remove("history").apply()
            chatContainer.removeAllViews()
            addBubble("تم مسح سجل المحادثة.", false)
        }

        header.addView(title)
        header.addView(modelSpinner)
        header.addView(btnSettings)
        header.addView(btnClear)
        root.addView(header)

        statusText = TextView(this).apply {
            text = "جاهز للعمل"
            textSize = 12f
            setTextColor(Color.parseColor("#9ECE6A"))
            setPadding(4, 0, 4, 12)
        }
        root.addView(statusText)

        scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 8, 8, 8)
        }
        scrollView.addView(chatContainer)
        root.addView(scrollView)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 16, 0, 0)
        }

        val btnImg = makeIconBtn("🖼️") {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            startActivityForResult(intent, 101)
        }

        val btnMic = makeIconBtn("🎤") {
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
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1A1B26"))
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnSend = makeIconBtn("➤") { sendMessage() }

        bottomBar.addView(btnImg)
        bottomBar.addView(btnMic)
        bottomBar.addView(inputEdit)
        bottomBar.addView(btnSend)
        root.addView(bottomBar)

        setContentView(root)
    }

    private fun makeIconBtn(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#24283B"))
            val lp = LinearLayout.LayoutParams(110, 110)
            lp.setMargins(6, 0, 6, 0)
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun showApiDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 24)
        }
        val geminiInput = EditText(this).apply {
            hint = "مفتاح Google Gemini API"
            setText(prefs.getString("gemini_key", ""))
        }
        val groqInput = EditText(this).apply {
            hint = "مفتاح Groq API (gsk_...)"
            setText(prefs.getString("groq_key", ""))
        }
        layout.addView(geminiInput)
        layout.addView(groqInput)

        AlertDialog.Builder(this)
            .setTitle("إعدادات مفاتيح API")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                prefs.edit()
                    .putString("gemini_key", geminiInput.text.toString().trim())
                    .putString("groq_key", groqInput.text.toString().trim())
                    .apply()
                Toast.makeText(this, "تم حفظ المفاتيح بنجاح", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun sendMessage() {
        val prompt = inputEdit.text.toString().trim()
        if (prompt.isEmpty() && selectedImageBase64 == null) return

        val displayMsg = if (selectedImageBase64 != null) "[صورة مرفقة]\n$prompt" else prompt
        addBubble(displayMsg, true)
        saveMessage(displayMsg, true)
        inputEdit.setText("")

        val imgData = selectedImageBase64
        selectedImageBase64 = null
        val mode = modelSpinner.selectedItemPosition
        statusText.text = "جاري المعالجة..."

        thread {
            try {
                when (mode) {
                    0 -> callGemini(prompt, imgData)
                    1 -> callGroq(prompt)
                    2 -> generateImage(prompt)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "خطأ"
                    addBubble("حدث خطأ: ${e.message}", false)
                }
            }
        }
    }

    private fun callGemini(prompt: String, imgBase64: String?) {
        val key = prefs.getString("gemini_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "مفتاح Gemini مفقود"
                addBubble("يرجى إدخال مفتاح Google Gemini من زر الإعدادات ⚙️ أولاً.", false)
            }
            return
        }

        val host = listOf("https:/", "https://googleapis.com", "v1beta", "models", "gemini-2.5-flash:generateContent?key=$key").joinToString("/")
        val parts = JSONArray()
        if (prompt.isNotEmpty()) parts.put(JSONObject().put("text", prompt))
        if (imgBase64 != null) {
            parts.put(JSONObject().put("inline_data", JSONObject().apply {
                put("mime_type", "image/jpeg")
                put("data", imgBase64)
            }))
        }

        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        val conn = (URL(host).openConnection() as HttpURLConnection).apply {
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
            statusText.text = "Gemini 2.5 Flash"
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }

    private fun callGroq(prompt: String) {
        val key = prefs.getString("groq_key", "") ?: ""
        if (key.isEmpty()) {
            runOnUiThread {
                statusText.text = "مفتاح Groq مفقود"
                addBubble("يرجى إدخال مفتاح Groq API من زر الإعدادات ⚙️ أولاً.", false)
            }
            return
        }

        val host = listOf("https:/", "https://groq.com", "openai", "v1", "chat", "completions").joinToString("/")
        val msgObj = JSONObject().put("role", "user").put("content", prompt)
        val body = JSONObject()
            .put("model", "llama-3.3-70b-versatile")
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
            statusText.text = "Groq Llama 3.3"
            addBubble(reply, false)
            saveMessage(reply, false)
        }
    }

    private fun generateImage(prompt: String) {
        val encoded = URLEncoder.encode(prompt, "UTF-8")
        val imgUrl = listOf("https:/", "image.pollinations.ai", "prompt", "$encoded?nologo=true").joinToString("/")
        val conn = URL(imgUrl).openConnection() as HttpURLConnection
        val bmp = BitmapFactory.decodeStream(conn.inputStream)

        runOnUiThread {
            statusText.text = "تم توليد الصورة"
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
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(28, 20, 28, 20)
            setTextIsSelectable(true)
            background = GradientDrawable().apply {
                cornerRadius = 24f
                setColor(Color.parseColor(if (isUser) "#3D59A1" else "#1F2335"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                setMargins(12, 8, 12, 8)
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
            statusText.text = "تم إرفاق صورة من المعرض ✅"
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
