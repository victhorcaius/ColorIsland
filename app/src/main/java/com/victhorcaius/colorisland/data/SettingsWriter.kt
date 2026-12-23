/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.data

import androidx.datastore.preferences.core.MutablePreferences
import com.victhorcaius.colorisland.model.EventColors
import com.victhorcaius.colorisland.model.FloatingWindowMode
import com.victhorcaius.colorisland.model.GestureSensitivity
import com.victhorcaius.colorisland.model.IdleSchedule
import com.victhorcaius.colorisland.model.IdleSlots
import com.victhorcaius.colorisland.model.IdleWidgets
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.LandscapeLayoutStyle
import com.victhorcaius.colorisland.model.LedTick
import com.victhorcaius.colorisland.model.MergeStyle
import com.victhorcaius.colorisland.model.NetSpeedRules
import com.victhorcaius.colorisland.model.UtilityLayout
import com.victhorcaius.colorisland.model.WeatherConfig
import com.victhorcaius.colorisland.model.WeatherPill
import com.victhorcaius.colorisland.model.WeatherReadouts
import com.victhorcaius.colorisland.model.WeatherRules
import com.victhorcaius.colorisland.model.WidgetIslandContent
import com.victhorcaius.colorisland.model.WidgetIslandTimer
import com.victhorcaius.colorisland.util.AnimationSpeed
import com.victhorcaius.colorisland.util.HapticStrength

/** Weather API key is not written, backups never hold it. */
internal fun writeSettings(prefs: MutablePreferences, settings: ColorIslandSettings) {
    settings.writePillLook(prefs)
    settings.writeEventColors(prefs)
    settings.writeShortcuts(prefs)
    settings.writeNotificationRules(prefs)
    settings.writeAutoExpand(prefs)
    settings.writeExpandedStyle(prefs)
    settings.writeAppBehaviour(prefs)
    settings.writeNotificationCooldown(prefs)
    settings.writeFaceAndStatusBar(prefs)
    settings.writeCameraCutout(prefs)
    settings.writeGestures(prefs)
    settings.writeLandscape(prefs)
    settings.writeTimings(prefs)
    settings.writeIdleBehaviour(prefs)
    settings.writeIdleWidgets(prefs)
    settings.writeWeather(prefs)
    settings.writeIdleSchedule(prefs)
    settings.writeLedTick(prefs)
}

private fun ColorIslandSettings.writePillLook(prefs: MutablePreferences) {
    prefs[SettingsKeys.Enabled] = enabled
    prefs[SettingsKeys.Width] = validDimension(
        width,
        ColorIslandSettings.Default.width,
        ColorIslandSettings.MIN_WIDTH,
        ColorIslandSettings.MAX_WIDTH
    )
    prefs[SettingsKeys.Height] = validDimension(
        height,
        ColorIslandSettings.Default.height,
        ColorIslandSettings.MIN_HEIGHT,
        ColorIslandSettings.MAX_HEIGHT
    )
    prefs[SettingsKeys.XOffset] = validDimension(
        xOffset,
        ColorIslandSettings.Default.xOffset,
        ColorIslandSettings.MIN_X_OFFSET,
        ColorIslandSettings.MAX_X_OFFSET
    )
    prefs[SettingsKeys.YOffset] = validDimension(
        yOffset,
        ColorIslandSettings.Default.yOffset,
        ColorIslandSettings.MIN_Y_OFFSET,
        ColorIslandSettings.MAX_Y_OFFSET
    )
    prefs[SettingsKeys.CornerRadius] = validDimension(
        cornerRadius,
        ColorIslandSettings.Default.cornerRadius,
        ColorIslandSettings.MIN_CORNER_RADIUS,
        ColorIslandSettings.MAX_CORNER_RADIUS
    )
    prefs[SettingsKeys.Opacity] = validDimension(
        opacity,
        ColorIslandSettings.Default.opacity,
        ColorIslandSettings.MIN_OPACITY,
        ColorIslandSettings.MAX_OPACITY
    )
    prefs[SettingsKeys.PillColor] = validColor(pillColor, ColorIslandSettings.Default.pillColor)
    prefs[SettingsKeys.OledBlack] = oledBlack
    prefs[SettingsKeys.EnableShadow] = enableShadow
    prefs[SettingsKeys.ShadowElevation] = validDimension(
        shadowElevation,
        ColorIslandSettings.Default.shadowElevation,
        ColorIslandSettings.MIN_SHADOW_ELEVATION,
        ColorIslandSettings.MAX_SHADOW_ELEVATION
    )
    prefs[SettingsKeys.EnableMusicArtworkBackground] = enableMusicArtworkBackground
    prefs[SettingsKeys.EnableNotificationBackdrop] = enableNotificationBackdrop
}

private fun ColorIslandSettings.writeEventColors(prefs: MutablePreferences) {
    prefs[SettingsKeys.BatteryColor] = validColor(batteryColor, ColorIslandSettings.Default.batteryColor)
    prefs[SettingsKeys.NotificationDotColor] = validColor(notificationDotColor,
        ColorIslandSettings.Default.notificationDotColor)
    prefs[SettingsKeys.MusicVisualizerColor] = validColor(musicVisualizerColor,
        ColorIslandSettings.Default.musicVisualizerColor)
    prefs[SettingsKeys.HotspotColor] = validColor(hotspotColor, ColorIslandSettings.Default.hotspotColor)
    prefs[SettingsKeys.CallColor] = validColor(callColor, ColorIslandSettings.Default.callColor)
    prefs[SettingsKeys.LiveActivityColor] = validColor(liveActivityColor,
        ColorIslandSettings.Default.liveActivityColor)
    prefs[SettingsKeys.TransferColor] = validColor(transferColor, ColorIslandSettings.Default.transferColor)
    prefs[SettingsKeys.NavigationColor] = validColor(navigationColor,
        ColorIslandSettings.Default.navigationColor)
    prefs[SettingsKeys.BluetoothColor] = validColor(bluetoothColor, ColorIslandSettings.Default.bluetoothColor)
    prefs[SettingsKeys.FlashlightColor] = validColor(flashlightColor,
        ColorIslandSettings.Default.flashlightColor)
    prefs[SettingsKeys.ScreenRecordingColor] = validColor(screenRecordingColor,
        ColorIslandSettings.Default.screenRecordingColor)
    prefs[SettingsKeys.TimerColor] = validColor(timerColor, ColorIslandSettings.Default.timerColor)
    prefs[SettingsKeys.StopwatchColor] = validColor(stopwatchColor, ColorIslandSettings.Default.stopwatchColor)
    prefs[SettingsKeys.VolumeColor] = validColor(volumeColor, ColorIslandSettings.Default.volumeColor)
    prefs[SettingsKeys.EventColors] = EventColors.encode(eventColors)
}

private fun ColorIslandSettings.writeShortcuts(prefs: MutablePreferences) {
    prefs[SettingsKeys.EnableAppShortcuts] = enableAppShortcuts
    writePinnedApps(prefs, shortcutPackages)
    prefs[SettingsKeys.ShowRecentApps] = showRecentApps
    prefs[SettingsKeys.UtilityLayout] = UtilityLayout.encode(
        UtilityLayout.decode(utilityLayout)
    )
    prefs[SettingsKeys.UtilityCalculatorPackage] = utilityCalculatorPackage.take(255)
    prefs[SettingsKeys.UtilityCalculatorFloating] = utilityCalculatorFloating
}

private fun ColorIslandSettings.writeNotificationRules(prefs: MutablePreferences) {
    prefs[SettingsKeys.ShowOnLockScreen] = showOnLockScreen
    prefs[SettingsKeys.ShowInForegroundEvents] = showInForegroundEvents
        .filter { id -> IslandEvent.FOREGROUND_SWITCHABLE.any { it.id == id } }
        .toSet()
    prefs[SettingsKeys.HideInFullscreen] = hideInFullscreen
    prefs[SettingsKeys.ColorOsIsland] = colorOsIsland
    prefs[SettingsKeys.ColorOsDot] = colorOsDot
    prefs[SettingsKeys.HideIconsBehindIsland] = hideIconsBehindIsland
    prefs[SettingsKeys.BlockSystemPopups] = blockSystemPopups
    prefs[SettingsKeys.StockIslandOff] = stockIslandOff
    prefs[SettingsKeys.KeepAlive] = keepAlive
    prefs[SettingsKeys.ColorOsDotExtraDp] = colorOsDotExtraDp
    prefs[SettingsKeys.HideInShade] = hideInShade
    prefs[SettingsKeys.LockScreenPrivacy] = lockScreenPrivacy.takeIf { it in VALID_LOCK_SCREEN_PRIVACY_VALUES }
        ?: ColorIslandSettings.Default.lockScreenPrivacy
    prefs[SettingsKeys.ShowNotificationActions] = showNotificationActions
    prefs[SettingsKeys.HideFromNotificationShade] = hideFromNotificationShade
    prefs[SettingsKeys.LiveActivitiesEnabled] = liveActivitiesEnabled
    prefs[SettingsKeys.NavigationEnabled] = navigationEnabled
    prefs[SettingsKeys.DisabledNotificationPackages] = disabledNotificationPackages.validPackages()
    prefs[SettingsKeys.DisabledSoundPackages] = disabledSoundPackages
    prefs[SettingsKeys.DisabledEvents] = disabledEvents.validPackages()
    prefs[SettingsKeys.DisabledEventsLandscape] = disabledEventsLandscape.validPackages()
    prefs[SettingsKeys.HideAllOnLockScreen] = hideAllOnLockScreen
    prefs[SettingsKeys.HideOnLockScreenEvents] = hideOnLockScreenEvents
        .filter { id -> IslandEvent.entries.any { it.id == id && it.canHideOnLockScreen } }
        .toSet()
    prefs[SettingsKeys.NotificationsEnabled] = notificationsEnabled
    prefs[SettingsKeys.HideOnLockScreenPackages] = hideOnLockScreenPackages.validPackages()
}

private fun ColorIslandSettings.writeAutoExpand(prefs: MutablePreferences) {
    prefs[SettingsKeys.AutoExpandOnNotification] = autoExpandOnNotification
    prefs[SettingsKeys.AutoExpandOnLockScreen] = autoExpandOnLockScreen
    prefs[SettingsKeys.ShowSuggestedReplies] = showSuggestedReplies
    prefs[SettingsKeys.ShowCopyCodeChip] = showCopyCodeChip
    prefs[SettingsKeys.NoExpandPackages] = noExpandPackages.validPackages()
    prefs[SettingsKeys.NoAutoExpandPackages] = noAutoExpandPackages.validPackages()
    prefs[SettingsKeys.AutoExpandPackages] = autoExpandPackages
        .asSequence()
        .filter { it.isNotBlank() && it.length <= MAX_PACKAGE_NAME_LENGTH }
        .filter { it !in noAutoExpandPackages }
        .toSet()
    prefs[SettingsKeys.NoAutoExpandEvents] = noAutoExpandEvents
        .filter { id -> IslandEvent.entries.any { it.id == id } }
        .toSet()
    prefs[SettingsKeys.NoAutoExpandEventsLandscape] = noAutoExpandEventsLandscape
        .filter { id -> IslandEvent.entries.any { it.id == id } }
        .toSet()
}

private fun ColorIslandSettings.writeExpandedStyle(prefs: MutablePreferences) {
    prefs[SettingsKeys.ExpandedBlurEnabled] = expandedBlurEnabled
    prefs[SettingsKeys.ExpandedBlurRadius] = expandedBlurRadius
        .coerceIn(ColorIslandSettings.MIN_EXPANDED_BLUR, ColorIslandSettings.MAX_EXPANDED_BLUR)
    prefs[SettingsKeys.MediaBlurEnabled] = mediaBlurEnabled
    prefs[SettingsKeys.MediaBlurRadius] = mediaBlurRadius
        .coerceIn(ColorIslandSettings.MIN_EXPANDED_BLUR, ColorIslandSettings.MAX_EXPANDED_BLUR)
    prefs[SettingsKeys.MediaOpacity] = validDimension(
        mediaOpacity,
        ColorIslandSettings.Default.mediaOpacity,
        ColorIslandSettings.MIN_OPACITY,
        ColorIslandSettings.MAX_OPACITY
    )
    prefs[SettingsKeys.IconScalePercent] = ColorIslandSettings.normalizeScalePercent(iconScalePercent)
    prefs[SettingsKeys.ExpandedGradientEnabled] = expandedGradientEnabled
    prefs[SettingsKeys.ExpandedGradientColor] = validColor(expandedGradientColor,
        ColorIslandSettings.Default.expandedGradientColor)
    prefs[SettingsKeys.ExpandedGradientStrength] = expandedGradientStrength
        .coerceIn(ColorIslandSettings.MIN_GRADIENT_STRENGTH, ColorIslandSettings.MAX_GRADIENT_STRENGTH)
    prefs[SettingsKeys.ThemeMode] = themeMode
    prefs[SettingsKeys.LiquidGlassTheme] = liquidGlassTheme
    prefs[SettingsKeys.MaterialYou] = materialYou
    prefs[SettingsKeys.AccentColor] = validColor(accentColor, ColorIslandSettings.Default.accentColor)
    prefs[SettingsKeys.ExpandedTheme] =
        if (expandedTheme in ColorIslandSettings.VALID_EXPANDED_THEMES) expandedTheme else ColorIslandSettings.Default.expandedTheme
    prefs[SettingsKeys.IslandFont] = islandFont
}

private fun ColorIslandSettings.writeAppBehaviour(prefs: MutablePreferences) {
    prefs[SettingsKeys.WelcomeDialogShown] = welcomeDialogShown
    prefs[SettingsKeys.TorchStrobeAcknowledged] = torchStrobeAcknowledged
    prefs[SettingsKeys.DeviceType] = deviceType
    prefs[SettingsKeys.AllowNetworkChecks] = allowNetworkChecks
    prefs[SettingsKeys.DetectTransfersBySpeed] = detectTransfersBySpeed
    prefs[SettingsKeys.EnableNotificationHistory] = enableNotificationHistory
    prefs[SettingsKeys.NotificationHistoryRetentionHours] = notificationHistoryRetentionHours
    prefs[SettingsKeys.ShowBluetoothBattery] = showBluetoothBattery
    prefs[SettingsKeys.ShowMusicLyrics] = showMusicLyrics
    prefs[SettingsKeys.EnableBatteryMode] = enableBatteryMode
    prefs[SettingsKeys.DeveloperModeEnabled] = developerModeEnabled
    prefs[SettingsKeys.ShowDemoSection] = showDemoSection
    prefs[SettingsKeys.RecordLogs] = recordLogs
    prefs[SettingsKeys.AutoExpandDuringDnd] = autoExpandDuringDnd
}

private fun ColorIslandSettings.writeNotificationCooldown(prefs: MutablePreferences) {
    prefs[SettingsKeys.EnableNotificationCooldown] = enableNotificationCooldown
    prefs[SettingsKeys.NotificationCooldownDurationMinutes] = notificationCooldownDurationMinutes
    prefs[SettingsKeys.NotificationCooldownThreshold] = notificationCooldownThreshold
    prefs[SettingsKeys.NotificationCooldownExcludedPackages] = notificationCooldownExcludedPackages
    prefs[SettingsKeys.NotificationCooldownSystemEvents] = notificationCooldownSystemEvents
}

private fun ColorIslandSettings.writeFaceAndStatusBar(prefs: MutablePreferences) {
}

private fun ColorIslandSettings.writeCameraCutout(prefs: MutablePreferences) {
    prefs[SettingsKeys.EnableNotchMode] = enableNotchMode
    prefs[SettingsKeys.CameraCutoutManual] = cameraCutoutManual
    prefs[SettingsKeys.CameraCutoutStyle] = cameraCutoutStyle.takeIf { it in VALID_CUTOUT_STYLES }
        ?: ColorIslandSettings.Default.cameraCutoutStyle
    prefs[SettingsKeys.CameraCutoutX] = validDimension(cameraCutoutX,
        ColorIslandSettings.Default.cameraCutoutX, ColorIslandSettings.MIN_CUTOUT_X, ColorIslandSettings.MAX_CUTOUT_X)
    prefs[SettingsKeys.CameraCutoutY] = validDimension(cameraCutoutY,
        ColorIslandSettings.Default.cameraCutoutY, ColorIslandSettings.MIN_Y_OFFSET, ColorIslandSettings.MAX_Y_OFFSET)
    prefs[SettingsKeys.CameraCutoutWidth] = validDimension(cameraCutoutWidth,
        ColorIslandSettings.Default.cameraCutoutWidth, ColorIslandSettings.MIN_CUTOUT_WIDTH,
        ColorIslandSettings.MAX_CUTOUT_WIDTH)
    prefs[SettingsKeys.CameraCutoutHeight] = validDimension(cameraCutoutHeight,
        ColorIslandSettings.Default.cameraCutoutHeight, ColorIslandSettings.MIN_CUTOUT_HEIGHT,
        ColorIslandSettings.MAX_CUTOUT_HEIGHT)
}

private fun ColorIslandSettings.writeGestures(prefs: MutablePreferences) {
    prefs[SettingsKeys.EnableSwipeActions] = enableSwipeActions
    prefs[SettingsKeys.SwipeUpAction] = swipeUpAction
    prefs[SettingsKeys.SwipeHoldUpAction] = swipeHoldUpAction
    prefs[SettingsKeys.SwipeDownAction] = swipeDownAction
    prefs[SettingsKeys.SwipeDownCollapsedAction] = swipeDownCollapsedAction
    prefs[SettingsKeys.SwipeLeftAction] = swipeLeftAction
    prefs[SettingsKeys.SwipeRightAction] = swipeRightAction
    prefs[SettingsKeys.SwipeHorizontalCollapsedAction] = swipeHorizontalCollapsedAction
    prefs[SettingsKeys.EnablePillSwipeActions] = enablePillSwipeActions
    prefs[SettingsKeys.PillSwipeUpAction] = pillSwipeUpAction
    prefs[SettingsKeys.PillSwipeDownAction] = pillSwipeDownAction
    prefs[SettingsKeys.PillSwipeLeftAction] = pillSwipeLeftAction
    prefs[SettingsKeys.PillSwipeRightAction] = pillSwipeRightAction
    prefs[SettingsKeys.LongPressAction] = longPressAction
    prefs[SettingsKeys.HapticStrength] = hapticStrength
        .takeIf { it in HapticStrength.VALID_IDS } ?: ColorIslandSettings.Default.hapticStrength
    prefs[SettingsKeys.GestureSensitivityId] = gestureSensitivity
        .takeIf { it in GestureSensitivity.VALID_IDS } ?: ColorIslandSettings.Default.gestureSensitivity
}

private fun ColorIslandSettings.writeLandscape(prefs: MutablePreferences) {
    prefs[SettingsKeys.ShowInLandscape] = showInLandscape
    prefs[SettingsKeys.CirclePosition] = if (circlePosition in VALID_CIRCLE_POSITIONS) {
        circlePosition
    } else {
        ColorIslandSettings.CIRCLE_POSITION_RIGHT
    }
    prefs[SettingsKeys.LandscapeShape] = landscapeShape.takeIf { it in VALID_LANDSCAPE_SHAPES }
        ?: ColorIslandSettings.Default.landscapeShape
    prefs[SettingsKeys.LandscapeWidth] = landscapeWidth
    prefs[SettingsKeys.LandscapeHeight] = landscapeHeight
    prefs[SettingsKeys.LandscapeXOffset] = landscapeXOffset
    prefs[SettingsKeys.LandscapeYOffset] = landscapeYOffset
    prefs[SettingsKeys.LandscapeCornerRadius] = landscapeCornerRadius
    prefs[SettingsKeys.LandscapeOpacity] = landscapeOpacity
    prefs[SettingsKeys.LandscapeCircleSize] = landscapeCircleSize
    prefs[SettingsKeys.LandscapeCircleOpacity] = landscapeCircleOpacity
    prefs[SettingsKeys.LandscapeCircleEdgeInset] = landscapeCircleEdgeInset
    prefs[SettingsKeys.LandscapeCircleYOffset] = landscapeCircleYOffset
    prefs[SettingsKeys.LandscapeCircleXAdjust] = landscapeCircleXAdjust
    prefs[SettingsKeys.LandscapeCircleYAdjust] = landscapeCircleYAdjust
    prefs[SettingsKeys.LandscapeCirclePosition] =
        landscapeCirclePosition.takeIf { it in VALID_LANDSCAPE_POSITIONS }
        ?: ColorIslandSettings.Default.landscapeCirclePosition
    prefs[SettingsKeys.LandscapePillPosition] =
        landscapePillPosition.takeIf { it in VALID_LANDSCAPE_POSITIONS }
        ?: ColorIslandSettings.Default.landscapePillPosition
    prefs[SettingsKeys.LandscapeLayoutStyle] = LandscapeLayoutStyle.fromId(landscapeLayoutStyle)
    prefs[SettingsKeys.EdgePill] = edgePill.coerced().encode()
}

private fun ColorIslandSettings.writeTimings(prefs: MutablePreferences) {
    prefs[SettingsKeys.HideWhenIdle] = hideWhenIdle
    prefs[SettingsKeys.AutoHidePill] = autoHidePill
    prefs[SettingsKeys.AutoHideTimeoutSeconds] = autoHideTimeoutSeconds
        .coerceIn(ColorIslandSettings.MIN_AUTO_HIDE_SECONDS, ColorIslandSettings.MAX_AUTO_HIDE_SECONDS)
    prefs[SettingsKeys.NotificationAutoClearSeconds] =
        ColorIslandSettings.normalizeAutoClearSeconds(notificationAutoClearSeconds)
    prefs[SettingsKeys.IdleTimeoutNever] = idleTimeoutNever
    prefs[SettingsKeys.IdleTimeoutMs] = idleTimeoutMs
        .coerceIn(ColorIslandSettings.MIN_IDLE_TIMEOUT_MS, ColorIslandSettings.MAX_IDLE_TIMEOUT_MS)
    prefs[SettingsKeys.BatteryWarningMs] = batteryWarningMs
        .coerceIn(ColorIslandSettings.MIN_BATTERY_WARNING_MS, ColorIslandSettings.MAX_BATTERY_WARNING_MS)
    prefs[SettingsKeys.PulseHoldPercent] = pulseHoldPercent
        .coerceIn(ColorIslandSettings.MIN_PULSE_HOLD_PERCENT, ColorIslandSettings.MAX_PULSE_HOLD_PERCENT)
    prefs[SettingsKeys.TransferExpiryMinutes] = transferExpiryMinutes
        .coerceIn(0, ColorIslandSettings.MAX_TRANSFER_EXPIRY_MINUTES)
    prefs[SettingsKeys.SecondaryMergeMs] = secondaryMergeMs
        .coerceIn(ColorIslandSettings.MIN_SECONDARY_MERGE_MS, ColorIslandSettings.MAX_SECONDARY_MERGE_MS)
    prefs[SettingsKeys.AnimSpeedPortrait] = animSpeedPortrait
        .takeIf { it in AnimationSpeed.VALID_IDS } ?: ColorIslandSettings.Default.animSpeedPortrait
    prefs[SettingsKeys.AnimSpeedLandscape] = animSpeedLandscape
        .takeIf { it in AnimationSpeed.VALID_IDS } ?: ColorIslandSettings.Default.animSpeedLandscape
    prefs[SettingsKeys.MergeStyleId] = mergeStyle
        .takeIf { it in MergeStyle.VALID_IDS } ?: ColorIslandSettings.Default.mergeStyle
    prefs[SettingsKeys.MergeStyleLandscapeId] = mergeStyleLandscape
        .takeIf { it in MergeStyle.VALID_IDS } ?: ColorIslandSettings.Default.mergeStyleLandscape
    prefs[SettingsKeys.FloatingWindowEnabled] = floatingWindowEnabled
    prefs[SettingsKeys.FloatingWindowMode] = floatingWindowMode
        .takeIf { it in FloatingWindowMode.VALID_IDS } ?: ColorIslandSettings.Default.floatingWindowMode
}

private fun ColorIslandSettings.writeIdleBehaviour(prefs: MutablePreferences) {
    prefs[SettingsKeys.IdleWidgetsEnabled] = idleWidgetsEnabled
    prefs[SettingsKeys.IdleWidgetsEnabledLandscape] = idleWidgetsEnabledLandscape
    prefs[SettingsKeys.IdleOffAfterTapClose] = idleOffAfterTapClose
    prefs[SettingsKeys.IdleOffAfterTapCloseLandscape] = idleOffAfterTapCloseLandscape
    prefs[SettingsKeys.IdleOffAfterLongPress] = idleOffAfterLongPress
    prefs[SettingsKeys.IdleOffAfterLongPressLandscape] = idleOffAfterLongPressLandscape
    prefs[SettingsKeys.IdleOffWhenStored] = idleOffWhenStored
    prefs[SettingsKeys.ContentPillSameAsIdle] = contentPillSameAsIdle
    prefs[SettingsKeys.ContentPillWidthPercent] = contentPillWidthPercent
    prefs[SettingsKeys.IslandExemptApps] = islandExemptApps.validPackages()
    prefs[SettingsKeys.IslandExemptAppsLandscape] = islandExemptAppsLandscape.validPackages()
    prefs[SettingsKeys.IslandExemptAppsStatic] = islandExemptAppsStatic.validPackages()
    prefs[SettingsKeys.ContentPillSameAsIdleLandscape] = contentPillSameAsIdleLandscape
    prefs[SettingsKeys.ContentPillWidthPercentLandscape] = contentPillWidthPercentLandscape
    prefs[SettingsKeys.IdleOffWhenStoredLandscape] = idleOffWhenStoredLandscape
}

private fun ColorIslandSettings.writeIdleWidgets(prefs: MutablePreferences) {
    prefs[SettingsKeys.IdleGlyphTickSeconds] = IdleSlots.normalizeTickSeconds(idleGlyphTickSeconds)
    prefs[SettingsKeys.IdleWidgetIds] = IdleWidgets.normalize(idleWidgetIds)
    prefs[SettingsKeys.IdleWidgetCycleSeconds] = idleWidgetCycleSeconds.coerceIn(
        IdleWidgets.MIN_CYCLE_SECONDS,
        IdleWidgets.MAX_CYCLE_SECONDS
    )
    prefs[SettingsKeys.WidgetIslandCloseSeconds] = WidgetIslandTimer.normalize(widgetIslandCloseSeconds)
    prefs[SettingsKeys.IdleAlarmHideBeyond12h] = idleAlarmHideBeyond12h
    prefs[SettingsKeys.BatteryOnlyWhenCharging] = batteryOnlyWhenCharging
    prefs[SettingsKeys.IdleBeatOnlyOnChange] = idleBeatOnlyOnChange
    prefs[SettingsKeys.WidgetIslandBatteryMetric] = widgetIslandBatteryMetric
        .takeIf { it in WidgetIslandContent.VALID_BATTERY_METRICS } ?: WidgetIslandContent.BATTERY_WATT
    prefs[SettingsKeys.IdleGlyphFont] = idleGlyphFont.takeIf { it.isEmpty()
        || ColorIslandSettings.isValidFont(it) } ?: ""
    prefs[SettingsKeys.FontMixEnabled] = fontMixEnabled
    prefs[SettingsKeys.FontMixLight] = fontMixLight.takeIf { it.isEmpty()
        || ColorIslandSettings.isValidFont(it) } ?: ""
    prefs[SettingsKeys.FontMixRegular] = fontMixRegular.takeIf { it.isEmpty()
        || ColorIslandSettings.isValidFont(it) } ?: ""
    prefs[SettingsKeys.FontMixMedium] = fontMixMedium.takeIf { it.isEmpty()
        || ColorIslandSettings.isValidFont(it) } ?: ""
    prefs[SettingsKeys.IdleGlyphScale] = IdleSlots.normalizeGlyphScale(idleGlyphScale)
    prefs[SettingsKeys.IdleWidgetTempUnit] = idleWidgetTempUnit
        .takeIf { it in IdleWidgets.VALID_UNITS }
        ?: IdleWidgets.UNIT_AUTO
    prefs[SettingsKeys.IdleWidgetWindUnit] = idleWidgetWindUnit
        .takeIf { it in IdleWidgets.VALID_WIND_UNITS }
        ?: IdleWidgets.UNIT_AUTO
    prefs[SettingsKeys.IdleWidgetPinnedFirst] = IdleSchedule.normalizePinned(idleWidgetPinnedFirst)
}

private fun ColorIslandSettings.writeWeather(prefs: MutablePreferences) {
    prefs[SettingsKeys.WeatherLocationSource] = WeatherConfig.normalizeSource(weatherLocationSource)
    prefs[SettingsKeys.WeatherManualCity] = WeatherConfig.normalizeCity(weatherManualCity)
    prefs[SettingsKeys.WeatherManualLat] = weatherManualLat
    prefs[SettingsKeys.WeatherManualLon] = weatherManualLon
    prefs[SettingsKeys.WeatherRefreshMinutes] = WeatherConfig.normalizeRefreshMinutes(weatherRefreshMinutes)
    prefs[SettingsKeys.WeatherProvider] = WeatherConfig.normalizeProvider(weatherProvider)
    prefs[SettingsKeys.WeatherCustomUrl] = WeatherConfig.normalizeCustomUrl(weatherCustomUrl)
    // a restore does not carry the API key (backups never hold it)
    prefs[SettingsKeys.WeatherPillMode] = WeatherPill.normalize(weatherPillMode)
    prefs[SettingsKeys.WeatherIslandReadouts] = WeatherReadouts.normalize(weatherIslandReadouts)
    prefs[SettingsKeys.WeatherIconAnimated] = weatherIconAnimated
    prefs[SettingsKeys.WeatherIconPauseOnSaver] = weatherIconPauseOnSaver
    prefs[SettingsKeys.WeatherShowRule] = WeatherRules.normalizeMode(weatherShowRule)
    prefs[SettingsKeys.WeatherNotableTriggers] = WeatherRules.normalizeTriggers(weatherNotableTriggers)
    prefs[SettingsKeys.WeatherHotC] = WeatherRules.normalizeHotC(weatherHotC)
    prefs[SettingsKeys.WeatherColdC] = WeatherRules.normalizeColdC(weatherColdC)
    prefs[SettingsKeys.WeatherHideAtNight] = weatherHideAtNight
    prefs[SettingsKeys.WeatherNightStartHour] = WeatherRules.normalizeHour(weatherNightStartHour)
    prefs[SettingsKeys.WeatherNightEndHour] = WeatherRules.normalizeHour(weatherNightEndHour)
    prefs[SettingsKeys.NetSpeedThresholdKbps] = NetSpeedRules.normalize(netSpeedThresholdKbps)
    prefs[SettingsKeys.NetSpeedConnection] = NetSpeedRules.normalizeConnection(netSpeedConnection)
}

private fun ColorIslandSettings.writeIdleSchedule(prefs: MutablePreferences) {
    prefs[SettingsKeys.IdleScheduleWorkEnabled] = idleScheduleWorkEnabled
    prefs[SettingsKeys.IdleScheduleWorkHidden] = IdleSchedule.normalizeHidden(idleScheduleWorkHidden)
    prefs[SettingsKeys.IdleScheduleWorkStartHour] = IdleSchedule.normalizeHour(idleScheduleWorkStartHour)
    prefs[SettingsKeys.IdleScheduleWorkEndHour] = IdleSchedule.normalizeHour(idleScheduleWorkEndHour)
    prefs[SettingsKeys.IdleScheduleWorkWeekdaysOnly] = idleScheduleWorkWeekdaysOnly
    prefs[SettingsKeys.IdleScheduleNightEnabled] = idleScheduleNightEnabled
    prefs[SettingsKeys.IdleScheduleNightHidden] = IdleSchedule.normalizeHidden(idleScheduleNightHidden)
    prefs[SettingsKeys.IdleScheduleNightStartHour] = IdleSchedule.normalizeHour(idleScheduleNightStartHour)
    prefs[SettingsKeys.IdleScheduleNightEndHour] = IdleSchedule.normalizeHour(idleScheduleNightEndHour)
    prefs[SettingsKeys.IdleScheduleChargingEnabled] = idleScheduleChargingEnabled
    prefs[SettingsKeys.IdleScheduleChargingHidden] = IdleSchedule.normalizeHidden(idleScheduleChargingHidden)
}

private fun ColorIslandSettings.writeLedTick(prefs: MutablePreferences) {
    prefs[SettingsKeys.IdleTickStyle] = LedTick.normalizeStyle(idleTickStyle)
    prefs[SettingsKeys.LedTickPattern] = LedTick.normalizePattern(ledTickPattern)
    prefs[SettingsKeys.LedTickPaceMs] = LedTick.normalizePace(ledTickPaceMs)
    prefs[SettingsKeys.LedTickFont] = ledTickFont.takeIf { it.isEmpty()
        || ColorIslandSettings.isValidFont(it) } ?: ""
    prefs[SettingsKeys.LedTickColor] = LedTick.normalizeColor(ledTickColor)
    prefs[SettingsKeys.LedTickStagger] = ledTickStagger
}

internal fun writePinnedApps(prefs: MutablePreferences, value: List<String>) {
    prefs[SettingsKeys.ShortcutOrder] = PinnedApps.encode(value)
    prefs.remove(SettingsKeys.ShortcutPackages)
}
