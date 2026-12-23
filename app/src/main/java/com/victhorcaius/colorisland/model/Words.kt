/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

import java.util.Locale

/**
 * A short text of a card, in the language the app was set to: Vietnamese when that is chosen, English otherwise. For texts
 * that are made where no resources are at hand; everything else is in res/values
 */
internal fun say(vi: String, en: String): String = if (Locale.getDefault().language == "vi") vi else en
