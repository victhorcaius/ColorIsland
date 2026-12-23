/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class Tab(val label: Int, val icon: ImageVector) {
    Island(R.string.tab_island, Icons.Rounded.Waves),
    Content(R.string.tab_content, Icons.Rounded.GridView),
    System(R.string.tab_system, Icons.Rounded.Tune)
}

@Composable
internal fun MainScreen(
    repository: ColorIslandSettingsRepository,
    notifications: INotificationRepository,
    settings: ColorIslandSettings,
    gate: Gate,
    onSetup: () -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var apps by rememberSaveable { mutableStateOf(false) }
    var restartSheet by remember { mutableStateOf(false) }
    val lens = rememberLensSource()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editor = rememberEditor(repository, settings)
    val phone = remember { DemoState() }
    val deck = remember { DemoDeck(context, notifications, scope) }
    LaunchedEffect(deck) {
        // Something to look at, one after the other
        for (kind in listOf(DemoKind.Music, DemoKind.Timer, DemoKind.Message)) {
            delay(1_100L)
            if (!deck.touched) deck.send(kind, byUser = false)
        }
    }
    BackHandler(apps || tab != 0) { if (apps) apps = false else tab = 0 }

    Box(Modifier.fillMaxSize()) {
        // The light is part of what the bar's lens bends, so it is drawn inside its source too
        Box(Modifier.fillMaxSize().lensSource(lens)) {
            GlassLight()
            AnimatedContent(
                if (apps) -1 else tab,
                transitionSpec = {
                    val from = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(230)) + slideInHorizontally(spring(0.9f, 420f)) { from * it / 9 }) togetherWith
                        fadeOut(tween(120))
                },
                label = "tab"
            ) { shown ->
                if (shown < 0) AppsPage(editor, onBack = { apps = false })
                else {
                    val at = Tab.entries[shown]
                    Page(
                        stringResource(if (at == Tab.Island) R.string.app_name else at.label), settings.enabled && at == Tab.Island,
                        // What is changed on the first two tabs is to be seen there
                        phone.takeIf { at != Tab.System }, { room -> if (!phone.full) DemoPhone(deck, phone, editor, room) }
                    ) {
                        when (at) {
                            Tab.Island -> {
                                IslandTab(editor, deck, gate)
                                UninstallNote { tab = Tab.System.ordinal }
                            }
                            Tab.Content -> {
                                Try(deck)
                                ContentTab(editor, gate, onApps = { apps = true })
                            }
                            Tab.System -> SystemTab(editor, gate, onSetup, onRestart = { restartSheet = true })
                        }
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RestartReminder(lens, onOpen = { restartSheet = true })
            Verdict(lens, editor)
            if (!apps) TabBar(lens, tab) { tab = it }
        }
        AnimatedVisibility(phone.full, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) { FullDemo(deck, phone, editor) }
        RestartSheet(lens, restartSheet) { restartSheet = false }
    }
}

/** What was tried is kept or taken back; until then the real island goes on as before. */
@Composable
private fun Verdict(lens: LensSource, editor: SettingsEditor) {
    AnimatedVisibility(
        editor.changed, enter = fadeIn() + slideInVertically { it / 2 } + expandVertically(), exit = fadeOut() + slideOutVertically { it / 2 } + shrinkVertically()
    ) {
        LensPane(lens, Modifier.fillMaxWidth(), radius = 26.dp) {
            Row(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.draft_note), style = AppType.note, color = LocalAppColors.current.inkSoft,
                    modifier = Modifier.weight(1f).padding(start = 10.dp)
                )
                GlassButton(stringResource(R.string.draft_revert), editor::revert)
                GlassButton(stringResource(R.string.draft_apply), editor::apply, strong = true)
            }
        }
    }
}

/** A page that scrolls. With a [phone] it has the little phone at the top, which stays there and gets lower. */
@Composable
private fun Page(
    title: String, running: Boolean, phone: DemoState?, demo: @Composable (room: () -> Float) -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppColors.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val upper = WindowInsets.statusBars.getTop(density) + with(density) { 6.dp.toPx() }
    val shrinks = with(density) { DEMO_SHRINKS.toPx() }
    var head by remember { mutableFloatStateOf(0f) }
    // First it goes up to the edge, then it gives up its height
    val room = { (1f - (scroll.value - (head - upper)) / shrinks).coerceIn(0f, 1f) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, top = 22.dp, bottom = 4.dp)
                    .onPlaced { head = it.positionInParent().y + it.size.height + with(density) { 16.dp.toPx() } },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = AppType.title, color = c.ink, modifier = Modifier.weight(1f))
                if (running) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        StatusDot(c.good)
                        Text(stringResource(R.string.running), style = AppType.chip, color = c.inkSoft)
                    }
                }
            }
            if (phone != null) Spacer(Modifier.height(with(density) { phone.rest.toDp() }))
            content()
            Spacer(Modifier.height(170.dp))
        }
        if (phone != null) Box(
            Modifier.layout { measurable, limits ->
                val p = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
                layout(limits.maxWidth, p.height) { p.place(0, max(head - scroll.value, upper).roundToInt()) }
            }.drawBehind {
                // What scrolls by goes under it and is not to be seen above it
                val shade = ((scroll.value - (head - upper)) / 24.dp.toPx()).coerceIn(0f, 1f)
                if (shade > 0f) drawRect(
                    Brush.verticalGradient(0f to c.base, 0.9f to c.base.copy(alpha = 0.9f), 1f to Color.Transparent, startY = -upper, endY = size.height + 14.dp.toPx()),
                    Offset(0f, -upper), Size(size.width, size.height + upper + 14.dp.toPx()), shade
                )
            }.padding(horizontal = 16.dp).scrollable(scroll, Orientation.Vertical, reverseDirection = true)
        ) { demo(room) }
    }
}

@Composable
private fun TabBar(lens: LensSource, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalAppColors.current
    LensPane(lens, Modifier.fillMaxWidth(), radius = 32.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).padding(6.dp)) {
            val step = maxWidth / Tab.entries.size
            val x by animateDpAsState(step * selected, spring(0.72f, 380f), label = "tab")
            Box(
                Modifier.offset(x = x).width(step).fillMaxHeight().clip(RoundedCornerShape(26.dp))
                    .background(if (c.dark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.75f))
                    .glassRim(26.dp, c)
            )
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEachIndexed { i, tab ->
                    val ink = if (i == selected) c.accent else c.inkSoft
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(26.dp))
                            .selectable(i == selected, role = Role.Tab) { onSelect(i) },
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(tab.icon, null, Modifier.size(22.dp), ink)
                        Text(stringResource(tab.label), style = AppType.tiny, color = ink)
                    }
                }
            }
        }
    }
}
