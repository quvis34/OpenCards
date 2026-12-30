// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

/** Keeps the launcher long-press menu in sync with the saved cards. */
object ShortcutSync {
    fun update(context: Context, cards: List<Card>) {
        val manager = context.getSystemService(ShortcutManager::class.java)
        if (manager == null) return

        try {
            val max = manager.maxShortcutCountPerActivity
            if (max <= 0) return

            val shortcuts = ArrayList<ShortcutInfo>()
            val cardLimit = (max - 1).coerceAtLeast(0)
            var index = 0
            for (card in cards) {
                if (index >= cardLimit) break
                if (!Uid.valid(card.uid)) continue

                var name = card.name.trim()
                if (name.isEmpty()) name = context.getString(R.string.default_card_name)
                val longLabel = if (card.hideUid) {
                    name
                } else {
                    name + " · " + Uid.format(card.uid)
                }

                val shortcutId = "card_" + index + "_" + Uid.normalize(card.uid)
                val intent = Intent(context, ShortcutHandlerActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(ShortcutService.EXTRA_TOKEN, Settings.shortcutToken(context))
                    .putExtra(ShortcutService.EXTRA_SHORTCUT_ID, shortcutId)
                    .putExtra(ShortcutService.EXTRA_UID, Uid.normalize(card.uid))
                    .putExtra(ShortcutService.EXTRA_NAME, name)

                shortcuts.add(
                    ShortcutInfo.Builder(context, shortcutId)
                        .setShortLabel(shortLabel(name))
                        .setLongLabel(longLabel)
                        .setIcon(Icon.createWithResource(context, R.drawable.ic_cards))
                        .setIntent(intent)
                        .build()
                )
                index++
            }

            val reset = Intent(context, ShortcutHandlerActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(ShortcutService.EXTRA_TOKEN, Settings.shortcutToken(context))
                .putExtra(ShortcutService.EXTRA_SHORTCUT_ID, "reset")
                .putExtra(ShortcutService.EXTRA_RESET, true)
            shortcuts.add(
                ShortcutInfo.Builder(context, "reset")
                    .setShortLabel(context.getString(R.string.reset))
                    .setLongLabel(context.getString(R.string.reset))
                    .setIcon(Icon.createWithResource(context, R.drawable.ic_reset))
                    .setIntent(reset)
                    .build()
            )

            manager.setDynamicShortcuts(shortcuts)
        } catch (ignored: Exception) {
            // Some launchers impose stricter limits or temporarily rate-limit updates.
        }
    }

    private fun shortLabel(value: String?): String {
        if (value == null) return ""
        val trimmed = value.trim()
        return if (trimmed.length > 40) trimmed.substring(0, 40) else trimmed
    }
}
