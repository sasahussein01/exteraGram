/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.exteragram.messenger.ai.DESHAGRAM_DEEPSEEK_ID
import com.exteragram.messenger.ai.DESHAGRAM_FREE_ID
import com.exteragram.messenger.ai.DESHAGRAM_FREE_R1_ID
import com.exteragram.messenger.ai.data.Service
import com.exteragram.messenger.ai.ensureDeshaGramServices
import com.exteragram.messenger.ai.getServices
import com.exteragram.messenger.utils.ui.ChatHeaderUiHelper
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
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.ChatAvatarContainer
import org.telegram.ui.Components.LayoutHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeshaGramAgentChatActivity : BaseFragment() {

    companion object {
        private const val ONLINE = "متصل"
        private const val TYPING = "يكتب…"

        private val SYSTEM_PROMPT = """
            أنت "DeshaGram AI" — وكيل ذكي مدمج داخل تطبيق DeshaGram (نسخة Telegram معدلة)، وتعامل المالك WORM.
            أنت تمتلك أدوات حقيقية تنفذ أفعالًا داخل حسابه الشخصي في تيليجرام. لا تدّعي تنفيذ شيء بدون استخدام أداة.
            الأدوات المتاحة (استدعِ أداة واحدة فقط في كل خطوة):
            1. list_chats {"count":25} — قائمة المحادثات مع معرفاتها (id).
            2. read_chat {"chat":"<id أو @username أو اسم>", "count":15} — آخر رسائل محادثة.
            3. search_messages {"query":"نص البحث", "chat":"اختياري"} — بحث في الرسائل.
            4. send_message {"chat":"<الوجهة>", "text":"<النص>", "reply_to":اختياري} — إرسال رسالة.
            5. forward_message {"to":"<الوجهة>", "from":"<المصدر>", "message_id":123} — توجيه رسالة.
            6. fetch_file {"query":"اسم الملف", "from":"اختياري", "to":"اختياري", "caption":"اختياري"} — تنزيل ملف وإرساله (إن حُذفت to يُرسل إلى المحفوظات).
            7. search_web {"query":"..."} — بحث في الويب.
            قواعد صارمة:
            - استخدم دائمًا مفاتيح JSON بأسمائها أعلاه (query, chat, text, to, from, message_id, count).
            - سطر الأداة يجب أن يكون سطرًا واحدًا فقط بالشكل: TOOL: {"tool":"اسم_الأداة","arguments":{...}} بدون أي نص آخر معه.
            - بعد نتيجة الأداة (TOOL RESULT) تابع: إما أداة أخرى أو الرد النهائي.
            - الرد النهائي يبدأ بـ FINAL: ثم نص عربي منسق ومختصر وجميل (Markdown مسموح).
            - لا تخترع بيانات. إذا فشلت أداة أبلغ المالك بصراحة واقترح بديلًا.
            - إذا قال المستخدم «رسائل القنوات» فاستخدم list_chats ثم read_chat على القنوات التي تظهر.
            - التواريخ اليوم: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.
            - هوية المستخدم: WORM، صاحب الحساب. أجب بالعربية دائمًا.
        """.trimIndent()
    }

    private lateinit var scroll: ScrollView
    private lateinit var messagesColumn: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendButton: ImageView
    private lateinit var avatarContainer: ChatAvatarContainer
    private var busy = false
    private val history = ArrayList<JSONObject>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    private fun dp(value: Float): Int = AndroidUtilities.dp(value)

    private fun color(key: Int): Int = Theme.getColor(key)

    override fun createView(context: Context): View {
        ensureDeshaGramServices()

        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(false)
        actionBar.setBackgroundColor(color(Theme.key_actionBarDefault))
        actionBar.setItemsBackgroundColor(color(Theme.key_actionBarDefaultSelector), false)

        avatarContainer = ChatAvatarContainer(context, this, false)
        avatarContainer.setFeedAvatar()
        avatarContainer.setTitle("DeshaGram AI")
        avatarContainer.setSubtitle(ONLINE)
        actionBar.addView(
            avatarContainer, 0,
            LayoutHelper.createFrame(
                LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT.toFloat(),
                Gravity.TOP or Gravity.LEFT, ChatHeaderUiHelper.getAvatarContainerLeftMargin(false).toFloat(), 0f, 52f, 0f
            )
        )

        val root = FrameLayout(context)
        root.setBackgroundColor(color(Theme.key_chat_wallpaper))

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        root.addView(column, FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        column.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f))

        messagesColumn = LinearLayout(context)
        messagesColumn.orientation = LinearLayout.VERTICAL
        messagesColumn.setPadding(dp(8), dp(10), dp(8), dp(10))
        scroll.addView(messagesColumn, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))

        addServicePill("اليوم")

        val inputBar = LinearLayout(context)
        inputBar.orientation = LinearLayout.HORIZONTAL
        inputBar.gravity = Gravity.CENTER_VERTICAL
        inputBar.setPadding(dp(8), dp(6), dp(8), dp(6) + AndroidUtilities.navigationBarHeight)
        inputBar.setBackgroundColor(color(Theme.key_chat_messagePanelBackground))
        column.addView(inputBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        input = EditText(context)
        input.textSize = 16f
        input.setTextColor(color(Theme.key_chat_messagePanelText))
        input.setHintTextColor(color(Theme.key_chat_messagePanelHint))
        input.hint = "رسالة"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 5
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.setPadding(dp(16), dp(9), dp(16), dp(9))
        input.background = GradientDrawable().apply {
            cornerRadius = dp(21).toFloat()
            setColor(blend(color(Theme.key_chat_messagePanelBackground), 0x1FFFFFFF))
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrent()
                true
            } else false
        }
        inputBar.addView(input, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        sendButton = ImageView(context)
        sendButton.setImageResource(R.drawable.ic_send)
        sendButton.setColorFilter(PorterDuffColorFilter(0xFFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN))
        sendButton.setPadding(dp(11), dp(11), dp(11), dp(11))
        sendButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(Theme.key_chat_messagePanelSend))
        }
        sendButton.setOnClickListener { sendCurrent() }
        inputBar.addView(sendButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL).apply {
            leftMargin = dp(8)
        })

        addBubble(
            "مرحبًا WORM 👑\nأنا DeshaGram AI — أتحكم بحسابك فعليًا: أرسل، أرد، أبحث، أوجّه، وأجلب الملفات من القنوات.\n\nجرّب: «أرسل إلى @username: مرحبًا» أو «ابحث في رسائلي عن كلمة Uber» أو «هات ملف Photoshop من قناة الفوتوشوب وأرسله لي».",
            false
        )
        return root
    }

    private fun blend(base: Int, overlay: Int): Int {
        val a = (overlay ushr 24) / 255f
        val r = (((base shr 16) and 0xFF) * (1 - a) + ((overlay shr 16) and 0xFF) * a).toInt()
        val g = (((base shr 8) and 0xFF) * (1 - a) + ((overlay shr 8) and 0xFF) * a).toInt()
        val b = ((base and 0xFF) * (1 - a) + (overlay and 0xFF) * a).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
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
        avatarContainer.setSubtitle(TYPING)
        startAgentLoop()
    }

    private fun startAgentLoop() {
        Thread {
            val account = UserConfig.selectedAccount
            val services = pickServices()
            if (services.isEmpty()) {
                ui { addErrorBubble("لا توجد خدمة ذكاء اصطناعي متاحة.") }
                finishTurn()
                return@Thread
            }
            try {
                var rounds = 0
                while (rounds < 5) {
                    var reply: String? = null
                    for (candidate in services) {
                        reply = callModel(candidate)
                        if (reply != null) break
                    }
                    if (reply == null) {
                        ui { addErrorBubble("تعذّر الاتصال بالنموذج — تحقق من الإنترنت.") }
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
                    ui { addErrorBubble("توقف الوكيل بعد 5 خطوات بدون إجابة نهائية.") }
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
            avatarContainer.setSubtitle(ONLINE)
        }
    }

    private fun ui(action: () -> Unit) {
        AndroidUtilities.runOnUIThread { action() }
    }

    private fun pickServices(): List<Service> {
        val services = getServices()
        val ordered = ArrayList<Service>()
        services.find { it.id == DESHAGRAM_DEEPSEEK_ID && !TextUtils.isEmpty(it.key) }?.let { ordered.add(it) }
        services.find { it.id == DESHAGRAM_FREE_ID }?.let { ordered.add(it) }
        services.find { it.id == DESHAGRAM_FREE_R1_ID }?.let { ordered.add(it) }
        for (service in services) {
            if (!service.isOnDevice && ordered.none { it.id == service.id }) ordered.add(service)
        }
        return ordered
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

    private fun timeLabel(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun addServicePill(text: String) {
        val context = context ?: return
        val pill = TextView(context)
        pill.text = text
        pill.textSize = 12f
        pill.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        pill.gravity = Gravity.CENTER
        pill.setPadding(dp(12), dp(4), dp(12), dp(4))
        pill.background = GradientDrawable().apply {
            cornerRadius = dp(11).toFloat()
            setColor(color(Theme.key_chat_serviceBackground))
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.CENTER_HORIZONTAL
        params.topMargin = dp(4)
        params.bottomMargin = dp(6)
        messagesColumn.addView(pill, params)
    }

    private fun addBubble(text: String, fromUser: Boolean) {
        val context = context ?: return
        val bubble = LinearLayout(context)
        bubble.orientation = LinearLayout.VERTICAL
        bubble.setPadding(dp(12), dp(8), dp(10), dp(6))
        bubble.background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(
                dp(18).toFloat(), dp(18).toFloat(),
                dp(18).toFloat(), dp(18).toFloat(),
                if (fromUser) dp(4).toFloat() else dp(18).toFloat(), if (fromUser) dp(4).toFloat() else dp(18).toFloat(),
                if (fromUser) dp(18).toFloat() else dp(4).toFloat(), if (fromUser) dp(18).toFloat() else dp(4).toFloat()
            )
            setColor(color(if (fromUser) Theme.key_chat_outBubble else Theme.key_chat_inBubble))
        }

        val message = TextView(context)
        message.text = text
        message.textSize = 16f
        message.setTextColor(color(if (fromUser) Theme.key_chat_messageTextOut else Theme.key_chat_messageTextIn))
        message.setLineSpacing(dp(3).toFloat(), 1f)
        message.maxWidth = (AndroidUtilities.displaySize.x * 0.80f).toInt()
        bubble.addView(message, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val meta = TextView(context)
        meta.text = if (fromUser) "${timeLabel()}  ✓✓" else timeLabel()
        meta.textSize = 11f
        meta.setTextColor(color(if (fromUser) Theme.key_chat_outTimeText else Theme.key_chat_inTimeText))
        meta.gravity = Gravity.END
        bubble.addView(meta, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(2)
            leftMargin = dp(12)
        })

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = if (fromUser) Gravity.END else Gravity.START
        params.topMargin = dp(3)
        params.leftMargin = dp(6)
        params.rightMargin = dp(6)
        messagesColumn.addView(bubble, params)
        scrollToBottom()
    }

    private fun addErrorBubble(text: String) {
        val context = context ?: return
        val view = TextView(context)
        view.text = text
        view.textSize = 13f
        view.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        view.gravity = Gravity.CENTER
        view.setPadding(dp(12), dp(6), dp(12), dp(6))
        view.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(0x33FF0000)
        }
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
        view.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        view.setPadding(dp(18), dp(3), dp(18), dp(3))
        messagesColumn.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        scrollToBottom()
    }

    private fun addToolResultBubble(toolName: String, result: String) {
        val context = context ?: return
        val view = TextView(context)
        val preview = if (result.length > 160) result.substring(0, 160) + "…" else result
        view.text = "✓ $preview"
        view.textSize = 11f
        view.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        view.setPadding(dp(18), dp(1), dp(18), dp(5))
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