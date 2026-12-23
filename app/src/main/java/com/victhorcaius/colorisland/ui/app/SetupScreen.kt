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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.util.IslandGrant
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.NeighbourApps
import com.victhorcaius.colorisland.util.RootShell
import com.victhorcaius.colorisland.util.SetupMemory
import kotlinx.coroutines.launch

private enum class Step { Busy, Done, Todo, Waiting }

/** The door of the app: root, module, permissions. Each step answers by itself, the button at the end opens the app. */
@Composable
internal fun SetupScreen(gate: Gate, onChecked: () -> Unit, onEnter: () -> Unit) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val lens = rememberLensSource()
    var granting by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }
    var withoutModule by remember { mutableStateOf(SetupMemory.withoutModule(context)) }
    var restartSheet by remember { mutableStateOf(false) }
    val moduleOn = gate.module.connected && gate.module.server

    fun grant() {
        if (granting) return
        granting = true
        scope.launch {
            IslandGrants.grantAll(context)
            onChecked()
            granting = false
            tried = true
        }
    }
    // Everything is granted at once and without asking what to leave out
    LaunchedEffect(gate.powers) { if (gate.phoneFits && gate.powers && gate.missing.isNotEmpty() && !tried) grant() }

    val rootStep = when {
        gate.root.state == RootShell.State.Ready || gate.module.server -> Step.Done
        gate.root.state == RootShell.State.Checking || gate.root.state == RootShell.State.Unknown ||
            gate.root.state == RootShell.State.RestartNeeded -> Step.Busy
        else -> Step.Todo
    }
    val moduleStep = when {
        moduleOn -> Step.Done
        rootStep != Step.Done -> Step.Waiting
        withoutModule -> Step.Done
        else -> Step.Todo
    }
    val grantStep = when {
        granting -> Step.Busy
        gate.missing.isEmpty() -> Step.Done
        !gate.powers -> Step.Waiting
        else -> Step.Todo
    }
    val ready = gate.phoneFits && gate.powers && gate.missing.isEmpty() && moduleStep == Step.Done

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().lensSource(lens).verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp, start = 4.dp)) {
                Text(stringResource(R.string.setup_title), style = AppType.title, color = c.ink)
                Text(
                    stringResource(R.string.setup_intro), style = AppType.body, color = c.inkSoft,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            LanguageGroup(stringResource(R.string.language_note))
            if (!gate.phoneFits) {
                StepPane(stringResource(R.string.setup_phone), stringResource(R.string.setup_phone_other), Step.Todo)
            } else {
                RootStep(gate, rootStep)
                ModuleStep(gate, moduleStep, moduleOn, onRestart = { restartSheet = true }, onSkip = {
                    withoutModule = true
                    SetupMemory.setWithoutModule(context, true)
                })
                GrantStep(gate, grantStep, tried, onGrant = ::grant)
                ForerunnerNote()
            }
            Spacer(Modifier.height(96.dp))
        }
        if (gate.phoneFits) {
            LensPane(
                lens, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
                    .widthIn(max = 560.dp).fillMaxWidth(), radius = 30.dp
            ) {
                GlassButton(
                    stringResource(if (ready) R.string.setup_enter else R.string.setup_not_ready), onEnter,
                    Modifier.fillMaxWidth().padding(7.dp), strong = ready, enabled = ready
                )
            }
        }
        RestartSheet(lens, restartSheet) { restartSheet = false }
    }
}

@Composable
private fun RootStep(gate: Gate, step: Step) {
    val context = LocalContext.current
    val state = gate.root.state
    val note = when {
        state == RootShell.State.Ready -> stringResource(R.string.root_ready)
        gate.module.server -> stringResource(R.string.root_by_module)
        step == Step.Busy -> stringResource(R.string.root_checking)
        state == RootShell.State.Denied -> stringResource(R.string.root_refused)
        else -> stringResource(R.string.root_missing)
    }
    StepPane(stringResource(R.string.setup_root), note, step) {
        if (step != Step.Todo) return@StepPane
        Hints(R.string.root_hint_1, R.string.root_hint_2, R.string.root_hint_3)
        val manager = remember { NeighbourApps.rootManager(context) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (manager != null) {
                GlassButton(
                    stringResource(R.string.root_open_manager), { NeighbourApps.open(context, manager) },
                    Modifier.weight(1f), icon = Icons.Rounded.OpenInNew
                )
            }
            GlassButton(
                stringResource(R.string.root_check_again), {
                    // From scratch: a new process, so that nothing of the last look is left
                    (context as? Activity)?.let { SetupMemory.restart(it) }
                },
                Modifier.weight(1f), icon = Icons.Rounded.Refresh, strong = true
            )
        }
        Details(gate)
    }
}

/** What was tried, for somebody who wants to know or to report it. */
@Composable
private fun Details(gate: Gate) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    var open by remember { mutableStateOf(false) }
    Text(
        stringResource(if (open) R.string.details_hide else R.string.details_show), style = AppType.chip, color = c.accent,
        modifier = Modifier.clip(CircleShape).clickable { open = !open }.padding(horizontal = 6.dp, vertical = 8.dp)
    )
    AnimatedVisibility(open) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                gate.root.attempts.joinToString("\n").ifEmpty { "-" },
                style = AppType.tiny.copy(fontFamily = FontFamily.Monospace), color = c.inkSoft
            )
            GlassButton(stringResource(R.string.copy), { copyText(context, statusText(context, gate, null)) })
        }
    }
}

@Composable
private fun ModuleStep(gate: Gate, step: Step, on: Boolean, onRestart: () -> Unit, onSkip: () -> Unit) {
    val note = when {
        on -> stringResource(R.string.module_on)
        step == Step.Waiting -> stringResource(R.string.module_waiting)
        gate.module.connected || gate.module.server -> stringResource(R.string.module_half)
        step == Step.Done -> stringResource(R.string.module_skipped)
        else -> stringResource(R.string.module_off)
    }
    StepPane(stringResource(R.string.setup_module), note, step, soft = step == Step.Done && !on) {
        if (step != Step.Todo) return@StepPane
        Hints(R.string.module_hint_1, R.string.module_hint_2, R.string.module_hint_3)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(stringResource(R.string.module_skip), onSkip, Modifier.weight(1f))
            GlassButton(stringResource(R.string.restart_open), onRestart, Modifier.weight(1f), strong = true)
        }
    }
}

@Composable
private fun GrantStep(gate: Gate, step: Step, tried: Boolean, onGrant: () -> Unit) {
    val note = when (step) {
        Step.Done -> stringResource(R.string.grants_done)
        Step.Busy -> stringResource(R.string.grants_busy)
        Step.Waiting -> stringResource(R.string.grants_waiting)
        Step.Todo -> stringResource(if (tried) R.string.grants_some_missing else R.string.grants_todo)
    }
    val c = LocalAppColors.current
    StepPane(stringResource(R.string.setup_grants), note, step) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            IslandGrant.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { grant ->
                        val has = grant !in gate.missing
                        Row(
                            Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier.size(18.dp).clip(CircleShape).background(if (has) c.good else c.inkFaint),
                                contentAlignment = Alignment.Center
                            ) { if (has) Icon(Icons.Rounded.Check, null, Modifier.size(13.dp), c.base) }
                            Text(stringResource(grant.label()), style = AppType.note, color = if (has) c.ink else c.inkSoft)
                        }
                    }
                }
            }
        }
        if (step == Step.Todo) {
            GlassButton(stringResource(R.string.grants_again), onGrant, Modifier.fillMaxWidth(), strong = true)
        }
    }
}

private fun IslandGrant.label(): Int = when (this) {
    IslandGrant.Accessibility -> R.string.grant_accessibility
    IslandGrant.NotificationAccess -> R.string.grant_listener
    IslandGrant.Overlay -> R.string.grant_overlay
    IslandGrant.Notifications -> R.string.grant_notifications
    IslandGrant.Battery -> R.string.grant_battery
    IslandGrant.Bluetooth -> R.string.grant_bluetooth
    IslandGrant.WifiName -> R.string.grant_wifi
    IslandGrant.Usage -> R.string.grant_usage
    IslandGrant.DoNotDisturb -> R.string.grant_dnd
    IslandGrant.SystemSettings -> R.string.grant_settings
}

/** Two islands would lie on top of each other. */
@Composable
private fun ForerunnerNote() {
    val context = LocalContext.current
    var other by remember { mutableStateOf(NeighbourApps.forerunner(context)) }
    val found = other ?: return
    LaunchedEffect(found) {
        while (other != null) {
            kotlinx.coroutines.delay(1_500L)
            other = NeighbourApps.forerunner(context)
        }
    }
    GlassPane(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.other_island), style = AppType.section, color = LocalAppColors.current.ink)
            Text(stringResource(R.string.other_island_note), style = AppType.note, color = LocalAppColors.current.inkSoft)
            GlassButton(stringResource(R.string.other_island_remove), { NeighbourApps.askToUninstall(context, found) })
        }
    }
}

@Composable
private fun Hints(vararg lines: Int) {
    val c = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        lines.forEachIndexed { i, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(20.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) { Text("${i + 1}", style = AppType.tiny, color = c.accent) }
                Text(stringResource(line), style = AppType.body, color = c.ink, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StepPane(
    title: String,
    note: String,
    step: Step,
    soft: Boolean = false,
    content: @Composable () -> Unit = {}
) {
    val c = LocalAppColors.current
    GlassPane(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
        Column(Modifier.padding(18.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                StepMark(step, soft)
                Column(Modifier.weight(1f)) {
                    Text(title, style = AppType.section, color = c.ink)
                    Text(note, style = AppType.note, color = c.inkSoft)
                }
            }
            content()
        }
    }
}

@Composable
private fun StepMark(step: Step, soft: Boolean) {
    val c = LocalAppColors.current
    when (step) {
        Step.Busy -> {
            val turn by rememberInfiniteTransition(label = "busy").animateFloat(
                0f, 360f, infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart), label = "turn"
            )
            Canvas(Modifier.size(30.dp)) {
                val w = 3.dp.toPx()
                drawArc(
                    c.accent, turn, 250f, false, Offset(w, w), Size(size.width - 2 * w, size.height - 2 * w),
                    style = Stroke(w, cap = StrokeCap.Round)
                )
            }
        }
        else -> {
            val color = when {
                step == Step.Done -> if (soft) c.inkFaint else c.good
                step == Step.Todo -> c.warn
                else -> c.inkFaint
            }
            Box(Modifier.size(30.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                if (step == Step.Done) Icon(Icons.Rounded.Check, null, Modifier.size(19.dp), if (soft) c.inkSoft else c.base)
                if (step == Step.Todo) Icon(Icons.Rounded.PriorityHigh, null, Modifier.size(18.dp), c.base)
            }
        }
    }
}
