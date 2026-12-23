/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.AppUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal sealed interface UpdateState {
    data object Idle : UpdateState
    data object Looking : UpdateState
    data object Latest : UpdateState
    data object NoRelease : UpdateState
    data object Offline : UpdateState
    data class Found(val release: AppUpdates.Release) : UpdateState
    data class Loading(val percent: Int) : UpdateState
    data object Installing : UpdateState
    data object NotGenuine : UpdateState
    data object NotInstalled : UpdateState
}

/** Looks for a new version when it is pressed, and installs it when that is pressed. */
@Composable
internal fun UpdateRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }

    fun run(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppUpdates.NotGenuine) {
                state = UpdateState.NotGenuine
            } catch (e: Exception) {
                AppLogRecorder.w("AppUpdates", "GitHub not reached: $e")
                state = UpdateState.Offline
            }
        }
    }

    UpdateView(
        state,
        onCheck = {
            state = UpdateState.Looking
            run {
                val release = AppUpdates.latest()
                state = when {
                    release == null -> UpdateState.NoRelease
                    release.isNewerThan(BuildConfig.VERSION_NAME) -> UpdateState.Found(release)
                    else -> UpdateState.Latest
                }
            }
        },
        onUpdate = { release ->
            state = UpdateState.Loading(0)
            run {
                val file = AppUpdates.download(context, release) { state = UpdateState.Loading(it) }
                state = UpdateState.Installing
                if (!AppUpdates.install(context, file)) state = UpdateState.NotInstalled
            }
        },
        onPage = { AppUpdates.openPage(context) }
    )
}

@Composable
internal fun UpdateView(state: UpdateState, onCheck: () -> Unit, onUpdate: (AppUpdates.Release) -> Unit, onPage: () -> Unit) {
    val busy = state is UpdateState.Looking || state is UpdateState.Loading || state is UpdateState.Installing
    val note = when (state) {
        UpdateState.Idle -> null
        UpdateState.Looking -> stringResource(R.string.update_looking)
        UpdateState.Latest -> stringResource(R.string.update_latest)
        UpdateState.NoRelease -> stringResource(R.string.update_none)
        UpdateState.Offline -> stringResource(R.string.update_offline)
        is UpdateState.Found -> stringResource(R.string.update_found, state.release.version)
        is UpdateState.Loading -> stringResource(R.string.update_loading, state.percent)
        UpdateState.Installing -> stringResource(R.string.update_installing)
        UpdateState.NotGenuine -> stringResource(R.string.update_not_genuine)
        UpdateState.NotInstalled -> stringResource(R.string.update_not_installed)
    }
    Column {
        LinkRow(stringResource(R.string.update_check), Icons.Rounded.SystemUpdateAlt, note) { if (!busy) onCheck() }
        when (state) {
            is UpdateState.Found -> GlassButton(
                stringResource(R.string.update_now, state.release.version), { onUpdate(state.release) },
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), strong = true
            )
            UpdateState.NotInstalled, UpdateState.NotGenuine -> GlassButton(
                stringResource(R.string.update_page), onPage, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)
            )
            else -> Unit
        }
    }
}

/** What changed in the newest version, in the words of its commits. Fetched when it is opened. */
@Composable
internal fun ChangelogRow() {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var changes by remember { mutableStateOf<AppUpdates.Changes?>(null) }
    ChangelogView(open, looking, failed, changes) {
        open = !open
        if (!open || looking || changes != null) return@ChangelogView
        looking = true
        failed = false
        scope.launch {
            try {
                changes = AppUpdates.changes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogRecorder.w("AppUpdates", "changelog not read: $e")
                failed = true
            } finally {
                looking = false
            }
        }
    }
}

@Composable
internal fun ChangelogView(open: Boolean, looking: Boolean, failed: Boolean, changes: AppUpdates.Changes?, onToggle: () -> Unit) {
    val c = LocalAppColors.current
    Column {
        LinkRow(stringResource(R.string.changelog), Icons.Rounded.History, open = open, onClick = onToggle)
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (changes == null) {
                    Text(
                        stringResource(if (looking) R.string.update_looking else if (failed) R.string.update_offline else R.string.changelog_none),
                        style = AppType.note, color = c.inkSoft
                    )
                    return@Column
                }
                Text(
                    listOfNotNull(stringResource(R.string.changelog_version, changes.version), changes.date).joinToString(" · "),
                    style = AppType.chip, color = c.accent
                )
                changes.list.forEach { change ->
                    Text(change.title, style = AppType.row, color = c.ink)
                    change.lines.forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•", style = AppType.note, color = c.accent)
                            Text(line, style = AppType.note, color = c.inkSoft, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
