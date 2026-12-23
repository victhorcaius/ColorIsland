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
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.HapticStrength
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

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
    val IslandSize = intPreferencesKey("island_size")
    val IdleTimeoutNever = booleanPreferencesKey("idle_timeout_never")
    val IdleTimeoutMs = intPreferencesKey("idle_timeout_ms")
    val Speed = stringPreferencesKey("anim_speed_portrait")
    val Haptics = stringPreferencesKey("haptic_strength")
    val DisabledEvents = stringSetPreferencesKey("disabled_events")
    val DisabledPackages = stringSetPreferencesKey("disabled_notification_packages")
    val AutoOpen = booleanPreferencesKey("auto_expand_on_notification")
    val Lyrics = booleanPreferencesKey("show_music_lyrics")
    val Bubble = booleanPreferencesKey("second_bubble")
    val Spin = booleanPreferencesKey("spin_cover")
    val OnLockScreen = booleanPreferencesKey("show_on_lock_screen")
    val OnlyCallsOnLockScreen = booleanPreferencesKey("hide_all_on_lock_screen")
    val LockScreenPrivacy = stringPreferencesKey("lock_screen_privacy")
    val HideInFullscreen = booleanPreferencesKey("hide_in_fullscreen")
    val HideIcons = booleanPreferencesKey("hide_icons_behind_island")
    val BlockPopups = booleanPreferencesKey("block_system_popups")
    val KeepAlive = booleanPreferencesKey("keep_alive")
    val StockOff = booleanPreferencesKey("stock_island_off")
    val Theme = stringPreferencesKey("theme_mode")
    val RecordLogs = booleanPreferencesKey("record_logs")
}

internal fun readSettings(p: Preferences): ColorIslandSettings {
    val d = ColorIslandSettings.Default
    return ColorIslandSettings(
        enabled = p[Keys.Enabled] ?: d.enabled,
        islandX = (p[Keys.IslandX] ?: d.islandX).coerceIn(ColorIslandSettings.MOVE_X),
        islandY = (p[Keys.IslandY] ?: d.islandY).coerceIn(ColorIslandSettings.MOVE_Y),
        islandSize = (p[Keys.IslandSize] ?: d.islandSize).coerceIn(ColorIslandSettings.SIZE),
        idleTimeoutNever = p[Keys.IdleTimeoutNever] ?: d.idleTimeoutNever,
        idleTimeoutMs = (p[Keys.IdleTimeoutMs] ?: d.idleTimeoutMs)
            .coerceIn(ColorIslandSettings.MIN_IDLE_TIMEOUT_MS, ColorIslandSettings.MAX_IDLE_TIMEOUT_MS),
        animSpeedPortrait = p[Keys.Speed]?.takeIf { it in AnimationSpeed.VALID_IDS } ?: d.animSpeedPortrait,
        hapticStrength = p[Keys.Haptics]?.takeIf { it in HapticStrength.VALID_IDS } ?: d.hapticStrength,
        disabledEvents = p[Keys.DisabledEvents] ?: d.disabledEvents,
        disabledNotificationPackages = p[Keys.DisabledPackages] ?: d.disabledNotificationPackages,
        autoExpandOnNotification = p[Keys.AutoOpen] ?: d.autoExpandOnNotification,
        showMusicLyrics = p[Keys.Lyrics] ?: d.showMusicLyrics,
        secondBubble = p[Keys.Bubble] ?: d.secondBubble,
        spinCover = p[Keys.Spin] ?: d.spinCover,
        showOnLockScreen = p[Keys.OnLockScreen] ?: d.showOnLockScreen,
        hideAllOnLockScreen = p[Keys.OnlyCallsOnLockScreen] ?: d.hideAllOnLockScreen,
        lockScreenPrivacy = p[Keys.LockScreenPrivacy] ?: d.lockScreenPrivacy,
        hideInFullscreen = p[Keys.HideInFullscreen] ?: d.hideInFullscreen,
        hideIconsBehindIsland = p[Keys.HideIcons] ?: d.hideIconsBehindIsland,
        blockSystemPopups = p[Keys.BlockPopups] ?: d.blockSystemPopups,
        keepAlive = p[Keys.KeepAlive] ?: d.keepAlive,
        stockIslandOff = p[Keys.StockOff] ?: d.stockIslandOff,
        themeMode = p[Keys.Theme] ?: d.themeMode,
        recordLogs = p[Keys.RecordLogs] ?: d.recordLogs
    )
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

    suspend fun setEnabled(value: Boolean) = put(Keys.Enabled, value)
    suspend fun setPlace(x: Float, y: Float) = edit {
        it[Keys.IslandX] = x
        it[Keys.IslandY] = y
    }

    suspend fun setIslandSize(value: Int) = put(Keys.IslandSize, value)
    suspend fun resetPlace() = edit {
        it.remove(Keys.IslandX)
        it.remove(Keys.IslandY)
        it.remove(Keys.IslandSize)
    }

    suspend fun setIdleTimeoutNever(value: Boolean) = put(Keys.IdleTimeoutNever, value)
    suspend fun setIdleTimeoutMs(value: Int) = put(Keys.IdleTimeoutMs, value)
    suspend fun setAnimSpeedPortrait(value: String) = put(Keys.Speed, value)
    suspend fun setHapticStrength(value: String) = put(Keys.Haptics, value)
    suspend fun setEventEnabled(eventId: String, on: Boolean) = edit {
        val now = it[Keys.DisabledEvents] ?: ColorIslandSettings.Default.disabledEvents
        it[Keys.DisabledEvents] = if (on) now - eventId else now + eventId
    }

    suspend fun setAppExcluded(packageName: String, excluded: Boolean) = edit {
        val now = it[Keys.DisabledPackages].orEmpty()
        it[Keys.DisabledPackages] = if (excluded) now + packageName else now - packageName
    }

    suspend fun setAutoExpandOnNotification(value: Boolean) = put(Keys.AutoOpen, value)
    suspend fun setShowMusicLyrics(value: Boolean) = put(Keys.Lyrics, value)
    suspend fun setSecondBubble(value: Boolean) = put(Keys.Bubble, value)
    suspend fun setSpinCover(value: Boolean) = put(Keys.Spin, value)
    suspend fun setShowOnLockScreen(value: Boolean) = put(Keys.OnLockScreen, value)
    suspend fun setHideAllOnLockScreen(value: Boolean) = put(Keys.OnlyCallsOnLockScreen, value)
    suspend fun setLockScreenPrivacy(value: String) = put(Keys.LockScreenPrivacy, value)
    suspend fun setHideInFullscreen(value: Boolean) = put(Keys.HideInFullscreen, value)
    suspend fun setHideIconsBehindIsland(value: Boolean) = put(Keys.HideIcons, value)
    suspend fun setBlockSystemPopups(value: Boolean) = put(Keys.BlockPopups, value)
    suspend fun setKeepAlive(value: Boolean) = put(Keys.KeepAlive, value)
    suspend fun setStockIslandOff(value: Boolean) = put(Keys.StockOff, value)
    suspend fun setThemeMode(value: String) = put(Keys.Theme, value)

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) = edit { it[key] = value }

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
