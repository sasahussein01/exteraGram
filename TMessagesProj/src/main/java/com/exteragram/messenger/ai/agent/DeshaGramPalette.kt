/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.Theme

object DeshaGramPalette {

    val isDark: Boolean
        get() = Theme.isCurrentThemeDark()

    val accent: Int
        get() = if (isDark) 0xFF7C8CFF.toInt() else 0xFF4D6BFE.toInt()

    val accentDeep: Int
        get() = if (isDark) 0xFF5A6BEA.toInt() else 0xFF3A50E0.toInt()

    val violet: Int
        get() = 0xFF8B5CF6.toInt()

    val backgroundTop: Int
        get() = if (isDark) 0xFF0A0B10.toInt() else 0xFFFFFFFF.toInt()

    val backgroundBottom: Int
        get() = if (isDark) 0xFF0F1117.toInt() else 0xFFF4F6FA.toInt()

    val surface: Int
        get() = if (isDark) 0xFF16181E.toInt() else 0xFFFFFFFF.toInt()

    val surfaceHigh: Int
        get() = if (isDark) 0xFF1E2129.toInt() else 0xFFF1F3F8.toInt()

    val surfaceUser: Int
        get() = if (isDark) 0xFF23262F.toInt() else 0xFFECF0F7.toInt()

    val border: Int
        get() = if (isDark) 0xFF272B34.toInt() else 0xFFE3E7EF.toInt()

    val textPrimary: Int
        get() = if (isDark) 0xFFECEDF2.toInt() else 0xFF15171D.toInt()

    val textSecondary: Int
        get() = if (isDark) 0xFF9AA0AE.toInt() else 0xFF6B7280.toInt()

    val codeBackground: Int
        get() = if (isDark) 0xFF111318.toInt() else 0xFFF3F5F9.toInt()

    val codeText: Int
        get() = if (isDark) 0xFFE3E6ED.toInt() else 0xFF1F2430.toInt()

    val danger: Int
        get() = if (isDark) 0xFFFF8A80.toInt() else 0xFFD14343.toInt()

    fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())

    fun background(): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(backgroundTop, backgroundBottom))

    fun rounded(color: Int, radius: Int, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(color)
            if (stroke > 0) setStroke(dp(stroke), strokeColor)
        }
    }

    fun showDialog(context: Context, title: String, message: String) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(14))
            background = rounded(surface, 22, 1, border)
        }
        val titleView = TextView(context).apply {
            text = title
            textSize = 17f
            setTextColor(textPrimary)
            setTypeface(AndroidUtilities.bold())
        }
        card.addView(titleView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        val messageView = TextView(context).apply {
            this.text = message
            textSize = 14f
            setTextColor(textSecondary)
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        card.addView(messageView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        val dialog = AlertDialog.Builder(context).setView(card).create()
        val ok = TextView(context).apply {
            text = "حسنًا"
            textSize = 14f
            setTextColor(accent)
            setTypeface(AndroidUtilities.bold())
            setPadding(dp(14), dp(10), dp(14), dp(6))
            gravity = Gravity.END
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(ok, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) })
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setLayout(
                (AndroidUtilities.displaySize.x * 0.88f).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    fun showToast(context: Context, text: String) {
        val view = TextView(context).apply {
            this.text = text
            textSize = 13f
            setTextColor(textPrimary)
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = rounded(surfaceHigh, 18, 1, border)
            elevation = dp(6).toFloat()
        }
        val toast = Toast(context)
        toast.duration = Toast.LENGTH_SHORT
        toast.view = view
        toast.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(120))
        toast.show()
    }

    fun divider(context: Context, paddingV: Int = 8): View {
        val line = View(context)
        line.setBackgroundColor(border)
        return line
    }
}