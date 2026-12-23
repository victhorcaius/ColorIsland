/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.ui.expanded

import com.victhorcaius.colorisland.model.say
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.IslandNotification

/** Mic glyph, timer and the recorder's own Pause / Resume and Stop buttons. */
@Composable
fun AudioRecordingExpanded(
    notification: IslandNotification?,
    bottomPadding: Dp,
    onCollapse: () -> Unit,
    settings: ColorIslandSettings = ColorIslandSettings.Default
) {
    RecorderCard(
        notification = notification,
        bottomPadding = bottomPadding,
        onCollapse = onCollapse,
        accent = Color(settings.screenRecordingColor),
        defaultTitle = say("Ghi âm", "Audio recording"),
        statusLabel = say("Đang ghi âm", "Audio recording"),
        leadingIcon = Icons.Rounded.Mic
    )
}
