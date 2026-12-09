package com.remote.ledger

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.remote.ledger.core.Money
import com.remote.ledger.core.TxType

/** Small helpers to build the screens in code (keeps the app to a few files). */
object Ui {
    const val GREEN = 0xFF1B8A5A.toInt()
    const val RED = 0xFFD64545.toInt()
    const val BLUE = 0xFF2F6BE0.toInt()
    const val ORANGE = 0xFFE08A1E.toInt()
    const val TEXT = 0xFF1C1F24.toInt()
    const val DIM = 0xFF6B7280.toInt()
    const val CARD = 0xFFFFFFFF.toInt()
    const val BG = 0xFFF3F4F6.toInt()

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    fun dh(centimes: Long) = "${Money.format(centimes)} درهم"

    fun typeColor(t: TxType) = when (t) {
        TxType.SALE -> GREEN
        TxType.PURCHASE -> BLUE
        TxType.RECEIPT -> GREEN
        TxType.PAYMENT -> ORANGE
        TxType.EXPENSE -> RED
    }

    fun column(ctx: Context, padding: Int = 16): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        val p = ctx.dp(padding)
        setPadding(p, p, p, p)
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        gravity = Gravity.CENTER_VERTICAL
    }

    /** Sets a scrolling column as the activity's content and returns the column. */
    fun scrollScreen(a: Activity): LinearLayout {
        val col = column(a)
        a.setContentView(ScrollView(a).apply { setBackgroundColor(BG); addView(col) })
        return col
    }

    fun text(ctx: Context, s: CharSequence, size: Float = 16f, color: Int = TEXT, bold: Boolean = false) =
        TextView(ctx).apply {
            text = s
            textSize = size
            setTextColor(color)
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    fun title(ctx: Context, s: String) = text(ctx, s, 24f, bold = true).apply {
        setPadding(0, 0, 0, ctx.dp(12))
    }

    fun button(ctx: Context, s: String, color: Int = BLUE, onClick: () -> Unit) = MaterialButton(ctx).apply {
        text = s
        textSize = 16f
        isAllCaps = false
        setBackgroundColor(color)
        cornerRadius = ctx.dp(14)
        minHeight = ctx.dp(56)
        setOnClickListener { onClick() }
    }

    fun cardBackground(ctx: Context) = GradientDrawable().apply {
        setColor(CARD)
        cornerRadius = ctx.dp(16).toFloat()
    }

    /** A white rounded box with a small label and a big value. */
    fun statCard(ctx: Context, label: String, value: String, color: Int, onClick: (() -> Unit)? = null): View =
        column(ctx, 14).apply {
            background = cardBackground(ctx)
            addView(text(ctx, label, 13f, DIM))
            addView(text(ctx, value, 20f, color, bold = true))
            if (onClick != null) {
                isClickable = true
                setOnClickListener { onClick() }
            }
        }

    fun LinearLayout.addWeighted(v: View, marginDp: Int = 4) {
        addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            val m = context.dp(marginDp); setMargins(m, m, m, m)
        })
    }

    fun LinearLayout.addFull(v: View, topMarginDp: Int = 8) {
        addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(topMarginDp)
        })
    }
}
