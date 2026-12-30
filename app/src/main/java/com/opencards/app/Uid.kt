// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import java.util.Locale

object Uid {
    private val NON_HEX = Regex("[^0-9a-fA-F]")
    private val VALID_HEX_LENGTHS = setOf(8, 14, 20)
    private const val MASK = "########"

    fun normalize(value: String?): String =
        NON_HEX.replace(value.orEmpty(), "").uppercase(Locale.US)

    fun valid(value: String?): Boolean = normalize(value).length in VALID_HEX_LENGTHS

    fun format(value: String?): String = normalize(value).chunked(2).joinToString(":")

    fun mask(): String = MASK

    fun setPacket(value: String?): String {
        val hex = normalize(value)
        val length = hex.length / 2
        return "2002" + String.format(Locale.US, "%02X", 3 + length) +
            "0133" + String.format(Locale.US, "%02X", length) + hex
    }
}
