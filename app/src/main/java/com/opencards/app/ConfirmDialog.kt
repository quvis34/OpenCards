// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager

object ConfirmDialog {
    fun show(activity: Activity, p: Palette, title: String, message: String,
             confirmLabel: String, onConfirm: Runnable?) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val box = Ui.column(activity)
        box.background = Ui.shape(activity, p.surface, 28)
        Ui.pad(box, 24, 24, 24, 20)

        val heading = Ui.text(activity, title, 21, p.onSurface, Typeface.BOLD)
        box.addView(heading)

        val body = Ui.text(activity, message, 14, p.onSurfaceVariant, Typeface.NORMAL)
        body.setPadding(0, Ui.dp(activity, 10), 0, 0)
        body.setLineSpacing(Ui.dp(activity, 3).toFloat(), 1f)
        box.addView(body)

        val buttons = Ui.row(activity)
        buttons.setPadding(0, Ui.dp(activity, 22), 0, 0)

        val cancel = Ui.textButton(activity, activity.getString(R.string.cancel), p)
        cancel.setTextColor(p.onSurfaceVariant)
        cancel.background = Ui.ripple(p.onSurface, Ui.shape(activity, Color.TRANSPARENT, 14))
        cancel.setOnClickListener { dialog.dismiss() }
        val cancelLp = Ui.llp(0, Ui.dp(activity, 50), 1)
        cancelLp.rightMargin = Ui.dp(activity, 8)
        cancel.layoutParams = cancelLp
        buttons.addView(cancel)

        val fg = if (Color.luminance(p.error) > 0.5f) Color.BLACK else Color.WHITE
        val confirm = Ui.filledButton(activity, confirmLabel, p.error, fg)
        confirm.layoutParams = Ui.llp(0, Ui.dp(activity, 50), 1)
        confirm.setOnClickListener {
            dialog.dismiss()
            onConfirm?.run()
        }
        buttons.addView(confirm)
        box.addView(buttons)

        dialog.setContentView(box)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.55f)
        }
        dialog.show()
        if (window != null) {
            val width = activity.resources.displayMetrics.widthPixels - Ui.dp(activity, 48)
            val lp = window.attributes
            lp.width = width
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.gravity = Gravity.CENTER
            window.attributes = lp
        }
    }
}
