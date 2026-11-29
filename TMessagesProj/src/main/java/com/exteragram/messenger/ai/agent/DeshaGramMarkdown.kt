/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import java.io.File
import java.util.Locale

object DeshaGramMarkdown {

    data class Style(
        val textColor: Int,
        val accentColor: Int,
        val metaColor: Int,
        val codeBackground: Int,
        val codeBorder: Int,
        val codeText: Int,
        val maxWidth: Int
    )

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    fun render(container: LinearLayout, markdown: String, style: Style) {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val paragraph = StringBuilder()
        var index = 0

        fun flushParagraph() {
            val text = paragraph.toString().trim()
            paragraph.setLength(0)
            if (text.isNotEmpty()) addParagraph(container, text, style)
        }

        while (index < lines.size) {
            val rawLine = lines[index]
            val line = rawLine.trimEnd()
            val trimmed = line.trim()

            if (trimmed.startsWith("```")) {
                flushParagraph()
                val language = trimmed.removePrefix("```").trim()
                val code = StringBuilder()
                index++
                while (index < lines.size && !lines[index].trim().startsWith("```")) {
                    code.append(lines[index]).append('\n')
                    index++
                }
                index++
                addCodeCard(container, language, code.toString().trimEnd('\n'), style)
                continue
            }

            when {
                trimmed.isEmpty() -> {
                    flushParagraph()
                    index++
                }
                trimmed.matches(Regex("^([-*_])\\1{2,}$")) -> {
                    flushParagraph()
                    addDivider(container, style)
                    index++
                }
                trimmed.startsWith("#") -> {
                    flushParagraph()
                    val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 4)
                    addHeading(container, inline(trimmed.trimStart('#').trim(), style), level, style)
                    index++
                }
                isBullet(trimmed) -> {
                    flushParagraph()
                    addBullet(container, inline(trimmed.substring(1).trim(), style), style)
                    index++
                }
                isNumbered(trimmed) -> {
                    flushParagraph()
                    val marker = trimmed.substringBefore('.').trim()
                    val body = trimmed.substringAfter('.', "").trim()
                    addNumbered(container, marker, inline(body, style), style)
                    index++
                }
                trimmed.startsWith(">") -> {
                    flushParagraph()
                    addQuote(container, inline(trimmed.trimStart('>').trim(), style), style)
                    index++
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line.trim())
                    index++
                }
            }
        }
        flushParagraph()
    }

    private fun isBullet(line: String): Boolean =
        (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ")) && line.length > 2

    private fun isNumbered(line: String): Boolean {
        val dot = line.indexOf('.')
        if (dot <= 0 || dot > 3) return false
        return line.substring(0, dot).all { it.isDigit() } && line.length > dot + 1 && line[dot + 1] == ' '
    }

    fun inline(text: String, style: Style): CharSequence {
        val builder = SpannableStringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i) {
                    val start = builder.length
                    builder.append(text, i + 1, end)
                    builder.setSpan(TypefaceSpan("monospace"), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    builder.setSpan(ForegroundColorSpan(style.accentColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                    continue
                }
            }
            if (ch == '*' || ch == '_') {
                val marker = if (i + 1 < text.length && text[i + 1] == ch) "$ch$ch" else ch.toString()
                val end = text.indexOf(marker, i + marker.length)
                if (end > i + marker.length) {
                    val start = builder.length
                    builder.append(text, i + marker.length, end)
                    val typeface = if (marker.length == 2) Typeface.BOLD else Typeface.ITALIC
                    builder.setSpan(StyleSpan(typeface), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + marker.length
                    continue
                }
                i += marker.length
                continue
            }
            if (ch == '[') {
                val close = text.indexOf("](", i + 1)
                val end = if (close > 0) text.indexOf(')', close + 2) else -1
                if (close > 0 && end > 0) {
                    val label = text.substring(i + 1, close)
                    val url = text.substring(close + 2, end)
                    val start = builder.length
                    builder.append(label)
                    builder.setSpan(URLSpan(url), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    builder.setSpan(ForegroundColorSpan(style.accentColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                    continue
                }
            }
            builder.append(ch)
            i++
        }
        return builder
    }

    private fun createText(container: LinearLayout, size: Float, color: Int): TextView {
        return TextView(container.context).apply {
            textSize = size
            setTextColor(color)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextIsSelectable(true)
            maxWidth = dp(styleMaxWidthDp)
            movementMethod = LinkMovementMethod.getInstance()
            highlightColor = 0x336366F1
        }
    }

    private var styleMaxWidthDp: Int = 280

    private fun applyMaxWidth(style: Style) {
        styleMaxWidthDp = (style.maxWidth / AndroidUtilities.density).toInt().coerceAtLeast(200)
    }

    private fun addParagraph(container: LinearLayout, text: String, style: Style) {
        applyMaxWidth(style)
        val view = createText(container, 15.5f, style.textColor)
        view.text = inline(text, style)
        container.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(2) })
    }

    private fun addHeading(container: LinearLayout, text: CharSequence, level: Int, style: Style) {
        applyMaxWidth(style)
        val size = when (level) {
            1 -> 21f
            2 -> 18.5f
            3 -> 16.5f
            else -> 15.5f
        }
        val view = createText(container, size, style.textColor)
        view.setTypeface(AndroidUtilities.bold())
        view.text = text
        container.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(if (level == 1) 10 else 8) })
    }

    private fun addBullet(container: LinearLayout, text: CharSequence, style: Style) {
        applyMaxWidth(style)
        val row = LinearLayout(container.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val dot = TextView(container.context).apply {
            this.text = "•"
            textSize = 15f
            setTextColor(style.accentColor)
            setTypeface(AndroidUtilities.bold())
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(16), LinearLayout.LayoutParams.WRAP_CONTENT))
        val body = createText(container, 15.5f, style.textColor)
        body.text = text
        row.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))
        container.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })
    }

    private fun addNumbered(container: LinearLayout, marker: String, text: CharSequence, style: Style) {
        applyMaxWidth(style)
        val row = LinearLayout(container.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val number = TextView(container.context).apply {
            this.text = "$marker."
            textSize = 14f
            setTextColor(style.accentColor)
            setTypeface(AndroidUtilities.bold())
            minWidth = dp(22)
        }
        row.addView(number, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = dp(4) })
        val body = createText(container, 15.5f, style.textColor)
        body.text = text
        row.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))
        container.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })
    }

    private fun addQuote(container: LinearLayout, text: CharSequence, style: Style) {
        applyMaxWidth(style)
        val row = LinearLayout(container.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(0, dp(2), 0, dp(2))
        }
        val bar = View(container.context).apply {
            setBackgroundColor(style.accentColor)
        }
        row.addView(bar, LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT))
        val body = createText(container, 15f, style.metaColor)
        body.setPadding(dp(10), 0, 0, 0)
        body.text = text
        row.addView(body, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))
        container.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })
    }

    private fun addDivider(container: LinearLayout, style: Style) {
        val line = View(container.context).apply { setBackgroundColor(style.codeBorder) }
        container.addView(line, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ).apply {
            topMargin = dp(9)
            bottomMargin = dp(3)
        })
    }

    private fun addCodeCard(container: LinearLayout, language: String, code: String, style: Style) {
        if (code.isEmpty()) return
        val context = container.context
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(style.codeBackground)
                setStroke(dp(1), style.codeBorder)
            }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(7), dp(8), dp(7))
        }
        val tag = TextView(context).apply {
            text = language.ifEmpty { "code" }.lowercase(Locale.US)
            textSize = 11f
            setTextColor(style.accentColor)
            typeface = Typeface.create("monospace", Typeface.BOLD)
            letterSpacing = 0.08f
        }
        header.addView(tag, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))

        header.addView(actionButton(context, "نسخ", style) {
            AndroidUtilities.addToClipboard(code)
            Toast.makeText(context, "تم نسخ الكود", Toast.LENGTH_SHORT).show()
        })
        header.addView(actionButton(context, "تنزيل", style) {
            saveCode(context, language, code)
        })
        card.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val separator = View(context).apply { setBackgroundColor(style.codeBorder) }
        card.addView(separator, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ))

        val codeView = TextView(context).apply {
            text = code
            textSize = 12.5f
            setTextColor(style.codeText)
            typeface = Typeface.create("monospace", Typeface.NORMAL)
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextIsSelectable(true)
            setPadding(dp(13), dp(9), dp(13), dp(11))
        }
        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
        }
        hScroll.addView(codeView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        card.addView(hScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        container.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(7)
            bottomMargin = dp(5)
        })
    }

    private fun actionButton(
        context: android.content.Context,
        label: String,
        style: Style,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            textSize = 12f
            setTextColor(style.accentColor)
            setTypeface(AndroidUtilities.bold())
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { onClick() }
        }
    }

    private fun saveCode(context: android.content.Context, language: String, code: String) {
        try {
            val extension = when (language.lowercase(Locale.US)) {
                "kotlin", "kt" -> "kt"
                "java" -> "java"
                "python", "py" -> "py"
                "javascript", "js" -> "js"
                "typescript", "ts" -> "ts"
                "json" -> "json"
                "xml", "html" -> "xml"
                "css" -> "css"
                "sql" -> "sql"
                "bash", "sh", "shell" -> "sh"
                "php" -> "php"
                "c", "cpp", "c++" -> "c"
                "swift" -> "swift"
                else -> "txt"
            }
            val base = context.getExternalFilesDir(null) ?: File(AndroidUtilities.getCacheDir().absolutePath)
            val dir = File(base, "DeshaGram")
            dir.mkdirs()
            val file = File(dir, "code_${System.currentTimeMillis()}.$extension")
            file.writeText(code)
            Toast.makeText(context, "تم الحفظ في ${file.absolutePath}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            FileLog.e(e)
            Toast.makeText(context, "تعذر حفظ الملف", Toast.LENGTH_SHORT).show()
        }
    }
}