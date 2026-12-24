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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.service.ListenerCare
import com.victhorcaius.colorisland.service.OverlayCare
import com.victhorcaius.colorisland.util.IslandGrant
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.LastCrash
import com.victhorcaius.colorisland.util.ModuleLink
import com.victhorcaius.colorisland.util.PhoneCheck
import com.victhorcaius.colorisland.util.Restart
import com.victhorcaius.colorisland.util.RestartHint
import com.victhorcaius.colorisland.util.RootShell
import com.victhorcaius.colorisland.util.SetupMemory
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What decides whether the app opens. */
internal data class Gate(
    val phoneFits: Boolean,
    val root: RootShell.Report,
    val module: ModuleLink.Status,
    val missing: List<IslandGrant>,
    /** The setup was finished once: a root shell that is still opening does not lock the door again. */
    val done: Boolean
) {
    /** Root itself, or the module inside the system server, which can do the same for the setup. */
    val powers: Boolean get() = root.state == RootShell.State.Ready || module.server

    private val stillLooking: Boolean
        get() = root.state == RootShell.State.Unknown || root.state == RootShell.State.Checking

    val open: Boolean get() = phoneFits && missing.isEmpty() && (powers || done && stillLooking)
}

@Composable
internal fun AppRoot(repository: ColorIslandSettingsRepository, notifications: INotificationRepository) {
    val context = LocalContext.current
    val settings by repository.settings.collectAsStateWithLifecycle(ColorIslandSettings.Default)
    val root by RootShell.report.collectAsStateWithLifecycle()
    val module by ModuleLink.status.collectAsStateWithLifecycle()
    var missing by remember { mutableStateOf(IslandGrants.missing(context)) }
    var done by remember { mutableStateOf(SetupMemory.done(context)) }
    var notesRead by remember { mutableStateOf(SetupMemory.notesRead(context)) }
    val gate = Gate(remember { PhoneCheck.fits() }, root, module, missing, done)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Back from KernelSU or the settings: look again, nobody has to press a button for it
            if (RootShell.report.value.state != RootShell.State.Ready) RootShell.check()
            ModuleLink.lookAgain()
            RestartHint.load(context)
            while (true) {
                missing = IslandGrants.missing(context)
                delay(1_200L)
            }
        }
    }
    LaunchedEffect(root.state) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (root.state == RootShell.State.RestartNeeded && SetupMemory.mayRestart(activity)) SetupMemory.restart(activity)
    }
    LaunchedEffect(module.outdated) { if (module.outdated) RestartHint.mark(context) }

    AppTheme(settings.themeMode, settings.effects) {
        Box(Modifier.fillMaxSize()) {
            GlassLight()
            AnimatedContent(
                if (!gate.open || !done) Room.Setup else if (!notesRead) Room.Notes else Room.Main,
                transitionSpec = {
                    (fadeIn(tween(320, 90)) + scaleIn(tween(320, 90), 0.97f)) togetherWith fadeOut(tween(160))
                },
                label = "gate"
            ) { room ->
                when (room) {
                    Room.Main -> MainScreen(repository, notifications, settings, gate, onSetup = { done = false })
                    Room.Notes -> NotesScreen {
                        SetupMemory.setNotesRead(context, true)
                        notesRead = true
                    }
                    Room.Setup -> {
                        val scope = rememberCoroutineScope()
                        SetupScreen(
                            gate = gate,
                            onChecked = { missing = IslandGrants.missing(context) },
                            onEnter = {
                                val first = !SetupMemory.done(context)
                                SetupMemory.setDone(context)
                                // Every setup ends with the notes
                                SetupMemory.setNotesRead(context, false)
                                notesRead = false
                                done = true
                                if (first) scope.launch { repository.setEnabled(true) }
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class Room { Setup, Notes, Main }

/** A small reminder above the tab bar. It waits to be answered and never stands in the way. */
@Composable
internal fun RestartReminder(source: LensSource, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val needed by RestartHint.needed.collectAsStateWithLifecycle()
    AnimatedVisibility(
        needed, modifier,
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }
    ) {
        LensPane(source, Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.restart_hint), style = AppType.body, color = LocalAppColors.current.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(stringResource(R.string.later), { RestartHint.later(context) }, Modifier.weight(1f))
                    GlassButton(stringResource(R.string.restart_open), onOpen, Modifier.weight(1.3f), strong = true)
                }
            }
        }
    }
}

/** What to start again: the phone, or only system UI. */
@Composable
internal fun BoxScope.RestartSheet(source: LensSource, shown: Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var failed by remember(shown) { mutableStateOf(false) }
    BackHandler(shown, onClose)
    AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
        )
    }
    AnimatedVisibility(
        shown, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(14.dp).widthIn(max = 560.dp),
        enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut() + slideOutVertically { it / 3 }
    ) {
        LensPane(source, Modifier.fillMaxWidth(), radius = 30.dp) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val c = LocalAppColors.current
                Text(stringResource(R.string.restart_title), style = AppType.section, color = c.ink)
                Text(
                    stringResource(if (failed) R.string.restart_failed else R.string.restart_note),
                    style = AppType.body, color = if (failed) c.bad else c.inkSoft, modifier = Modifier.padding(bottom = 4.dp)
                )
                GlassButton(
                    stringResource(R.string.restart_phone),
                    { scope.launch { if (!Restart.phone()) failed = true } }, Modifier.fillMaxWidth(), strong = true
                )
                GlassButton(
                    stringResource(R.string.restart_system_ui),
                    { scope.launch { if (Restart.systemUi()) onClose() else failed = true } }, Modifier.fillMaxWidth()
                )
                GlassButton(stringResource(R.string.later), onClose, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Plain text for a bug report: what the phone is and what the setup found. */
internal fun statusText(context: Context, gate: Gate, settings: ColorIslandSettings?): String = buildString {
    appendLine("ColorIsland ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.DISPLAY}")
    appendLine("Root: ${gate.root.state} ${gate.root.way.orEmpty()}")
    gate.root.attempts.forEach { appendLine("  $it") }
    appendLine("Module: ${gate.module}")
    appendLine("Missing: ${gate.missing.ifEmpty { listOf("-") }.joinToString()}")
    if (settings != null) appendLine("On: ${settings.enabled}, off events: ${settings.disabledEvents.joinToString()}")
    appendLine("Island service: ${if (OverlayCare.running.value) "bound, ${quietly { OverlayCare.tell() }}" else "not bound"}")
    val found = HoleFinder.find(context, HoleFinder.place.value)
    appendLine("Notifications: ${ListenerCare.path.value}")
    appendLine("Hole: ${HoleFinder.place.value ?: "-"} -> ${found.hole} (${found.source}), density ${context.resources.displayMetrics.density}")
    if (settings != null) appendLine(
        "Island: x ${settings.islandX}, y ${settings.islandY}, ${settings.islandWidth} x ${settings.islandHeight}, always ${settings.alwaysThere}, auto-hide ${if (settings.idleTimeoutNever) "off" else "${settings.idleTimeoutMs} ms"}"
    )
    append("Build ${context.packageName} ${Build.VERSION.SECURITY_PATCH}")
    LastCrash.read(context)?.let { append("\nLast crash: $it") }
}

internal fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("ColorIsland", text))
}
