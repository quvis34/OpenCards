// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.content.Context
import android.content.res.Configuration

import java.util.Locale

object LocaleHelper {
    fun wrap(base: Context): Context {
        val language = Settings.language(base)
        if (language == "system") return base
        val locale = Locale.forLanguageTag(language)
        Locale.setDefault(locale)
        val config = Configuration(base.getResources().getConfiguration())
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
