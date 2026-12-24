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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeDown
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.island.HoleFinder
import com.victhorcaius.colorisland.model.MiddleKind
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticStrength
import com.victhorcaius.colorisland.util.UnlockScan
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** First tab: the island itself, how it looks, where it is and who stands in it. The little phone above shows each change. */
@Composable
internal fun IslandTab(editor: SettingsEditor, deck: DemoDeck, gate: Gate) {
    val s = editor.now
    val c = LocalAppColors.current
    fun set(how: (ColorIslandSettings) -> ColorIslandSettings) = editor.change(how)

    Try(deck)

    GlassPane(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().toggleable(s.enabled, role = Role.Switch) { on -> editor.atOnce { it.copy(enabled = on) } }
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.island_switch), style = AppType.section, color = c.ink)
                Text(stringResource(if (s.enabled) R.string.island_on else R.string.island_off), style = AppType.note, color = c.inkSoft)
            }
            GlassSwitch(s.enabled)
        }
    }

    PlaceGroup(s, ::set)

    Group(stringResource(R.string.shape_title)) {
        Choice(stringResource(R.string.bubble)) {
            ChoiceBar(
                listOf(0 to stringResource(R.string.bubble_none), 1 to stringResource(R.string.bubble_one), 2 to stringResource(R.string.bubble_two)),
                s.bubbles, { n -> set { it.copy(bubbles = n) } }
            )
            Text(
                stringResource(
                    when (s.bubbles) {
                        0 -> R.string.bubble_none_note
                        1 -> R.string.bubble_one_note
                        else -> R.string.bubble_two_note
                    }
                ), style = AppType.note, color = c.inkSoft
            )
        }
        Unfolds(s.bubbles > 0) {
            Text(stringResource(R.string.middle_title), style = AppType.row, color = c.ink, modifier = Modifier.padding(top = 6.dp))
            Text(stringResource(R.string.middle_note), style = AppType.note, color = c.inkSoft, modifier = Modifier.padding(bottom = 6.dp))
            MiddleOrder(s.middle) { order -> set { it.copy(middle = order) } }
            Reset(s.middle != MiddleKind.DEFAULT) { set { it.copy(middle = MiddleKind.DEFAULT) } }
        }
    }

    Group(stringResource(R.string.shelf_title)) {
        SwitchRow(stringResource(R.string.shelf_switch), s.shelf, { on -> set { it.copy(shelf = on) } }, note = stringResource(R.string.shelf_note))
    }

    Group(stringResource(R.string.bar_title)) {
        SwitchRow(
            stringResource(R.string.hide_icons), s.hideIconsBehindIsland, { on -> set { it.copy(hideIconsBehindIsland = on) } },
            note = stringResource(if (gate.module.icons) R.string.hide_icons_note else R.string.needs_module)
        )
        Unfolds(s.hideIconsBehindIsland) {
            FineSlider(stringResource(R.string.gap_clock), "${s.clockGap}", s.clockGap, ColorIslandSettings.GAP) { v -> set { it.copy(clockGap = v) } }
            FineSlider(stringResource(R.string.gap_battery), "${s.batteryGap}", s.batteryGap, ColorIslandSettings.GAP) { v -> set { it.copy(batteryGap = v) } }
            val d = ColorIslandSettings.Default
            Reset(s.clockGap != d.clockGap || s.batteryGap != d.batteryGap) { set { it.copy(clockGap = d.clockGap, batteryGap = d.batteryGap) } }
        }
        SwitchRow(
            stringResource(R.string.fullscreen), s.hideInFullscreen, { on -> set { it.copy(hideInFullscreen = on) } },
            note = stringResource(R.string.fullscreen_note)
        )
    }

    Group(stringResource(R.string.hide_title)) {
        SwitchRow(
            stringResource(R.string.hide_auto), !s.idleTimeoutNever, { on -> set { it.copy(idleTimeoutNever = !on) } },
            note = stringResource(R.string.hide_auto_note)
        )
        // Either it goes by itself, or it can be there all the time
        Unfolds(s.idleTimeoutNever) {
            SwitchRow(
                stringResource(R.string.always_there), s.alwaysThere, { on -> set { it.copy(alwaysThere = on) } },
                note = stringResource(R.string.always_there_note)
            )
        }
        Unfolds(!s.idleTimeoutNever) {
            val seconds = (s.idleTimeoutMs + 500) / 1000
            val step = HideSteps.indices.minBy { abs(HideSteps[it] - seconds) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(stringResource(R.string.hide_after), style = AppType.row, color = c.ink, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.seconds, seconds), style = AppType.row, color = c.accent)
            }
            val choose = { n: Int -> set { it.copy(idleTimeoutMs = HideSteps[n] * 1000) } }
            StepSlider(step, HideSteps.indices, stringResource(R.string.hide_after), choose, onStep = choose)
        }
    }

    Group(stringResource(R.string.motion_title)) {
        SwitchRow(
            stringResource(R.string.effects), s.effects, { on -> set { it.copy(effects = on) } },
            note = stringResource(if (s.effects) R.string.effects_note else R.string.effects_off_note)
        )
        Choice(stringResource(R.string.motion_speed)) {
            ChoiceBar(
                listOf(
                    AnimationSpeed.ID_RELAXED to stringResource(R.string.speed_slow),
                    AnimationSpeed.ID_NORMAL to stringResource(R.string.speed_normal),
                    AnimationSpeed.ID_SNAPPY to stringResource(R.string.speed_fast)
                ),
                s.animSpeedPortrait, { v -> set { it.copy(animSpeedPortrait = v) } }
            )
        }
        SwitchRow(
            stringResource(R.string.spin), s.spinCover, { on -> set { it.copy(spinCover = on) } }, note = stringResource(R.string.spin_note)
        )
        Choice(stringResource(R.string.haptics)) {
            ChoiceBar(
                listOf(
                    HapticStrength.OFF.id to stringResource(R.string.haptics_off),
                    HapticStrength.LIGHT.id to stringResource(R.string.haptics_light),
                    HapticStrength.NORMAL.id to stringResource(R.string.haptics_normal),
                    HapticStrength.STRONG.id to stringResource(R.string.haptics_strong)
                ),
                s.hapticStrength, { v -> set { it.copy(hapticStrength = v) } }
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

/** Only there when the switch above it makes it matter. */
@Composable
internal fun Unfolds(on: Boolean, content: @Composable ColumnScope.() -> Unit) =
    AnimatedVisibility(on, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { Column(content = content) }

@Composable
private fun Reset(on: Boolean, onClick: () -> Unit) = Unfolds(on) {
    GlassButton(stringResource(R.string.place_reset), onClick, Modifier.fillMaxWidth().padding(top = 8.dp), Icons.Rounded.RestartAlt)
}

/** Everything that can be sent to the little phone. */
@Composable
internal fun Try(deck: DemoDeck) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.try_title), style = AppType.chip, color = c.inkSoft, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            for (line in DemoKind.entries.chunked((DemoKind.entries.size + 1) / 2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (kind in line) TryChip(kind.label, kind.icon, deck.has(kind)) { deck.send(kind) }
                if (DemoKind.entries.last() in line) {
                    TryChip(R.string.try_face, Icons.Rounded.Face, false) { deck.unlock(UnlockScan.Kind.Face) }
                    TryChip(R.string.try_finger, Icons.Rounded.Fingerprint, false) { deck.unlock(UnlockScan.Kind.Finger) }
                    TryChip(R.string.demo_camera, Icons.Rounded.CameraFront, deck.camera) { deck.openCamera() }
                }
            }
        }
    }
}

/** The island finds the lens by itself; this is for the last half millimetre. */
@Composable
private fun PlaceGroup(s: ColorIslandSettings, set: ((ColorIslandSettings) -> ColorIslandSettings) -> Unit) {
    val context = LocalContext.current
    val place by HoleFinder.place.collectAsState()
    val found = remember(place) { HoleFinder.find(context, place) }
    val x = (s.islandX * 2f).roundToInt()
    val y = (s.islandY * 2f).roundToInt()
    Group(
        stringResource(R.string.place_title),
        stringResource(
            when (found.source) {
                HoleFinder.Source.ColorOs -> R.string.place_exact
                HoleFinder.Source.Cutout -> R.string.place_cutout
                HoleFinder.Source.Guess -> R.string.place_guess
            }
        )
    ) {
        FineSlider(stringResource(R.string.place_x), dpText(x), x, halves(ColorIslandSettings.MOVE_X)) { v -> set { it.copy(islandX = v / 2f) } }
        FineSlider(stringResource(R.string.place_y), dpText(y), y, halves(ColorIslandSettings.MOVE_Y)) { v -> set { it.copy(islandY = v / 2f) } }
        // Lower than the lens there is nothing to choose
        val low = ceil(found.hole.size / context.resources.displayMetrics.density).toInt() + 2
        val heights = low.coerceIn(ColorIslandSettings.HEIGHT.first, ColorIslandSettings.HEIGHT.last - 1)..ColorIslandSettings.HEIGHT.last
        val high = s.islandHeight.coerceIn(heights)
        FineSlider(stringResource(R.string.place_width), "${s.islandWidth} dp", s.islandWidth, ColorIslandSettings.WIDTH) { v -> set { it.copy(islandWidth = v) } }
        FineSlider(stringResource(R.string.place_height), "$high dp", high, heights) { v -> set { it.copy(islandHeight = v) } }
        val d = ColorIslandSettings.Default
        Reset(x != 0 || y != 0 || s.islandWidth != d.islandWidth || s.islandHeight != d.islandHeight) {
            set { it.copy(islandX = 0f, islandY = 0f, islandWidth = d.islandWidth, islandHeight = d.islandHeight) }
        }
    }
}

private fun halves(range: ClosedFloatingPointRange<Float>) = (range.start * 2).roundToInt()..(range.endInclusive * 2).roundToInt()

private fun dpText(half: Int): String = (if (half > 0) "+" else "") + (if (half % 2 == 0) "${half / 2}" else "${half / 2f}")

@Composable
private fun TryChip(label: Int, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        Modifier.clip(CircleShape).background(if (on) c.accent else c.pane).glassRim(20.dp, c).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(icon, null, Modifier.size(18.dp), if (on) c.onAccent else c.accent)
        Text(stringResource(label), style = AppType.chip, color = if (on) c.onAccent else c.ink)
    }
}
