/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList

/**
 * The language of the app and of the island. Android keeps the choice (it is the app language of the system settings) and
 * hands it to every part of the app at once, so nothing has to start again. English until the user chooses.
 */
object AppLanguage {
    const val ENGLISH = "en"
    const val VIETNAMESE = "vi"

    /** Names stay as they are in every language, or nobody would find their own. */
    val ALL = listOf(ENGLISH to "English", VIETNAMESE to "Tiếng Việt")

    fun of(configuration: Configuration): String =
        if (configuration.locales.get(0)?.language == VIETNAMESE) VIETNAMESE else ENGLISH

    /** The first start: English, whatever language the phone speaks. */
    fun start(context: Context) {
        quietly {
            val manager = context.getSystemService(LocaleManager::class.java)
            if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(ENGLISH)
        }
    }

    fun choose(context: Context, language: String) {
        runCatchingLogged("AppLanguage", "Language not changed") {
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
        }
    }
}
