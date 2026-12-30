// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout

object ActionSheet {
    class Item {
        val title: String

        val icon: Int

        val color: Int

        val selected: Boolean

        val action: Runnable?

        constructor(title: String, icon: Int, color: Int, action: Runnable?) :
            this(title, icon, color, false, action)

        constructor(title: String, icon: Int, color: Int, selected: Boolean, action: Runnable?) {
            this.title = title
            this.icon = icon
            this.color = color
            this.selected = selected
            this.action = action
        }
    }

    fun show(activity: Activity, p: Palette, title: String?, vararg items: Item) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(false)

        val box = Ui.column(activity)
        val background: GradientDrawable = Ui.sheetShape(activity, p.surface, 28)
        box.background = background
        Ui.pad(box, 16, 10, 16, 18)

        val handle = View(activity)
        handle.background = Ui.shape(activity, Ui.alpha(p.onSurfaceVariant, 90), 2)
        val handleLp = Ui.llp(Ui.dp(activity, 32), Ui.dp(activity, 4))
        handleLp.gravity = Gravity.CENTER_HORIZONTAL
        handle.layoutParams = handleLp
        box.addView(handle)

        if (title != null && title.isNotEmpty()) {
            val heading = Ui.text(activity, title, 17, p.onSurface,
                android.graphics.Typeface.BOLD)
            heading.setPadding(0, Ui.dp(activity, 14), 0, Ui.dp(activity, 8))
            box.addView(heading)
        }

        for (item in items) {
            val row = Ui.row(activity)
            row.background = Ui.ripple(p.primary, Ui.shape(activity, Color.TRANSPARENT, 14))
            Ui.pad(row, 12, 0, 12, 0)
            row.layoutParams = Ui.llp(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 54))
            if (item.icon != 0) {
                row.addView(Ui.icon(activity, item.icon, item.color, 22))
            }
            val label = Ui.text(activity, item.title, 15, item.color,
                android.graphics.Typeface.NORMAL)
            val labelLp = Ui.llp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
            if (item.icon != 0) labelLp.leftMargin = Ui.dp(activity, 16)
            label.layoutParams = labelLp
            row.addView(label)
            if (item.selected) {
                val check = Ui.icon(activity, R.drawable.ic_check, p.primary, 20)
                val checkLp = Ui.llp(
                    Ui.dp(activity, 20), Ui.dp(activity, 20))
                checkLp.leftMargin = Ui.dp(activity, 12)
                row.addView(check, checkLp)
            }
            row.setOnClickListener {
                dialog.dismiss()
                item.action?.run()
            }
            box.addView(row)
        }

        val sheetLayout = SheetLayout(activity, box, Runnable { dialog.dismiss() })
        val scrim = View(activity)
        scrim.setBackgroundColor(Ui.alpha(Color.BLACK, 115))
        scrim.setOnClickListener { dialog.dismiss() }
        sheetLayout.addView(scrim, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        sheetLayout.addView(box, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM))
        dialog.setContentView(sheetLayout)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setGravity(Gravity.BOTTOM)
        }
        dialog.show()
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private class SheetLayout(
        activity: Activity,
        private val sheet: View,
        private val dismiss: Runnable
    ) : FrameLayout(activity) {
        private val touchSlop: Int
        private val dismissDistance: Float
        private var downX = 0f
        private var downY = 0f
        private var startedOnSheet = false
        private var dragging = false

        init {
            this.touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
            this.dismissDistance = Ui.dp(activity, 40).toFloat()
            setClipChildren(false)
            setClipToPadding(false)
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startedOnSheet = event.y >= sheet.top.toFloat()
                    dragging = false
                    sheet.translationY = 0f
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!startedOnSheet) return super.onInterceptTouchEvent(event)
                    val dy = event.rawY - downY
                    val dx = event.rawX - downX
                    if (dy > touchSlop.toFloat() && dy > Math.abs(dx)) {
                        dragging = true
                        return true
                    }
                }
                else -> {
                }
            }
            return super.onInterceptTouchEvent(event)
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> return true
                MotionEvent.ACTION_MOVE -> {
                    if (dragging) {
                        sheet.translationY = (event.rawY - downY).coerceAtLeast(0f)
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) {
                        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                        return true
                    }
                    val dy = sheet.translationY
                    if (dy > maxOf(dismissDistance, sheet.height * 0.15f)) {
                        sheet.animate().translationY(sheet.height.toFloat())
                            .setDuration(160)
                            .withEndAction(dismiss)
                            .start()
                    } else {
                        sheet.animate().translationY(0f).setDuration(170).start()
                    }
                    dragging = false
                    return true
                }
                else -> return true
            }
        }
    }
}
