/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.exteragram.messenger.ai.DESHAGRAM_DEEPSEEK_ID
import com.exteragram.messenger.ai.DESHAGRAM_FREE_ID
import com.exteragram.messenger.ai.data.Service
import com.exteragram.messenger.ai.ensureDeshaGramServices
import com.exteragram.messenger.ai.getServices
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.LayoutHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeshaGramAgentChatActivity : BaseFragment() {

    companion object {
        private val GOLD = 0xFFD4AF37.toInt()
        private val CARD = 0xFF12151D.toInt()
        private val INPUT = 0xFF1A1E28.toInt()
        private val TEXT = 0xFFF2EFE6.toInt()
        private val DIM = 0xFF9AA0AC.toInt()
        private val ERROR = 0xFFFF6B5E.toInt()

        private val SYSTEM_PROMPT = """
            أنت "DeshaGram Agent" — وكيل ذكي مدمج داخل تطبيق DeshaGram (نسخة Telegram معدلة)، وتعامل المالك WORM.
            أنت تمتلك أدوات حقيقية تنفذ أفعالًا داخل حسابه الشخصي في تيليجرام. لا تدّعي تنفيذ شيء بدون استخدام أداة.
            الأدوات المتاحة (استدعِ أداة واحدة فقط في كل خطوة):
            1. list_chats {"count":25} — قائمة المحادثات مع معرفاتها.
            2. read_chat {"chat":"@username | اسم | id", "count":15} — آخر رسائل محادثة.
            3. search_messages {"query":"نص", "chat":"اختياري"} — بحث في الرسائل (محادثة محددة أو عام).
            4. send_message {"chat":"...", "text":"...", "reply_to":اختياري} — إرسال رسالة/رد.
            5. forward_message {"to":"...", "from":"...", "message_id":123} — توجيه رسالة.
            6. fetch_file {"query":"اسم الملف", "from":"اختياري", "to":"...", "caption":"اختياري"} — العثور على ملف وتنزيله وإرساله.
            7. search_web {"query":"..."} — بحث في الويب.
            قواعد صارمة:
            - إن احتجت أداة، اكتب سطرًا واحدًا فقط بالشكل: TOOL: {"tool":"اسم_الأداة","arguments":{...}} ولا تكتب أي شيء آخر معه.
            - لا تضع سطر TOOL داخل أي نص أو شرح. بعد وصول نتيجة الأداة (TOOL RESULT) تابع.
            - عندما تنتهي، ابدأ ردك بـ FINAL: ثم اكتب ردًا عربيًا منسقًا ومختصرًا وجميلًا (Markdown مسموح).
            - لا تخترع بيانات أو نتائج غير موجودة. إذا فشلت أداة، جرّب بديلًا أو أبلغ المالك بصراحة.
            - التواريخ اليوم: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.
            - هوية المستخدم: WORM، صاحب الحساب. أجب بالعربية دائمًا.
        """.trimIndent()
    }

    private lateinit var scroll: ScrollView
    private lateinit var messagesColumn: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendButton: TextView
    private var busy = false
    private val history = ArrayList<JSONObject>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    private fun dp(value: Float): Int = AndroidUtilities.dp(value)

    override fun createView(context: Context): View {
        ensureDeshaGramServices()

        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(false)
        actionBar.setTitle("DeshaGram Agent")

        val root = FrameLayout(context)
        root.setBackgroundColor(0xFF070910.toInt())

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        root.addView(column, FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        scroll = ScrollView(context)
        scroll.isFillViewport = true
        column.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f))

        messagesColumn = LinearLayout(context)
        messagesColumn.orientation = LinearLayout.VERTICAL
        messagesColumn.setPadding(dp(6), dp(10), dp(6), dp(10))
        scroll.addView(messagesColumn, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))

        val inputBar = LinearLayout(context)
        inputBar.orientation = LinearLayout.HORIZONTAL
        inputBar.gravity = Gravity.CENTER_VERTICAL
        inputBar.setPadding(dp(10), dp(8), dp(10), dp(8) + AndroidUtilities.navigationBarHeight)
        inputBar.setBackgroundColor(0xFF0C0F15.toInt())
        column.addView(inputBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        input = EditText(context)
        input.textSize = 15f
        input.setTextColor(TEXT)
        input.setHintTextColor(0xFF5E6470.toInt())
        input.hint = "اكتب طلبك للوكيل…"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 4
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.setPadding(dp(14), dp(9), dp(14), dp(9))
        input.background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(INPUT)
            setStroke(dp(1f), 0x22FFFFFF)
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrent()
                true
            } else false
        }
        inputBar.addView(input, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        sendButton = TextView(context)
        sendButton.text = "إرسال"
        sendButton.setTextColor(0xFF11131A.toInt())
        sendButton.textSize = 14f
        sendButton.typeface = Typeface.DEFAULT_BOLD
        sendButton.gravity = Gravity.CENTER
        sendButton.setPadding(dp(16), dp(9), dp(16), dp(9))
        sendButton.background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(GOLD)
        }
        sendButton.setOnClickListener { sendCurrent() }
        inputBar.addView(sendButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply {
            leftMargin = dp(8)
        })

        addBubble(
            "مرحبًا WORM 👑\nأنا DeshaGram Agent — أتحكم بحسابك فعليًا: أرسل، أرد، أبحث، أوجّه، وأجلب الملفات من القنوات.\n\nجرّب: «أرسل إلى @username: مرحبًا» أو «ابحث في رسائلي عن كلمة Uber» أو «هات ملف Photoshop من قناة الفوتوشوب وأرسله لي».",
            false
        )
        return root
    }

    private fun sendCurrent() {
        if (busy) return
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.setText("")
        addBubble(text, true)
        history.add(JSONObject().put("role", "user").put("content", text))
        busy = true
        sendButton.alpha = 0.4f
        startAgentLoop()
    }

    private fun startAgentLoop() {
        Thread {
            val account = UserConfig.selectedAccount
            val service = pickService()
            if (service == null) {
                finishTurn()
                return@Thread
            }
            try {
                var rounds = 0
                while (rounds < 5) {
                    val reply = callModel(service)
                    if (reply == null) {
                        ui { addErrorBubble("فشل الاتصال بالنموذج. تحقق من اتصالك أو سجّل الدخول من صفحة DeshaGram Agent.") }
                        break
                    }
                    val tool = extractToolCall(reply)
                    if (tool == null) {
                        history.add(JSONObject().put("role", "assistant").put("content", reply))
                        val finalText = stripFinal(reply)
                        ui { addBubble(finalText, false) }
                        break
                    }
                    history.add(JSONObject().put("role", "assistant").put("content", reply))
                    val toolName = tool.optString("tool")
                    val arguments = tool.optJSONObject("arguments") ?: JSONObject()
                    ui { addToolBubble(toolName) }
                    val result = DeshaGramAgentTools.execute(account, toolName, arguments)
                    val clipped = if (result.length > 3500) result.substring(0, 3500) + "…" else result
                    history.add(JSONObject().put("role", "user").put("content", "TOOL RESULT ($toolName):\n$clipped"))
                    ui { addToolResultBubble(toolName, result) }
                    rounds++
                }
                if (rounds >= 5) {
                    ui { addErrorBubble("الوكيل توقف بعد 5 خطوات متتالية بدون إجابة نهائية.") }
                }
            } catch (e: Exception) {
                FileLog.e(e)
                ui { addErrorBubble("خطأ في الوكيل: ${e.message}") }
            }
            finishTurn()
        }.start()
    }

    private fun finishTurn() {
        ui {
            busy = false
            sendButton.alpha = 1f
        }
    }

    private fun ui(action: () -> Unit) {
        AndroidUtilities.runOnUIThread { action() }
    }

    private fun pickService(): Service? {
        val services = getServices()
        val deepseek = services.find { it.id == DESHAGRAM_DEEPSEEK_ID && !TextUtils.isEmpty(it.key) }
        val free = services.find { it.id == DESHAGRAM_FREE_ID }
        return deepseek ?: free ?: services.firstOrNull { !it.isOnDevice }
    }

    private fun buildMessages(): JSONArray {
        val array = JSONArray()
        array.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        val from = maxOf(0, history.size - 24)
        for (i in from until history.size) {
            array.put(history[i])
        }
        return array
    }

    private fun callModel(service: Service): String? {
        try {
            val base = service.url?.trimEnd('/') ?: return null
            val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
            val body = JSONObject()
                .put("model", service.model)
                .put("messages", buildMessages())
                .put("stream", false)
                .put("temperature", 0.6)
                .put("max_tokens", 2000)
                .toString()
            val builder = Request.Builder()
                .url(url)
                .post(body.toRequestBody("application/json".toMediaType()))
                .header("Authorization", "Bearer " + (service.key ?: "free"))
                .header("User-Agent", "DeshaGram/13.2.2")
            if (url.contains("api.free.ai")) {
                builder.header("Origin", "https://free.ai")
            }
            http.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    FileLog.e("Agent HTTP ${response.code}: ${text.take(400)}")
                    return null
                }
                val json = JSONObject(text)
                val choices = json.optJSONArray("choices") ?: return null
                val message = choices.optJSONObject(0)?.optJSONObject("message") ?: return null
                val content = message.optString("content")
                return content.ifEmpty { message.optString("reasoning_content") }
            }
        } catch (e: Exception) {
            FileLog.e(e)
            return null
        }
    }

    private fun extractToolCall(reply: String): JSONObject? {
        val marker = reply.indexOf("TOOL:", ignoreCase = true)
        if (marker < 0) return null
        val open = reply.indexOf('{', marker)
        if (open < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in open until reply.length) {
            val ch = reply[i]
            if (inString) {
                when {
                    escape -> escape = false
                    ch == '\\' -> escape = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        val candidate = reply.substring(open, i + 1)
                        return try {
                            JSONObject(candidate)
                        } catch (e: Exception) {
                            null
                        }
                    }
                }
            }
        }
        return null
    }

    private fun stripFinal(text: String): String {
        return text.replace(Regex("(?im)^\\s*FINAL:\\s*"), "").trim()
    }

    private fun addBubble(text: String, fromUser: Boolean) {
        val context = context ?: return
        val bubble = TextView(context)
        bubble.text = text
        bubble.textSize = 14f
        bubble.setTextColor(if (fromUser) 0xFF11131A.toInt() else TEXT)
        bubble.setLineSpacing(dp(4).toFloat(), 1f)
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10))
        bubble.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            if (fromUser) {
                setColor(GOLD)
            } else {
                setColor(CARD)
                setStroke(dp(1f), 0x33D4AF37)
            }
        }
        bubble.maxWidth = (AndroidUtilities.displaySize.x * 0.84f).toInt()
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = if (fromUser) Gravity.END else Gravity.START
        params.topMargin = dp(6)
        params.leftMargin = dp(10)
        params.rightMargin = dp(10)
        messagesColumn.addView(bubble, params)
        scrollToBottom()
    }

    private fun addErrorBubble(text: String) {
        val context = context ?: return
        val view = TextView(context)
        view.text = text
        view.textSize = 13f
        view.setTextColor(ERROR)
        view.gravity = Gravity.CENTER
        view.setPadding(dp(12), dp(8), dp(12), dp(8))
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(6)
        messagesColumn.addView(view, params)
        scrollToBottom()
    }

    private fun addToolBubble(toolName: String) {
        val context = context ?: return
        val view = TextView(context)
        view.text = "⚙ $toolName…"
        view.textSize = 12f
        view.setTextColor(DIM)
        view.setPadding(dp(16), dp(4), dp(16), dp(4))
        messagesColumn.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        scrollToBottom()
    }

    private fun addToolResultBubble(toolName: String, result: String) {
        val context = context ?: return
        val view = TextView(context)
        val preview = if (result.length > 180) result.substring(0, 180) + "…" else result
        view.text = "✓ $toolName: $preview"
        view.textSize = 11f
        view.setTextColor(0xFF6F7A88.toInt())
        view.setPadding(dp(16), dp(2), dp(16), dp(6))
        messagesColumn.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        scrollToBottom()
    }

    private fun scrollToBottom() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}