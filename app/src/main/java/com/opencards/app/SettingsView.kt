// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsView(
    private val activity: Activity,
    private val p: Palette,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onLanguageChanged()

        fun onThemeChanged()

        fun onPrivacyChanged()

        fun onHideLogUidChanged(hidden: Boolean)

        fun onActivePanelChanged(visible: Boolean)

        fun onOpenXposed()

        fun onImportCards()

        fun onExportCards()

        fun onWalletRole()

        fun onScreenOffChanged(on: Boolean)

        fun onNotificationChanged(enabled: Boolean)

        fun onBack()
    }

    private val ui = Handler(Looper.getMainLooper())
    private val root: LinearLayout
    private val scroll: ScrollView
    private val xposedValue: TextView
    private val rootValue: TextView
    private val walletValue: TextView
    private val logLevelValue: TextView
    private val screenOff: Switch
    private val screenOffHint: TextView
    private val autoDisable: Switch
    private val notification: Switch
    private val hideUid: Switch
    private val hideActiveUid: Switch
    private val hideNotificationUid: Switch
    private val hideWalletUid: Switch
    private val hideLogUid: Switch
    private val autoDisableTime: TextView
    private val autoDisableTimeRow: View
    private val rootRow: View
    private var xposedAvailable = false
    private var xposedActive = false
    private var ignoreScreenOff = false
    private var ignoreAutoDisable = false
    private var ignoreNotification = false
    private var ignoreHideUid = false
    private var ignoreHideActiveUid = false
    private var ignoreHideNotificationUid = false
    private var ignoreHideWalletUid = false
    private var ignoreHideLogUid = false

    init {
        root = Ui.column(activity)
        root.setClipToPadding(false)

        val header = Ui.row(activity)
        header.setGravity(Gravity.CENTER_VERTICAL)
        header.setPadding(Ui.dp(activity, 16f), Ui.dp(activity, 12f),
            Ui.dp(activity, 24f), Ui.dp(activity, 4f))

        val back = Ui.icon(activity, R.drawable.ic_back, p.onSurface, 22)
        back.setContentDescription(activity.getString(R.string.back))
        back.setBackground(Ui.ripple(p.onSurfaceVariant,
            Ui.oval(activity, Color.TRANSPARENT)))
        back.setPadding(Ui.dp(activity, 9f), Ui.dp(activity, 9f),
            Ui.dp(activity, 9f), Ui.dp(activity, 9f))
        back.setLayoutParams(Ui.llp(Ui.dp(activity, 40f), Ui.dp(activity, 40f)))
        back.setOnClickListener { callbacks.onBack() }
        header.addView(back)

        val title = Ui.text(activity, activity.getString(R.string.settings_title),
            28f, p.onSurface, Typeface.BOLD)
        val titleLp = Ui.llp(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        titleLp.leftMargin = Ui.dp(activity, 10f)
        title.setLayoutParams(titleLp)
        header.addView(title)
        root.addView(header)

        scroll = ScrollView(activity)
        scroll.setFillViewport(true)
        scroll.setClipToPadding(false)
        scroll.setVerticalScrollBarEnabled(false)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val content = Ui.column(activity)
        content.setPadding(Ui.dp(activity, 24f), 0, Ui.dp(activity, 24f),
            Ui.dp(activity, 40f))
        scroll.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        section(content, R.string.appearance)

        val themeValue = valueText()
        themeValue.setText(themeLabel(Settings.theme(activity)))
        content.addView(textRow(activity.getString(R.string.theme),
            themeValue, true) { chooseTheme(themeValue) })
        content.addView(separator())

        val languageValue = valueText()
        languageValue.setText(languageLabel(Settings.language(activity)))
        content.addView(textRow(activity.getString(R.string.language),
            languageValue, true) { chooseLanguage(languageValue) })
        content.addView(separator())

        val activePanel = styledSwitch()
        activePanel.setChecked(Settings.showActivePanel(activity))
        activePanel.setOnCheckedChangeListener { _, isChecked ->
            Settings.setShowActivePanel(activity, isChecked)
            callbacks.onActivePanelChanged(isChecked)
        }
        content.addView(switchRow(activity.getString(R.string.show_active_panel),
            activePanel))

        section(content, R.string.emulation)

        autoDisable = styledSwitch()
        autoDisable.setChecked(Settings.autoDisable(activity))
        autoDisable.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreAutoDisable) return@setOnCheckedChangeListener
            Settings.setAutoDisable(activity, isChecked)
            updateAutoDisableTimeRow()
            if (!isChecked) {
                AutoDisable.cancel(activity)
            } else if (Uid.valid(Settings.selectedUid(activity))) {
                AutoDisable.schedule(activity)
            }
        }
        content.addView(switchRow(activity.getString(R.string.auto_disable_title),
            autoDisable))
        content.addView(separator())

        autoDisableTime = valueText()
        autoDisableTime.setText(minutesLabel(Settings.autoDisableMinutes(activity)))
        autoDisableTimeRow = textRow(activity.getString(R.string.auto_disable_time),
            autoDisableTime, true) { chooseAutoDisableTime() }
        content.addView(autoDisableTimeRow)
        content.addView(separator())

        notification = styledSwitch()
        notification.setChecked(Settings.showNotification(activity))
        notification.setOnCheckedChangeListener { _, isChecked ->
            if (!ignoreNotification) callbacks.onNotificationChanged(isChecked)
        }
        content.addView(switchRow(activity.getString(R.string.notification_setting),
            notification))
        content.addView(separator())

        screenOff = styledSwitch()
        screenOff.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreScreenOff) return@setOnCheckedChangeListener
            if (isChecked && !xposedActive) {
                ignoreScreenOff = true
                screenOff.isChecked = false
                ignoreScreenOff = false
                toast(activity.getString(R.string.toast_xposed_required))
                return@setOnCheckedChangeListener
            }
            setScreenOff(isChecked)
        }
        content.addView(switchRow(activity.getString(R.string.screen_off_title),
            screenOff))

        screenOffHint = Ui.text(activity,
            activity.getString(R.string.screen_off_requires_xposed),
            12f, p.error, Typeface.NORMAL)
        screenOffHint.setPadding(0, 0, 0, Ui.dp(activity, 10))
        screenOffHint.visibility = View.GONE
        content.addView(screenOffHint)

        updateAutoDisableTimeRow()

        section(content, R.string.privacy)

        hideUid = styledSwitch()
        hideUid.setChecked(Settings.hideUid(activity))
        hideUid.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreHideUid) return@setOnCheckedChangeListener
            Settings.setHideUid(activity, isChecked)
        }
        content.addView(switchRow(activity.getString(R.string.hide_uid), hideUid))
        content.addView(separator())

        hideActiveUid = styledSwitch()
        hideActiveUid.setChecked(Settings.hideActiveUid(activity))
        hideActiveUid.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreHideActiveUid) return@setOnCheckedChangeListener
            Settings.setHideActiveUid(activity, isChecked)
            callbacks.onPrivacyChanged()
        }
        content.addView(switchRow(activity.getString(R.string.hide_active_uid),
            hideActiveUid))
        content.addView(separator())

        hideNotificationUid = styledSwitch()
        hideNotificationUid.setChecked(Settings.hideNotificationUid(activity))
        hideNotificationUid.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreHideNotificationUid) return@setOnCheckedChangeListener
            Settings.setHideNotificationUid(activity, isChecked)
            callbacks.onPrivacyChanged()
        }
        content.addView(switchRow(activity.getString(R.string.hide_notification_uid),
            hideNotificationUid))
        content.addView(separator())

        hideWalletUid = styledSwitch()
        hideWalletUid.setChecked(Settings.hideWalletUid(activity))
        hideWalletUid.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreHideWalletUid) return@setOnCheckedChangeListener
            Settings.setHideWalletUid(activity, isChecked)
            callbacks.onPrivacyChanged()
        }
        content.addView(switchRow(activity.getString(R.string.hide_wallet_uid),
            hideWalletUid))
        content.addView(separator())

        hideLogUid = styledSwitch()
        hideLogUid.setChecked(Settings.hideLogUid(activity))
        hideLogUid.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreHideLogUid) return@setOnCheckedChangeListener
            Settings.setHideLogUid(activity, isChecked)
            callbacks.onHideLogUidChanged(isChecked)
        }
        content.addView(switchRow(activity.getString(R.string.hide_log_uid), hideLogUid))

        section(content, R.string.access)

        rootValue = valueText()
        rootValue.setText(R.string.root_checking)
        rootRow = textRow(activity.getString(R.string.root_access),
            rootValue, true) { requestRoot() }
        content.addView(rootRow)
        content.addView(separator())

        xposedValue = valueText()
        xposedValue.setText(R.string.xposed_checking)
        content.addView(textRow(activity.getString(R.string.xposed_title),
            xposedValue, true) { onXposedClick() })
        content.addView(separator())

        walletValue = valueText()
        walletValue.setText(R.string.unknown)
        content.addView(textRow(activity.getString(R.string.wallet_default),
            walletValue, true) { callbacks.onWalletRole() })

        section(content, R.string.data_section)

        content.addView(textRow(activity.getString(R.string.import_cards),
            null, true) { callbacks.onImportCards() })
        content.addView(separator())
        content.addView(textRow(activity.getString(R.string.export_cards),
            null, true) { callbacks.onExportCards() })

        section(content, R.string.diagnostics)

        logLevelValue = valueText()
        logLevelValue.setText(logLevelLabel(Settings.logLevel(activity)))
        content.addView(textRow(activity.getString(R.string.log_level),
            logLevelValue, true) { chooseLogLevel() })
        content.addView(separator())

        content.addView(textRow(activity.getString(R.string.logs_title),
            null, true) { openLogs() })
        content.addView(separator())

        content.addView(textRow(activity.getString(R.string.device_info),
            null, true) { openDeviceInfo() })

        section(content, R.string.about)

        val version = valueText()
        version.setText(versionName())
        content.addView(textRow(activity.getString(R.string.version), version, false, null))
    }

    fun getView(): View {
        return root
    }

    fun resetScroll() {
        scroll.clearFocus()
        scroll.post { scroll.fullScroll(View.FOCUS_UP) }
        scroll.postDelayed({ scroll.fullScroll(View.FOCUS_UP) }, 250L)
    }

    fun scrollPosition(): Int {
        return scroll.scrollY
    }

    fun restoreScroll(position: Int) {
        val target = position.coerceAtLeast(0)
        scroll.clearFocus()
        scroll.post { scroll.scrollTo(0, target) }
        scroll.postDelayed({ scroll.scrollTo(0, target) }, 180L)
    }

    fun refresh() {
        Thread {
            val screen = NfcController.getScreenOff()
            val rootInfo = NfcController.rootInfo()
            val xposedInfo = NfcController.xposedInfo(activity)
            ui.post {
                updateXposed(xposedInfo)
                val effectiveScreenOff = screen && xposedActive
                callbacks.onScreenOffChanged(effectiveScreenOff)
                ignoreScreenOff = true
                screenOff.setChecked(effectiveScreenOff)
                ignoreScreenOff = false

                ignoreAutoDisable = true
                autoDisable.setChecked(Settings.autoDisable(activity))
                ignoreAutoDisable = false
                autoDisableTime.setText(minutesLabel(Settings.autoDisableMinutes(activity)))
                updateAutoDisableTimeRow()

                ignoreNotification = true
                notification.setChecked(Settings.showNotification(activity))
                ignoreNotification = false

                ignoreHideUid = true
                hideUid.setChecked(Settings.hideUid(activity))
                ignoreHideUid = false

                ignoreHideActiveUid = true
                hideActiveUid.setChecked(Settings.hideActiveUid(activity))
                ignoreHideActiveUid = false

                ignoreHideNotificationUid = true
                hideNotificationUid.setChecked(Settings.hideNotificationUid(activity))
                ignoreHideNotificationUid = false

                ignoreHideWalletUid = true
                hideWalletUid.setChecked(Settings.hideWalletUid(activity))
                ignoreHideWalletUid = false

                ignoreHideLogUid = true
                hideLogUid.setChecked(Settings.hideLogUid(activity))
                ignoreHideLogUid = false

                updateRoot(rootInfo)
                updateWalletStatus()
                refreshLogLevel()
            }
        }.start()
    }

    private fun updateRoot(info: NfcController.RootInfo) {
        rootValue.setText(if (info.granted) R.string.root_granted else R.string.root_not_granted)
        rootValue.setTextColor(if (info.granted) p.primary else p.error)
        rootRow.setEnabled(true)
        rootRow.setAlpha(1f)
    }

    private fun updateXposed(info: NfcController.XposedInfo) {
        xposedAvailable = info.available
        xposedActive = info.available && "active" == info.state
        if (!info.available) {
            xposedValue.setText(R.string.xposed_not_installed)
            xposedValue.setTextColor(p.onSurfaceVariant)
        } else if (xposedActive) {
            xposedValue.setText(R.string.xposed_active)
            xposedValue.setTextColor(p.primary)
        } else if ("enabled" == info.state) {
            xposedValue.setText(R.string.xposed_enabled)
            xposedValue.setTextColor(p.onSurfaceVariant)
        } else {
            xposedValue.setText(R.string.xposed_not_enabled)
            xposedValue.setTextColor(p.error)
        }
        updateScreenOffAvailability()
    }

    private fun updateScreenOffAvailability() {
        screenOff.setEnabled(xposedActive)
        screenOff.setAlpha(if (xposedActive) 1f else 0.45f)
        screenOffHint.visibility = if (xposedActive) View.GONE else View.VISIBLE
        if (!xposedActive) {
            ignoreScreenOff = true
            screenOff.setChecked(false)
            ignoreScreenOff = false
        }
    }

    private fun onXposedClick() {
        if (xposedAvailable) callbacks.onOpenXposed()
        else toast(activity.getString(R.string.toast_xposed_missing))
    }

    private fun requestRoot() {
        rootRow.setEnabled(false)
        rootRow.setAlpha(0.6f)
        rootValue.setText(R.string.root_requesting)
        rootValue.setTextColor(p.onSurfaceVariant)
        Logs.info("ROOT", "manual access request")
        Thread {
            val info = NfcController.rootInfo()
            val xposedInfo = NfcController.xposedInfo(activity)
            Logs.info("ROOT", if (info.granted) "access granted" else "access not granted")
            ui.post {
                updateRoot(info)
                updateXposed(xposedInfo)
                refreshLogLevel()
                toast(activity.getString(if (info.granted)
                    R.string.toast_root_granted else R.string.toast_root_missing))
            }
        }.start()
    }

    @SuppressLint("InlinedApi")
    private fun updateWalletStatus() {
        if (Build.VERSION.SDK_INT < 29) {
            walletValue.setText(R.string.wallet_role_unavailable)
            walletValue.setTextColor(p.onSurfaceVariant)
            return
        }
        val manager = activity.getSystemService(RoleManager::class.java)
        if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_WALLET)) {
            walletValue.setText(R.string.wallet_role_unavailable)
            walletValue.setTextColor(p.onSurfaceVariant)
            return
        }
        val held = manager.isRoleHeld(RoleManager.ROLE_WALLET)
        walletValue.setText(if (held)
            R.string.wallet_role_set else R.string.wallet_role_not_set)
        walletValue.setTextColor(if (held) p.primary else p.onSurfaceVariant)
    }

    private fun chooseTheme(valueView: TextView) {
        val current = Settings.theme(activity)
        ActionSheet.show(activity, p, activity.getString(R.string.theme),
            option(R.string.theme_system, "system", current, valueView, true),
            option(R.string.theme_light, "light", current, valueView, true),
            option(R.string.theme_dark, "dark", current, valueView, true))
    }

    private fun chooseLanguage(valueView: TextView) {
        val current = Settings.language(activity)
        ActionSheet.show(activity, p, activity.getString(R.string.language),
            option(R.string.language_system, "system", current, valueView, false),
            option(R.string.language_en, "en", current, valueView, false),
            option(R.string.language_ru, "ru", current, valueView, false))
    }

    private fun option(labelRes: Int, value: String, current: String?,
                       valueView: TextView, theme: Boolean): ActionSheet.Item {
        val label = activity.getString(labelRes)
        return ActionSheet.Item(label, 0, p.onSurface, value == current, Runnable {
            if (theme) {
                Settings.setTheme(activity, value)
            } else {
                Settings.setLanguage(activity, value)
            }
            valueView.setText(label)
            if (theme) callbacks.onThemeChanged()
            else callbacks.onLanguageChanged()
        })
    }

    private fun chooseLogLevel() {
        val current = Settings.logLevel(activity)
        ActionSheet.show(activity, p, activity.getString(R.string.logging),
            logOption(R.string.log_level_off, Logs.OFF, current),
            logOption(R.string.log_level_error, Logs.ERROR, current),
            logOption(R.string.log_level_info, Logs.INFO, current),
            logOption(R.string.log_level_debug, Logs.DEBUG, current))
    }

    private fun logOption(labelRes: Int, level: Int, current: Int): ActionSheet.Item {
        val label = activity.getString(labelRes)
        return ActionSheet.Item(label, 0, p.onSurface, level == current, Runnable {
            Settings.setLogLevel(activity, level)
            Logs.setLevel(level)
            logLevelValue.setText(label)
            refreshLogLevel()
        })
    }

    private fun openLogs() {
        LogsDialog.show(activity, p, Runnable { refreshLogLevel() })
    }

    private fun openDeviceInfo() {
        DeviceInfoDialog.show(activity, p)
    }

    private fun refreshLogLevel() {
        logLevelValue.setText(logLevelLabel(Settings.logLevel(activity)))
    }

    private fun themeLabel(value: String?): String {
        if ("light" == value) return activity.getString(R.string.theme_light)
        if ("dark" == value) return activity.getString(R.string.theme_dark)
        return activity.getString(R.string.theme_system)
    }

    private fun languageLabel(value: String?): String {
        if ("en" == value) return activity.getString(R.string.language_en)
        if ("ru" == value) return activity.getString(R.string.language_ru)
        return activity.getString(R.string.language_system)
    }

    private fun logLevelLabel(level: Int): String {
        return when (level) {
            Logs.OFF -> activity.getString(R.string.log_level_off)
            Logs.ERROR -> activity.getString(R.string.log_level_error)
            Logs.DEBUG -> activity.getString(R.string.log_level_debug)
            else -> activity.getString(R.string.log_level_info)
        }
    }

    private fun valueText(): TextView {
        val v = Ui.text(activity, "", 13f, p.onSurfaceVariant, Typeface.NORMAL)
        v.setSingleLine(true)
        v.setEllipsize(TextUtils.TruncateAt.END)
        v.setGravity(Gravity.END)
        return v
    }

    private fun textRow(title: String, value: TextView?, chevron: Boolean,
                        action: (() -> Unit)?): View {
        val row = Ui.row(activity)
        row.setMinimumHeight(Ui.dp(activity, 56f))
        row.setPadding(0, Ui.dp(activity, 14f), 0, Ui.dp(activity, 14f))
        if (action != null) {
            row.setBackground(Ui.ripple(p.onSurface,
                Ui.shape(activity, Color.TRANSPARENT, 12f)))
        }

        val label = Ui.text(activity, title, 15f, p.onSurface, Typeface.NORMAL)
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        label.setLayoutParams(Ui.llp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(label)

        if (value != null) {
            value.setPadding(Ui.dp(activity, 12f), 0, 0, 0)
            value.setMaxWidth(Ui.dp(activity, 210f))
            row.addView(value)
        }

        if (chevron) {
            val icon = Ui.icon(activity, R.drawable.ic_chevron,
                p.onSurfaceVariant, 18)
            val iconLp = Ui.llp(
                Ui.dp(activity, 18f), Ui.dp(activity, 18f))
            iconLp.leftMargin = Ui.dp(activity, 6f)
            row.addView(icon, iconLp)
        }

        if (action != null) row.setOnClickListener { action() }
        return row
    }

    private fun switchRow(title: String, control: Switch): View {
        val row = Ui.row(activity)
        row.setGravity(Gravity.CENTER_VERTICAL)
        row.setMinimumHeight(Ui.dp(activity, 56f))
        row.setPadding(0, Ui.dp(activity, 8f), 0, Ui.dp(activity, 8f))
        row.setBackground(Ui.ripple(p.onSurface,
            Ui.shape(activity, Color.TRANSPARENT, 12f)))

        val label = Ui.text(activity, title, 15f, p.onSurface, Typeface.NORMAL)
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        label.setLayoutParams(Ui.llp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(label)
        row.addView(control)
        row.setOnClickListener { if (control.isEnabled) control.toggle() }
        return row
    }

    private fun styledSwitch(): Switch {
        val sw = Switch(activity)
        sw.setFocusable(false)
        sw.setFocusableInTouchMode(false)
        sw.setThumbTintList(ColorStateList.valueOf(p.primary))
        sw.setTrackTintList(ColorStateList.valueOf(Ui.alpha(p.primary, 80)))
        return sw
    }

    private fun section(parent: LinearLayout, titleRes: Int) {
        val label = Ui.text(activity, activity.getString(titleRes),
            11f, p.onSurfaceVariant, Typeface.BOLD)
        label.setAllCaps(true)
        label.setLetterSpacing(0.12f)
        label.setPadding(0, Ui.dp(activity, 26f), 0, Ui.dp(activity, 6f))
        parent.addView(label)
    }

    private fun separator(): View {
        val divider = Ui.divider(activity, Ui.alpha(p.outline, 35))
        divider.setLayoutParams(LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 1f).coerceAtLeast(1)))
        return divider
    }

    private fun updateAutoDisableTimeRow() {
        val enabled = autoDisable.isChecked
        autoDisableTimeRow.setEnabled(enabled)
        autoDisableTimeRow.setAlpha(if (enabled) 1f else 0.45f)
    }

    private fun chooseAutoDisableTime() {
        if (!autoDisable.isChecked) return
        MinutesDialog.show(activity, p, Settings.autoDisableMinutes(activity)) { minutes ->
            Settings.setAutoDisableMinutes(activity, minutes)
            autoDisableTime.setText(minutesLabel(minutes))
            if (Settings.autoDisable(activity)
                && Uid.valid(Settings.selectedUid(activity))) {
                AutoDisable.schedule(activity)
            }
        }
    }

    private fun minutesLabel(minutes: Int): String {
        return activity.getString(R.string.auto_disable_minutes, minutes)
    }

    private fun setScreenOff(on: Boolean) {
        if (on && !xposedActive) {
            toast(activity.getString(R.string.toast_xposed_required))
            return
        }
        Logs.info("NFC", "screen-off " + (if (on) "enabled" else "disabled"))
        Thread {
            NfcController.setScreenOff(on)
            ui.post {
                callbacks.onScreenOffChanged(on)
                refreshLogLevel()
                toast(activity.getString(
                    if (on) R.string.toast_screen_on else R.string.toast_screen_off))
            }
        }.start()
    }

    private fun versionName(): String {
        return try {
            activity.getPackageManager()
                .getPackageInfo(activity.getPackageName(), 0).versionName ?: "?"
        } catch (ignored: Exception) {
            "?"
        }
    }

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }
}
