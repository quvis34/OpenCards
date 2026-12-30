// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText

import java.util.Locale

/** Small numeric dialog used for the auto-disable timeout. */
object MinutesDialog {
    fun interface OnSave {
        fun save(minutes: Int)
    }

    @Suppress("DEPRECATION")
    fun show(activity: Activity, p: Palette, current: Int, onSave: OnSave) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val box = Ui.column(activity)
        box.background = Ui.shape(activity, p.surface, 28)
        Ui.pad(box, 24, 24, 24, 20)

        val title = Ui.text(activity, activity.getString(
            R.string.auto_disable_dialog_title), 21, p.onSurface, Typeface.BOLD)
        box.addView(title)

        val label = Ui.text(activity, activity.getString(R.string.auto_disable_time),
            12, p.onSurfaceVariant, Typeface.BOLD)
        label.setPadding(0, Ui.dp(activity, 18), 0, Ui.dp(activity, 6))
        box.addView(label)

        val input = EditText(activity)
        input.isSingleLine = true
        input.setTextSize(16f)
        input.setTextColor(p.onSurface)
        input.setHintTextColor(p.onSurfaceVariant)
        input.setHint(R.string.auto_disable_hint)
        input.background = Ui.shape(activity, p.surfaceVariant, 14)
        input.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 12),
            Ui.dp(activity, 14), Ui.dp(activity, 12))
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.setText(String.format(Locale.US, "%d", current))
        input.setSelection(input.length())
        box.addView(input, Ui.llp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT))

        val error = Ui.text(activity, activity.getString(R.string.auto_disable_error),
            12, p.error, Typeface.NORMAL)
        error.setPadding(0, Ui.dp(activity, 8), 0, 0)
        error.visibility = View.GONE
        box.addView(error)

        val buttons = Ui.row(activity)
        buttons.setPadding(0, Ui.dp(activity, 18), 0, 0)

        val cancel = Ui.textButton(activity, activity.getString(R.string.cancel), p)
        cancel.setTextColor(p.onSurfaceVariant)
        cancel.background = Ui.ripple(p.onSurface,
            Ui.shape(activity, Color.TRANSPARENT, 14))
        cancel.setOnClickListener { dialog.dismiss() }
        val cancelLp = Ui.llp(0, Ui.dp(activity, 50), 1)
        cancelLp.rightMargin = Ui.dp(activity, 8)
        cancel.layoutParams = cancelLp
        buttons.addView(cancel)

        val save = Ui.filledButton(activity, activity.getString(R.string.save),
            p.primary, p.onPrimary)
        save.layoutParams = Ui.llp(0, Ui.dp(activity, 50), 1)
        save.setOnClickListener {
            val minutes = input.text.toString().trim().toIntOrNull() ?: -1
            if (minutes < 1 || minutes > 1440) {
                error.visibility = View.VISIBLE
                input.requestFocus()
                return@setOnClickListener
            }
            dialog.dismiss()
            onSave.save(minutes)
        }
        buttons.addView(save)
        box.addView(buttons)

        dialog.setContentView(box)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.55f)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        if (window != null) {
            val width = activity.resources.displayMetrics.widthPixels - Ui.dp(activity, 40)
            val lp = window.attributes
            lp.width = width
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            lp.gravity = Gravity.CENTER
            window.attributes = lp
        }
    }
}
