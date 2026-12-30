// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Service
import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast

/** Applies or resets a card requested by a launcher shortcut. */
class ShortcutService : Service() {
    companion object {
        const val EXTRA_UID = "card_uid"
        const val EXTRA_NAME = "card_name"
        const val EXTRA_RESET = "card_reset"
        const val EXTRA_TOKEN = "shortcut_token"
        const val EXTRA_SHORTCUT_ID = "shortcut_id"
    }

    private val ui = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent.getStringExtra(EXTRA_TOKEN) != Settings.shortcutToken(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val reset = intent.getBooleanExtra(EXTRA_RESET, false)
        val uid = Uid.normalize(intent.getStringExtra(EXTRA_UID))
        val name = intent.getStringExtra(EXTRA_NAME)
        val shortcutId = intent.getStringExtra(EXTRA_SHORTCUT_ID)
        if (!reset && !Uid.valid(uid)) {
            stopSelf()
            return START_NOT_STICKY
        }

        Thread {
            val ok = if (reset) {
                NfcController.resetUid(this)
            } else {
                NfcController.applyUid(this, uid)
            }
            if (ok) {
                Settings.setSelectedUid(this, if (reset) "" else uid)
            }
            ui.post {
                if (ok) {
                    if (!shortcutId.isNullOrBlank()) {
                        getSystemService(ShortcutManager::class.java)
                            ?.reportShortcutUsed(shortcutId)
                    }
                    val label = if (name.isNullOrBlank()) Uid.format(uid) else name.trim()
                    Toast.makeText(
                        this,
                        if (reset) {
                            getString(R.string.toast_reset_done)
                        } else {
                            getString(R.string.toast_card_applied, label)
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        getString(
                            if (reset) R.string.toast_reset_failed
                            else R.string.toast_apply_failed
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                stopSelf()
            }
        }.start()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
