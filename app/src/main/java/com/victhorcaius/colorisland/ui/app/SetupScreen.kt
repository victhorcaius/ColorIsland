/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.adb.PairingService
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.adb.WrongCode
import com.victhorcaius.colorisland.util.IslandGrant
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.NeighbourApps
import com.victhorcaius.colorisland.util.StockIsland
import com.victhorcaius.colorisland.util.quietly
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Step { Busy, Done, Todo, Waiting }

/** The door of the app: the connection, then the permissions. The connection only saves work, so it can be left out. */
@Composable
internal fun SetupScreen(gate: Gate, stockOff: Boolean, onStockOff: () -> Unit, onChecked: () -> Unit, onEnter: () -> Unit) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val lens = rememberLensSource()
    var granting by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }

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
    LaunchedEffect(gate.linked) { if (gate.linked && gate.missing.isNotEmpty() && !tried) grant() }

    val grantStep = when {
        granting -> Step.Busy
        gate.missing.isEmpty() -> Step.Done
        else -> Step.Todo
    }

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
            LinkStep(gate)
            if (gate.linked) KeepStep()
            if (gate.linked) StockStep(stockOff, onStockOff)
            GrantStep(gate, grantStep, tried, onGrant = ::grant)
            ForerunnerNote()
            Spacer(Modifier.height(96.dp))
        }
        LensPane(
            lens, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
                .widthIn(max = 560.dp).fillMaxWidth(), radius = 30.dp
        ) {
            GlassButton(
                stringResource(if (gate.open) R.string.setup_enter else R.string.setup_not_ready), onEnter,
                Modifier.fillMaxWidth().padding(7.dp), strong = gate.open, enabled = gate.open
            )
        }
    }
}

/** What stands in the way of the connection, in words. */
internal fun linkNote(link: ShellLink.Report): Int = when (link.state) {
    ShellLink.State.Ready -> R.string.link_on
    ShellLink.State.Working, ShellLink.State.Unknown -> R.string.link_working
    ShellLink.State.Off -> when (link.problem) {
        ShellLink.Problem.None -> R.string.link_working
        ShellLink.Problem.NotPaired -> if (link.forgotten) R.string.link_forgotten else R.string.link_not_paired
        ShellLink.Problem.NoWifi -> R.string.link_no_wifi
        ShellLink.Problem.Off -> R.string.link_off
        ShellLink.Problem.NotFound -> R.string.link_not_found
        ShellLink.Problem.NoHelper -> R.string.link_no_helper
    }
}

/** Pairing with the wireless debugging of this phone. */
@Composable
private fun LinkStep(gate: Gate) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage by PairingService.stage.collectAsStateWithLifecycle()
    val busy = gate.link.state == ShellLink.State.Working || gate.link.state == ShellLink.State.Unknown ||
        stage == PairingService.Stage.Pairing || stage == PairingService.Stage.Connecting
    val step = if (gate.linked) Step.Done else if (busy) Step.Busy else Step.Todo
    val note = when {
        gate.linked -> R.string.link_on
        stage == PairingService.Stage.Looking || stage == PairingService.Stage.Asking -> R.string.link_waits
        stage == PairingService.Stage.WrongCode -> R.string.pair_wrong_note
        stage == PairingService.Stage.Failed -> R.string.pair_failed_note
        else -> linkNote(gate.link)
    }
    var byHand by remember { mutableStateOf(false) }
    var developer by remember { mutableStateOf(WirelessPage.developer(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            developer = WirelessPage.developer(context)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { given ->
        // Without a notification there is no place for the code but this screen
        if (given) WirelessPage.pair(context) else byHand = true
    }
    StepPane(stringResource(R.string.setup_link), stringResource(note), step) {
        if (step != Step.Todo) return@StepPane
        if (gate.link.problem != ShellLink.Problem.NotPaired) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(stringResource(R.string.link_open_page), { WirelessPage.open(context) }, Modifier.weight(1f))
                GlassButton(
                    stringResource(R.string.link_connect), { scope.launch { ShellLink.connect(context, asked = true) } },
                    Modifier.weight(1f), icon = Icons.Rounded.Refresh, strong = true
                )
            }
            return@StepPane
        }
        if (!developer) {
            Hints(R.string.dev_hint_1, R.string.dev_hint_2, R.string.dev_hint_3)
            GlassButton(stringResource(R.string.dev_open), { WirelessPage.openAbout(context) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.OpenInNew, strong = true)
            return@StepPane
        }
        Hints(R.string.pair_hint_1, R.string.pair_hint_2, R.string.pair_hint_3)
        GlassButton(
            stringResource(R.string.pair_start), {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !IslandGrant.Notifications.granted(context)) {
                    ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else WirelessPage.pair(context)
            },
            Modifier.fillMaxWidth(), icon = Icons.Rounded.OpenInNew, strong = true
        )
        Text(
            stringResource(R.string.pair_by_hand), style = AppType.chip, color = LocalAppColors.current.accent,
            modifier = Modifier.clip(CircleShape).clickable { byHand = !byHand }.padding(horizontal = 6.dp, vertical = 8.dp)
        )
        AnimatedVisibility(byHand) { ByHand() }
    }
}

/** For split screen, and for phones whose notifications take no text. */
@Composable
private fun ByHand() {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<Int?>(null) }
    val at = port.substringAfterLast(':').toIntOrNull()?.takeIf { it in 1..65_535 }
    val ready = !busy && at != null && code.count { it.isDigit() } == 6
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.pair_by_hand_note), style = AppType.note, color = c.inkSoft)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(port, R.string.pair_port, Modifier.weight(1f)) { port = it.take(21) }
            NumberField(code, R.string.pair_code, Modifier.weight(1f)) { code = it.take(7) }
        }
        trouble?.let { Text(stringResource(it), style = AppType.note, color = c.bad) }
        GlassButton(
            stringResource(R.string.pair_go), {
                busy = true
                trouble = null
                scope.launch {
                    trouble = try {
                        ShellLink.pair(context, at ?: 0, code)
                        if (PairingService.finish(context)) null else linkNote(ShellLink.report.value)
                    } catch (e: IOException) {
                        if (e is WrongCode) R.string.pair_wrong_note else R.string.pair_failed_note
                    }
                    busy = false
                }
            },
            Modifier.fillMaxWidth(), strong = ready, enabled = ready
        )
    }
}

@Composable
private fun NumberField(value: String, hint: Int, modifier: Modifier, onValue: (String) -> Unit) {
    val c = LocalAppColors.current
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).background(c.pane).padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(stringResource(hint), style = AppType.body, color = c.inkSoft)
        BasicTextField(
            value, onValue, Modifier.fillMaxWidth(), singleLine = true, textStyle = AppType.body.copy(color = c.ink),
            cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }
}

/** Without this the shell ends with the Wi-Fi. It changes the phone, so it is the user's to decide. */
@Composable
private fun KeepStep() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kept by remember { mutableStateOf(ShellLink.kept(context)) }
    StepPane(
        stringResource(R.string.setup_keep), stringResource(if (kept) R.string.keep_done else R.string.keep_note),
        if (kept) Step.Done else Step.Todo
    ) {
        if (!kept) GlassButton(
            stringResource(R.string.keep_do), { scope.launch { kept = ShellLink.keep(context) } }, Modifier.fillMaxWidth(), strong = true
        )
    }
}

/** Only on phones that have an island themselves: the two would lie on top of each other. */
@Composable
private fun StockStep(off: Boolean, onOff: () -> Unit) {
    val context = LocalContext.current
    if (!remember { StockIsland.there(context) }) return
    StepPane(
        stringResource(R.string.stock_title), stringResource(if (off) R.string.stock_chosen else R.string.stock_step_note),
        if (off) Step.Done else Step.Todo
    ) {
        if (!off) GlassButton(stringResource(R.string.stock_do), onOff, Modifier.fillMaxWidth(), strong = true)
    }
}

@Composable
private fun GrantStep(gate: Gate, step: Step, tried: Boolean, onGrant: () -> Unit) {
    val activity = LocalContext.current as? Activity
    val note = when (step) {
        Step.Done -> stringResource(R.string.grants_done)
        Step.Busy -> stringResource(R.string.grants_busy)
        else -> stringResource(if (!gate.linked) R.string.grants_by_hand else if (tried) R.string.grants_some_missing else R.string.grants_todo)
    }
    val c = LocalAppColors.current
    StepPane(stringResource(R.string.setup_grants), note, step) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            IslandGrant.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { grant ->
                        val has = grant !in gate.missing
                        Row(
                            Modifier.weight(1f).clip(CircleShape)
                                .clickable(enabled = !has && activity != null) { activity?.let { IslandGrants.open(it, grant) } }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier.size(18.dp).clip(CircleShape)
                                    .background(if (has) c.good else if (grant.needed) c.warn else c.inkFaint),
                                contentAlignment = Alignment.Center
                            ) { if (has) Icon(Icons.Rounded.Check, null, Modifier.size(13.dp), c.base) }
                            Text(
                                stringResource(grant.label()), style = AppType.note, color = if (has) c.ink else c.accent
                            )
                        }
                    }
                }
            }
        }
        if (step != Step.Todo) return@StepPane
        if (gate.linked) {
            makersHint()?.takeIf { tried }?.let { Text(stringResource(it), style = AppType.note, color = c.ink) }
            GlassButton(stringResource(R.string.grants_again), onGrant, Modifier.fillMaxWidth(), strong = true)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null) {
            Text(stringResource(R.string.grants_locked), style = AppType.note, color = c.inkSoft)
            GlassButton(stringResource(R.string.grants_app_page), { IslandGrants.openAppPage(activity) }, Modifier.fillMaxWidth())
        }
    }
}

/** Two makers keep the debugging shell from granting anything until a switch of their own is on. */
private fun makersHint(): Int? = when (Build.MANUFACTURER.orEmpty().lowercase()) {
    "xiaomi", "redmi", "poco" -> R.string.hint_xiaomi
    "oppo", "oneplus", "realme" -> R.string.hint_oppo
    else -> null
}

/** The pages of the phone's settings that belong to the connection. */
internal object WirelessPage {
    private const val KEY = ":settings:fragment_args_key"
    private const val WIRELESS = "toggle_adb_wireless"

    fun developer(context: Context): Boolean =
        quietly(true) { Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 }

    fun pair(context: Context) {
        PairingService.start(context)
        open(context)
    }

    fun open(context: Context) = go(
        context,
        // The settings scroll down to that line and light it up
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(KEY, WIRELESS)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(KEY, WIRELESS) }),
        Intent(Settings.ACTION_SETTINGS)
    )

    fun openAbout(context: Context) = go(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    private fun go(context: Context, vararg pages: Intent) {
        pages.firstOrNull { quietly(false) { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } }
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
