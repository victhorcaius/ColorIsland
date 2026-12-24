/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.victhorcaius.colorisland.BuildConfig
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.service.ListenerCare
import com.victhorcaius.colorisland.service.OverlayCare
import com.victhorcaius.colorisland.util.IslandGrant
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.LastCrash
import com.victhorcaius.colorisland.util.SetupMemory
import com.victhorcaius.colorisland.util.StockIsland
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What decides whether the app opens. */
internal data class Gate(
    val link: ShellLink.Report,
    val missing: List<IslandGrant>,
    /** The setup was finished once. */
    val done: Boolean
) {
    val linked: Boolean get() = link.state == ShellLink.State.Ready

    /** The permissions are what counts. The shell only makes them easy, and makes room in the status bar. */
    val open: Boolean get() = missing.none { it.needed }
}

@Composable
internal fun AppRoot(repository: ColorIslandSettingsRepository, notifications: INotificationRepository) {
    val context = LocalContext.current
    val settings by repository.settings.collectAsStateWithLifecycle(ColorIslandSettings.Default)
    val link by ShellLink.report.collectAsStateWithLifecycle()
    var missing by remember { mutableStateOf(IslandGrants.missing(context)) }
    var done by remember { mutableStateOf(SetupMemory.done(context)) }
    var notesRead by remember { mutableStateOf(SetupMemory.notesRead(context)) }
    val gate = Gate(link, missing, done)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Back from the settings: look again, nobody has to press a button for it
            ShellLink.look()
            while (true) {
                missing = IslandGrants.missing(context)
                delay(1_200L)
            }
        }
    }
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
                            stockOff = settings.stockIslandOff,
                            onStockOff = { scope.launch { repository.change { it.copy(stockIslandOff = true) } } },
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

/** Plain text for a bug report: what the phone is and what the setup found. */
internal fun statusText(context: Context, gate: Gate, settings: ColorIslandSettings?): String = buildString {
    appendLine("ColorIsland ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.DISPLAY}")
    appendLine("Shell: ${gate.link.state} ${gate.link.problem} ${gate.link.detail}")
    appendLine("Wi-Fi ${ShellLink.onWifi(context)}, wireless ${ShellLink.wirelessOn(context)}, USB ${ShellLink.usbDebuggingOn(context)}, paired ${ShellLink.paired(context)}")
    if (StockIsland.there(context)) appendLine("Stock island: ${if (StockIsland.isOff(context)) "off" else "on"}, wanted off ${settings?.stockIslandOff}, refused ${StockIsland.refused.value}")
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
