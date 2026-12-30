// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build

object ThemeManager {
    private const val SEED_COLOR = 0xFF3F6B4F.toInt()
    private const val ERROR_LIGHT = 0xFFB3261E.toInt()
    private const val ERROR_DARK = 0xFFF2B8B5.toInt()

    fun resolve(c: Context): Palette {
        val dark = when (Settings.theme(c)) {
            "dark" -> true
            "light" -> false
            else -> isNight(c.resources.configuration)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            dynamic(c, dark)?.let { return it }
        }
        return preset(dark)
    }

    private fun isNight(config: Configuration): Boolean =
        (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun dynamic(c: Context, dark: Boolean): Palette? {
        val neutral0 = sys(c, "system_neutral1_0")
        val neutral50 = sys(c, "system_neutral1_50")
        val neutral100 = sys(c, "system_neutral1_100")
        val neutral900 = sys(c, "system_neutral1_900")
        val accent100 = sys(c, "system_accent1_100")
        val accent200 = sys(c, "system_accent1_200")
        val accent700 = sys(c, "system_accent1_700")
        val accent900 = sys(c, "system_accent1_900")
        val variant100 = sys(c, "system_neutral2_100")
        val variant300 = sys(c, "system_neutral2_300")
        val variant500 = sys(c, "system_neutral2_500")
        val variant700 = sys(c, "system_neutral2_700")

        val required = intArrayOf(
            neutral0, neutral50, neutral100, neutral900,
            accent100, accent200, accent700, accent900,
            variant100, variant300, variant500, variant700
        )
        if (required.any { it == 0 }) return null

        return if (dark) {
            Palette(
                true, neutral900, neutral900, variant700,
                accent200, accent900, accent700,
                neutral100, variant300, variant500, ERROR_DARK
            )
        } else {
            Palette(
                false, neutral50, neutral0, variant100,
                accent700, neutral0, accent100,
                neutral900, variant700, variant500, ERROR_LIGHT
            )
        }
    }

    private fun preset(dark: Boolean): Palette {
        return if (dark) {
            Palette(
                true,
                0xFF121216.toInt(), 0xFF121216.toInt(), 0xFF242329.toInt(),
                blend(SEED_COLOR, Color.WHITE, 0.55f), 0xFF1A1A1A.toInt(),
                blend(SEED_COLOR, 0xFF121216.toInt(), 0.62f),
                0xFFE6E1E5.toInt(), 0xFFC9C5CE.toInt(), 0xFF918F99.toInt(), ERROR_DARK
            )
        } else {
            Palette(
                false,
                0xFFFDFBFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF0EDF4.toInt(),
                SEED_COLOR, 0xFFFFFFFF.toInt(),
                blend(SEED_COLOR, Color.WHITE, 0.82f),
                0xFF1B1B1F.toInt(), 0xFF5A5860.toInt(), 0xFF7A7780.toInt(), ERROR_LIGHT
            )
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun sys(c: Context, name: String): Int {
        val id = c.resources.getIdentifier(name, "color", "android")
        return if (id == 0) 0 else c.getColor(id)
    }

    private fun blend(a: Int, b: Int, amount: Float): Int {
        val red = (Color.red(a) + (Color.red(b) - Color.red(a)) * amount).toInt()
        val green = (Color.green(a) + (Color.green(b) - Color.green(a)) * amount).toInt()
        val blue = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * amount).toInt()
        return Color.rgb(red, green, blue)
    }
}
