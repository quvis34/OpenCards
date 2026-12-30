// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.content.ClipData
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

class CardsView(
    private val activity: Activity,
    private val p: Palette,
    cards: List<Card>,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onAdd(card: Card)

        fun onUpdate(card: Card, name: String, uid: String, hideUid: Boolean)

        fun onDelete(card: Card)

        fun onToggleApply(card: Card)

        fun onReorder()

        fun onAddRequested()

        fun onToggleHide(card: Card)

        fun onShowTools()

        fun onRefreshActive()
    }

    @Suppress("UNCHECKED_CAST")
    private val cards: MutableList<Card> = cards as MutableList<Card>
    private val root: LinearLayout
    private val list: LinearLayout
    private val empty: LinearLayout
    private val activeInfo: LinearLayout
    private val activeBadge: FrameLayout
    private val activeDot: View
    private val activeLabel: TextView
    private val activeName: TextView
    private val activeUidText: TextView
    private val activeRefresh: ImageView
    private var activeUid = ""
    private var nfcEnabled = true
    private var activePanelVisible = true
    private var busyUid = ""
    private var busyReset = false
    private var draggingCard: Card? = null
    private var dragSourceView: View? = null
    private var dragTargetView: View? = null
    private var orderChanged = false

    init {
        root = Ui.column(activity)
        root.setClipToPadding(false)

        val scroll = ScrollView(activity)
        scroll.setFillViewport(true)
        scroll.setClipToPadding(false)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val content = Ui.column(activity)
        content.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 18),
            Ui.dp(activity, 20), Ui.dp(activity, 24))
        scroll.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val header = Ui.row(activity)
        header.gravity = Gravity.CENTER_VERTICAL
        val title = Ui.title(activity, activity.getString(R.string.cards_title), p)
        title.layoutParams = Ui.llp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
        header.addView(title)

        val tools = Ui.icon(activity, R.drawable.ic_more,
            p.onSurfaceVariant, 22)
        tools.contentDescription = activity.getString(R.string.cards_tools)
        tools.background = Ui.ripple(p.onSurfaceVariant,
            Ui.oval(activity, Color.TRANSPARENT))
        tools.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9),
            Ui.dp(activity, 9), Ui.dp(activity, 9))
        tools.layoutParams = Ui.llp(Ui.dp(activity, 40), Ui.dp(activity, 40))
        tools.setOnClickListener { callbacks.onShowTools() }
        header.addView(tools)
        content.addView(header)

        val subtitle = Ui.subtitle(activity, activity.getString(R.string.cards_subtitle), p)
        subtitle.setPadding(0, Ui.dp(activity, 4), 0, 0)
        content.addView(subtitle)

        activeInfo = Ui.row(activity)
        activeInfo.gravity = Gravity.CENTER_VERTICAL
        activeInfo.background = Ui.ripple(p.onSurface,
            Ui.sheetShape(activity, cardColor(), 24))
        activeInfo.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 12),
            Ui.dp(activity, 14), Ui.dp(activity, 12))
        activeInfo.contentDescription = activity.getString(R.string.refresh_active)
        activeInfo.isClickable = true
        activeInfo.isFocusable = true
        activeInfo.setOnClickListener { callbacks.onRefreshActive() }

        activeBadge = FrameLayout(activity)
        activeBadge.background = Ui.oval(activity, Ui.alpha(p.outline, 45))
        val badgeLp = Ui.llp(
            Ui.dp(activity, 38), Ui.dp(activity, 38))
        badgeLp.rightMargin = Ui.dp(activity, 12)
        activeBadge.layoutParams = badgeLp
        activeInfo.addView(activeBadge)

        activeDot = View(activity)
        activeDot.background = Ui.oval(activity, p.primary)
        activeBadge.addView(activeDot, FrameLayout.LayoutParams(
            Ui.dp(activity, 8), Ui.dp(activity, 8), Gravity.CENTER))

        val activeText = Ui.column(activity)
        activeText.layoutParams = Ui.llp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)

        activeLabel = Ui.text(activity, activity.getString(R.string.current_card_name),
            9, p.onSurfaceVariant, Typeface.BOLD)
        activeLabel.isAllCaps = true
        activeLabel.letterSpacing = 0.08f
        activeText.addView(activeLabel)

        activeName = Ui.text(activity, "", 14, p.onSurface, Typeface.BOLD)
        activeName.isSingleLine = true
        activeName.ellipsize = TextUtils.TruncateAt.END
        activeName.setPadding(0, Ui.dp(activity, 2), 0, 0)
        activeText.addView(activeName)

        activeUidText = Ui.mono(activity, "", 11, p.onSurfaceVariant,
            Typeface.NORMAL)
        activeUidText.isSingleLine = true
        activeUidText.setPadding(0, Ui.dp(activity, 2), 0, 0)
        activeText.addView(activeUidText)
        activeInfo.addView(activeText)

        activeRefresh = Ui.icon(activity, R.drawable.ic_reset, p.onSurface, 20)
        activeRefresh.contentDescription = activity.getString(R.string.refresh_active)
        activeRefresh.background = Ui.ripple(p.onSurface,
            Ui.oval(activity, p.surfaceVariant))
        activeRefresh.setPadding(Ui.dp(activity, 11), Ui.dp(activity, 11),
            Ui.dp(activity, 11), Ui.dp(activity, 11))
        activeRefresh.layoutParams = Ui.llp(Ui.dp(activity, 44), Ui.dp(activity, 44))
        activeInfo.addView(activeRefresh)

        root.addView(activeInfo, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        list = Ui.column(activity)
        val listLp = Ui.llp(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        listLp.topMargin = Ui.dp(activity, 20)
        content.addView(list, listLp)

        empty = buildEmpty()
        content.addView(empty, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun getView(): View {
        return root
    }

    fun setActiveUid(uid: String) {
        activeUid = Uid.normalize(uid)
        render()
    }

    fun refreshActiveInfo() {
        updateActiveInfo()
    }

    fun setBusy(card: Card?, resetting: Boolean, busy: Boolean) {
        busyUid = if (busy && card != null) Uid.normalize(card.uid) else ""
        busyReset = busy && resetting
        render()
    }

    private fun updateActiveInfo() {
        if (!activePanelVisible) {
            activeInfo.visibility = View.GONE
            return
        }
        activeInfo.visibility = View.VISIBLE
        if (!nfcEnabled) {
            styleActivePanel(false)
            activeDot.background = Ui.oval(activity, p.error)
            activeName.setText(activity.getString(R.string.nfc_off_status))
            activeUidText.setText("")
            return
        }
        if (activeUid.isEmpty()) {
            styleActivePanel(false)
            activeDot.background = Ui.oval(activity, p.outline)
            activeName.setText(activity.getString(R.string.no_card_selected))
            activeUidText.setText("")
            return
        }
        if (Uid.normalize(NfcController.DEFAULT_UID) == activeUid) {
            styleActivePanel(false)
            activeDot.background = Ui.oval(activity, p.outline)
            activeName.setText(activity.getString(R.string.default_uid))
            activeUidText.setText(if (Settings.hideActiveUid(activity))
                Uid.mask() else Uid.format(NfcController.DEFAULT_UID))
            return
        }
        styleActivePanel(true)
        activeDot.background = Ui.oval(activity, p.primary)
        var active: Card? = null
        for (card in cards) {
            if (Uid.normalize(card.uid) == activeUid) {
                active = card
                break
            }
        }
        if (active == null) {
            activeName.setText(activity.getString(R.string.uid_not_saved))
            activeUidText.setText(if (Settings.hideActiveUid(activity))
                Uid.mask() else Uid.format(activeUid))
        } else {
            activeName.setText(active.name)
            activeUidText.setText(if (active.hideUid || Settings.hideActiveUid(activity))
                Uid.mask() else Uid.format(active.uid))
        }
    }

    private fun styleActivePanel(active: Boolean) {
        activeInfo.background = Ui.ripple(p.onSurface,
            Ui.sheetShape(activity, cardColor(), 24))
        activeLabel.setTextColor(p.onSurfaceVariant)
        activeBadge.background = Ui.oval(activity,
            Ui.alpha(p.outline, if (active) 55 else 45))
    }

    fun setNfcEnabled(enabled: Boolean) {
        nfcEnabled = enabled
        updateActiveInfo()
    }

    fun setActivePanelVisible(visible: Boolean) {
        activePanelVisible = visible
        updateActiveInfo()
    }

    fun setActiveRefreshing(refreshing: Boolean) {
        activeRefresh.animate().cancel()
        if (refreshing) {
            activeRefresh.alpha = 0.5f
            activeRefresh.animate().rotationBy(360f).setDuration(650).start()
        } else {
            activeRefresh.animate().alpha(1f).setDuration(150).start()
        }
    }

    fun render() {
        updateActiveInfo()
        list.removeAllViews()
        val isEmpty = cards.isEmpty()
        empty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        list.visibility = if (isEmpty) View.GONE else View.VISIBLE
        if (isEmpty) return

        val actionBusy = busyUid.isNotEmpty()
        val bgColor = cardColor()
        for (card in cards) {
            val active = activeUid.isNotEmpty() &&
                Uid.normalize(card.uid) == activeUid
            val busyCard = busyUid.isNotEmpty() &&
                Uid.normalize(card.uid) == busyUid

            val row = Ui.row(activity)
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(Ui.dp(activity, 18), Ui.dp(activity, 15),
                Ui.dp(activity, 8), Ui.dp(activity, 15))
            row.background = Ui.ripple(p.primary,
                Ui.shape(activity, bgColor, 20))
            val rowLp = Ui.llp(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            rowLp.bottomMargin = Ui.dp(activity, 10)
            row.layoutParams = rowLp

            val text = Ui.column(activity)
            val name = Ui.text(activity, card.name, 16,
                p.onSurface, Typeface.BOLD)
            name.isSingleLine = true
            name.ellipsize = TextUtils.TruncateAt.END
            text.addView(name)

            val uid = Ui.mono(activity,
                if (card.hideUid) "" else Uid.format(card.uid), 12,
                p.onSurfaceVariant, Typeface.NORMAL)
            uid.setPadding(0, Ui.dp(activity, 4), 0, 0)
            if (card.hideUid) uid.visibility = View.GONE
            text.addView(uid)
            val textLp = Ui.llp(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1)
            text.layoutParams = textLp
            row.addView(text)

            val applyLp = Ui.llp(
                Ui.dp(activity, 36), Ui.dp(activity, 36))
            applyLp.rightMargin = Ui.dp(activity, 4)
            if (busyCard) {
                val progress = ProgressBar(activity, null,
                    android.R.attr.progressBarStyleSmall)
                progress.isIndeterminate = true
                progress.indeterminateTintList = ColorStateList.valueOf(p.primary)
                progress.contentDescription = activity.getString(
                    if (active && busyReset) R.string.resetting else R.string.applying)
                progress.layoutParams = applyLp
                row.addView(progress)
            } else {
                val apply = Ui.icon(activity, R.drawable.ic_check,
                    if (active) p.onPrimary else p.primary, 18)
                apply.contentDescription = activity.getString(
                    if (active) R.string.reset else R.string.quick_apply)
                apply.background = Ui.ripple(p.primary, if (active)
                    Ui.oval(activity, p.primary)
                else
                    Ui.shape(activity, Color.TRANSPARENT, 18,
                        Ui.alpha(p.outline, 170), 1))
                apply.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9),
                    Ui.dp(activity, 9), Ui.dp(activity, 9))
                apply.layoutParams = applyLp
                apply.isEnabled = !actionBusy
                apply.alpha = if (apply.isEnabled) 1f else 0.5f
                apply.setOnClickListener {
                    if (busyUid.isNotEmpty()) return@setOnClickListener
                    callbacks.onToggleApply(card)
                }
                row.addView(apply)
            }

            row.setOnClickListener {
                if (busyUid.isNotEmpty()) return@setOnClickListener
                openActions(card)
            }
            row.setOnLongClickListener {
                if (busyUid.isNotEmpty() || cards.size < 2) return@setOnLongClickListener true
                startCardDrag(row, card)
                true
            }
            row.setOnDragListener { v, event -> handleDrag(v, event, card) }
            list.addView(row)
        }
    }

    private fun cardColor(): Int {
        return Ui.cardColor(p)
    }

    private fun startCardDrag(row: View, card: Card) {
        draggingCard = card
        dragSourceView = row
        orderChanged = false
        Logs.info("CARD", "drag started uid=" + Uid.format(card.uid))
        row.alpha = 0.45f
        val data = ClipData.newPlainText("OpenCards card", card.uid)
        val started = row.startDragAndDrop(data,
            View.DragShadowBuilder(row), card, 0)
        if (!started) {
            resetDragState()
        }
    }

    private fun handleDrag(view: View, event: DragEvent, card: Card): Boolean {
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> return draggingCard != null
            DragEvent.ACTION_DRAG_ENTERED -> {
                if (draggingCard != null && card !== draggingCard) {
                    clearDragTarget()
                    dragTargetView = view
                    view.background = Ui.shape(activity, cardColor(), 20,
                        p.primary, 1.5f)
                }
                return true
            }
            DragEvent.ACTION_DRAG_EXITED -> {
                if (dragTargetView === view) clearDragTarget()
                return true
            }
            DragEvent.ACTION_DROP -> {
                if (draggingCard != null && card !== draggingCard) {
                    moveCard(draggingCard!!, card)
                }
                return true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                finishDrag()
                return true
            }
            else -> return true
        }
    }

    private fun moveCard(fromCard: Card, toCard: Card) {
        val from = cards.indexOf(fromCard)
        val to = cards.indexOf(toCard)
        if (from < 0 || to < 0 || from == to) return
        cards.removeAt(from)
        cards.add(to, fromCard)
        orderChanged = true
        Logs.info("CARD", "moved from=" + from + " to=" + to)
    }

    private fun clearDragTarget() {
        val target = dragTargetView ?: return
        target.background = Ui.ripple(p.primary,
            Ui.shape(activity, cardColor(), 20))
        dragTargetView = null
    }

    private fun finishDrag() {
        clearDragTarget()
        dragSourceView?.alpha = 1f
        dragSourceView = null
        draggingCard = null
        if (orderChanged) {
            orderChanged = false
            list.post {
                render()
                callbacks.onReorder()
            }
        }
    }

    private fun resetDragState() {
        clearDragTarget()
        dragSourceView?.alpha = 1f
        dragSourceView = null
        draggingCard = null
        orderChanged = false
    }

    fun showAdd() {
        callbacks.onAddRequested()
    }

    private fun buildEmpty(): LinearLayout {
        val box = Ui.column(activity)
        box.gravity = Gravity.CENTER
        box.visibility = View.GONE

        val desc = Ui.text(activity, activity.getString(R.string.no_cards_desc),
            14, p.onSurfaceVariant, Typeface.NORMAL)
        desc.gravity = Gravity.CENTER
        desc.setPadding(Ui.dp(activity, 24), 0, Ui.dp(activity, 24), 0)
        box.addView(desc)

        val add = Ui.filledButton(activity, activity.getString(R.string.add_card),
            p.primary, p.onPrimary)
        add.setTextSize(14f)
        val addLp = Ui.llp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(activity, 46))
        addLp.topMargin = Ui.dp(activity, 16)
        add.layoutParams = addLp
        add.setPadding(Ui.dp(activity, 24), 0, Ui.dp(activity, 24), 0)
        add.setOnClickListener { showAdd() }
        box.addView(add)
        return box
    }

    private fun openActions(card: Card) {
        ActionSheet.show(activity, p, card.name,
            ActionSheet.Item(activity.getString(R.string.edit),
                R.drawable.ic_edit, p.onSurface, Runnable { edit(card) }),
            ActionSheet.Item(activity.getString(if (card.hideUid)
                R.string.action_show_uid else R.string.action_hide_uid),
                if (card.hideUid) R.drawable.ic_eye else R.drawable.ic_eye_off,
                p.onSurface, Runnable { callbacks.onToggleHide(card) }),
            ActionSheet.Item(activity.getString(R.string.delete),
                R.drawable.ic_delete, p.error, Runnable { confirmDelete(card) }))
    }

    private fun edit(card: Card) {
        CardDialog.show(activity, p, card,
            CardDialog.OnSave { name, uid, hideUid ->
                callbacks.onUpdate(card, name, uid, hideUid)
            })
    }

    private fun confirmDelete(card: Card) {
        ConfirmDialog.show(activity, p,
            activity.getString(R.string.delete_title),
            activity.getString(R.string.delete_message, card.name),
            activity.getString(R.string.delete),
            Runnable { callbacks.onDelete(card) })
    }
}
