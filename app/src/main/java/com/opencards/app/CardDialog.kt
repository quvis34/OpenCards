// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView

object CardDialog {
    fun interface OnSave {
        fun save(name: String, uid: String, hideUid: Boolean)
    }

    class AddSession internal constructor(
        private val dialog: Dialog,
        private val p: Palette,
        private val uid: EditText,
        private val error: TextView,
        private val scanHint: TextView,
        nfcEnabled: Boolean
    ) {
        private var nfcEnabled = nfcEnabled
        private var copied = false

        init {
            updateScanHint()
        }

        fun setScannedUid(uid: String) {
            this.uid.setText(Uid.format(uid))
            this.uid.setSelection(this.uid.length())
            error.visibility = View.GONE
            copied = true
            updateScanHint()
        }

        fun setNfcEnabled(enabled: Boolean) {
            if (nfcEnabled == enabled) return
            nfcEnabled = enabled
            updateScanHint()
        }

        fun dismiss() {
            dialog.dismiss()
        }

        private fun updateScanHint() {
            scanHint.setText(when {
                !nfcEnabled -> R.string.scan_nfc_off
                copied -> R.string.scan_copied
                else -> R.string.scan_prompt_desc
            })
            scanHint.setTextColor(when {
                !nfcEnabled -> p.error
                copied -> p.primary
                else -> p.onSurfaceVariant
            })
        }
    }

    private class Built(
        val dialog: Dialog,
        val uid: EditText,
        val error: TextView,
        val help: TextView
    )

    fun show(activity: Activity, p: Palette, existing: Card, onSave: OnSave) {
        val built = build(activity, p,
            title = activity.getString(R.string.edit_card),
            existing = existing,
            defaultName = existing.name,
            defaultUid = existing.uid,
            defaultHideUid = existing.hideUid,
            onSave = onSave)
        showDialog(built.dialog, activity)
    }

    fun showAdd(activity: Activity, p: Palette, nfcEnabled: Boolean,
                onSave: OnSave, onDismiss: Runnable?): AddSession {
        val built = build(activity, p,
            title = activity.getString(R.string.new_card),
            existing = null,
            defaultName = null,
            defaultUid = null,
            defaultHideUid = Settings.hideUid(activity),
            onSave = onSave)
        val session = AddSession(built.dialog, p, built.uid, built.error,
            built.help, nfcEnabled)
        built.dialog.setOnDismissListener { onDismiss?.run() }
        showDialog(built.dialog, activity)
        return session
    }

    private fun build(activity: Activity, p: Palette, title: String, existing: Card?,
                      defaultName: String?, defaultUid: String?,
                      defaultHideUid: Boolean, onSave: OnSave): Built {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val box = Ui.column(activity)
        box.background = Ui.shape(activity, p.surface, 28)
        Ui.pad(box, 24, 24, 24, 20)

        box.addView(Ui.text(activity, title, 22, p.onSurface, Typeface.BOLD))

        val nameLabel = Ui.text(activity, activity.getString(R.string.card_name),
            12, p.onSurfaceVariant, Typeface.BOLD)
        nameLabel.setPadding(0, Ui.dp(activity, 20), 0, Ui.dp(activity, 6))
        box.addView(nameLabel)

        val name = EditText(activity)
        name.isSingleLine = true
        name.setTextSize(16f)
        name.setTextColor(p.onSurface)
        name.setHintTextColor(p.onSurfaceVariant)
        name.setHint(R.string.card_name_hint)
        name.background = Ui.shape(activity, p.surfaceVariant, 14)
        name.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 12),
            Ui.dp(activity, 14), Ui.dp(activity, 12))
        name.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        if (existing != null) {
            name.setText(existing.name)
            name.setSelection(name.length())
        } else if (defaultName != null) {
            name.setText(defaultName)
        }
        box.addView(name, Ui.llp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT))

        val uidLabel = Ui.text(activity, activity.getString(R.string.card_uid),
            12, p.onSurfaceVariant, Typeface.BOLD)
        uidLabel.setPadding(0, Ui.dp(activity, 16), 0, Ui.dp(activity, 6))
        box.addView(uidLabel)

        val uid = EditText(activity)
        uid.isSingleLine = true
        uid.setTextSize(16f)
        uid.typeface = Typeface.MONOSPACE
        uid.setTextColor(p.onSurface)
        uid.setHintTextColor(p.onSurfaceVariant)
        uid.setHint(R.string.card_uid_hint)
        uid.background = Ui.shape(activity, p.surfaceVariant, 14)
        uid.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 12),
            Ui.dp(activity, 14), Ui.dp(activity, 12))
        uid.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val initialUid = existing?.uid ?: defaultUid
        if (initialUid != null && initialUid.isNotEmpty()) {
            uid.setText(Uid.format(initialUid))
            uid.setSelection(uid.length())
        }
        box.addView(uid, Ui.llp(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT))

        val help = Ui.text(activity,
            activity.getString(if (existing == null) R.string.scan_prompt_desc
                else R.string.card_uid_help),
            11, p.onSurfaceVariant, Typeface.NORMAL)
        help.setPadding(0, Ui.dp(activity, 7), 0, 0)
        box.addView(help)

        val error = Ui.text(activity, activity.getString(R.string.error_uid),
            12, p.error, Typeface.NORMAL)
        error.setPadding(0, Ui.dp(activity, 8), 0, 0)
        error.visibility = View.GONE
        box.addView(error)

        val buttons = Ui.row(activity)
        buttons.setPadding(0, Ui.dp(activity, 18), 0, 0)

        val cancel = Ui.textButton(activity, activity.getString(R.string.cancel), p)
        cancel.setTextColor(p.onSurfaceVariant)
        cancel.background = Ui.ripple(p.onSurface, Ui.shape(activity, Color.TRANSPARENT, 14))
        cancel.setOnClickListener { dialog.dismiss() }
        val cancelLp = Ui.llp(0, Ui.dp(activity, 50), 1)
        cancelLp.rightMargin = Ui.dp(activity, 8)
        cancel.layoutParams = cancelLp
        buttons.addView(cancel)

        val save = Ui.filledButton(activity, activity.getString(R.string.save),
            p.primary, p.onPrimary)
        save.layoutParams = Ui.llp(0, Ui.dp(activity, 50), 1)
        save.setOnClickListener {
            val cardName = name.text.toString().trim()
            val cardUid = Uid.normalize(uid.text.toString())
            if (cardName.isEmpty()) {
                error.setText(R.string.error_name)
                error.visibility = View.VISIBLE
                name.requestFocus()
                return@setOnClickListener
            }
            if (!Uid.valid(cardUid)) {
                error.setText(R.string.error_uid)
                error.visibility = View.VISIBLE
                uid.requestFocus()
                return@setOnClickListener
            }
            dialog.dismiss()
            onSave.save(cardName, cardUid,
                if (existing != null) existing.hideUid else defaultHideUid)
        }
        buttons.addView(save)
        box.addView(buttons)

        dialog.setContentView(box)
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.55f)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        }
        attachUidFormatter(uid)
        return Built(dialog, uid, error, help)
    }

    private fun attachUidFormatter(uid: EditText) {
        uid.addTextChangedListener(object : TextWatcher {
            private var formatting = false

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int,
                                          after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int,
                                       count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (formatting || s == null) return
                val raw = s.toString()
                val digits = Uid.normalize(raw).take(20)
                val formatted = digits.chunked(2).joinToString(":")
                if (formatted == raw) return
                val cursor = uid.selectionStart.coerceAtLeast(0).coerceAtMost(raw.length)
                val digitsBefore = Uid.normalize(raw.substring(0, cursor)).length
                var position = 0
                var seen = 0
                while (position < formatted.length && seen < digitsBefore) {
                    if (formatted[position] != ':') seen++
                    position++
                }
                formatting = true
                s.replace(0, s.length, formatted)
                uid.setSelection(position.coerceIn(0, formatted.length))
                formatting = false
            }
        })
    }

    private fun showDialog(dialog: Dialog, activity: Activity) {
        dialog.show()
        val window = dialog.window ?: return
        val width = activity.resources.displayMetrics.widthPixels - Ui.dp(activity, 40)
        val lp = window.attributes
        lp.width = width
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
        lp.gravity = Gravity.CENTER
        window.attributes = lp
    }
}
