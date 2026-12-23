/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.model.MiddleKind

private val ROW = 48.dp

private val MiddleKind.label: Int
    get() = when (this) {
        MiddleKind.Music -> R.string.event_music
        MiddleKind.Call -> R.string.event_call
        MiddleKind.Route -> R.string.event_route
        MiddleKind.Clock -> R.string.middle_clock
        MiddleKind.Record -> R.string.event_recording
        MiddleKind.Delivery -> R.string.event_delivery
        MiddleKind.Transfer -> R.string.event_transfer
        MiddleKind.Message -> R.string.event_message
        MiddleKind.State -> R.string.middle_state
    }

/** Who has the middle of the island before others: a list to be dragged into order, and below it whoever goes to the bubbles. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MiddleOrder(order: List<MiddleKind>, onChange: (List<MiddleKind>) -> Unit) {
    val c = LocalAppColors.current
    val row = with(LocalDensity.current) { ROW.toPx() }
    var list by remember(order) { mutableStateOf(order) }
    var held by remember(order) { mutableStateOf<MiddleKind?>(null) }
    var pulled by remember(order) { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxWidth().height(ROW * list.size)) {
        for (kind in order) key(kind) {
            val at = list.indexOf(kind)
            val mine = held == kind
            val y by animateFloatAsState(if (mine) pulled else at * row, if (mine) snap() else spring(0.86f, 520f), label = "row")
            Row(
                Modifier.zIndex(if (mine) 1f else 0f).fillMaxWidth().height(ROW).graphicsLayer {
                    translationY = y
                    scaleX = if (mine) 1.02f else 1f
                    scaleY = if (mine) 1.02f else 1f
                }.padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (mine) c.accent.copy(alpha = 0.22f) else c.paneSunk),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp, ROW).pointerInput(order) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                pulled = list.indexOf(kind) * row
                                held = kind
                            },
                            onDragEnd = {
                                held = null
                                onChange(list)
                            },
                            onDragCancel = {
                                held = null
                                list = order
                            }
                        ) { change, dy ->
                            change.consume()
                            pulled = (pulled + dy).coerceIn(0f, row * (list.size - 1))
                            val to = ((pulled + row / 2f) / row).toInt().coerceIn(list.indices)
                            if (list.indexOf(kind) != to) list = (list - kind).toMutableList().apply { add(to, kind) }
                        }
                    }, Alignment.Center
                ) { Icon(Icons.Rounded.DragHandle, null, Modifier.size(21.dp), c.inkSoft) }
                Text("${at + 1}", style = AppType.chip, color = c.accent, modifier = Modifier.padding(end = 10.dp))
                Text(stringResource(kind.label), style = AppType.row, color = c.ink, maxLines = 1, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { onChange(order - kind) }, Alignment.Center
                ) { Icon(Icons.Rounded.Remove, stringResource(R.string.middle_remove), Modifier.size(19.dp), c.inkSoft) }
            }
        }
    }
    val rest = MiddleKind.entries - order.toSet()
    if (rest.isEmpty()) return
    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.middle_rest), style = AppType.note, color = c.inkSoft)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in rest) Row(
                Modifier.clip(CircleShape).background(c.paneSunk).clickable(role = Role.Button) { onChange(order + kind) }
                    .padding(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
                Arrangement.spacedBy(5.dp), Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Add, stringResource(R.string.middle_add), Modifier.size(17.dp), c.accent)
                Text(stringResource(kind.label), style = AppType.chip, color = c.ink)
            }
        }
    }
}
