// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build

/**
 * Optional ongoing notification shown while a UID is applied. The expanded
 * notification has a Disable action that resets the controller immediately.
 */
object EmulationNotification {
    const val ACTION_DISABLE = "com.opencards.app.DISABLE"
    private const val CHANNEL = "emulation"
    private const val NOTIFICATION_ID = 4202

    fun sync(c: Context) {
        if (!Settings.showNotification(c)) {
            cancel(c)
            return
        }
        val uid = Uid.normalize(Settings.selectedUid(c))
        if (!Uid.valid(uid) || NfcController.DEFAULT_UID == uid) {
            cancel(c)
            return
        }
        show(c, uid)
    }

    fun show(c: Context, uid: String) {
        if (!Settings.showNotification(c)) {
            cancel(c)
            return
        }
        val normalized = Uid.normalize(uid)
        if (!Uid.valid(normalized) || NfcController.DEFAULT_UID == normalized) {
            cancel(c)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            cancel(c)
            return
        }

        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm == null) return
        ensureChannel(c, nm)

        var name: String? = null
        var hidden = Settings.hideNotificationUid(c)
        val cards = CardStore.load(c)
        for (card in cards) {
            if (normalized == Uid.normalize(card.uid)) {
                name = card.name
                hidden = hidden || card.hideUid
                break
            }
        }
        if (name == null || name.trim().isEmpty()) {
            name = c.getString(R.string.default_card_name)
        }
        val shownUid = if (hidden) Uid.mask() else Uid.format(normalized)

        val open = Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val openPi = PendingIntent.getActivity(c, 11, open, piFlags())

        val disable = Intent(c, NotificationActionReceiver::class.java)
            .setAction(ACTION_DISABLE)
        val disablePi = PendingIntent.getBroadcast(c, 12, disable, piFlags())

        val action = Notification.Action.Builder(
            Icon.createWithResource(c, R.drawable.ic_reset),
            c.getString(R.string.notification_disable),
            disablePi
        ).build()

        val notification = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_wave)
            .setContentTitle(c.getString(R.string.notification_title))
            .setContentText(c.getString(R.string.notification_text, name, shownUid))
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(action)
            .build()
        nm.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm != null) nm.cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel(c: Context, nm: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL,
            c.getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW
        )
        channel.setShowBadge(false)
        channel.setSound(null, null)
        channel.enableVibration(false)
        nm.createNotificationChannel(channel)
    }

    private fun piFlags(): Int {
        return PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
