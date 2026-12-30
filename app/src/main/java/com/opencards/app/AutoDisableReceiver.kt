// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Alarm target that drops the active UID after the auto-disable timeout. */
class AutoDisableReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null || AutoDisable.ACTION != intent.action) return
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                val due = Settings.autoDisableDue(app)
                val now = System.currentTimeMillis()
                if (due > now + 1500L) {
                    // A newer card was applied after this alarm was queued.
                    AutoDisable.scheduleAt(app, due)
                    return@Thread
                }
                if (!Settings.autoDisable(app)) {
                    AutoDisable.cancel(app)
                    return@Thread
                }
                if (!Uid.valid(Settings.selectedUid(app))) return@Thread

                Logs.init(app)
                Logs.info("NFC", "auto-disable timeout")
                val ok = NfcController.resetUid(app)
                if (ok) {
                    Settings.setSelectedUid(app, "")
                    Settings.setAutoDisableDue(app, 0L)
                    Logs.info("NFC", "auto-disabled")
                } else {
                    Logs.error("NFC", "auto-disable reset failed")
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
