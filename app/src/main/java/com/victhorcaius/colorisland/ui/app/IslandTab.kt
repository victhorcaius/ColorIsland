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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.service.ListenerCare
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.DemoEvents
import com.victhorcaius.colorisland.util.DemoNotification
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.UnlockScan
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** With auto-hide on a sample leaves by itself; with it off it stays until its button is tapped again. */
private const val DEMO_MS = 12_000L
private const val PLACE_SAMPLE_MS = 8_000L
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

    TryIt(notifications, settings, scope)

    PlaceGroup(repository, notifications, settings)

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
            }
        }
    }

    Group(stringResource(R.string.shape_title)) {
        SwitchRow(
            stringResource(R.string.bubble), settings.secondBubble, { on -> save { repository.setSecondBubble(on) } },
            note = stringResource(R.string.bubble_note), icon = Icons.Rounded.BubbleChart
        )
        SwitchRow(
            stringResource(R.string.spin), settings.spinCover, { on -> save { repository.setSpinCover(on) } },
            note = stringResource(R.string.spin_note), icon = Icons.Rounded.Album
        )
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
                { save { repository.setAnimSpeedPortrait(it) } }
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
        PlainRow(stringResource(R.string.gesture_side), icon = Icons.Rounded.Swipe)
        PlainRow(stringResource(R.string.gesture_show), icon = Icons.Rounded.CameraFront)
        PlainRow(stringResource(R.string.gesture_up), icon = Icons.Rounded.SwipeUp)
        PlainRow(stringResource(R.string.gesture_shade), icon = Icons.Rounded.SwipeDown)
        PlainRow(stringResource(R.string.gesture_sideways), icon = Icons.Rounded.ScreenRotation)
    }
}

/** Seconds, close together where it matters. */
private val HideSteps = listOf(1, 2, 3, 4, 5, 6, 8, 10, 15, 20, 30, 45, 60)

/** Sends a sample to the real island at the top of the screen; a second tap takes it away again. */
@Composable
private fun TryIt(repo: INotificationRepository, settings: ColorIslandSettings, scope: CoroutineScope) {
    val context = LocalContext.current
    val enabled = settings.enabled
    val cards by repo.notifications.collectAsState()
    val path by ListenerCare.path.collectAsState()
    val on = cards.filter { DemoEvents.isDemoKey(it.key) }
        .mapTo(HashSet()) { if (DemoNotification.isDemoKey(it.key)) DemoEvents.keyFor(IslandEvent.NOTIFICATION) else it.key }
    fun card(event: IslandEvent) {
        if (DemoEvents.keyFor(event) in on) return DemoEvents.clear(repo, event, context)
        DemoEvents.show(context, repo, event, autoExpand = false, stays = settings.idleTimeoutNever)
        if (settings.idleTimeoutNever) return
        scope.launch {
            delay(DEMO_MS)
            DemoEvents.clear(repo, event, context)
        }
    }
    fun unlock(kind: UnlockScan.Kind) {
        scope.launch {
            UnlockScan.demo(kind)
            delay(if (kind == UnlockScan.Kind.Face) UNLOCK_DEMO_MS else 0L)
            UnlockScan.demoMatch()
        }
    }
    val c = LocalAppColors.current
    @Composable
    fun Chip(label: Int, icon: ImageVector, event: IslandEvent) =
        TryChip(label, icon, enabled, DemoEvents.keyFor(event) in on) { card(event) }
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        Text(
            stringResource(R.string.try_title), style = AppType.chip, color = c.inkSoft,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(R.string.try_message, Icons.Rounded.ChatBubble, IslandEvent.NOTIFICATION)
            Chip(R.string.event_music, Icons.Rounded.MusicNote, IslandEvent.MUSIC)
            Chip(R.string.try_charging, Icons.Rounded.BatteryChargingFull, IslandEvent.PLUGGED_IN)
            Chip(R.string.event_timer, Icons.Rounded.Timer, IslandEvent.TIMER)
            TryChip(R.string.try_face, Icons.Rounded.Face, enabled, false) { unlock(UnlockScan.Kind.Face) }
            TryChip(R.string.try_finger, Icons.Rounded.Fingerprint, enabled, false) { unlock(UnlockScan.Kind.Finger) }
        }
        if (enabled && path == ListenerCare.Path.None) {
            Text(
                stringResource(R.string.try_no_listener), style = AppType.note, color = c.warn,
                modifier = Modifier.padding(start = 6.dp, top = 8.dp)
            )
        }
    }
}

/** The island finds the lens by itself; this is for the last half millimetre. The real island follows the finger. */
@Composable
private fun PlaceGroup(repository: ColorIslandSettingsRepository, repo: INotificationRepository, settings: ColorIslandSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val place by HoleFinder.place.collectAsState()
    val source = remember(place) { HoleFinder.find(context, place).source }
    var touched by remember { mutableIntStateOf(0) }
    if (settings.enabled) LaunchedEffect(touched) {
        if (touched == 0) return@LaunchedEffect
        // Something has to be on the island to see it move
        if (repo.notifications.value.isEmpty()) DemoEvents.show(context, repo, IslandEvent.TIMER, autoExpand = false, stays = true)
        else return@LaunchedEffect
        delay(PLACE_SAMPLE_MS)
        while (true) {
            val before = touched
            delay(PLACE_SAMPLE_MS)
            if (before == touched) break
        }
        DemoEvents.clear(repo, IslandEvent.TIMER, context)
    }
    fun save(block: suspend () -> Unit) {
        touched++
        scope.launch { block() }
    }
    val x = (settings.islandX * 2f).roundToInt()
    val y = (settings.islandY * 2f).roundToInt()
    val size = settings.islandSize
    Group(
        stringResource(R.string.place_title),
        stringResource(
            when (source) {
                HoleFinder.Source.ColorOs -> R.string.place_exact
                HoleFinder.Source.Cutout -> R.string.place_cutout
                HoleFinder.Source.Guess -> R.string.place_guess
            }
        )
    ) {
        FineSlider(stringResource(R.string.place_x), dpText(x), x, halves(ColorIslandSettings.MOVE_X)) {
            save { repository.setPlace(it / 2f, settings.islandY) }
        }
        FineSlider(stringResource(R.string.place_y), dpText(y), y, halves(ColorIslandSettings.MOVE_Y)) {
            save { repository.setPlace(settings.islandX, it / 2f) }
        }
        FineSlider(stringResource(R.string.place_size), "$size%", size, ColorIslandSettings.SIZE) {
            save { repository.setIslandSize(it) }
        }
        AnimatedVisibility(x != 0 || y != 0 || size != 100, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            GlassButton(
                stringResource(R.string.place_reset), { save { repository.resetPlace() } },
                Modifier.fillMaxWidth().padding(top = 8.dp), Icons.Rounded.RestartAlt
            )
        }
    }
}

private fun halves(range: ClosedFloatingPointRange<Float>) = (range.start * 2).roundToInt()..(range.endInclusive * 2).roundToInt()

private fun dpText(half: Int): String = (if (half > 0) "+" else "") + (if (half % 2 == 0) "${half / 2}" else "${half / 2f}")

@Composable
private fun TryChip(label: Int, icon: ImageVector, enabled: Boolean, on: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        Modifier.clip(CircleShape).background(if (on) c.accent else c.pane).glassRim(20.dp, c)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, null, Modifier.size(18.dp), if (on) c.onAccent else c.accent)
        Text(stringResource(label), style = AppType.chip, color = if (on) c.onAccent else c.ink)
    }
}

private class Sample(val icon: ImageVector, val tint: Color, val value: Int, val width: Dp)

private val Samples = listOf(
    Sample(Icons.Rounded.MusicNote, Color(0xFFFF7A59), 0, 104.dp),
    Sample(Icons.Rounded.Timer, Color(0xFFFFA62B), R.string.sample_timer, 122.dp),
    Sample(Icons.Rounded.BatteryChargingFull, Color(0xFF2CC58A), R.string.sample_battery, 104.dp),
    Sample(Icons.Rounded.ChatBubble, Color(0xFF3E8BFF), R.string.sample_name, 140.dp)
)

private enum class Pose { Hole, Capsule }

/** The top of a small screen with an island that behaves the way it is set up below. */
@Composable
private fun Stage(settings: ColorIslandSettings, modifier: Modifier = Modifier) {
    val speed = AnimationSpeed.fromId(settings.animSpeedPortrait)
    var pose by remember { mutableStateOf(Pose.Hole) }
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.enabled, settings.idleTimeoutNever, settings.animSpeedPortrait) {
        pose = Pose.Hole
        if (!settings.enabled) return@LaunchedEffect
        delay(350)
        while (true) {
            pose = Pose.Capsule
            delay(2_300)
            if (!settings.idleTimeoutNever) {
                pose = Pose.Hole
                delay(1_500)
            }
            index = (index + 1) % Samples.size
        }
    }
    val sample = Samples[index]
    val scale = settings.islandSize / 100f
    val spec = spring<Dp>(0.74f, 330f * speed.stiffnessScale)
    val width by animateDpAsState(if (pose == Pose.Capsule) sample.width * scale else HOLE, spec, label = "w")
    val height by animateDpAsState(if (pose == Pose.Capsule) 28.dp * scale else HOLE, spec, label = "h")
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
        }
        // The camera is always there, whatever the island does
        if (pose != Pose.Hole) {
            Box(
                Modifier.align(Alignment.TopCenter).offset(y = 23.dp - 9.5.dp).size(19.dp).clip(CircleShape)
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

private val HOLE = 19.dp

@Composable
private fun Capsule(sample: Sample) {
    Row(Modifier.fillMaxSize().padding(horizontal = 4.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(19.dp).clip(CircleShape).background(sample.tint), contentAlignment = Alignment.Center) {
            Icon(sample.icon, null, Modifier.size(12.dp), Color.White)
        }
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
