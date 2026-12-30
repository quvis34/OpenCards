// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the Disable button in the ongoing emulation notification. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null ||
            EmulationNotification.ACTION_DISABLE != intent.action
        ) {
            return
        }
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                Logs.init(app)
                val ok = NfcController.resetUid(app)
                if (ok) {
                    Settings.setSelectedUid(app, "")
                    EmulationNotification.cancel(app)
                    Logs.info("NFC", "disabled from notification")
                } else {
                    Logs.error("NFC", "notification disable failed")
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
