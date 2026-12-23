/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A titled group: a pane with rows. */
@Composable
internal fun Group(
    title: String? = null,
    note: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalAppColors.current
    GlassPane(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title != null) {
                Text(title, style = AppType.section, color = c.ink, modifier = Modifier.padding(bottom = 2.dp))
            }
            if (note != null) {
                Text(note, style = AppType.note, color = c.inkSoft, modifier = Modifier.padding(bottom = 6.dp))
            }
            content()
        }
    }
}

@Composable
internal fun RowIcon(icon: ImageVector, tint: Color = LocalAppColors.current.accent) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(20.dp), tint) }
}

@Composable
internal fun PlainRow(
    title: String,
    note: String? = null,
    icon: ImageVector? = null,
    tint: Color = LocalAppColors.current.accent,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val c = LocalAppColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).alpha(if (enabled) 1f else 0.45f).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        if (icon != null) RowIcon(icon, tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.row, color = c.ink)
            if (note != null) Text(note, style = AppType.note, color = c.inkSoft)
        }
        trailing()
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    note: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    PlainRow(
        title, note, icon, enabled = enabled,
        modifier = Modifier.clip(RoundedCornerShape(14.dp))
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
    ) { GlassSwitch(checked) }
}

/** Only drawn: the row around it takes the touch. */
@Composable
internal fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val track by animateColorAsState(if (checked) c.accent else c.inkFaint, label = "track")
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, spring(0.72f, 500f), label = "thumb")
    Box(modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape).background(track).glassRim(16.dp, c)) {
        Box(
            Modifier.offset(x = x, y = 2.dp).size(28.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(Color.White)
        )
    }
}

/** A few choices side by side, a lit pane slides to the chosen one. */
@Composable
internal fun <T> ChoiceBar(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val index = options.indexOfFirst { it.first == selected }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(16.dp)).background(c.paneSunk)
    ) {
        val step = maxWidth / options.size
        if (index >= 0) {
            val x by animateDpAsState(step * index, spring(0.8f, 420f), label = "choice")
            Box(
                Modifier.offset(x = x).width(step).fillMaxHeight().padding(4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (c.dark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.92f))
                    .glassRim(12.dp, c)
            )
        }
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEach { (value, label) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                        .selectable(value == selected, role = Role.RadioButton) { onSelect(value) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, style = AppType.chip, color = if (value == selected) c.ink else c.inkSoft,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun Choice(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = AppType.row, color = LocalAppColors.current.ink)
        content()
    }
}

/** Whole steps on a glass rail. [onDone] comes once the finger leaves. */
@Composable
internal fun StepSlider(
    value: Int,
    range: IntRange,
    label: String,
    onDone: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onStep: (Int) -> Unit = {}
) {
    val c = LocalAppColors.current
    val stepped = rememberUpdatedState(onStep)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val done = rememberUpdatedState(onDone)
    val now = rememberUpdatedState(value)
    val span = (range.last - range.first).coerceAtLeast(1)
    val share = dragged ?: ((value - range.first).toFloat() / span).coerceIn(0f, 1f)
    fun stepAt(s: Float) = range.first + (s * span).roundToInt()
    Column(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(40.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat())
                    setProgress { done.value(it.roundToInt().coerceIn(range)); true }
                }
                .pointerInput(range) {
                    detectTapGestures { done.value(stepAt((it.x / size.width).coerceIn(0f, 1f))) }
                }
                .pointerInput(range) {
                    var at = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { at = (it.x / size.width).coerceIn(0f, 1f); dragged = at },
                        onDragEnd = {
                            done.value(stepAt(at))
                            dragged = null
                        },
                        onDragCancel = { dragged = null; stepped.value(now.value) }
                    ) { change, dx ->
                        change.consume()
                        at = (at + dx / size.width).coerceIn(0f, 1f)
                        dragged = (stepAt(at) - range.first).toFloat() / span
                        stepped.value(stepAt(at))
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val travel = maxWidth - 26.dp
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.inkFaint))
            Box(Modifier.width(13.dp + travel * share).height(8.dp).clip(CircleShape).background(c.accent))
            Box(
                Modifier.offset(x = travel * share).size(26.dp).shadow(4.dp, CircleShape).clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

/** A slider with a step back and a step on beside it. [onChange] follows the finger. */
@Composable
internal fun FineSlider(title: String, shown: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val c = LocalAppColors.current
    Column(Modifier.padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, style = AppType.row, color = c.ink, modifier = Modifier.weight(1f))
            Text(shown, style = AppType.row, color = c.accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Nudge(Icons.Rounded.Remove, title, value > range.first) { onChange(value - 1) }
            StepSlider(value, range, title, onChange, Modifier.weight(1f), onChange)
            Nudge(Icons.Rounded.Add, title, value < range.last) { onChange(value + 1) }
        }
    }
}

@Composable
private fun Nudge(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(
        Modifier.size(38.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(c.paneSunk).glassRim(19.dp, c)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, Modifier.size(18.dp), c.ink) }
}

@Composable
internal fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    strong: Boolean = false,
    enabled: Boolean = true
) {
    val c = LocalAppColors.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f, spring(0.6f, 700f), label = "press")
    val ink = if (strong) c.onAccent else c.ink
    Row(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .heightIn(min = 46.dp).alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(23.dp))
            .background(if (strong) c.accent else c.paneSunk)
            .glassRim(23.dp, c)
            .clickable(touch, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(19.dp), ink)
        Text(label, style = AppType.row, color = ink, textAlign = TextAlign.Center)
    }
}

/** A tile of the event grid: lit while its events reach the island. */
@Composable
internal fun EventTile(label: String, icon: ImageVector, tint: Color, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val lit by animateFloatAsState(if (on) 1f else 0f, label = "tile")
    Column(
        modifier.heightIn(min = 92.dp).clip(RoundedCornerShape(20.dp))
            .background(c.paneSunk.copy(alpha = c.paneSunk.alpha + (if (c.dark) 0.07f else 0f) * lit))
            .background(Color.White.copy(alpha = if (c.dark) 0f else 0.55f * lit))
            .then(if (on) Modifier.glassRim(20.dp, c) else Modifier)
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (on) tint else c.inkFaint),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(20.dp), if (on) Color.White else c.inkSoft) }
        Text(
            label, style = AppType.tiny, color = if (on) c.ink else c.inkSoft, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(9.dp).clip(CircleShape).background(color))
}
