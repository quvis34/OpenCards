// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

object Ui {
    fun dp(c: Context, value: Number): Int {
        return (value.toFloat() * c.resources.displayMetrics.density + 0.5f).toInt()
    }

    fun text(c: Context, value: CharSequence, sp: Number, color: Int, style: Int): TextView {
        val v = TextView(c)
        v.text = value
        v.setTextSize(sp.toFloat())
        v.setTextColor(color)
        v.typeface = Typeface.create("sans-serif", style)
        v.includeFontPadding = false
        return v
    }

    fun mono(c: Context, value: CharSequence, sp: Number, color: Int, style: Int): TextView {
        val v = TextView(c)
        v.text = value
        v.setTextSize(sp.toFloat())
        v.setTextColor(color)
        v.typeface = Typeface.create("monospace", style)
        v.includeFontPadding = false
        return v
    }

    fun title(c: Context, value: CharSequence, p: Palette): TextView {
        return text(c, value, 30f, p.onSurface, Typeface.BOLD)
    }

    fun subtitle(c: Context, value: CharSequence, p: Palette): TextView {
        return text(c, value, 13f, p.onSurfaceVariant, Typeface.NORMAL)
    }

    fun column(c: Context): LinearLayout {
        val v = LinearLayout(c)
        v.orientation = LinearLayout.VERTICAL
        return v
    }

    fun row(c: Context): LinearLayout {
        val v = LinearLayout(c)
        v.orientation = LinearLayout.HORIZONTAL
        v.gravity = Gravity.CENTER_VERTICAL
        return v
    }

    fun shape(c: Context, color: Int, radiusDp: Number): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(color)
        d.cornerRadius = dp(c, radiusDp).toFloat()
        return d
    }

    fun shape(c: Context, color: Int, radiusDp: Number,
              strokeColor: Int, strokeDp: Number): GradientDrawable {
        val d = shape(c, color, radiusDp)
        d.setStroke(dp(c, strokeDp), strokeColor)
        return d
    }

    fun sheetShape(c: Context, color: Int, radiusDp: Number): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        val r = dp(c, radiusDp).toFloat()
        d.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        return d
    }

    fun oval(c: Context, color: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(color)
        return d
    }

    fun ripple(color: Int, content: Drawable?): Drawable {
        val alpha = Color.argb(52, Color.red(color), Color.green(color), Color.blue(color))
        return RippleDrawable(ColorStateList.valueOf(alpha), content, null)
    }

    fun pad(v: View, l: Int, t: Int, r: Int, b: Int) {
        val c = v.context
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b))
    }

    fun llp(width: Int, height: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(width, height)
    }

    fun llp(width: Int, height: Int, weight: Number): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(width, height, weight.toFloat())
    }

    fun flp(width: Int, height: Int, gravity: Int): FrameLayout.LayoutParams {
        return FrameLayout.LayoutParams(width, height, gravity)
    }

    fun icon(c: Context, res: Int, color: Int, sizeDp: Int): ImageView {
        val v = ImageView(c)
        v.setImageResource(res)
        v.setColorFilter(color)
        v.scaleType = ImageView.ScaleType.CENTER_INSIDE
        v.layoutParams = llp(dp(c, sizeDp), dp(c, sizeDp))
        return v
    }

    fun filledButton(c: Context, text: String, bg: Int, fg: Int): TextView {
        val v = Ui.text(c, text, 15f, fg, Typeface.NORMAL)
        v.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        v.gravity = Gravity.CENTER
        v.isAllCaps = false
        v.background = ripple(fg, shape(c, bg, 16f))
        v.setPadding(dp(c, 16), 0, dp(c, 16), 0)
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 52))
        return v
    }

    fun outlinedButton(c: Context, text: String, p: Palette): TextView {
        val v = Ui.text(c, text, 15f, p.primary, Typeface.NORMAL)
        v.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        v.gravity = Gravity.CENTER
        v.isAllCaps = false
        v.background = ripple(p.primary, shape(c, Color.TRANSPARENT, 16f, p.outline, 1f))
        v.setPadding(dp(c, 14), 0, dp(c, 14), 0)
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 48))
        return v
    }

    fun textButton(c: Context, text: String, p: Palette): TextView {
        val v = Ui.text(c, text, 15f, p.primary, Typeface.NORMAL)
        v.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        v.gravity = Gravity.CENTER
        v.isAllCaps = false
        v.background = ripple(p.primary, shape(c, Color.TRANSPARENT, 14f))
        v.setPadding(dp(c, 12), 0, dp(c, 12), 0)
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 48))
        return v
    }

    fun divider(c: Context, color: Int): View {
        val v = View(c)
        v.setBackgroundColor(color)
        v.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1).coerceAtLeast(1))
        return v
    }

    fun alpha(color: Int, a: Int): Int {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun blend(from: Int, to: Int, amount: Number): Int {
        val a = amount.toFloat()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * a).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * a).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * a).toInt()
        return Color.rgb(r, g, b)
    }

    fun cardColor(p: Palette): Int {
        return if (p.dark) blend(p.surface, p.onSurface, 0.06f) else p.surface
    }
}
