/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.ui.activities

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
import com.exteragram.messenger.ai.AiController
import com.exteragram.messenger.ai.ensureDeshaGramServices
import com.exteragram.messenger.ai.saveDeshaGramToken
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.LayoutHelper
import java.net.HttpURLConnection
import java.net.URL

class DeshaGramAgentLoginActivity : BaseFragment() {

    companion object {
        private const val LOGIN_URL = "https://deepseek-pow.contact-3mh.workers.dev/api/login"
        private val GOLD = 0xFFD4AF37.toInt()
        private val GOLD_SOFT = 0x33D4AF37
        private val BG_TOP = 0xFF070910.toInt()
        private val BG_BOTTOM = 0xFF10131C.toInt()
        private val CARD = 0xFF12151D.toInt()
        private val INPUT = 0xFF1A1E28.toInt()
        private val TEXT = 0xFFF2EFE6.toInt()
        private val TEXT_DIM = 0xFF9AA0AC.toInt()
        private val ERROR = 0xFFFF6B5E.toInt()
        private val OK = 0xFF5ED67A.toInt()
    }

    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var statusView: TextView
    private lateinit var loginButton: TextView

    override fun createView(context: Context): View {
        ensureDeshaGramServices()
        AiController.getInstance().loadServices()

        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(false)
        actionBar.setTitle("DeshaGram Agent")

        val root = FrameLayout(context)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(BG_TOP, BG_BOTTOM)
        )

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.setPadding(dp(24), dp(32), dp(24), dp(36))
        scroll.addView(column, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))

        // Brand emblem
        val emblem = TextView(context)
        emblem.text = "D"
        emblem.setTextColor(GOLD)
        emblem.textSize = 38f
        emblem.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        emblem.gravity = Gravity.CENTER
        emblem.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF0B0D13.toInt())
            setStroke(dp(1.5f), GOLD)
        }
        column.addView(emblem, LayoutHelper.createLinear(92, 92, Gravity.CENTER_HORIZONTAL))

        val title = TextView(context)
        title.text = "DeshaGram Agent"
        title.setTextColor(TEXT)
        title.textSize = 27f
        title.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        title.letterSpacing = 0.06f
        title.gravity = Gravity.CENTER
        column.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(18)
        })

        val subtitle = TextView(context)
        subtitle.text = "مساعدك الذكي للتحكم الكامل في حسابك — بحث، إرسال، رد، توجيه ونشر.\nسجّل الدخول بحساب DeepSeek لتفعيل الوكيل."
        subtitle.setTextColor(TEXT_DIM)
        subtitle.textSize = 14f
        subtitle.gravity = Gravity.CENTER
        subtitle.setLineSpacing(dp(4).toFloat(), 1f)
        column.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(10)
        })

        // Card
        val card = LinearLayout(context)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(20), dp(22), dp(20), dp(22))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(CARD)
            setStroke(dp(1f), GOLD_SOFT)
        }
        column.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(26)
        })

        card.addView(fieldLabel(context, "البريد الإلكتروني (DeepSeek)"))

        emailInput = EditText(context)
        styleInput(emailInput)
        emailInput.hint = "you@example.com"
        emailInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        emailInput.imeOptions = EditorInfo.IME_ACTION_NEXT
        card.addView(emailInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52).apply {
            topMargin = dp(8)
        })

        card.addView(fieldLabel(context, "كلمة المرور"), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        passwordInput = EditText(context)
        styleInput(passwordInput)
        passwordInput.hint = "••••••••"
        passwordInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        passwordInput.imeOptions = EditorInfo.IME_ACTION_DONE
        passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                performLogin()
                true
            } else false
        }
        card.addView(passwordInput, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52).apply {
            topMargin = dp(8)
        })

        loginButton = TextView(context)
        loginButton.text = "تسجيل الدخول"
        loginButton.setTextColor(0xFF11131A.toInt())
        loginButton.textSize = 16f
        loginButton.typeface = Typeface.DEFAULT_BOLD
        loginButton.gravity = Gravity.CENTER
        loginButton.background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(GOLD)
        }
        loginButton.setOnClickListener { performLogin() }
        card.addView(loginButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52).apply {
            topMargin = dp(22)
        })

        val dividerRow = LinearLayout(context)
        dividerRow.orientation = LinearLayout.HORIZONTAL
        dividerRow.gravity = Gravity.CENTER_VERTICAL
        dividerRow.addView(dividerLine(context), LayoutHelper.createLinear(0, 1, 1f))
        val orLabel = TextView(context)
        orLabel.text = " أو "
        orLabel.setTextColor(TEXT_DIM)
        orLabel.textSize = 12f
        dividerRow.addView(orLabel, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT).apply {
            leftMargin = dp(10)
            rightMargin = dp(10)
        })
        dividerRow.addView(dividerLine(context), LayoutHelper.createLinear(0, 1, 1f))
        card.addView(dividerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(18)
        })

        val manual = TextView(context)
        manual.text = "استخدام توكن DeepSeek يدويًا"
        manual.setTextColor(GOLD)
        manual.textSize = 14f
        manual.gravity = Gravity.CENTER
        manual.setPadding(0, dp(10), 0, dp(4))
        manual.setOnClickListener { showTokenDialog() }
        card.addView(manual, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        statusView = TextView(context)
        statusView.setTextColor(TEXT_DIM)
        statusView.textSize = 13f
        statusView.gravity = Gravity.CENTER
        statusView.setLineSpacing(dp(3).toFloat(), 1f)
        column.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(18)
        })

        val footer = TextView(context)
        footer.text = "اتصال آمن عبر deepseek-pow.contact-3mh.workers.dev\nالنماذج المجانية تعمل بدون تسجيل مسبقًا"
        footer.setTextColor(0x66FFFFFF)
        footer.textSize = 11f
        footer.gravity = Gravity.CENTER
        footer.setLineSpacing(dp(3).toFloat(), 1f)
        column.addView(footer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(22)
        })

        return root
    }

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    private fun dp(value: Float): Int = AndroidUtilities.dp(value)

    private fun fieldLabel(context: Context, text: String): TextView {
        val label = TextView(context)
        label.text = text
        label.setTextColor(TEXT_DIM)
        label.textSize = 12f
        return label
    }

    private fun styleInput(input: EditText) {
        input.setTextColor(TEXT)
        input.setHintTextColor(0xFF5E6470.toInt())
        input.textSize = 15f
        input.setPadding(dp(16), 0, dp(16), 0)
        input.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(INPUT)
            setStroke(dp(1f), 0x22FFFFFF)
        }
    }

    private fun dividerLine(context: Context): View {
        val line = View(context)
        line.setBackgroundColor(0x22FFFFFF)
        return line
    }

    private fun setStatus(text: String, isError: Boolean) {
        statusView.text = text
        statusView.setTextColor(if (isError) ERROR else OK)
    }

    private fun performLogin() {
        val email = emailInput.text.toString().trim()
        val password = passwordInput.text.toString()
        if (TextUtils.isEmpty(email) || TextUtils.isEmpty(password)) {
            setStatus("أدخل البريد الإلكتروني وكلمة المرور أولًا.", true)
            return
        }
        loginButton.isEnabled = false
        loginButton.text = "جارٍ تسجيل الدخول…"
        setStatus("يتم التحقق من حساب DeepSeek…", false)

        Thread {
            var token: String? = null
            var error: String? = null
            try {
                val connection = URL(LOGIN_URL).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 30000
                connection.readTimeout = 45000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "DeshaGram/13.2.2")

                val payload = JSONObject()
                    .put("email", email)
                    .put("password", password)
                    .toString()
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val json = try {
                    JSONObject(body)
                } catch (e: Exception) {
                    null
                }

                if (code in 200..299) {
                    token = findToken(json)
                    if (token == null) {
                        error = "تم قبول الطلب لكن لم يصل توكن. جرّب إدخال التوكن يدويًا."
                    }
                } else {
                    val serverError = json?.optString("error", "").orEmpty()
                    error = when {
                        serverError.contains("PASSWORD_OR_USER_NAME", true) -> "البريد أو كلمة المرور غير صحيحة."
                        serverError.isNotEmpty() -> "رفض الخادم: $serverError"
                        else -> "فشل تسجيل الدخول (HTTP $code)."
                    }
                }
            } catch (e: Exception) {
                FileLog.e(e)
                error = "تعذر الاتصال بالخادم: ${e.message}"
            }

            AndroidUtilities.runOnUIThread {
                loginButton.isEnabled = true
                loginButton.text = "تسجيل الدخول"
                val result = token
                if (result != null) {
                    applyToken(result)
                } else {
                    setStatus(error ?: "خطأ غير معروف.", true)
                }
            }
        }.start()
    }

    private fun applyToken(token: String) {
        saveDeshaGramToken(token)
        setStatus("تم ربط DeshaGram Agent بنجاح ✓", false)
        BulletinFactory.of(this).createSuccessBulletin("تم تفعيل DeshaGram Agent").show()
    }

    private fun findToken(json: JSONObject?): String? {
        if (json == null) return null
        val keys = arrayOf("token", "access_token", "accessToken", "deepseek_token", "user_token")

        fun dig(obj: JSONObject, depth: Int): String? {
            for (key in keys) {
                val value = obj.optString(key, "")
                if (value.length > 8) return value
            }
            if (depth >= 5) return null
            for (key in obj.keys()) {
                val nested = obj.opt(key)
                if (nested is JSONObject) {
                    dig(nested, depth + 1)?.let { return it }
                }
            }
            return null
        }

        return dig(json, 0)
    }

    private fun showTokenDialog() {
        val context = parentActivity ?: return
        val edit = EditText(context)
        edit.hint = "Bearer token / DeepSeek token"
        edit.setTextColor(TEXT)
        edit.textSize = 15f
        edit.setSingleLine(false)
        edit.setPadding(dp(14), dp(10), dp(14), dp(10))
        edit.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(INPUT)
        }

        val builder = AlertDialog.Builder(context)
        builder.setTitle("توكن DeepSeek")
        builder.setMessage("ألصق التوكن الخاص بحسابك. يمكن الحصول عليه عبر /api/login أو من متصفح DeepSeek.")
        builder.setView(edit)
        builder.setPositiveButton("حفظ") { _, _ ->
            val token = edit.text.toString().trim()
            if (token.isNotEmpty()) {
                applyToken(token)
            } else {
                setStatus("التوكن فارغ.", true)
            }
        }
        builder.setNegativeButton("إلغاء", null)
        builder.show()
    }
}