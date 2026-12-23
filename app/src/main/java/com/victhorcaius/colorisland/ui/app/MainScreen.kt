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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository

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
                if (shown < 0) AppsPage(repository, settings, onBack = { apps = false })
                else Page(stringResource(if (shown == 0) R.string.app_name else Tab.entries[shown].label), settings.enabled && shown == 0) {
                    when (Tab.entries[shown]) {
                        Tab.Island -> {
                            IslandTab(repository, notifications, settings)
                            UninstallNote { tab = Tab.System.ordinal }
                        }
                        Tab.Content -> ContentTab(repository, settings, gate, onApps = { apps = true })
                        Tab.System -> SystemTab(repository, settings, gate, onSetup, onRestart = { restartSheet = true })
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
            if (!apps) TabBar(lens, tab) { tab = it }
        }
        RestartSheet(lens, restartSheet) { restartSheet = false }
    }
}

@Composable
private fun Page(title: String, running: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalAppColors.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 22.dp, bottom = 4.dp),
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
        content()
        Spacer(Modifier.height(110.dp))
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
