/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.OpenableColumns
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeshaGramAgentChatActivity : BaseFragment() {

    companion object {
        private const val ONLINE = "متصل · جاهز"
        private const val TYPING = "يكتب…"
        private const val REQ_FILE = 0xA11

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
            7. read_file {"query":"اسم الملف", "from":"اختياري"} — تنزيل ملف نصي أو docx وقراءة محتواه وتحليله.
            8. send_photo {"query":"وصف اختياري", "from":"اختياري", "to":"اختياري"} — جلب صورة من محادثة/قناة وإرسالها.
            9. search_web {"query":"..."} — بحث في الويب.
            ملاحظة: إذا أرفق المستخدم ملفًا فسيظهر محتواه النصي أسفل رسالته مباشرة — حلّله فورًا دون أداة.
            قواعد صارمة:
            - استخدم دائمًا مفاتيح JSON بأسمائها أعلاه (query, chat, text, to, from, message_id, count).
            - سطر الأداة يجب أن يكون سطرًا واحدًا فقط بالشكل: TOOL: {"tool":"اسم_الأداة","arguments":{...}} بدون أي نص آخر معه.
            - بعد نتيجة الأداة (TOOL RESULT) تابع: إما أداة أخرى أو الرد النهائي.
            - الرد النهائي يبدأ بـ FINAL: ثم رد عربي احترافي منسق.
            - استخدم Markdown صحيحًا فقط: عناوين ###، قوائم -، **عريض**، `كود سطري`، وكتل ```لغة``` للأكواد. لا تكتب نجومًا حرفية أبدًا.
            - اجعل الردود واضحة ومقسمة: فكرة أولى، ثم تفاصيل، ثم خلاصة قصيرة عند الحاجة.
            - لا تخترع بيانات. إذا فشلت أداة أبلغ المالك بصراحة واقترح بديلًا.
            - التواريخ اليوم: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.
            - هوية المستخدم: WORM، صاحب الحساب. أجب بالعربية دائمًا.
        """.trimIndent()
    }

    private lateinit var scroll: ScrollView
    private lateinit var messagesColumn: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendButton: ImageView
    private lateinit var attachButton: ImageView
    private lateinit var composer: LinearLayout
    private lateinit var attachChipWrap: LinearLayout
    private lateinit var attachChip: TextView
    private lateinit var avatarContainer: ChatAvatarContainer
    private var pendingAttachment: File? = null
    private var busy = false
    private var typingView: View? = null
    private var typingAnimator: ValueAnimator? = null
    private val history = ArrayList<JSONObject>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    private fun dp(value: Float): Int = AndroidUtilities.dp(value)

    private fun color(key: Int): Int = Theme.getColor(key)

    private fun isDark(): Boolean = Theme.isCurrentThemeDark()

    private fun wallpaper(): Int = color(Theme.key_chat_wallpaper)

    private fun accent(): Int = color(Theme.key_chat_messagePanelSend)

    private fun backgroundGradient(): GradientDrawable {
        val base = wallpaper()
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
            blend(base, if (isDark()) 0x14FFFFFF else 0x00FFFFFF),
            base,
            blend(base, if (isDark()) 0x38000000 else 0x16000000)
        ))
    }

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
        root.background = backgroundGradient()

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        root.addView(column, FrameLayout.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.clipToPadding = false
        column.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f))

        messagesColumn = LinearLayout(context)
        messagesColumn.orientation = LinearLayout.VERTICAL
        messagesColumn.setPadding(dp(14), dp(8), dp(14), dp(12))
        scroll.addView(messagesColumn, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))

        buildComposer(context, column)

        addServicePill("اليوم")
        addAssistantMessage(
            """
            ### أهلًا WORM 👑
            أنا **DeshaGram AI** — وكيلك داخل تيليجرام، أنفّذ فعليًا لا أتحدث فقط:
            - أرسل وأقرأ وأوجّه الرسائل في محادثاتك
            - أبحث في رسائلك وفي الويب
            - أجلب الملفات، أقرأ محتواها، وأحلّلها لك
            - أجلب الصور من قنواتك وأرسلها

            > جرّب: «أرسل إلى @username: مرحبًا» أو «هات ملف PDF من قناة كذا وحلّله» أو أرفق ملفًا بالزر **+**.
            """.trimIndent(),
            "مرحبًا! أنا DeshaGram AI."
        )
        return root
    }

    private fun buildComposer(context: Context, column: LinearLayout) {
        val composerWrap = LinearLayout(context)
        composerWrap.orientation = LinearLayout.VERTICAL
        composerWrap.setPadding(dp(10), dp(2), dp(10), dp(6) + AndroidUtilities.navigationBarHeight)
        column.addView(composerWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val chipsScroll = HorizontalScrollView(context)
        chipsScroll.isHorizontalScrollBarEnabled = false
        chipsScroll.clipToPadding = false
        val chips = LinearLayout(context)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.setPadding(dp(2), 0, dp(2), 0)
        chipsScroll.addView(chips, FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        composerWrap.addView(chipsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        addQuickChip(context, chips, "📥 آخر الرسائل") {
            quickPrompt("اعرض آخر الرسائل من أهم محادثاتي ثم لخّصها لي باختصار.")
        }
        addQuickChip(context, chips, "🔎 بحث في رسائلي") {
            quickPrompt("ابحث في رسائلي عن: ")
        }
        addQuickChip(context, chips, "🌐 بحث ويب") {
            quickPrompt("ابحث في الويب عن: ")
        }
        addQuickChip(context, chips, "📄 حلّل ملفًا") {
            pickAttachment()
        }
        addQuickChip(context, chips, "🗂 ملفات القنوات") {
            quickPrompt("هات لي ملفًا من قناة: ")
        }
        addQuickChip(context, chips, "🖼 صورة من قناة") {
            quickPrompt("أرسل لي صورة من قناة: ")
        }

        composer = LinearLayout(context)
        composer.orientation = LinearLayout.VERTICAL
        composer.setPadding(dp(6), dp(6), dp(6), dp(6))
        composer.background = GradientDrawable().apply {
            cornerRadius = dp(26).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1FFFFFFF else 0xE6FFFFFF.toInt()))
            setStroke(dp(1), blend(wallpaper(), if (isDark()) 0x2BFFFFFF else 0x1F000000))
        }
        composer.elevation = dp(6).toFloat()
        composerWrap.addView(composer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        attachChipWrap = LinearLayout(context)
        attachChipWrap.orientation = LinearLayout.HORIZONTAL
        attachChipWrap.visibility = View.GONE
        attachChipWrap.setPadding(dp(8), dp(2), dp(8), 0)
        attachChip = TextView(context)
        attachChip.textSize = 12f
        attachChip.setTextColor(color(Theme.key_chat_messagePanelText))
        attachChip.setPadding(dp(12), dp(6), dp(12), dp(6))
        attachChip.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1FFFFFFF else 0x14000000))
            setStroke(dp(1), blend(wallpaper(), if (isDark()) 0x33FFFFFF else 0x1F000000))
        }
        attachChip.setOnClickListener { clearAttachment() }
        attachChipWrap.addView(attachChip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        composer.addView(attachChipWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val inputRow = LinearLayout(context)
        inputRow.orientation = LinearLayout.HORIZONTAL
        inputRow.gravity = Gravity.CENTER_VERTICAL
        composer.addView(inputRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        attachButton = ImageView(context)
        attachButton.setImageResource(R.drawable.mini_attach)
        attachButton.setColorFilter(PorterDuffColorFilter(color(Theme.key_chat_messagePanelText), PorterDuff.Mode.SRC_IN))
        attachButton.setPadding(dp(10), dp(10), dp(10), dp(10))
        attachButton.contentDescription = "إرفاق ملف"
        attachButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(blend(wallpaper(), if (isDark()) 0x17FFFFFF else 0x12000000))
        }
        attachButton.setOnClickListener { pickAttachment() }
        inputRow.addView(attachButton, LayoutHelper.createLinear(42, 42, Gravity.CENTER_VERTICAL))

        input = EditText(context)
        input.textSize = 16f
        input.setTextColor(color(Theme.key_chat_messagePanelText))
        input.setHintTextColor(color(Theme.key_chat_messagePanelHint))
        input.hint = "اسأل DeshaGram AI…"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 6
        input.background = null
        input.setPadding(dp(10), dp(9), dp(10), dp(9))
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrent()
                true
            } else {
                false
            }
        }
        inputRow.addView(input, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        sendButton = ImageView(context)
        sendButton.setImageResource(R.drawable.ic_send)
        sendButton.setColorFilter(PorterDuffColorFilter(0xFFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN))
        sendButton.setPadding(dp(12), dp(12), dp(12), dp(12))
        sendButton.contentDescription = "إرسال"
        sendButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent())
        }
        sendButton.setOnClickListener { sendCurrent() }
        inputRow.addView(sendButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL).apply {
            leftMargin = dp(4)
        })
    }

    private fun addQuickChip(context: Context, parent: LinearLayout, label: String, onClick: () -> Unit) {
        val chip = TextView(context)
        chip.text = label
        chip.textSize = 12.5f
        chip.setTextColor(color(Theme.key_chat_messagePanelText))
        chip.setPadding(dp(14), dp(8), dp(14), dp(8))
        chip.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1AFFFFFF else 0x14FFFFFF))
            setStroke(dp(1), blend(wallpaper(), if (isDark()) 0x22FFFFFF else 0x1A000000))
        }
        chip.setOnClickListener { onClick() }
        parent.addView(chip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = dp(8) })
    }

    private fun quickPrompt(text: String) {
        input.setText(text)
        input.setSelection(input.text.length)
        input.requestFocus()
        AndroidUtilities.showKeyboard(input)
    }

    private fun blend(base: Int, overlay: Int): Int {
        val a = (overlay ushr 24) / 255f
        val r = (((base shr 16) and 0xFF) * (1 - a) + ((overlay shr 16) and 0xFF) * a).toInt()
        val g = (((base shr 8) and 0xFF) * (1 - a) + ((overlay shr 8) and 0xFF) * a).toInt()
        val b = ((base and 0xFF) * (1 - a) + (overlay and 0xFF) * a).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun toast(text: String) {
        val ctx = context ?: return
        Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
    }

    private fun assistantStyle(): DeshaGramMarkdown.Style {
        val dark = isDark()
        val base = wallpaper()
        return DeshaGramMarkdown.Style(
            textColor = color(Theme.key_chat_messageTextIn),
            accentColor = accent(),
            metaColor = color(Theme.key_chat_inTimeText),
            codeBackground = blend(base, if (dark) 0x30FFFFFF else 0x0F000000),
            codeBorder = blend(base, if (dark) 0x3AFFFFFF else 0x1F000000),
            codeText = color(Theme.key_chat_messageTextIn),
            maxWidth = (AndroidUtilities.displaySize.x * 0.84f).toInt()
        )
    }

    private fun assistantAvatar(context: Context): TextView {
        val avatar = TextView(context)
        avatar.text = "✦"
        avatar.textSize = 13f
        avatar.gravity = Gravity.CENTER
        avatar.setTextColor(0xFFFFFFFF.toInt())
        avatar.setTypeface(AndroidUtilities.bold())
        avatar.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
            accent(),
            blend(accent(), 0xFF7C3AED.toInt())
        )).apply { shape = GradientDrawable.OVAL }
        return avatar
    }

    private fun appendMessage(view: View, params: LinearLayout.LayoutParams) {
        val typing = typingView
        val index = if (typing != null) messagesColumn.indexOfChild(typing) else -1
        if (index >= 0) {
            messagesColumn.addView(view, index, params)
        } else {
            messagesColumn.addView(view, params)
        }
        scrollToBottom()
    }

    private fun addServicePill(text: String) {
        val context = context ?: return
        val pill = TextView(context)
        pill.text = text
        pill.textSize = 11.5f
        pill.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        pill.gravity = Gravity.CENTER
        pill.setPadding(dp(14), dp(5), dp(14), dp(5))
        pill.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1AFFFFFF else 0x0D000000))
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.CENTER_HORIZONTAL
        params.topMargin = dp(2)
        params.bottomMargin = dp(8)
        messagesColumn.addView(pill, params)
    }

    private fun addUserMessage(markdown: String, raw: String) {
        val context = context ?: return
        hideTypingIndicator()
        val wrap = LinearLayout(context)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(dp(14), dp(9), dp(14), dp(7))
        wrap.background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(
                dp(20).toFloat(), dp(20).toFloat(),
                dp(20).toFloat(), dp(20).toFloat(),
                dp(20).toFloat(), dp(20).toFloat(),
                dp(5).toFloat(), dp(5).toFloat()
            )
            setColor(color(Theme.key_chat_outBubble))
        }
        val body = TextView(context)
        body.textSize = 15.5f
        body.maxWidth = (AndroidUtilities.displaySize.x * 0.78f).toInt()
        body.setTextColor(color(Theme.key_chat_messageTextOut))
        body.setLineSpacing(dp(4).toFloat(), 1f)
        body.text = DeshaGramMarkdown.inline(markdown, assistantStyle().copy(
            textColor = color(Theme.key_chat_messageTextOut),
            accentColor = color(Theme.key_chat_outTimeText),
            codeBackground = color(Theme.key_chat_outBubble)
        ))
        wrap.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        wrap.setOnLongClickListener {
            AndroidUtilities.addToClipboard(raw)
            toast("تم نسخ الرسالة")
            true
        }

        val meta = TextView(context)
        meta.text = timeLabel()
        meta.textSize = 10.5f
        meta.setTextColor(color(Theme.key_chat_outTimeText))
        meta.gravity = Gravity.END
        meta.alpha = 0.8f
        wrap.addView(meta, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.END
        params.topMargin = dp(4)
        params.leftMargin = dp(36)
        messagesColumn.addView(wrap, params)
        scrollToBottom()
    }

    private fun addAssistantMessage(markdown: String, raw: String) {
        hideTypingIndicator()
        val context = context ?: return
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP

        val avatar = assistantAvatar(context)
        row.addView(avatar, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            rightMargin = dp(10)
            topMargin = dp(2)
        })

        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        DeshaGramMarkdown.render(content, markdown, assistantStyle())
        row.addView(content, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        row.setOnLongClickListener {
            AndroidUtilities.addToClipboard(raw)
            toast("تم نسخ الرد")
            true
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(8)
        params.bottomMargin = dp(4)
        appendMessage(row, params)
    }

    private fun addErrorBubble(text: String) {
        hideTypingIndicator()
        val context = context ?: return
        val view = TextView(context)
        view.text = text
        view.textSize = 12.5f
        view.setTextColor(0xFFFF8A80.toInt())
        view.gravity = Gravity.CENTER
        view.setPadding(dp(14), dp(8), dp(14), dp(8))
        view.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(blend(wallpaper(), 0x33FF5252))
            setStroke(dp(1), blend(wallpaper(), 0x55FF5252))
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.CENTER_HORIZONTAL
        params.topMargin = dp(8)
        appendMessage(view, params)
    }

    private fun toolLabel(toolName: String): String = when (toolName) {
        "list_chats" -> "📋 أقرأ محادثاتك"
        "read_chat" -> "💬 أقرأ الرسائل"
        "search_messages" -> "🔎 أبحث في الرسائل"
        "send_message" -> "✈️ أرسل الرسالة"
        "forward_message" -> "↪️ أوجّه الرسالة"
        "fetch_file" -> "📎 أجلب الملف"
        "read_file" -> "📄 أقرأ الملف"
        "send_photo" -> "🖼️ أرسل الصورة"
        "search_web" -> "🌐 أبحث في الويب"
        else -> "⚙️ $toolName"
    }

    private fun addToolCard(toolName: String): TextView? {
        val context = context ?: return null
        val card = TextView(context)
        card.text = "${toolLabel(toolName)}…"
        card.textSize = 12f
        card.maxLines = 2
        card.ellipsize = TextUtils.TruncateAt.END
        card.setTextColor(color(Theme.key_windowBackgroundWhiteGrayText))
        card.gravity = Gravity.CENTER
        card.setPadding(dp(14), dp(7), dp(14), dp(7))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1AFFFFFF else 0x0F000000))
            setStroke(dp(1), blend(wallpaper(), if (isDark()) 0x24FFFFFF else 0x14000000))
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.CENTER_HORIZONTAL
        params.topMargin = dp(6)
        params.bottomMargin = dp(2)
        params.leftMargin = dp(20)
        params.rightMargin = dp(20)
        appendMessage(card, params)
        return card
    }

    private fun updateToolCard(card: TextView?, toolName: String, result: String) {
        if (card == null) return
        val preview = result.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val short = if (preview.length > 70) preview.take(70) + "…" else preview
        card.text = if (short.isEmpty()) "✓ ${toolLabel(toolName)}" else "✓ ${toolLabel(toolName)} · $short"
        scrollToBottom()
    }

    private fun showTypingIndicator() {
        val context = context ?: return
        hideTypingIndicator()
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP

        row.addView(assistantAvatar(context), LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            rightMargin = dp(10)
            topMargin = dp(2)
        })

        val dotsWrap = LinearLayout(context)
        dotsWrap.orientation = LinearLayout.HORIZONTAL
        dotsWrap.gravity = Gravity.CENTER_VERTICAL
        dotsWrap.setPadding(dp(14), dp(11), dp(14), dp(11))
        dotsWrap.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(blend(wallpaper(), if (isDark()) 0x1AFFFFFF else 0x0F000000))
        }
        val dots = arrayOfNulls<TextView>(3)
        for (i in 0..2) {
            val dot = TextView(context)
            dot.text = "●"
            dot.textSize = 9f
            dot.setTextColor(accent())
            dots[i] = dot
            dotsWrap.addView(dot, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = if (i < 2) dp(4) else 0 })
        }
        row.addView(dotsWrap, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val animator = ValueAnimator.ofFloat(0f, 3f)
        animator.duration = 900
        animator.repeatCount = ValueAnimator.INFINITE
        animator.addUpdateListener { animation ->
            val phase = animation.animatedValue as Float
            for (i in 0..2) {
                dots[i]?.alpha = if (((phase.toInt() + i) % 3) == 0) 1f else 0.3f
            }
        }
        animator.start()
        typingAnimator = animator
        typingView = row

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(8)
        messagesColumn.addView(row, params)
        scrollToBottom()
    }

    private fun hideTypingIndicator() {
        typingAnimator?.cancel()
        typingAnimator = null
        typingView?.let { messagesColumn.removeView(it) }
        typingView = null
    }

    private fun sendCurrent() {
        if (busy) return
        val text = input.text.toString().trim()
        val attachment = pendingAttachment
        if (text.isEmpty() && attachment == null) return
        input.setText("")
        pendingAttachment = null
        attachChipWrap.visibility = View.GONE
        addUserMessage(
            if (attachment != null) "$text\n📎 ${attachment.name}".trim() else text,
            text
        )
        val modelContent = buildString {
            append(text)
            if (attachment != null) {
                val extracted = DeshaGramFileReader.extractText(attachment)
                if (!extracted.isNullOrBlank()) {
                    append("\n\n[محتوى الملف «${attachment.name}»]:\n")
                    append(extracted.take(24000))
                } else {
                    append("\n\n[أرفقت ملفًا: ${attachment.name} — تعذّر استخراج نصه]")
                }
            }
        }
        history.add(JSONObject().put("role", "user").put("content", modelContent))
        busy = true
        sendButton.alpha = 0.45f
        avatarContainer.setSubtitle(TYPING)
        showTypingIndicator()
        AndroidUtilities.hideKeyboard(input)
        startAgentLoop()
    }

    private fun pickAttachment() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT)
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            intent.type = "*/*"
            startActivityForResult(Intent.createChooser(intent, "اختر ملفًا للتحليل"), REQ_FILE)
        } catch (e: Exception) {
            FileLog.e(e)
            toast("تعذر فتح مدير الملفات")
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode == REQ_FILE && resultCode == Activity.RESULT_OK) {
            data?.data?.let { importAttachment(it) }
        }
    }

    private fun importAttachment(uri: Uri) {
        val ctx = context ?: return
        val resolver = ctx.applicationContext.contentResolver
        Thread {
            try {
                var name = "attachment"
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) {
                        name = cursor.getString(index) ?: name
                    }
                }
                name = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").take(80)
                val dir = File(AndroidUtilities.getCacheDir(), "agent")
                dir.mkdirs()
                val target = File(dir, name)
                resolver.openInputStream(uri)?.use { stream ->
                    target.outputStream().use { output -> stream.copyTo(output) }
                }
                if (!target.exists() || target.length() == 0L || target.length() > 25L * 1024 * 1024) {
                    target.delete()
                    ui { toast("تعذر قراءة الملف أو أنه أكبر من 25 ميجابايت") }
                    return@Thread
                }
                ui {
                    pendingAttachment = target
                    attachChip.text = "📎 $name  ✕"
                    attachChipWrap.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                FileLog.e(e)
                ui { toast("تعذر فتح الملف") }
            }
        }.start()
    }

    private fun clearAttachment() {
        pendingAttachment?.delete()
        pendingAttachment = null
        attachChipWrap.visibility = View.GONE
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
                        ui { addErrorBubble("تعذّر الاتصال بالنموذج — تحقق من الإنترنت وحاول مجددًا.") }
                        break
                    }
                    val tool = extractToolCall(reply)
                    if (tool == null) {
                        history.add(JSONObject().put("role", "assistant").put("content", reply))
                        val finalText = stripFinal(reply)
                        ui { addAssistantMessage(finalText, finalText) }
                        break
                    }
                    history.add(JSONObject().put("role", "assistant").put("content", reply))
                    val toolName = tool.optString("tool")
                    val arguments = tool.optJSONObject("arguments") ?: JSONObject()
                    var card: TextView? = null
                    ui { card = addToolCard(toolName) }
                    val result = DeshaGramAgentTools.execute(account, toolName, arguments)
                    val clipped = if (result.length > 3500) result.substring(0, 3500) + "…" else result
                    history.add(JSONObject().put("role", "user").put("content", "TOOL RESULT ($toolName):\n$clipped"))
                    ui { updateToolCard(card, toolName, result) }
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
            hideTypingIndicator()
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
                .put("max_tokens", 2400)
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

    private fun scrollToBottom() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}