// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.util.Log

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

object RootShell {
    private const val TAG = "RootShell"
    private val LOCK = Any()
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    fun run(cmd: String): String {
        synchronized(LOCK) {
            try {
                ensure()
                val marker = "__NFCUID_" + UUID.randomUUID().toString().replace("-", "") + "__"
                val w = writer!!
                w.write(cmd)
                w.write("\n")
                w.write("printf '\\n%s\\n' $marker\n")
                w.flush()

                val out = StringBuilder()
                val r = reader!!
                var closed = false
                while (true) {
                    val line = r.readLine()
                    if (line == null) {
                        closed = true
                        break
                    }
                    if (marker == line) break
                    out.append(line).append('\n')
                }
                if (closed) close()
                return out.toString()
            } catch (e: Exception) {
                close()
                return "ERROR: " + e
            }
        }
    }

    private fun ensure() {
        val current = process
        if (current != null && current.isAlive) return
        close()
        val suPaths = arrayOf(
            "/debug_ramdisk/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "su"
        )
        var last: Exception? = null
        for (su in suPaths) {
            try {
                val builder = ProcessBuilder(su, "-c", "/system/bin/sh")
                builder.redirectErrorStream(true)
                val started = builder.start()
                process = started
                writer = BufferedWriter(
                    OutputStreamWriter(started.getOutputStream(), "UTF-8")
                )
                reader = BufferedReader(
                    InputStreamReader(started.getInputStream(), "UTF-8")
                )
                Log.d(TAG, "started persistent /system/bin/sh via $su")
                return
            } catch (e: Exception) {
                last = e
                close()
            }
        }
        throw last ?: IllegalStateException("su not found")
    }

    private fun close() {
        try {
            writer?.close()
        } catch (ignored: Exception) {
        }
        try {
            process?.destroy()
        } catch (ignored: Exception) {
        }
        process = null
        writer = null
        reader = null
    }
}
