// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Tiny, invisible entry point used by launcher shortcuts and the Quick Settings tile.
 * The actual root work runs in [ShortcutService], so finishing this activity
 * immediately does not cancel the operation.
 */
class ShortcutHandlerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent
        if (source == null ||
            source.getStringExtra(ShortcutService.EXTRA_TOKEN) != Settings.shortcutToken(this)
        ) {
            finish()
            return
        }
        val service = Intent(this, ShortcutService::class.java)
        service.putExtras(source)
        service.setAction(source.action)
        try {
            startService(service)
        } catch (ignored: Exception) {
        }
        finish()
    }
}
