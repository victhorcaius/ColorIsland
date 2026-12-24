/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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

    /** Android keeps a language for each app since 13. Before that the app does it itself. */
    private val ownChoice = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

    private val _chosen = MutableStateFlow(ENGLISH)

    /** The choice on phones older than Android 13; the overlay has to follow it by itself. */
    val chosen: StateFlow<String> = _chosen

    /** The first start: English, whatever language the phone speaks. */
    fun start(context: Context) {
        quietly {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val manager = context.getSystemService(LocaleManager::class.java)
                if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(ENGLISH)
            } else {
                _chosen.value = kept(context)
                Locale.setDefault(Locale.forLanguageTag(_chosen.value))
            }
        }
    }

    /** [context] in the language of the app. It stays the same one where Android takes care of that. */
    fun speaking(context: Context): Context {
        if (!ownChoice) return context
        val own = Configuration()
        own.fontScale = 0f
        own.setLocales(LocaleList.forLanguageTags(kept(context)))
        return context.createConfigurationContext(own)
    }

    fun choose(activity: Activity, language: String) {
        runCatchingLogged("AppLanguage", "Language not changed") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
            } else if (language != kept(activity)) {
                store(activity).edit().putString(KEY, language).commit()
                start(activity)
                activity.recreate()
            }
        }
    }

    private fun kept(context: Context) = quietly { store(context).getString(KEY, null) } ?: ENGLISH
    private fun store(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)
    private const val KEY = "chosen"
}
