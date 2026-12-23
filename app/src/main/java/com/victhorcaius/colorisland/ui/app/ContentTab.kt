/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.data.AppShortcutProvider
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.LaunchableApp
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Events that belong together share one tile. */
internal enum class EventGroup(val label: Int, val icon: ImageVector, val tint: Color, vararg val events: IslandEvent) {
    Message(R.string.event_message, Icons.Rounded.Notifications, Color(0xFF3E8BFF), IslandEvent.NOTIFICATION),
    Call(R.string.event_call, Icons.Rounded.Call, Color(0xFF24B36B), IslandEvent.CALL, IslandEvent.CALL_ENDED),
    Music(R.string.event_music, Icons.Rounded.MusicNote, Color(0xFFFF6B57), IslandEvent.MUSIC),
    Clock(
        R.string.event_timer, Icons.Rounded.Alarm, Color(0xFFF59A1B),
        IslandEvent.TIMER, IslandEvent.TIMER_FINISHED, IslandEvent.STOPWATCH
    ),
    Route(R.string.event_route, Icons.Rounded.Navigation, Color(0xFF12A594), IslandEvent.NAVIGATION),
    Delivery(R.string.event_delivery, Icons.Rounded.LocalShipping, Color(0xFFD9722B), IslandEvent.LIVE_ACTIVITY),
    Recording(
        R.string.event_recording, Icons.Rounded.FiberManualRecord, Color(0xFFE5484D),
        IslandEvent.SCREEN_RECORDING, IslandEvent.AUDIO_RECORDING
    ),
    Transfer(
        R.string.event_transfer, Icons.Rounded.Download, Color(0xFF2F9BD8), IslandEvent.DOWNLOAD, IslandEvent.UPLOAD,
        IslandEvent.BACKUP, IslandEvent.FILE_COPY_MOVE, IslandEvent.FILE_DELETE, IslandEvent.APP_INSTALL
    ),
    Battery(
        R.string.event_battery, Icons.Rounded.BatteryChargingFull, Color(0xFF2BB673), IslandEvent.PLUGGED_IN,
        IslandEvent.PLUGGED_OUT, IslandEvent.LOW_BATTERY, IslandEvent.BATTERY_SAVER, IslandEvent.FULLY_CHARGED
    ),
    Devices(
        R.string.event_devices, Icons.Rounded.Bluetooth, Color(0xFF4C6FFF),
        *IslandEvent.entries.filter { "bluetooth" in it.id || "headphones" in it.id || "usb" in it.id }.toTypedArray()
    ),
    Network(
        R.string.event_network, Icons.Rounded.Wifi, Color(0xFF0FA3B1),
        *IslandEvent.entries.filter {
            it.id.startsWith("wifi") || it.id.startsWith("vpn") || it.id == "hotspot" || it.id == "airplane_mode"
        }.toTypedArray()
    ),
    Torch(R.string.event_torch, Icons.Rounded.FlashlightOn, Color(0xFFE0A100), IslandEvent.FLASHLIGHT),
    Ringer(
        R.string.event_ringer, Icons.Rounded.Vibration, Color(0xFF7C66DC),
        IslandEvent.RING, IslandEvent.VIBRATE, IslandEvent.SILENT, IslandEvent.DND, IslandEvent.MODE
    ),
    Volume(R.string.event_volume, Icons.Rounded.VolumeUp, Color(0xFF5B7083), IslandEvent.VOLUME),
    Unlock(R.string.event_unlock, Icons.Rounded.Face, Color(0xFF0C8A5B), IslandEvent.FACE_UNLOCK)
}

private enum class LockChoice { Full, IconOnly, CallsOnly, Nothing }

private fun lockChoice(s: ColorIslandSettings): LockChoice = when {
    !s.showOnLockScreen -> LockChoice.Nothing
    s.hideAllOnLockScreen -> LockChoice.CallsOnly
    s.lockScreenPrivacy == "AppIconOnly" -> LockChoice.IconOnly
    else -> LockChoice.Full
}

/** Second tab: what comes to the island. */
@Composable
internal fun ContentTab(editor: SettingsEditor, gate: Gate, onApps: () -> Unit) {
    val settings = editor.now
    val c = LocalAppColors.current
    fun set(how: (ColorIslandSettings) -> ColorIslandSettings) = editor.change(how)

    Group(stringResource(R.string.news_title)) {
        SwitchRow(
            stringResource(R.string.auto_open), settings.autoExpandOnNotification, { on -> set { it.copy(autoExpandOnNotification = on) } },
            note = stringResource(if (settings.autoExpandOnNotification) R.string.auto_open_on_note else R.string.auto_open_note)
        )
        Choice(stringResource(R.string.dnd_title)) {
            // With news that never opens there is nothing to keep from opening
            val choices = if (settings.autoExpandOnNotification) DndChoice.entries else listOf(DndChoice.Quiet, DndChoice.Off)
            ChoiceBar(
                choices.map {
                    it to stringResource(
                        when (it) {
                            DndChoice.Open -> R.string.dnd_open
                            DndChoice.Quiet -> if (settings.autoExpandOnNotification) R.string.dnd_quiet else R.string.dnd_same
                            DndChoice.Off -> R.string.dnd_off
                        }
                    )
                },
                if (settings.dnd in choices) settings.dnd else DndChoice.Quiet, { choice -> set { it.copy(dnd = choice) } }
            )
            Text(
                stringResource(
                    when {
                        settings.dnd == DndChoice.Off -> R.string.dnd_off_note
                        !settings.autoExpandOnNotification -> R.string.dnd_same_note
                        settings.dnd == DndChoice.Open -> R.string.dnd_open_note
                        else -> R.string.dnd_quiet_note
                    }
                ), style = AppType.note, color = c.inkSoft
            )
        }
        SwitchRow(
            stringResource(R.string.only_island), settings.blockSystemPopups, { on -> set { it.copy(blockSystemPopups = on) } },
            note = stringResource(if (gate.module.popups) R.string.only_island_note else R.string.needs_module)
        )
    }

    Group(stringResource(R.string.events_title), stringResource(R.string.events_note)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EventGroup.entries.chunked(3).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { group ->
                        EventTile(
                            stringResource(group.label), group.icon, group.tint,
                            group.events.any { settings.isEventEnabled(it.id) },
                            { on ->
                                val ids = group.events.map { it.id }.toSet()
                                set { it.copy(disabledEvents = if (on) it.disabledEvents - ids else it.disabledEvents + ids) }
                            },
                            Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        val off = settings.disabledNotificationPackages.size
        PlainRow(
            stringResource(R.string.apps_title),
            if (off == 0) stringResource(R.string.apps_all) else stringResource(R.string.apps_some_off, off),
            Icons.Rounded.Apps, modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onApps)
        ) { Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), c.inkSoft) }
    }

    Group(stringResource(R.string.lock_title)) {
        ChoiceBar(
            listOf(
                LockChoice.Full to stringResource(R.string.lock_full),
                LockChoice.IconOnly to stringResource(R.string.lock_icon),
                LockChoice.CallsOnly to stringResource(R.string.lock_calls),
                LockChoice.Nothing to stringResource(R.string.lock_nothing)
            ),
            lockChoice(settings),
            { choice ->
                set {
                    it.copy(
                        showOnLockScreen = choice != LockChoice.Nothing, hideAllOnLockScreen = choice == LockChoice.CallsOnly,
                        lockScreenPrivacy = if (choice == LockChoice.IconOnly) "AppIconOnly" else "FullContent"
                    )
                }
            },
            Modifier.padding(vertical = 4.dp)
        )
    }

    Group(stringResource(R.string.event_music)) {
        SwitchRow(
            stringResource(R.string.lyrics), settings.showMusicLyrics, { on -> set { it.copy(showMusicLyrics = on) } },
            note = stringResource(R.string.lyrics_note)
        )
        SwitchRow(
            stringResource(R.string.lyric_strip), settings.lyricStrip && settings.showMusicLyrics, { on -> set { it.copy(lyricStrip = on) } },
            note = stringResource(R.string.lyric_strip_note), enabled = settings.showMusicLyrics
        )
        if (settings.showMusicLyrics && settings.lyricStrip) ChoiceBar(
            listOf(false to stringResource(R.string.lyric_one), true to stringResource(R.string.lyric_two)),
            settings.lyricStripTwo, { two -> set { it.copy(lyricStripTwo = two) } }, Modifier.padding(vertical = 4.dp)
        )
    }
}

/** Which apps may send their notifications to the island. */
@Composable
internal fun AppsPage(editor: SettingsEditor, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = editor.now
    val c = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<LaunchableApp>?>(null) {
        value = withContext(Dispatchers.IO) { AppShortcutProvider.installedApps(context) }
    }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.pane).glassRim(22.dp, c)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.back), onClick = onBack),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), Modifier.size(22.dp), c.ink) }
            Text(stringResource(R.string.apps_title), style = AppType.title.copy(fontSize = AppType.section.fontSize * 1.35f),
                color = c.ink, modifier = Modifier.padding(start = 14.dp))
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape).background(c.pane).glassRim(24.dp, c)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), c.inkSoft)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(stringResource(R.string.apps_search), style = AppType.body, color = c.inkSoft)
                BasicTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = AppType.body.copy(color = c.ink), cursorBrush = SolidColor(c.accent)
                )
            }
        }
        GlassPane(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom + 16.dp
                )
            ) {
                items(shown, key = { it.packageName }) { app ->
                    val on = app.packageName !in settings.disabledNotificationPackages
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .toggleable(on, role = Role.Switch) { wanted ->
                                editor.change {
                                    val off = it.disabledNotificationPackages
                                    it.copy(disabledNotificationPackages = if (wanted) off - app.packageName else off + app.packageName)
                                }
                            }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIcon(app.packageName)
                        Text(
                            app.label, style = AppType.row, color = c.ink, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        GlassSwitch(on)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            quietly { context.packageManager.getApplicationIcon(packageName).toBitmap(108, 108).asImageBitmap() }
        }
    }
    val shape = RoundedCornerShape(11.dp)
    val shown = icon
    if (shown != null) Image(shown, null, Modifier.size(38.dp).clip(shape))
    else Box(Modifier.size(38.dp).clip(shape).background(LocalAppColors.current.inkFaint)) {
        Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(18.dp).align(Alignment.Center), LocalAppColors.current.inkSoft)
    }
}
