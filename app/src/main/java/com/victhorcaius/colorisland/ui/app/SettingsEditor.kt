/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What was changed and not yet applied. It outlives a turn of the screen and a look at another app. */
private var draft by mutableStateOf<ColorIslandSettings?>(null)

/**
 * The settings as the screens of the app show them. A change is tried on the little phone there first; the real island hears
 * of it only once the user has said yes.
 */
@Stable
internal class SettingsEditor(
    private val saved: ColorIslandSettings, private val repository: ColorIslandSettingsRepository, private val scope: CoroutineScope
) {
    val now: ColorIslandSettings get() = draft ?: saved
    val changed: Boolean get() = draft.let { it != null && it != saved }

    fun change(how: (ColorIslandSettings) -> ColorIslandSettings) {
        draft = how(now).takeIf { it != saved }
    }

    /** For what has nothing to do with the looks of the island. What is being tried stays as it is. */
    fun atOnce(how: (ColorIslandSettings) -> ColorIslandSettings) {
        draft = draft?.let(how)
        scope.launch { repository.change(how) }
    }

    fun apply() {
        val wanted = draft ?: return
        scope.launch { repository.change { wanted } }
    }

    fun revert() {
        draft = null
    }
}

@Composable
internal fun rememberEditor(repository: ColorIslandSettingsRepository, saved: ColorIslandSettings): SettingsEditor {
    val scope = rememberCoroutineScope()
    LaunchedEffect(saved) { if (draft == saved) draft = null }
    return remember(saved, repository) { SettingsEditor(saved, repository, scope) }
}
