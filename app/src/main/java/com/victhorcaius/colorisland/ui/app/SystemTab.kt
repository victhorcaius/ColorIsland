/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.service.ListenerCare
import com.victhorcaius.colorisland.service.OverlayCare
import com.victhorcaius.colorisland.util.AppLanguage
import com.victhorcaius.colorisland.util.AppUpdates
import com.victhorcaius.colorisland.util.DemoNotification
import com.victhorcaius.colorisland.util.NeighbourApps
import com.victhorcaius.colorisland.util.StockIsland
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Third tab: what the island needs of the phone, and what the app is. */
@Composable
internal fun SystemTab(
    editor: SettingsEditor,
    gate: Gate,
    onSetup: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalAppColors.current
    val path by ListenerCare.path.collectAsState()
    val running by OverlayCare.running.collectAsState()
    var copied by remember { mutableStateOf(false) }
    val settings = editor.now

    Group(stringResource(R.string.state_title)) {
        var kept by remember { mutableStateOf(ShellLink.kept(context)) }
        State(
            Icons.Rounded.Key, R.string.setup_link,
            stringResource(if (gate.linked && !ShellLink.usbDebuggingOn(context)) R.string.link_on_for_now else linkNote(gate.link)), gate.linked
        )
        if (gate.linked && !kept) {
            LinkRow(stringResource(R.string.setup_keep), Icons.Rounded.Lock, stringResource(R.string.keep_note)) {
                scope.launch { kept = ShellLink.keep(context) }
            }
        }
        if (gate.link.state == ShellLink.State.Off) {
            LinkRow(stringResource(R.string.link_connect), Icons.Rounded.Refresh) {
                if (gate.link.problem == ShellLink.Problem.NotPaired) onSetup() else scope.launch { ShellLink.connect(context, asked = true) }
            }
        }
        State(Icons.Rounded.VerifiedUser, R.string.setup_grants, stringResource(if (gate.missing.isEmpty()) R.string.grants_done else R.string.grants_some_missing), gate.missing.isEmpty())
        State(
            Icons.Rounded.NotificationsActive, R.string.state_listener,
            stringResource(
                when (path) {
                    ListenerCare.Path.Direct -> R.string.state_listener_direct
                    ListenerCare.Path.None -> R.string.state_listener_none
                }
            ),
            path != ListenerCare.Path.None
        )
        State(
            Icons.Rounded.Layers, R.string.state_island,
            stringResource(
                when {
                    !settings.enabled -> R.string.state_island_off
                    running -> R.string.state_island_on
                    else -> R.string.state_island_lost
                }
            ),
            running || !settings.enabled
        )
        LinkRow(stringResource(R.string.test_send), Icons.Rounded.Send, stringResource(R.string.test_send_note)) {
            // The real island is away as long as this screen is open
            quietly { context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            TestMessage.send(context)
        }
        LinkRow(stringResource(R.string.setup_again), Icons.Rounded.RestartAlt, onClick = onSetup)
    }

    if (remember { StockIsland.there(context) }) Group(stringResource(R.string.stock_title)) {
        val refused by StockIsland.refused.collectAsState()
        SwitchRow(
            stringResource(R.string.stock_off), settings.stockIslandOff, { on -> editor.atOnce { it.copy(stockIslandOff = on) } },
            note = stringResource(if (!gate.linked) R.string.needs_shell else if (refused) R.string.stock_refused else R.string.stock_off_note)
        )
    }

    Group(stringResource(R.string.look_title)) {
        ChoiceBar(
            listOf(
                "system" to stringResource(R.string.look_phone), "light" to stringResource(R.string.look_light),
                "dark" to stringResource(R.string.look_dark)
            ),
            settings.themeMode, { v -> editor.atOnce { it.copy(themeMode = v) } }, Modifier.padding(vertical = 4.dp)
        )
    }

    LanguageGroup()

    Group(stringResource(R.string.about_title)) {
        PlainRow("ColorIsland ${BuildConfig.VERSION_NAME}", stringResource(R.string.about_for), Icons.Rounded.Layers)
        PlainRow(stringResource(R.string.about_fork), stringResource(R.string.about_copyright), Icons.Rounded.Info)
        UpdateRow()
        ChangelogRow()
        LinkRow(stringResource(if (copied) R.string.copied else R.string.copy_state), Icons.Rounded.ContentCopy) {
            copyText(context, statusText(context, gate, settings))
            copied = true
            scope.launch { delay(2_000L); copied = false }
        }
        // Without the shell nobody can give the stock island back, and without the app nobody would
        var warned by remember { mutableStateOf(false) }
        LinkRow(
            stringResource(R.string.uninstall), Icons.Rounded.DeleteOutline,
            stringResource(if (warned) R.string.uninstall_connect else R.string.uninstall_note), tint = c.bad
        ) {
            if (!gate.linked && !warned && StockIsland.isOff(context)) warned = true else scope.launch {
                // Off first: the phone has its icons and pop-ups back before the app goes
                editor.atOnce { it.copy(enabled = false) }
                AppUpdates.cleanUp(context)
                delay(400L)
                ShellLink.leave(context)
                NeighbourApps.askToUninstall(context, context.packageName)
            }
        }
    }
}

@Composable
private fun State(icon: ImageVector, title: Int, note: String, good: Boolean) {
    val c = LocalAppColors.current
    PlainRow(stringResource(title), note, icon, tint = if (good) c.good else c.warn) {
        if (good) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), c.good)
    }
}

/** A row that does something or, with [open], shows more below it. */
@Composable
internal fun LinkRow(
    title: String,
    icon: ImageVector,
    note: String? = null,
    tint: Color = LocalAppColors.current.accent,
    open: Boolean? = null,
    onClick: () -> Unit
) {
    val turn by animateFloatAsState(if (open == true) 90f else 0f, label = "open")
    PlainRow(
        title, note, icon, tint,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
    ) { Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp).rotate(turn), LocalAppColors.current.inkSoft) }
}

/** English or Vietnamese, for the app and for the island. */
@Composable
internal fun LanguageGroup(note: String? = null) {
    val context = LocalContext.current
    Group(stringResource(R.string.language_title), note) {
        ChoiceBar(
            AppLanguage.ALL, AppLanguage.of(LocalConfiguration.current), { (context as? Activity)?.let { a -> AppLanguage.choose(a, it) } },
            Modifier.padding(vertical = 4.dp)
        )
    }
}

/** Goes on when the screen it was asked for on is gone. */
private object TestMessage {
    private const val WAIT_MS = 1_600L
    private val handler = Handler(Looper.getMainLooper())

    fun send(context: Context) {
        val app = context.applicationContext
        handler.postDelayed({ DemoNotification.post(app) }, WAIT_MS)
    }
}
