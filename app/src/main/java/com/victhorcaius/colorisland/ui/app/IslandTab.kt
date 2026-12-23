/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.DemoEvents
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.UnlockScan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Longest demo: the sample leaves by itself. */
private const val DEMO_MS = 12_000L
private const val UNLOCK_DEMO_MS = 900L

/** First tab: the island itself. What is changed here shows at once on the little screen at the top. */
@Composable
internal fun IslandTab(
    repository: ColorIslandSettingsRepository,
    notifications: INotificationRepository,
    settings: ColorIslandSettings
) {
    val scope = rememberCoroutineScope()
    val c = LocalAppColors.current
    fun save(block: suspend () -> Unit) { scope.launch { block() } }

    GlassPane(Modifier.fillMaxWidth(), radius = 30.dp) {
        Column {
            Stage(settings, Modifier.padding(8.dp))
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(settings.enabled, role = Role.Switch) { on -> save { repository.setEnabled(on) } }
                    .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.island_switch), style = AppType.section, color = c.ink)
                    Text(
                        stringResource(if (settings.enabled) R.string.island_on else R.string.island_off),
                        style = AppType.note, color = c.inkSoft
                    )
                }
                GlassSwitch(settings.enabled)
            }
        }
    }

    TryIt(notifications, settings.enabled, scope)

    Group(stringResource(R.string.hide_title)) {
        SwitchRow(
            stringResource(R.string.hide_auto), !settings.idleTimeoutNever,
            { on -> save { repository.setIdleTimeoutNever(!on) } }, note = stringResource(R.string.hide_auto_note)
        )
        AnimatedVisibility(
            !settings.idleTimeoutNever, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()
        ) {
            Column {
                val seconds = (settings.idleTimeoutMs + 500) / 1000
                var shown by remember(seconds) { mutableIntStateOf(seconds) }
                val step = HideSteps.indices.minBy { abs(HideSteps[it] - shown) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(stringResource(R.string.hide_after), style = AppType.row, color = c.ink, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.seconds, shown), style = AppType.row, color = c.accent)
                }
                StepSlider(
                    step, HideSteps.indices, stringResource(R.string.hide_after),
                    { shown = HideSteps[it]; save { repository.setIdleTimeoutMs(HideSteps[it] * 1000) } },
                    onStep = { shown = HideSteps[it] }
                )
                Choice(stringResource(R.string.hide_into)) {
                    ChoiceBar(
                        listOf(true to stringResource(R.string.hide_dot), false to stringResource(R.string.hide_gone)),
                        settings.colorOsDot, { save { repository.setColorOsDot(it) } }
                    )
                }
            }
        }
    }

    Group(stringResource(R.string.motion_title)) {
        Choice(stringResource(R.string.motion_speed)) {
            ChoiceBar(
                listOf(
                    AnimationSpeed.ID_RELAXED to stringResource(R.string.speed_slow),
                    AnimationSpeed.ID_NORMAL to stringResource(R.string.speed_normal),
                    AnimationSpeed.ID_SNAPPY to stringResource(R.string.speed_fast)
                ),
                settings.animSpeedPortrait,
                { save { repository.setAnimSpeedPortrait(it); repository.setAnimSpeedLandscape(it) } }
            )
        }
        Choice(stringResource(R.string.haptics)) {
            ChoiceBar(
                listOf(
                    HapticStrength.OFF.id to stringResource(R.string.haptics_off),
                    HapticStrength.LIGHT.id to stringResource(R.string.haptics_light),
                    HapticStrength.NORMAL.id to stringResource(R.string.haptics_normal),
                    HapticStrength.STRONG.id to stringResource(R.string.haptics_strong)
                ),
                settings.hapticStrength, { save { repository.setHapticStrength(it) } }
            )
        }
    }

    Group(stringResource(R.string.gestures_title)) {
        PlainRow(stringResource(R.string.gesture_tap), icon = Icons.Rounded.TouchApp)
        PlainRow(stringResource(R.string.gesture_hide), icon = Icons.Rounded.SwipeRight)
        PlainRow(stringResource(R.string.gesture_show), icon = Icons.Rounded.SwipeLeft)
        PlainRow(stringResource(R.string.gesture_shade), icon = Icons.Rounded.SwipeDown)
    }
}

/** Seconds, close together where it matters. */
private val HideSteps = listOf(1, 2, 3, 4, 5, 6, 8, 10, 15, 20, 30, 45, 60)

/** Sends a sample to the real island at the top of the screen. */
@Composable
private fun TryIt(repo: INotificationRepository, enabled: Boolean, scope: CoroutineScope) {
    val context = LocalContext.current
    fun card(event: IslandEvent) = sample(context, repo, scope, event)
    fun unlock(kind: UnlockScan.Kind) {
        scope.launch {
            UnlockScan.demo(kind)
            delay(if (kind == UnlockScan.Kind.Face) UNLOCK_DEMO_MS else 0L)
            UnlockScan.demoMatch()
        }
    }
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        Text(
            stringResource(R.string.try_title), style = AppType.chip, color = c.inkSoft,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TryChip(R.string.try_message, Icons.Rounded.ChatBubble, enabled) { card(IslandEvent.NOTIFICATION) }
            TryChip(R.string.event_music, Icons.Rounded.MusicNote, enabled) { card(IslandEvent.MUSIC) }
            TryChip(R.string.try_charging, Icons.Rounded.BatteryChargingFull, enabled) { card(IslandEvent.PLUGGED_IN) }
            TryChip(R.string.event_timer, Icons.Rounded.Timer, enabled) { card(IslandEvent.TIMER) }
            TryChip(R.string.try_face, Icons.Rounded.Face, enabled) { unlock(UnlockScan.Kind.Face) }
            TryChip(R.string.try_finger, Icons.Rounded.Fingerprint, enabled) { unlock(UnlockScan.Kind.Finger) }
        }
    }
}

private fun sample(context: Context, repo: INotificationRepository, scope: CoroutineScope, event: IslandEvent) {
    DemoEvents.show(context, repo, event, autoExpand = false)
    scope.launch {
        delay(DEMO_MS)
        DemoEvents.clear(repo, event, context)
    }
}

@Composable
private fun TryChip(label: Int, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        Modifier.clip(CircleShape).background(c.pane).glassRim(20.dp, c)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, null, Modifier.size(18.dp), c.accent)
        Text(stringResource(label), style = AppType.chip, color = c.ink)
    }
}

private class Sample(val icon: ImageVector, val tint: Color, val title: Int, val value: Int)

private val Samples = listOf(
    Sample(Icons.Rounded.MusicNote, Color(0xFFFF7A59), R.string.sample_song, 0),
    Sample(Icons.Rounded.Timer, Color(0xFFFFA62B), R.string.event_timer, R.string.sample_timer),
    Sample(Icons.Rounded.BatteryChargingFull, Color(0xFF2CC58A), R.string.try_charging, R.string.sample_battery),
    Sample(Icons.Rounded.ChatBubble, Color(0xFF3E8BFF), R.string.sample_name, R.string.sample_message)
)

private enum class Pose { Hole, Dot, Capsule }

/** The top of a small screen with an island that behaves the way it is set up below. */
@Composable
private fun Stage(settings: ColorIslandSettings, modifier: Modifier = Modifier) {
    val speed = AnimationSpeed.fromId(settings.animSpeedPortrait)
    var pose by remember { mutableStateOf(Pose.Hole) }
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.enabled, settings.colorOsDot, settings.idleTimeoutNever, settings.animSpeedPortrait) {
        pose = Pose.Hole
        if (!settings.enabled) return@LaunchedEffect
        delay(350)
        while (true) {
            pose = Pose.Capsule
            delay(2_300)
            if (!settings.idleTimeoutNever) {
                pose = if (settings.colorOsDot) Pose.Dot else Pose.Hole
                delay(1_500)
            }
            index = (index + 1) % Samples.size
        }
    }
    val spec = spring<androidx.compose.ui.unit.Dp>(0.74f, 330f * speed.stiffnessScale)
    val width by animateDpAsState(if (pose == Pose.Capsule) 214.dp else HOLE, spec, label = "w")
    val height by animateDpAsState(if (pose == Pose.Capsule) 34.dp else HOLE, spec, label = "h")
    val dot by animateFloatAsState(if (pose == Pose.Dot) 1f else 0f, tween(speed.userDurationMs(180)), label = "dot")
    val sample = Samples[index]
    Box(
        modifier.fillMaxWidth().height(142.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0F6FDB), Color(0xFF18A79B), Color(0xFFF2A27E))))
            .alpha(1f)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text("14:44", style = AppType.chip, color = Color.White, modifier = Modifier.weight(1f))
            Box(
                Modifier.padding(top = 3.dp).size(width = 22.dp, height = 11.dp).clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.35f))
            ) { Box(Modifier.size(width = 15.dp, height = 11.dp).background(Color.White)) }
        }
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = 23.dp - height / 2).size(width, height)
                .clip(CircleShape).background(Color.Black)
        ) {
            androidx.compose.animation.AnimatedVisibility(
                pose == Pose.Capsule, enter = fadeIn(tween(160, 90)), exit = fadeOut(tween(70))
            ) { Capsule(sample) }
            if (dot > 0f) {
                Icon(
                    sample.icon, null, Modifier.align(Alignment.Center).size(13.dp).alpha(dot), sample.tint
                )
            }
        }
        // The camera is always there, whatever the island does
        if (pose == Pose.Capsule) {
            Box(
                Modifier.align(Alignment.TopCenter).offset(y = 23.dp - 9.dp).size(18.dp).clip(CircleShape)
                    .background(Color(0xFF0B1118))
            )
        }
        AnimatedContent(
            settings.enabled, Modifier.align(Alignment.BottomStart).padding(18.dp),
            transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "line"
        ) { on ->
            Text(
                stringResource(if (on) R.string.stage_on else R.string.stage_off), style = AppType.body,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

private val HOLE = 21.dp

@Composable
private fun Capsule(sample: Sample) {
    Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(23.dp).clip(CircleShape).background(sample.tint), contentAlignment = Alignment.Center) {
            Icon(sample.icon, null, Modifier.size(14.dp), Color.White)
        }
        Text(
            stringResource(sample.title), style = AppType.tiny, color = Color.White, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp).width(58.dp)
        )
        Box(Modifier.weight(1f))
        if (sample.value != 0) {
            Text(
                stringResource(sample.value), style = AppType.tiny, color = sample.tint, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp)
            )
        } else {
            Row(
                Modifier.padding(end = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (h in listOf(7, 13, 9, 15, 8)) {
                    Box(Modifier.size(width = 2.5.dp, height = h.dp).clip(CircleShape).background(sample.tint))
                }
            }
        }
    }
}
