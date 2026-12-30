// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/**
 * Small in-memory diagnostic log. Messages are always English/ASCII so the
 * journal does not change language with the UI.
 */
object Logs {
    const val OFF = 0
    const val ERROR = 1
    const val INFO = 2
    const val DEBUG = 3

    private const val LIMIT = 400
    private val LOCK = Any()
    private val ENTRIES = ArrayList<Entry>()
    private val TIME = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val UID_PATTERN = Pattern.compile(
        "\\b[0-9A-F]{2}(?::[0-9A-F]{2}){3,9}\\b"
    )

    private var levelValue = INFO
    private var maskUids = false

    private class Entry(val time: String, val tag: String, val message: String)

    fun init(c: Context) {
        levelValue = Settings.logLevel(c)
        maskUids = Settings.hideLogUid(c)
    }

    fun setLevel(value: Int) {
        levelValue = value.coerceIn(OFF, DEBUG)
    }

    fun levelName(): String {
        return when (levelValue) {
            OFF -> "off"
            ERROR -> "error"
            DEBUG -> "debug"
            else -> "info"
        }
    }

    fun setMaskUids(value: Boolean) {
        maskUids = value
    }

    fun error(tag: String?, message: String?) {
        add(ERROR, tag, message)
    }

    fun info(tag: String?, message: String?) {
        add(INFO, tag, message)
    }

    fun debug(tag: String?, message: String?) {
        add(DEBUG, tag, message)
    }

    private fun add(severity: Int, tag: String?, message: String?) {
        if (levelValue == OFF || severity > levelValue) return
        val safeTag = ascii(tag)
        val safeMessage = ascii(message)
        synchronized(LOCK) {
            ENTRIES.add(Entry(TIME.format(Date()), safeTag, safeMessage))
            while (ENTRIES.size > LIMIT) ENTRIES.removeAt(0)
        }
    }

    fun count(): Int {
        synchronized(LOCK) {
            return ENTRIES.size
        }
    }

    fun clear() {
        synchronized(LOCK) {
            ENTRIES.clear()
        }
    }

    fun snapshot(maxLines: Int = LIMIT): String {
        if (maxLines <= 0) return ""
        synchronized(LOCK) {
            if (ENTRIES.isEmpty()) return ""
            val start = (ENTRIES.size - maxLines).coerceAtLeast(0)
            val out = StringBuilder()
            for (i in start until ENTRIES.size) {
                if (out.length > 0) out.append('\n')
                val entry = ENTRIES[i]
                out.append(entry.time).append("  ")
                    .append(entry.tag).append("  ")
                    .append(display(entry.message))
            }
            return out.toString()
        }
    }

    fun dump(): String {
        synchronized(LOCK) {
            val out = StringBuilder()
            out.append("OpenCards logs\n")
            out.append("level=").append(levelName())
                .append(" entries=").append(ENTRIES.size).append("\n\n")
            for (entry in ENTRIES) {
                out.append(entry.time).append("  ")
                    .append(entry.tag).append("  ")
                    .append(display(entry.message)).append('\n')
            }
            return out.toString()
        }
    }

    private fun display(message: String): String {
        if (!maskUids) return message
        return UID_PATTERN.matcher(message).replaceAll(Uid.mask())
    }

    private fun ascii(value: String?): String {
        if (value == null) return ""
        val out = StringBuilder(value.length)
        for (i in 0 until value.length) {
            val c = value[i]
            if (c == '\n' || c == '\r' || c == '\t') {
                out.append(' ')
            } else if (c.code >= 0x20 && c.code <= 0x7e) {
                out.append(c)
            } else {
                out.append('?')
            }
        }
        return out.toString()
    }
}
