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
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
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
import org.telegram.ui.ActionBar.ActionBar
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
            6. fetch_file {"query":"اسم الملف", "from":"اختياري", "to":"اختياري", "caption":"اختياري"} — تنزيل ملف وإرساله.
            7. read_file {"query":"اسم الملف", "from":"اختياري"} — تنزيل ملف نصي/docx وقراءة محتواه وتحليله.
            8. send_photo {"query":"وصف اختياري", "from":"اختياري", "to":"اختياري"} — جلب صورة وإرسالها.
            9. search_web {"query":"..."} — بحث في الويب.
            ملاحظة: إذا أرفق المستخدم ملفًا فسيظهر محتواه النصي أسفل رسالته مباشرة — حلّله فورًا دون أداة.
            قواعد صارمة:
            - استخدم دائمًا مفاتيح JSON بأسمائها أعلاه.
            - سطر الأداة يجب أن يكون سطرًا واحدًا: TOOL: {"tool":"اسم_الأداة","arguments":{...}} بدون نص آخر معه.
            - الرد النهائي يبدأ بـ FINAL: ثم رد عربي احترافي موجز.
            - اكتب مباشرة بالعربية بلا مقدمات طويلة. الردود العادية قصيرة ومركزة (فقرات وقوائم قصيرة).
            - استخدم Markdown صحيحًا: ### للعناوين، - للقوائم، **عريض**، `كود`، وكتل ```لغة``` للأكواد. لا تكتب نجومًا حرفية.
            - التواريخ اليوم: ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.
            - هوية المستخدم: WORM، صاحب الحساب.
        """.trimIndent()
    }

    private lateinit var scroll: ScrollView
    private lateinit var messagesColumn: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendButton: ImageView
    private lateinit var attachButton: ImageView
    private lateinit var searchPill: TextView
    private lateinit var attachChipWrap: LinearLayout
    private lateinit var attachChip: TextView
    private lateinit var avatarContainer: ChatAvatarContainer
    private var pendingAttachment: File? = null
    private var webSearchOn = false
    private var busy = false
    private var typingView: View? = null
    private var typingAnimator: ValueAnimator? = null
    private var liveRow: View? = null
    private var liveText: TextView? = null
    private var lastLiveUpdate = 0L
    private val history = ArrayList<JSONObject>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    private fun color(key: Int): Int = Theme.getColor(key)

    override fun createView(context: Context): View {
        ensureDeshaGramServices()

        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(false)
        actionBar.setBackgroundColor(color(Theme.key_actionBarDefault))
        actionBar.setItemsBackgroundColor(color(Theme.key_actionBarDefaultSelector), false)
        actionBar.createMenu().addItem(2, R.drawable.filled_crown_on)
        actionBar.setActionBarMenuOnItemClick(object : ActionBar.ActionBarMenuOnItemClick() {
            override fun onItemClick(id: Int) {
                if (id == 2) {
                    presentFragment(DeshaGramVipActivity())
                }
            }
        })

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
        root.background = DeshaGramPalette.background()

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
        messagesColumn.setPadding(dp(14), dp(10), dp(14), dp(12))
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

            > جرّب: «أرسل إلى @username: مرحبًا» أو «هات ملفًا من قناة كذا وحلّله» أو أرفق ملفًا بالزر **+**.
            """.trimIndent(),
            "مرحبًا! أنا DeshaGram AI."
        )
        return root
    }

    private fun buildComposer(context: Context, column: LinearLayout) {
        val composerWrap = LinearLayout(context)
        composerWrap.orientation = LinearLayout.VERTICAL
        composerWrap.setPadding(dp(12), dp(2), dp(12), dp(8) + AndroidUtilities.navigationBarHeight)
        column.addView(composerWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val chipsScroll = HorizontalScrollView(context)
        chipsScroll.isHorizontalScrollBarEnabled = false
        chipsScroll.clipToPadding = false
        val chips = LinearLayout(context)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.setPadding(dp(2), 0, dp(2), 0)
        chipsScroll.addView(chips, FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        composerWrap.addView(chipsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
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
        addQuickChip(context, chips, "👑 VIP") {
            presentFragment(DeshaGramVipActivity())
        }

        val composer = LinearLayout(context)
        composer.orientation = LinearLayout.VERTICAL
        composer.setPadding(dp(14), dp(10), dp(10), dp(8))
        composer.background = DeshaGramPalette.rounded(DeshaGramPalette.surface, 24, 1, DeshaGramPalette.border)
        composer.elevation = dp(5).toFloat()
        composerWrap.addView(composer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        attachChipWrap = LinearLayout(context)
        attachChipWrap.orientation = LinearLayout.HORIZONTAL
        attachChipWrap.visibility = View.GONE
        attachChipWrap.setPadding(0, 0, 0, dp(6))
        attachChip = TextView(context)
        attachChip.textSize = 12f
        attachChip.setTextColor(DeshaGramPalette.textPrimary)
        attachChip.setPadding(dp(12), dp(6), dp(12), dp(6))
        attachChip.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 14, 1, DeshaGramPalette.border)
        attachChip.setOnClickListener { clearAttachment() }
        attachChipWrap.addView(attachChip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        composer.addView(attachChipWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        input = EditText(context)
        input.textSize = 16f
        input.setTextColor(DeshaGramPalette.textPrimary)
        input.setHintTextColor(DeshaGramPalette.textSecondary)
        input.hint = "رسالة…"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.maxLines = 6
        input.minLines = 1
        input.minHeight = dp(44)
        input.background = null
        input.setPadding(dp(2), dp(8), dp(2), dp(6))
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrent()
                true
            } else {
                false
            }
        }
        composer.addView(input, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val actions = LinearLayout(context)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.gravity = Gravity.CENTER_VERTICAL
        composer.addView(actions, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(2)
        })

        attachButton = ImageView(context)
        attachButton.setImageResource(R.drawable.mini_attach)
        attachButton.setColorFilter(PorterDuffColorFilter(DeshaGramPalette.textPrimary, PorterDuff.Mode.SRC_IN))
        attachButton.setPadding(dp(9), dp(9), dp(9), dp(9))
        attachButton.contentDescription = "إرفاق ملف"
        attachButton.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 20, 1, DeshaGramPalette.border)
        attachButton.setOnClickListener { pickAttachment() }
        actions.addView(attachButton, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL))

        val spacer = View(context)
        actions.addView(spacer, LayoutHelper.createLinear(0, 1, 1f))

        searchPill = TextView(context)
        searchPill.textSize = 12.5f
        searchPill.setPadding(dp(13), dp(8), dp(13), dp(8))
        styleSearchPill()
        searchPill.setOnClickListener {
            webSearchOn = !webSearchOn
            styleSearchPill()
        }
        actions.addView(searchPill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply {
            rightMargin = dp(8)
        })

        sendButton = ImageView(context)
        sendButton.setImageResource(R.drawable.ic_send)
        sendButton.setColorFilter(PorterDuffColorFilter(0xFFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN))
        sendButton.setPadding(dp(11), dp(11), dp(11), dp(11))
        sendButton.contentDescription = "إرسال"
        sendButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(DeshaGramPalette.accent)
        }
        sendButton.setOnClickListener { sendCurrent() }
        actions.addView(sendButton, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL))
    }

    private fun styleSearchPill() {
        searchPill.text = "🌐 بحث"
        if (webSearchOn) {
            searchPill.setTextColor(DeshaGramPalette.accent)
            searchPill.setTypeface(AndroidUtilities.bold())
            searchPill.background = DeshaGramPalette.rounded(0x224D6BFE, 18, 1, DeshaGramPalette.accent)
        } else {
            searchPill.setTextColor(DeshaGramPalette.textSecondary)
            searchPill.setTypeface(android.graphics.Typeface.DEFAULT)
            searchPill.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 18, 1, DeshaGramPalette.border)
        }
    }

    private fun addQuickChip(context: Context, parent: LinearLayout, label: String, onClick: () -> Unit) {
        val chip = TextView(context)
        chip.text = label
        chip.textSize = 12.5f
        chip.setTextColor(DeshaGramPalette.textSecondary)
        chip.setPadding(dp(14), dp(8), dp(14), dp(8))
        chip.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 18, 1, DeshaGramPalette.border)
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

    private fun assistantStyle(): DeshaGramMarkdown.Style {
        return DeshaGramMarkdown.Style(
            textColor = DeshaGramPalette.textPrimary,
            accentColor = DeshaGramPalette.accent,
            metaColor = DeshaGramPalette.textSecondary,
            codeBackground = DeshaGramPalette.codeBackground,
            codeBorder = DeshaGramPalette.border,
            codeText = DeshaGramPalette.codeText,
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
            DeshaGramPalette.accent,
            DeshaGramPalette.violet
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
        pill.setTextColor(DeshaGramPalette.textSecondary)
        pill.gravity = Gravity.CENTER
        pill.setPadding(dp(14), dp(5), dp(14), dp(5))
        pill.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 12, 1, DeshaGramPalette.border)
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
        removeLiveBubble()
        val wrap = LinearLayout(context)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(dp(15), dp(10), dp(15), dp(10))
        wrap.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceUser, 18, 1, DeshaGramPalette.border)
        wrap.setOnLongClickListener {
            AndroidUtilities.addToClipboard(raw)
            DeshaGramPalette.showToast(context, "تم نسخ الرسالة")
            true
        }

        val body = TextView(context)
        body.textSize = 15.5f
        body.maxWidth = (AndroidUtilities.displaySize.x * 0.76f).toInt()
        body.setTextColor(DeshaGramPalette.textPrimary)
        body.setLineSpacing(dp(4).toFloat(), 1f)
        body.text = DeshaGramMarkdown.inline(markdown, assistantStyle().copy(
            textColor = DeshaGramPalette.textPrimary,
            accentColor = DeshaGramPalette.accent,
            codeBackground = DeshaGramPalette.surfaceUser,
            codeText = DeshaGramPalette.textPrimary
        ))
        wrap.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.END
        params.topMargin = dp(4)
        params.leftMargin = dp(40)
        messagesColumn.addView(wrap, params)
        scrollToBottom()
    }

    private fun addAssistantMessage(markdown: String, raw: String) {
        hideTypingIndicator()
        removeLiveBubble()
        val context = context ?: return
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP

        row.addView(assistantAvatar(context), LinearLayout.LayoutParams(dp(26), dp(26)).apply {
            rightMargin = dp(10)
            topMargin = dp(2)
        })

        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        DeshaGramMarkdown.render(content, markdown, assistantStyle())
        row.addView(content, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        row.setOnLongClickListener {
            AndroidUtilities.addToClipboard(raw)
            DeshaGramPalette.showToast(context, "تم نسخ الرد")
            true
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(8)
        params.bottomMargin = dp(2)
        appendMessage(row, params)
    }

    private fun addErrorBubble(text: String) {
        hideTypingIndicator()
        removeLiveBubble()
        val context = context ?: return
        val view = TextView(context)
        view.text = text
        view.textSize = 12.5f
        view.setTextColor(DeshaGramPalette.danger)
        view.gravity = Gravity.CENTER
        view.setPadding(dp(14), dp(8), dp(14), dp(8))
        view.background = DeshaGramPalette.rounded(
            if (DeshaGramPalette.isDark) 0x33FF5252 else 0x1FD14343,
            14,
            1,
            if (DeshaGramPalette.isDark) 0x55FF5252 else 0x33D14343
        )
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
        card.setTextColor(DeshaGramPalette.textSecondary)
        card.gravity = Gravity.CENTER
        card.setPadding(dp(14), dp(7), dp(14), dp(7))
        card.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 14, 1, DeshaGramPalette.border)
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
        card.setTextColor(DeshaGramPalette.accent)
        scrollToBottom()
    }

    private fun showTypingIndicator() {
        val context = context ?: return
        hideTypingIndicator()
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP

        row.addView(assistantAvatar(context), LinearLayout.LayoutParams(dp(26), dp(26)).apply {
            rightMargin = dp(10)
            topMargin = dp(2)
        })

        val dotsWrap = LinearLayout(context)
        dotsWrap.orientation = LinearLayout.HORIZONTAL
        dotsWrap.gravity = Gravity.CENTER_VERTICAL
        dotsWrap.setPadding(dp(14), dp(11), dp(14), dp(11))
        dotsWrap.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 18, 1, DeshaGramPalette.border)
        val dots = arrayOfNulls<TextView>(3)
        for (i in 0..2) {
            val dot = TextView(context)
            dot.text = "●"
            dot.textSize = 9f
            dot.setTextColor(DeshaGramPalette.accent)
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

    private fun ensureLiveBubble() {
        if (liveRow != null) return
        val context = context ?: return
        hideTypingIndicator()
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.TOP
        row.addView(assistantAvatar(context), LinearLayout.LayoutParams(dp(26), dp(26)).apply {
            rightMargin = dp(10)
            topMargin = dp(2)
        })
        val text = TextView(context)
        text.textSize = 15.5f
        text.setTextColor(DeshaGramPalette.textPrimary)
        text.setLineSpacing(dp(4).toFloat(), 1f)
        text.maxWidth = (AndroidUtilities.displaySize.x * 0.84f).toInt()
        row.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(8)
        messagesColumn.addView(row, params)
        liveRow = row
        liveText = text
        scrollToBottom()
    }

    private fun updateLiveBubble(full: String) {
        ensureLiveBubble()
        val view = liveText ?: return
        val preview = livePreview(full)
        val builder = SpannableStringBuilder(DeshaGramMarkdown.inline(preview, assistantStyle()))
        val start = builder.length
        builder.append("  ▍")
        builder.setSpan(ForegroundColorSpan(DeshaGramPalette.accent), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        view.text = builder
        scrollToBottom()
    }

    private fun livePreview(text: String): String {
        val tool = text.indexOf("TOOL:", ignoreCase = true)
        var preview = if (tool >= 0) text.substring(0, tool) else text
        val finalIndex = preview.lastIndexOf("FINAL:", ignoreCase = true)
        if (finalIndex >= 0) preview = preview.substring(finalIndex + 6)
        preview = preview.replace(Regex("(?im)^\\s*FINAL:\\s*"), "").trimStart()
        return preview
    }

    private fun removeLiveBubble() {
        liveRow?.let { messagesColumn.removeView(it) }
        liveRow = null
        liveText = null
    }

    private fun streamUpdate(full: String) {
        ui {
            val now = SystemClock.uptimeMillis()
            if (now - lastLiveUpdate < 55) return@ui
            lastLiveUpdate = now
            updateLiveBubble(full)
        }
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
            if (webSearchOn) append("[استخدم أداة search_web للبحث في الويب قبل الإجابة]\n")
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
            DeshaGramPalette.showToast(context ?: return, "تعذر فتح مدير الملفات")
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
                    ui { DeshaGramPalette.showToast(context ?: return@ui, "تعذر قراءة الملف أو أنه أكبر من 25 ميجابايت") }
                    return@Thread
                }
                ui {
                    pendingAttachment = target
                    attachChip.text = "📎 $name  ✕"
                    attachChipWrap.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                FileLog.e(e)
                ui { DeshaGramPalette.showToast(context ?: return@ui, "تعذر فتح الملف") }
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
                        ui { removeLiveBubble() }
                        reply = callModelStream(candidate) { full -> streamUpdate(full) }
                        if (reply == null) reply = callModel(candidate)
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
                        ui {
                            removeLiveBubble()
                            addAssistantMessage(finalText, finalText)
                        }
                        break
                    }
                    ui { removeLiveBubble() }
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
            removeLiveBubble()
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

    private fun requestBuilder(service: Service, stream: Boolean): Request? {
        val base = service.url?.trimEnd('/') ?: return null
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val body = JSONObject()
            .put("model", service.model)
            .put("messages", buildMessages())
            .put("stream", stream)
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
        return builder.build()
    }

    private fun callModelStream(service: Service, onDelta: (String) -> Unit): String? {
        try {
            val request = requestBuilder(service, true) ?: return null
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    FileLog.e("Agent stream HTTP ${response.code}")
                    return null
                }
                val source = response.body?.source() ?: return null
                val full = StringBuilder()
                while (true) {
                    val line = source.readUtf8Line() ?: break
                    if (line.isEmpty() || !line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    val json = try {
                        JSONObject(payload)
                    } catch (e: Exception) {
                        continue
                    }
                    val delta = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
                    val piece = delta.optString("content")
                    if (piece.isNotEmpty()) {
                        full.append(piece)
                        onDelta(full.toString())
                    }
                }
                return full.toString().ifEmpty { null }
            }
        } catch (e: Exception) {
            FileLog.e(e)
            return null
        }
    }

    private fun callModel(service: Service): String? {
        try {
            val request = requestBuilder(service, false) ?: return null
            http.newCall(request).execute().use { response ->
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
        val index = text.lastIndexOf("FINAL:", ignoreCase = true)
        val body = if (index >= 0) text.substring(index + 6) else text
        return body.replace(Regex("(?im)^\\s*FINAL:\\s*"), "").trim()
    }

    private fun scrollToBottom() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}