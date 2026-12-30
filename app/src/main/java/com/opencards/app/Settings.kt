// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.content.SharedPreferences

import java.util.UUID

object Settings {
    private const val PREF = "settings"
    private const val LANGUAGE = "language"
    private const val THEME = "theme"
    const val SELECTED_UID = "selected_uid"
    private const val HIDE_UID = "hide_uid"
    private const val HIDE_LOG_UID = "hide_log_uid"
    private const val HIDE_ACTIVE_UID = "hide_active_uid"
    private const val HIDE_NOTIFICATION_UID = "hide_notification_uid"
    private const val HIDE_WALLET_UID = "hide_wallet_uid"
    private const val SHOW_ACTIVE_PANEL = "show_active_panel"
    private const val LOG_LEVEL = "log_level"
    private const val AUTO_DISABLE = "auto_disable"
    private const val AUTO_DISABLE_MINUTES = "auto_disable_minutes"
    private const val AUTO_DISABLE_DUE = "auto_disable_due"
    private const val SHOW_NOTIFICATION = "show_notification"
    private const val SHORTCUT_TOKEN = "shortcut_token"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun edit(c: Context, update: SharedPreferences.Editor.() -> Unit) {
        val editor = prefs(c).edit()
        editor.update()
        editor.apply()
    }

    fun language(c: Context): String = prefs(c).getString(LANGUAGE, "system") ?: "system"

    fun setLanguage(c: Context, value: String?) = edit(c) { putString(LANGUAGE, value) }

    fun theme(c: Context): String = prefs(c).getString(THEME, "system") ?: "system"

    fun setTheme(c: Context, value: String?) = edit(c) { putString(THEME, value) }

    fun selectedUid(c: Context): String = prefs(c).getString(SELECTED_UID, "") ?: ""

    fun setSelectedUid(c: Context, value: String?) = edit(c) { putString(SELECTED_UID, value) }

    fun registerListener(c: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        prefs(c).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(c: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        prefs(c).unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun hideUid(c: Context): Boolean = prefs(c).getBoolean(HIDE_UID, true)

    fun setHideUid(c: Context, value: Boolean) = edit(c) { putBoolean(HIDE_UID, value) }

    fun hideActiveUid(c: Context): Boolean = prefs(c).getBoolean(HIDE_ACTIVE_UID, true)

    fun setHideActiveUid(c: Context, value: Boolean) = edit(c) { putBoolean(HIDE_ACTIVE_UID, value) }

    fun hideNotificationUid(c: Context): Boolean =
        prefs(c).getBoolean(HIDE_NOTIFICATION_UID, true)

    fun setHideNotificationUid(c: Context, value: Boolean) =
        edit(c) { putBoolean(HIDE_NOTIFICATION_UID, value) }

    fun hideWalletUid(c: Context): Boolean = prefs(c).getBoolean(HIDE_WALLET_UID, true)

    fun setHideWalletUid(c: Context, value: Boolean) =
        edit(c) { putBoolean(HIDE_WALLET_UID, value) }

    fun hideLogUid(c: Context): Boolean = prefs(c).getBoolean(HIDE_LOG_UID, false)

    fun setHideLogUid(c: Context, value: Boolean) = edit(c) { putBoolean(HIDE_LOG_UID, value) }

    fun showActivePanel(c: Context): Boolean = prefs(c).getBoolean(SHOW_ACTIVE_PANEL, false)

    fun setShowActivePanel(c: Context, value: Boolean) =
        edit(c) { putBoolean(SHOW_ACTIVE_PANEL, value) }

    fun logLevel(c: Context): Int {
        val value = prefs(c).getInt(LOG_LEVEL, Logs.INFO)
        return value.coerceIn(Logs.OFF, Logs.DEBUG)
    }

    fun setLogLevel(c: Context, value: Int) {
        edit(c) { putInt(LOG_LEVEL, value.coerceIn(Logs.OFF, Logs.DEBUG)) }
    }

    fun autoDisable(c: Context): Boolean = prefs(c).getBoolean(AUTO_DISABLE, true)

    fun setAutoDisable(c: Context, value: Boolean) = edit(c) { putBoolean(AUTO_DISABLE, value) }

    fun autoDisableMinutes(c: Context): Int =
        prefs(c).getInt(AUTO_DISABLE_MINUTES, 5).coerceIn(1, 1440)

    fun setAutoDisableMinutes(c: Context, value: Int) {
        edit(c) { putInt(AUTO_DISABLE_MINUTES, value.coerceIn(1, 1440)) }
    }

    fun autoDisableDue(c: Context): Long = prefs(c).getLong(AUTO_DISABLE_DUE, 0L)

    fun setAutoDisableDue(c: Context, value: Long) {
        edit(c) { putLong(AUTO_DISABLE_DUE, value.coerceAtLeast(0L)) }
    }

    fun showNotification(c: Context): Boolean =
        prefs(c).getBoolean(SHOW_NOTIFICATION, false)

    fun setShowNotification(c: Context, value: Boolean) =
        edit(c) { putBoolean(SHOW_NOTIFICATION, value) }

    /**
     * Secret used to authenticate intents sent to the exported shortcut
     * activity, so other apps cannot request an arbitrary UID.
     */
    @Synchronized
    fun shortcutToken(c: Context): String {
        val current = prefs(c).getString(SHORTCUT_TOKEN, "") ?: ""
        if (current.isNotEmpty()) return current
        val token = UUID.randomUUID().toString()
        edit(c) { putString(SHORTCUT_TOKEN, token) }
        return token
    }
}
