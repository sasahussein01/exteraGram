/*
 This is the source code of DeshaGram.

 Copyright @DeshaGram, 2026
*/

package com.exteragram.messenger.ai.agent

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper

class DeshaGramVipActivity : BaseFragment() {

    private data class Feature(val icon: String, val title: String, val description: String, val details: String)

    private val features = listOf(
        Feature("⚡", "ردود فورية", "نماذج أسرع واستجابة لحظية داخل المحادثة.", "مع عضوية VIP تُوجَّه طلباتك إلى أسرع الخدمات المتاحة مع أولوية في المعالجة، وتظهر الإجابة أثناء كتابتها لحظة بلحظة."),
        Feature("🧠", "نماذج متقدمة", "فهم أعمق وتحليل أدق للأوامر والملفات.", "يتم تفعيل نماذج متقدمة ذات سياق أكبر، تتعامل مع الأوامر الطويلة والمركبة وتحافظ على سياق المحادثة لفترة أطول."),
        Feature("📄", "تحليل الملفات", "ارفع مستندات كبيرة ودع الذكاء يقرأها ويحللها.", "يدعم VIP قراءة ملفات نصية وdocx وجداول xlsx وأرشيفات، مع حد أكبر لحجم الملف وطول النص المُحلَّل."),
        Feature("🖼️", "أولوية الوسائط", "جلب الصور والملفات من القنوات بشكل أسرع.", "تنزيل الوسائط يتم بأولوية أعلى، مع محاولات إعادة تلقائية عند تعثر الشبكة."),
        Feature("🎨", "ثيمات حصرية", "DeshaGram Black وMidnight ومظهر أنيق مخصص.", "ثيمان مبنيان داخل التطبيق بخلفيات سوداء عميقة وألوان هادئة: DeshaGram Black وDeshaGram Midnight، إضافة إلى تنسيق محادثة AI احترافي."),
        Feature("🛡️", "خصوصية أولًا", "بياناتك تبقى على جهازك ولا تُشارَك.", "المحادثات والملفات تُعالَج على جهازك أو تُرسَل فقط إلى مزوّد الذكاء الذي تختاره، دون أي تخزين خارجي من التطبيق."),
        Feature("⭐", "دعم مباشر", "أولوية في الرد من فريق ديشا.", "تحصل على قناة دعم مباشرة مع ديشا لتفعيل العضوية وحل أي مشكلة بسرعة.")
    )

    override fun createView(context: Context): View {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back)
        actionBar.setAllowOverlayTitle(true)
        actionBar.setTitle("DeshaGram VIP")
        actionBar.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefault))
        actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSelector), false)

        val scroll = ScrollView(context)
        scroll.background = DeshaGramPalette.background()
        scroll.isVerticalScrollBarEnabled = false
        scroll.clipToPadding = false

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(16), dp(14), dp(16), dp(24) + AndroidUtilities.navigationBarHeight)
        scroll.addView(column, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP))

        addHero(context, column)
        column.addView(sectionHeader(context, "المميزات الحصرية"), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(20)
            bottomMargin = dp(8)
        })
        addFeatures(context, column)
        column.addView(sectionHeader(context, "كيف أفعّل العضوية؟"), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(20)
            bottomMargin = dp(8)
        })
        addActivation(context, column)
        addFooter(context, column)
        return scroll
    }

    private fun addHero(context: Context, column: LinearLayout) {
        val hero = LinearLayout(context)
        hero.orientation = LinearLayout.VERTICAL
        hero.setPadding(dp(20), dp(22), dp(20), dp(20))
        hero.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
            DeshaGramPalette.accent,
            DeshaGramPalette.violet
        )).apply { cornerRadius = dp(26).toFloat() }
        hero.elevation = dp(6).toFloat()

        val crown = TextView(context)
        crown.text = "👑"
        crown.textSize = 30f
        hero.addView(crown, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))

        val title = TextView(context)
        title.text = "DeshaGram VIP"
        title.textSize = 24f
        title.setTextColor(0xFFFFFFFF.toInt())
        title.setTypeface(AndroidUtilities.bold())
        hero.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        val subtitle = TextView(context)
        subtitle.text = "ذكاء اصطناعي أسرع وأذكى، داخل تيليجرام وبلا حدود."
        subtitle.textSize = 13.5f
        subtitle.setTextColor(0xD9FFFFFF.toInt())
        subtitle.setLineSpacing(dp(3).toFloat(), 1f)
        hero.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        val pill = TextView(context)
        pill.text = "✦  عضوية مميزة"
        pill.textSize = 11.5f
        pill.setTextColor(0xFFFFFFFF.toInt())
        pill.setPadding(dp(12), dp(6), dp(12), dp(6))
        pill.background = DeshaGramPalette.rounded(0x2EFFFFFF, 14)
        hero.addView(pill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        column.addView(hero, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
    }

    private fun sectionHeader(context: Context, text: String): TextView {
        val header = TextView(context)
        header.text = text
        header.textSize = 13f
        header.setTextColor(DeshaGramPalette.textSecondary)
        header.setTypeface(AndroidUtilities.bold())
        header.setPadding(dp(4), 0, dp(4), 0)
        return header
    }

    private fun addFeatures(context: Context, column: LinearLayout) {
        val card = LinearLayout(context)
        card.orientation = LinearLayout.VERTICAL
        card.background = DeshaGramPalette.rounded(DeshaGramPalette.surface, 22, 1, DeshaGramPalette.border)
        card.elevation = dp(2).toFloat()

        features.forEachIndexed { index, feature ->
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(14), dp(12), dp(14), dp(12))
            row.isClickable = true
            row.setOnClickListener {
                DeshaGramPalette.showDialog(context, "${feature.icon} ${feature.title}", feature.details)
            }

            val icon = TextView(context)
            icon.text = feature.icon
            icon.textSize = 18f
            icon.gravity = Gravity.CENTER
            icon.background = DeshaGramPalette.rounded(DeshaGramPalette.surfaceHigh, 14, 1, DeshaGramPalette.border)
            row.addView(icon, LayoutHelper.createLinear(42, 42, Gravity.CENTER_VERTICAL))

            val texts = LinearLayout(context)
            texts.orientation = LinearLayout.VERTICAL
            val title = TextView(context)
            title.text = feature.title
            title.textSize = 15f
            title.setTextColor(DeshaGramPalette.textPrimary)
            title.setTypeface(AndroidUtilities.bold())
            texts.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
            val desc = TextView(context)
            desc.text = feature.description
            desc.textSize = 12f
            desc.setTextColor(DeshaGramPalette.textSecondary)
            desc.setLineSpacing(dp(2).toFloat(), 1f)
            texts.addView(desc, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
                topMargin = dp(2)
            })
            row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(12)
                rightMargin = dp(8)
            })

            val chevron = ImageView(context)
            chevron.setImageResource(R.drawable.msg_arrowright)
            chevron.setColorFilter(PorterDuffColorFilter(DeshaGramPalette.textSecondary, PorterDuff.Mode.SRC_IN))
            row.addView(chevron, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL))

            card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
            if (index < features.size - 1) {
                val divider = View(context)
                divider.setBackgroundColor(DeshaGramPalette.border)
                card.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1).apply {
                    leftMargin = dp(68)
                })
            }
        }
        column.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
    }

    private fun addActivation(context: Context, column: LinearLayout) {
        val card = LinearLayout(context)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(18), dp(16), dp(18), dp(16))
        card.background = DeshaGramPalette.rounded(DeshaGramPalette.surface, 22, 1, DeshaGramPalette.border)

        listOf(
            "أرسل كلمة VIP إلى ديشا لتفعيل العضوية.",
            "يتم التفعيل يدويًا خلال دقائق.",
            "تحصل على كل المميزات فورًا بعد التفعيل."
        ).forEachIndexed { index, line ->
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val number = TextView(context)
            number.text = "${index + 1}"
            number.textSize = 12f
            number.setTextColor(DeshaGramPalette.accent)
            number.setTypeface(AndroidUtilities.bold())
            number.gravity = Gravity.CENTER
            number.background = DeshaGramPalette.rounded(0x224D6BFE, 11, 1, DeshaGramPalette.accent)
            row.addView(number, LayoutHelper.createLinear(24, 24, Gravity.CENTER_VERTICAL))
            val text = TextView(context)
            text.text = line
            text.textSize = 13f
            text.setTextColor(DeshaGramPalette.textSecondary)
            row.addView(text, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f).apply {
                leftMargin = dp(10)
            })
            card.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
                topMargin = if (index == 0) 0 else dp(10)
            })
        }

        val cta = TextView(context)
        cta.text = "👑  تفعيل العضوية عبر @Mostafa_Desha1"
        cta.textSize = 14.5f
        cta.setTextColor(0xFFFFFFFF.toInt())
        cta.setTypeface(AndroidUtilities.bold())
        cta.gravity = Gravity.CENTER
        cta.setPadding(dp(16), dp(14), dp(16), dp(14))
        cta.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(
            DeshaGramPalette.accent,
            DeshaGramPalette.violet
        )).apply { cornerRadius = dp(18).toFloat() }
        cta.elevation = dp(4).toFloat()
        cta.setOnClickListener {
            try {
                MessagesController.getInstance(UserConfig.selectedAccount)
                    .openByUserName("Mostafa_Desha1", this, 1)
                DeshaGramPalette.showToast(context, "تم فتح محادثة التفعيل 👑")
            } catch (e: Exception) {
                DeshaGramPalette.showDialog(context, "تعذر فتح المحادثة", "افتح تيليجرام وابحث عن @Mostafa_Desha1 لتفعيل العضوية.")
            }
        }
        card.addView(cta, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        column.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
    }

    private fun addFooter(context: Context, column: LinearLayout) {
        val footer = TextView(context)
        footer.text = "© ديشا · @Mostafa_Desha1"
        footer.textSize = 11.5f
        footer.setTextColor(DeshaGramPalette.textSecondary)
        footer.gravity = Gravity.CENTER
        column.addView(footer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT).apply {
            topMargin = dp(18)
        })
    }

    private fun dp(value: Int): Int = AndroidUtilities.dp(value.toFloat())
}