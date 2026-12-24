/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.MiddleKind
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.HapticStrength
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.colorIslandDataStore by preferencesDataStore(
    name = "color_island_settings",
    corruptionHandler = ReplaceFileCorruptionHandler {
        AppLogRecorder.e("ColorIslandSettings", "settings corrupted, restoring defaults")
        emptyPreferences()
    }
)

/** The names under which the settings are kept. They must not change: people's choices are behind them. */
internal object Keys {
    val Enabled = booleanPreferencesKey("enabled")
    val IslandX = floatPreferencesKey("island_x")
    val IslandY = floatPreferencesKey("island_y")
    /** Up to 1.7 there was one size for both, in percent. */
    val IslandSize = intPreferencesKey("island_size")
    val IslandWidth = intPreferencesKey("island_width")
    val IslandHeight = intPreferencesKey("island_height")
    val AlwaysThere = booleanPreferencesKey("always_there")
    val IdleTimeoutNever = booleanPreferencesKey("idle_timeout_never")
    val IdleTimeoutMs = intPreferencesKey("idle_timeout_ms")
    val Speed = stringPreferencesKey("anim_speed_portrait")
    val Haptics = stringPreferencesKey("haptic_strength")
    val DisabledEvents = stringSetPreferencesKey("disabled_events")
    val DisabledPackages = stringSetPreferencesKey("disabled_notification_packages")
    val AutoOpen = booleanPreferencesKey("auto_expand_on_notification")
    val Dnd = stringPreferencesKey("dnd")
    val Lyrics = booleanPreferencesKey("show_music_lyrics")
    val LyricStrip = booleanPreferencesKey("lyric_strip")
    val LyricStripTwo = booleanPreferencesKey("lyric_strip_two")
    /** Up to 1.5 there was only a switch for them. */
    val Bubble = booleanPreferencesKey("second_bubble")
    val Bubbles = intPreferencesKey("bubbles")
    val Middle = stringPreferencesKey("middle")
    val ClockGap = intPreferencesKey("clock_gap")
    val BatteryGap = intPreferencesKey("battery_gap")
    val Spin = booleanPreferencesKey("spin_cover")
    val Effects = booleanPreferencesKey("effects")
    val OnLockScreen = booleanPreferencesKey("show_on_lock_screen")
    val OnlyCallsOnLockScreen = booleanPreferencesKey("hide_all_on_lock_screen")
    val LockScreenPrivacy = stringPreferencesKey("lock_screen_privacy")
    val HideInFullscreen = booleanPreferencesKey("hide_in_fullscreen")
    val HideIcons = booleanPreferencesKey("hide_icons_behind_island")
    val BlockPopups = booleanPreferencesKey("block_system_popups")
    val KeepAlive = booleanPreferencesKey("keep_alive")
    val StockOff = booleanPreferencesKey("stock_island_off")
    val QuietAccess = booleanPreferencesKey("quiet_access")
    val Shelf = booleanPreferencesKey("shelf")
    val Theme = stringPreferencesKey("theme_mode")
    val RecordLogs = booleanPreferencesKey("record_logs")
}

internal fun readSettings(p: Preferences): ColorIslandSettings {
    val d = ColorIslandSettings.Default
    return ColorIslandSettings(
        enabled = p[Keys.Enabled] ?: d.enabled,
        islandX = (p[Keys.IslandX] ?: d.islandX).coerceIn(ColorIslandSettings.MOVE_X),
        islandY = (p[Keys.IslandY] ?: d.islandY).coerceIn(ColorIslandSettings.MOVE_Y),
        islandWidth = (p[Keys.IslandWidth] ?: (d.islandWidth * (p[Keys.IslandSize] ?: 100) / 100)).coerceIn(ColorIslandSettings.WIDTH),
        islandHeight = (p[Keys.IslandHeight] ?: (d.islandHeight * (p[Keys.IslandSize] ?: 100) / 100)).coerceIn(ColorIslandSettings.HEIGHT),
        alwaysThere = p[Keys.AlwaysThere] ?: d.alwaysThere,
        idleTimeoutNever = p[Keys.IdleTimeoutNever] ?: d.idleTimeoutNever,
        idleTimeoutMs = (p[Keys.IdleTimeoutMs] ?: d.idleTimeoutMs)
            .coerceIn(ColorIslandSettings.MIN_IDLE_TIMEOUT_MS, ColorIslandSettings.MAX_IDLE_TIMEOUT_MS),
        animSpeedPortrait = p[Keys.Speed]?.takeIf { it in AnimationSpeed.VALID_IDS } ?: d.animSpeedPortrait,
        hapticStrength = p[Keys.Haptics]?.takeIf { it in HapticStrength.VALID_IDS } ?: d.hapticStrength,
        disabledEvents = p[Keys.DisabledEvents] ?: d.disabledEvents,
        disabledNotificationPackages = p[Keys.DisabledPackages] ?: d.disabledNotificationPackages,
        autoExpandOnNotification = p[Keys.AutoOpen] ?: d.autoExpandOnNotification,
        dnd = DndChoice.read(p[Keys.Dnd]) ?: d.dnd,
        showMusicLyrics = p[Keys.Lyrics] ?: d.showMusicLyrics,
        lyricStrip = p[Keys.LyricStrip] ?: d.lyricStrip,
        lyricStripTwo = p[Keys.LyricStripTwo] ?: d.lyricStripTwo,
        bubbles = (p[Keys.Bubbles] ?: if (p[Keys.Bubble] == false) 0 else d.bubbles).coerceIn(ColorIslandSettings.BUBBLES),
        middle = MiddleKind.read(p[Keys.Middle]) ?: d.middle,
        spinCover = p[Keys.Spin] ?: d.spinCover,
        effects = p[Keys.Effects] ?: d.effects,
        showOnLockScreen = p[Keys.OnLockScreen] ?: d.showOnLockScreen,
        hideAllOnLockScreen = p[Keys.OnlyCallsOnLockScreen] ?: d.hideAllOnLockScreen,
        lockScreenPrivacy = p[Keys.LockScreenPrivacy] ?: d.lockScreenPrivacy,
        hideInFullscreen = p[Keys.HideInFullscreen] ?: d.hideInFullscreen,
        hideIconsBehindIsland = p[Keys.HideIcons] ?: d.hideIconsBehindIsland,
        clockGap = (p[Keys.ClockGap] ?: d.clockGap).coerceIn(ColorIslandSettings.GAP),
        batteryGap = (p[Keys.BatteryGap] ?: d.batteryGap).coerceIn(ColorIslandSettings.GAP),
        blockSystemPopups = p[Keys.BlockPopups] ?: d.blockSystemPopups,
        keepAlive = p[Keys.KeepAlive] ?: d.keepAlive,
        stockIslandOff = p[Keys.StockOff] ?: d.stockIslandOff,
        quietAccess = p[Keys.QuietAccess] ?: d.quietAccess,
        shelf = p[Keys.Shelf] ?: d.shelf,
        themeMode = p[Keys.Theme] ?: d.themeMode,
        recordLogs = p[Keys.RecordLogs] ?: d.recordLogs
    )
}

internal fun writeSettings(p: MutablePreferences, s: ColorIslandSettings) {
    p[Keys.Enabled] = s.enabled
    p[Keys.IslandX] = s.islandX
    p[Keys.IslandY] = s.islandY
    p.remove(Keys.IslandSize)
    p[Keys.IslandWidth] = s.islandWidth
    p[Keys.IslandHeight] = s.islandHeight
    p[Keys.AlwaysThere] = s.alwaysThere
    p[Keys.IdleTimeoutNever] = s.idleTimeoutNever
    p[Keys.IdleTimeoutMs] = s.idleTimeoutMs
    p[Keys.Speed] = s.animSpeedPortrait
    p[Keys.Haptics] = s.hapticStrength
    p[Keys.DisabledEvents] = s.disabledEvents
    p[Keys.DisabledPackages] = s.disabledNotificationPackages
    p[Keys.AutoOpen] = s.autoExpandOnNotification
    p[Keys.Dnd] = s.dnd.id
    p[Keys.Lyrics] = s.showMusicLyrics
    p[Keys.LyricStrip] = s.lyricStrip
    p[Keys.LyricStripTwo] = s.lyricStripTwo
    p.remove(Keys.Bubble)
    p[Keys.Bubbles] = s.bubbles
    p[Keys.Middle] = MiddleKind.write(s.middle)
    p[Keys.Spin] = s.spinCover
    p[Keys.Effects] = s.effects
    p[Keys.OnLockScreen] = s.showOnLockScreen
    p[Keys.OnlyCallsOnLockScreen] = s.hideAllOnLockScreen
    p[Keys.LockScreenPrivacy] = s.lockScreenPrivacy
    p[Keys.HideInFullscreen] = s.hideInFullscreen
    p[Keys.HideIcons] = s.hideIconsBehindIsland
    p[Keys.ClockGap] = s.clockGap
    p[Keys.BatteryGap] = s.batteryGap
    p[Keys.BlockPopups] = s.blockSystemPopups
    p[Keys.KeepAlive] = s.keepAlive
    p[Keys.StockOff] = s.stockIslandOff
    p[Keys.QuietAccess] = s.quietAccess
    p[Keys.Shelf] = s.shelf
    p[Keys.Theme] = s.themeMode
    p[Keys.RecordLogs] = s.recordLogs
}

class ColorIslandSettingsRepository(private val context: Context) : SettingsSource {
    override val settings: Flow<ColorIslandSettings> = context.colorIslandDataStore.data
        .catch { error ->
            if (error !is IOException) throw error
            AppLogRecorder.e(TAG, "settings not read, using defaults", error)
            emit(emptyPreferences())
        }
        .map(::readSettings)
        .distinctUntilChanged()

    /** Everything at once, so that nobody ever sees half of a change. */
    suspend fun change(how: (ColorIslandSettings) -> ColorIslandSettings) = edit { writeSettings(it, how(readSettings(it))) }

    suspend fun setEnabled(on: Boolean) = change { it.copy(enabled = on) }

    private suspend fun edit(change: (MutablePreferences) -> Unit) {
        try {
            context.colorIslandDataStore.edit(change)
        } catch (e: IOException) {
            AppLogRecorder.e(TAG, "setting not saved", e)
        }
    }

    private companion object {
        const val TAG = "ColorIslandSettings"
    }
}
