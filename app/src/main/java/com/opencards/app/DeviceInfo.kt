// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.nfc.NfcAdapter
import android.os.Build

/**
 * Diagnostic snapshot intended to be copied and sent to the developer.
 * Labels stay in English so reports are consistent across UI languages.
 */
object DeviceInfo {
    fun collect(c: Context): String {
        val out = StringBuilder()
        fun add(label: String, value: String?) {
            if (value == null || value.trim().isEmpty()) return
            out.append(label).append(": ").append(value.trim()).append('\n')
        }

        val pkg = try {
            c.packageManager.getPackageInfo(c.packageName, 0)
        } catch (ignored: Exception) {
            null
        }
        val versionCode = if (pkg == null) {
            "?"
        } else if (Build.VERSION.SDK_INT >= 28) {
            pkg.longVersionCode.toString()
        } else {
            @Suppress("DEPRECATION")
            pkg.versionCode.toString()
        }
        add("App", c.getString(R.string.app_name) + " " + (pkg?.versionName ?: "?"))
        add("Package", c.packageName)
        add("Version code", versionCode)
        add("Android", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")")
        add("Security patch", Build.VERSION.SECURITY_PATCH)
        add("Device", (Build.MANUFACTURER + " " + Build.MODEL).trim())
        add("Product", Build.PRODUCT)
        add("Codename", Build.DEVICE)
        add("Board", Build.BOARD)
        add("Hardware", Build.HARDWARE)
        add("Bootloader", Build.BOOTLOADER)
        add("Build ID", Build.ID)
        add("Build display", Build.DISPLAY)
        add("Build type", Build.TYPE)
        add("Build tags", Build.TAGS)
        add("Fingerprint", Build.FINGERPRINT)
        if (Build.VERSION.SDK_INT >= 31) {
            add("SoC", (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL).trim())
        }
        add("ABI", Build.SUPPORTED_ABIS.joinToString(", "))
        add("Kernel", System.getProperty("os.version"))
        add("SELinux", RootShell.run("getenforce").trim())

        val metrics = c.resources.displayMetrics
        add("Screen", metrics.widthPixels.toString() + "x" + metrics.heightPixels +
            " @ " + metrics.densityDpi + " dpi")
        add("Locale", c.resources.configuration.locales[0]?.toString())

        val root = NfcController.rootInfo()
        add("Root", if (root.granted) "granted" else "not granted")
        add("Root manager", root.manager)
        add("su", root.suPath)

        val xposed = NfcController.xposedInfo(c)
        add("Xposed", if (!xposed.available) {
            "not installed"
        } else {
            listOf(xposed.name, xposed.version, "state=" + xposed.state)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        })
        add("Xposed manager package", xposed.packageName)

        val adapter = NfcAdapter.getDefaultAdapter(c)
        add("NFC adapter", when {
            adapter == null -> "not available"
            adapter.isEnabled -> "enabled"
            else -> "disabled"
        })
        add("NFC service", if (NfcController.nfcOnline()) "online" else "offline")
        add("NFC HAL PID", NfcController.halPid().ifEmpty { "not found" })
        return out.toString().trim()
    }
}
