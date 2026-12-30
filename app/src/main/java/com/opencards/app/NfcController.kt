// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.util.Log

import java.io.File
import java.util.Locale

object NfcController {
    const val DEFAULT_UID = "08000000"
    private const val TAG = "NfcController"
    private val UID_LENGTHS = setOf(4, 7, 10)
    private val BYTE = Regex("""\\x([0-9a-fA-F]{2})""")

    class RootInfo internal constructor(
        val granted: Boolean,
        val suPath: String,
        val identity: String,
        val manager: String
    )

    class XposedInfo internal constructor(
        val available: Boolean,
        val name: String,
        val version: String,
        val packageName: String?,
        val state: String
    )

    /**
     * Opening the root shell is what makes Magisk, KernelSU or APatch show
     * their permission prompt on a fresh install.
     */
    fun requestRoot(): RootInfo = rootInfo()

    fun rootInfo(): RootInfo {
        val out = RootShell.run(
            "id 2>/dev/null; echo __NFCUID_SU__; command -v su 2>/dev/null; " +
                "echo __NFCUID_MANAGER__; " +
                "if command -v magisk >/dev/null 2>&1; then " +
                "echo MAGISK:\$(magisk -v 2>/dev/null); " +
                "elif [ -x /data/adb/magisk/magisk ]; then " +
                "echo MAGISK:\$(/data/adb/magisk/magisk -v 2>/dev/null); " +
                "elif [ -d /data/adb/magisk ]; then echo MAGISK; " +
                "elif command -v ksud >/dev/null 2>&1; then " +
                "echo KSU:\$(ksud -V 2>/dev/null); " +
                "elif [ -x /data/adb/ksu/bin/ksud ]; then " +
                "echo KSU:\$(/data/adb/ksu/bin/ksud -V 2>/dev/null); " +
                "elif [ -d /data/adb/ksu ]; then echo KSU; " +
                "elif command -v apd >/dev/null 2>&1; then echo APATCH; " +
                "elif [ -x /data/adb/ap/bin/apd ] || [ -d /data/adb/ap ]; then " +
                "echo APATCH; else echo UNKNOWN; fi"
        )
        val suMarker = out.indexOf("__NFCUID_SU__")
        val managerMarker = out.indexOf("__NFCUID_MANAGER__")
        val identity = if (suMarker < 0) out.trim()
        else out.substring(0, suMarker).trim()
        var su = ""
        if (suMarker >= 0) {
            val end = if (managerMarker < 0) out.length else managerMarker
            su = out.substring(suMarker + "__NFCUID_SU__".length, end).trim()
            val newline = su.indexOf('\n')
            if (newline >= 0) su = su.substring(0, newline).trim()
        }
        val rawManager = if (managerMarker < 0) ""
        else out.substring(managerMarker + "__NFCUID_MANAGER__".length).trim()
        val granted = identity.contains("uid=0")
        return RootInfo(granted, su, identity, formatRootManager(rawManager))
    }

    private fun formatRootManager(raw: String): String {
        if (raw.isEmpty()) return ""
        if (raw == "MAGISK") return "Magisk"
        if (raw == "KSU") return "KernelSU"
        if (raw.startsWith("MAGISK:")) {
            var version = raw.substring("MAGISK:".length)
            val colon = version.indexOf(':')
            if (colon >= 0) version = version.substring(0, colon)
            version = version.trim()
            return if (version.isEmpty()) "Magisk" else "Magisk $version"
        }
        if (raw.startsWith("KSU:")) {
            var version = raw.substring("KSU:".length).trim()
            val newline = version.indexOf('\n')
            if (newline >= 0) version = version.substring(0, newline).trim()
            return if (version.isEmpty()) "KernelSU" else "KernelSU $version"
        }
        if (raw.startsWith("APATCH")) return "APatch"
        if (raw.startsWith("UNKNOWN")) return "Unknown"
        return raw
    }

    fun halPid(): String {
        var out = RootShell.run(
            "for n in android.hardware.nfc-service.sec " +
                "android.hardware.nfc-service " +
                "android.hardware.nfc@1.2-service " +
                "android.hardware.nfc@1.1-service " +
                "android.hardware.nfc@1.0-service " +
                "android.hardware.nfc@1.2-service-qti " +
                "nfc_hal vendor.nfc; do " +
                "p=\$(pidof \$n 2>/dev/null | awk '{print \$1}'); " +
                "[ -n \"\$p\" ] && { echo \$p; exit; }; done; " +
                "ps -A -o PID,NAME,ARGS 2>/dev/null | grep -i nfc " +
                "| grep -v -E 'com.android.nfc|opencards|grep' " +
                "| awk 'NR==1{print \$1}'"
        ).trim()
        if (out.isEmpty()) return ""
        val newline = out.indexOf('\n')
        if (newline >= 0) out = out.substring(0, newline).trim()
        return out
    }

    fun nfcOnline(): Boolean {
        val state = RootShell.run("dumpsys nfc 2>/dev/null | grep -m1 'mState='").trim()
        if (!state.contains("mState=on")) return false
        val initialized = RootShell.run("getprop nfc.initialized").trim()
        return initialized.isEmpty() || initialized == "true"
    }

    private fun applyPacket(c: Context, packet: String, tag: String): Boolean {
        try {
            val dex = ensureAsset(c, "nci.dex")
            val out = RootShell.run(
                "CLASSPATH='" + dex.absolutePath +
                    "' /system/bin/app_process /system/bin Nci " + packet
            )
            Log.d(TAG, "$tag: $out")
            return out.contains("ok=1")
        } catch (e: Exception) {
            Log.w(TAG, "$tag failed", e)
            return false
        }
    }

    fun applyUid(c: Context, uid: String): Boolean {
        val ok = applyPacket(c, Uid.setPacket(uid), "apply")
        if (ok) {
            AutoDisable.schedule(c)
            EmulationNotification.show(c, uid)
        }
        return ok
    }

    fun resetUid(c: Context): Boolean {
        val ok = applyPacket(c, Uid.setPacket(DEFAULT_UID), "reset")
        if (ok) {
            AutoDisable.cancel(c)
            EmulationNotification.cancel(c)
        }
        return ok
    }

    fun readUid(c: Context): String? {
        try {
            val dex = ensureAsset(c, "nci.dex")
            val script = ensureAsset(c, "getuid.sh")
            val out = RootShell.run(
                "NCI_DEX='" + dex.absolutePath +
                    "' sh '" + script.absolutePath + "'"
            )
            Log.d(TAG, "read: $out")
            return parseUid(out)
        } catch (e: Exception) {
            Log.w(TAG, "read failed", e)
            return null
        }
    }

    fun getScreenOff(): Boolean =
        RootShell.run("getprop persist.nfcuid.screenoff").trim() != "0"

    fun setScreenOff(on: Boolean) {
        RootShell.run("setprop persist.nfcuid.screenoff " + (if (on) "1" else "0"))
    }

    fun xposedInfo(c: Context): XposedInfo {
        val state = xposedState(c)
        val pkg = xposedManagerPackage(c)
        val props = xposedModuleProps(c)
        var name = "Xposed"
        var version = ""
        for (rawLine in props.split("\n")) {
            val line = rawLine.trim()
            if (line.startsWith("name=") && line.length > 5) {
                name = line.substring(5).trim()
            } else if (line.startsWith("version=") && line.length > 8) {
                version = line.substring(8).trim()
            }
        }
        val available = pkg != null || props.isNotEmpty()
        return XposedInfo(available, name, version, pkg, state)
    }

    private fun xposedManagerPackage(c: Context): String? {
        val out = RootShell.run("pm list packages 2>/dev/null")
        for (rawLine in out.split("\n")) {
            val line = rawLine.trim()
            if (!line.startsWith("package:")) continue
            val pkg = line.substring("package:".length).trim()
            if (!isXposedManagerName(pkg)) continue
            val resolved = RootShell.run(
                "cmd package resolve-activity --brief" +
                    " -a android.intent.action.MAIN" +
                    " -c android.intent.category.LAUNCHER" +
                    " -p " + pkg + " 2>/dev/null"
            ).trim()
            if (resolved.contains("/")) return pkg
        }
        return null
    }

    fun openXposed(c: Context): Boolean {
        val pkg = xposedManagerPackage(c)
        if (pkg != null) {
            val resolved = RootShell.run(
                "cmd package resolve-activity --brief" +
                    " -a android.intent.action.MAIN" +
                    " -c android.intent.category.LAUNCHER" +
                    " -p " + pkg + " 2>/dev/null"
            ).trim()
            val component = lastComponent(resolved)
            if (component != null && amStart("-n $component")) return true
        }

        val categories = arrayOf(
            "org.matrix.vector.manager.LAUNCH_MANAGER",
            "org.lsposed.manager.LAUNCH_MANAGER",
            "io.github.lsposed.manager.LAUNCH_MANAGER",
            "org.lsposed.lspatch.LAUNCH_MANAGER"
        )
        for (category in categories) {
            if (amStart(
                    "-c " + category +
                        " com.android.shell/.BugreportWarningActivity"
                )
            ) {
                return true
            }
        }
        return false
    }

    private fun isXposedManagerName(pkg: String): Boolean {
        if (pkg == "io.github.revenge.xposed" ||
            pkg == "io.github.lsposed.disableflagsecure"
        ) {
            return false
        }
        return pkg.contains("lsposed") ||
            pkg.contains("vector.manager") ||
            pkg.contains("lspatch") ||
            pkg.contains("xposed.manager")
    }

    private fun xposedModuleProps(c: Context): String {
        return RootShell.run(
            "if [ -d /data/adb/lspd ]; then echo name=Xposed; fi; " +
                "for d in /data/adb/modules/*; do " +
                "if [ -f \"\$d/manager.apk\" ] || [ -f \"\$d/daemon.apk\" ]" +
                " || echo \"\$d\" | grep -qiE 'lsposed|vector'; then " +
                "grep -E '^(name|version)=' \"\$d/module.prop\" 2>/dev/null; " +
                "fi; done"
        ).trim()
    }

    private fun lastComponent(resolved: String): String? {
        var component: String? = null
        for (rawLine in resolved.split("\n")) {
            val line = rawLine.trim()
            if (line.contains("/")) component = line
        }
        return component
    }

    private fun amStart(args: String): Boolean {
        val out = RootShell.run("/system/bin/am start -W $args 2>&1")
        return out.contains("Status: ok") || out.contains("Activity: ")
    }

    private fun xposedState(c: Context): String {
        val pkg = c.packageName
        val modules = RootShell.run(
            "/data/adb/lspd/cli modules ls --json 2>/dev/null"
        )
        val pos = modules.indexOf("\"PACKAGE\": \"$pkg\"")
        if (pos >= 0) {
            var status = "enabled"
            val sp = modules.indexOf("\"STATUS\": \"", pos)
            if (sp >= 0) {
                val end = modules.indexOf('"', sp + 11)
                if (end > sp + 11) status = modules.substring(sp + 11, end)
            }
            if (status != "enabled") return "disabled"
            val scope = RootShell.run(
                "/data/adb/lspd/cli scope ls $pkg --json 2>/dev/null"
            )
            return if (scope.contains("\"APP_PACKAGE\": \"com.android.nfc\""))
                "active" else "enabled"
        }

        // Fallback for older Xposed manager versions without the CLI.
        val cmd = "DB=/data/adb/lspd/config/modules_config.db; " +
            "if [ ! -f \"\$DB\" ]; then echo missing; exit 0; fi; " +
            "MID=\$(sqlite3 \"\$DB\" \"SELECT mid FROM modules WHERE module_pkg_name='$pkg' LIMIT 1;\" 2>/dev/null); " +
            "if [ -z \"\$MID\" ]; then echo missing; exit 0; fi; " +
            "EN=\$(sqlite3 \"\$DB\" \"SELECT enabled FROM modules WHERE mid=\$MID;\" 2>/dev/null); " +
            "SC=\$(sqlite3 \"\$DB\" \"SELECT count(*) FROM scope WHERE mid=\$MID AND app_pkg_name='com.android.nfc';\" 2>/dev/null); " +
            "echo \"enabled=\$EN scope=\$SC\""
        val out = RootShell.run(cmd).trim()
        if (out.contains("enabled=1") && out.contains("scope=1")) return "active"
        if (out.contains("enabled=1")) return "enabled"
        if (out.contains("enabled=0")) return "disabled"
        return "missing"
    }

    private fun ensureAsset(c: Context, name: String): File {
        val file = File(c.filesDir, name)
        c.assets.open(name).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (name.endsWith(".sh")) file.setExecutable(true, false)
        return file
    }

    private fun parseUid(output: String): String? {
        for (line in output.lineSequence()) {
            if (!line.contains("read(6")) continue
            val bytes = BYTE.findAll(line)
                .map { it.groupValues[1].toInt(16) }
                .toList()
            for (i in 0 until bytes.size - 1) {
                if (bytes[i] != 0x33) continue
                val length = bytes[i + 1]
                if (length in UID_LENGTHS && i + 2 + length <= bytes.size) {
                    val uid = StringBuilder()
                    for (j in 0 until length) {
                        uid.append(String.format(Locale.US, "%02X", bytes[i + 2 + j]))
                    }
                    return Uid.format(uid.toString())
                }
            }
        }
        return null
    }
}
