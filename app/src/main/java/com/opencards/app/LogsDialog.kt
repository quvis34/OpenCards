// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object LogsDialog {
    fun show(activity: Activity, p: Palette, onDismiss: Runnable?) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val box = Ui.column(activity)
        box.background = Ui.shape(activity, p.surface, 24)
        Ui.pad(box, 20, 18, 20, 16)

        val header = Ui.row(activity)
        header.gravity = Gravity.CENTER_VERTICAL

        val close = Ui.icon(activity, R.drawable.ic_back, p.onSurface, 22)
        close.contentDescription = activity.getString(R.string.back)
        close.background = Ui.ripple(p.onSurfaceVariant,
            Ui.oval(activity, Color.TRANSPARENT))
        close.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9),
            Ui.dp(activity, 9), Ui.dp(activity, 9))
        close.layoutParams = Ui.llp(Ui.dp(activity, 40), Ui.dp(activity, 40))
        close.setOnClickListener { dialog.dismiss() }
        header.addView(close)

        val title = Ui.text(activity, activity.getString(R.string.logs_title),
            20, p.onSurface, Typeface.BOLD)
        val titleLp = Ui.llp(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
        titleLp.leftMargin = Ui.dp(activity, 8)
        title.layoutParams = titleLp
        header.addView(title)

        box.addView(header)

        val preview = Ui.mono(activity, "", 11, p.onSurfaceVariant, Typeface.NORMAL)
        preview.setTextIsSelectable(true)
        preview.setLineSpacing(Ui.dp(activity, 2).toFloat(), 1f)
        preview.setPadding(Ui.dp(activity, 12), Ui.dp(activity, 10),
            Ui.dp(activity, 12), Ui.dp(activity, 10))
        preview.background = Ui.shape(activity, p.bg, 12)

        val scroll = ScrollView(activity)
        scroll.setFillViewport(true)
        scroll.setClipToPadding(false)
        scroll.addView(preview, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scrollLp = Ui.llp(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        scrollLp.topMargin = Ui.dp(activity, 14)
        box.addView(scroll, scrollLp)

        val actions = Ui.row(activity)
        actions.setPadding(0, Ui.dp(activity, 12), 0, 0)

        val copy = Ui.textButton(activity, activity.getString(R.string.copy_logs), p)
        copy.layoutParams = Ui.llp(0, Ui.dp(activity, 44), 1)
        copy.setOnClickListener { copyLogs(activity) }
        actions.addView(copy)

        val clear = Ui.textButton(activity, activity.getString(R.string.clear_logs), p)
        clear.setTextColor(p.error)
        clear.background = Ui.ripple(p.error,
            Ui.shape(activity, Color.TRANSPARENT, 14))
        val clearLp = Ui.llp(0, Ui.dp(activity, 44), 1)
        clearLp.leftMargin = Ui.dp(activity, 6)
        clear.layoutParams = clearLp
        clear.setOnClickListener {
            Logs.clear()
            refresh(activity, preview)
        }
        actions.addView(clear)
        box.addView(actions)

        refresh(activity, preview)

        dialog.setContentView(box)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.55f)
        }
        dialog.setOnDismissListener {
            onDismiss?.run()
        }
        dialog.show()
        if (window != null) {
            val width = activity.resources.displayMetrics.widthPixels - Ui.dp(activity, 40)
            val height = (activity.resources.displayMetrics.heightPixels * 0.72f).toInt()
            val lp = window.attributes
            lp.width = width
            lp.height = height
            lp.gravity = Gravity.CENTER
            window.attributes = lp
        }
    }

    private fun refresh(activity: Activity, preview: TextView) {
        val logs = Logs.snapshot()
        preview.text = if (logs.isEmpty()) activity.getString(R.string.logs_empty) else logs
    }

    private fun copyLogs(activity: Activity) {
        if (Logs.count() == 0) {
            Toast.makeText(activity, activity.getString(R.string.logs_empty),
                Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("OpenCards logs", Logs.dump()))
        Toast.makeText(activity, activity.getString(R.string.logs_copied),
            Toast.LENGTH_SHORT).show()
    }
}
