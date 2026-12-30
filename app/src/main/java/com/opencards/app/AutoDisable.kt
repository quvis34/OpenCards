// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Resets the active UID after the configured idle period. The alarm is
 * persisted by AlarmManager so the timeout still works after the app process
 * is killed.
 */
object AutoDisable {
    const val ACTION = "com.opencards.app.AUTO_DISABLE"
    private const val REQUEST_CODE = 4101

    fun schedule(c: Context) {
        if (!Settings.autoDisable(c)) {
            cancel(c)
            return
        }
        val due = System.currentTimeMillis() +
            Settings.autoDisableMinutes(c) * 60_000L
        Settings.setAutoDisableDue(c, due)
        scheduleAt(c, due)
    }

    @SuppressLint("MissingPermission")
    fun scheduleAt(c: Context, due: Long) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (am == null || due <= 0) return
        val pi = pending(c)
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pi)
            }
        } catch (ignored: Exception) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pi)
            } catch (ignoredFallback: Exception) {
            }
        }
    }

    fun cancel(c: Context) {
        Settings.setAutoDisableDue(c, 0L)
        val am = c.getSystemService(AlarmManager::class.java)
        if (am != null) {
            try {
                am.cancel(pending(c))
            } catch (ignored: Exception) {
            }
        }
    }

    /**
     * Restores the timer after an app update or process restart. If the stored
     * deadline is already in the past, the receiver resets immediately.
     */
    fun ensure(c: Context) {
        if (!Settings.autoDisable(c) || !Uid.valid(Settings.selectedUid(c))) {
            cancel(c)
            return
        }
        val due = Settings.autoDisableDue(c)
        val now = System.currentTimeMillis()
        if (due <= 0L) {
            schedule(c)
        } else if (due <= now) {
            val intent = Intent(c, AutoDisableReceiver::class.java).setAction(ACTION)
            c.sendBroadcast(intent)
        } else {
            scheduleAt(c, due)
        }
    }

    private fun pending(c: Context): PendingIntent {
        val intent = Intent(c, AutoDisableReceiver::class.java).setAction(ACTION)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(c, REQUEST_CODE, intent, flags)
    }
}
