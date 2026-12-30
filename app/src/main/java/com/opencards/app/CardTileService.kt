// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/**
 * Quick Settings tile. A single tap applies the currently selected card;
 * a quick double tap resets the controller to its defaults.
 */
class CardTileService : TileService() {
    companion object {
        private const val DOUBLE_TAP_MS = 420L
    }

    private val ui = Handler(Looper.getMainLooper())
    private var pendingApply: Runnable? = null
    private var lastClick = 0L

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onDestroy() {
        pendingApply?.let {
            ui.removeCallbacks(it)
            pendingApply = null
        }
        super.onDestroy()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onClick() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastClick < DOUBLE_TAP_MS) {
            lastClick = 0
            pendingApply?.let {
                ui.removeCallbacks(it)
                pendingApply = null
            }
            resetCard()
            return
        }

        lastClick = now
        pendingApply?.let { ui.removeCallbacks(it) }
        val runnable = Runnable { applySelectedCard() }
        pendingApply = runnable
        ui.postDelayed(runnable, 360L)
    }

    private fun applySelectedCard() {
        pendingApply = null
        val uid = Uid.normalize(Settings.selectedUid(this))
        if (!Uid.valid(uid)) {
            openApp()
            return
        }

        Thread {
            val ok = NfcController.applyUid(this, uid)
            if (ok) Settings.setSelectedUid(this, uid)
            ui.post {
                Toast.makeText(
                    this,
                    if (ok) {
                        getString(R.string.toast_card_applied, cardName(uid))
                    } else {
                        getString(R.string.toast_apply_failed)
                    },
                    Toast.LENGTH_SHORT
                ).show()
                updateTile()
            }
        }.start()
    }

    private fun resetCard() {
        Thread {
            val ok = NfcController.resetUid(this)
            if (ok) Settings.setSelectedUid(this, "")
            ui.post {
                Toast.makeText(
                    this,
                    getString(
                        if (ok) R.string.toast_reset_done else R.string.toast_reset_failed
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                updateTile()
            }
        }.start()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val uid = Uid.normalize(Settings.selectedUid(this))
        val active = Uid.valid(uid)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) cardName(uid) else getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_wave)
        tile.updateTile()
    }

    private fun cardName(uid: String): String {
        val cards = CardStore.load(this)
        for (card in cards) {
            if (uid == Uid.normalize(card.uid)) {
                if (card.name.trim().isNotEmpty()) return card.name.trim()
            }
        }
        return getString(R.string.app_name)
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val pending = PendingIntent.getActivity(
                    this, 2, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pending)
            } else {
                startActivityAndCollapse(intent)
            }
        } catch (ignored: Exception) {
        }
    }
}
