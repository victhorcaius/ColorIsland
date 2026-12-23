/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.SwipeAction
import com.victhorcaius.colorisland.util.AnimationSpeed
import org.json.JSONObject
import org.junit.Assert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorIslandSettingsTest {

    @Test
    fun equality() {
        val settings1 = ColorIslandSettings(enabled = true, width = 120f)
        val settings2 = ColorIslandSettings(enabled = true, width = 120f)
        val settings3 = ColorIslandSettings(enabled = false, width = 120f)

        assertEquals(settings1, settings2)
        assertNotEquals(settings1, settings3)
    }

    @Test
    fun toJsonAndFromJsonRoundTrip() {
        val original = ColorIslandSettings(
            enabled = true,
            showDemoSection = true,
            width = 135f,
            height = 38f,
            xOffset = -15f,
            yOffset = 20f,
            cornerRadius = 26f,
            opacity = 0.85f,
            pillColor = 0xFF1E293BL,
            modeColors = ModeColors(
                batteryColor = 0xFF22C55EL,
                notificationDotColor = 0xFF3B82F6L,
                musicVisualizerColor = 0xFFEC4899L,
                hotspotColor = 0xFFEAB308L,
                callColor = 0xFF10B981L,
                liveActivityColor = 0xFFA855F7L,
                transferColor = 0xFF06B6D4L,
                navigationColor = 0xFF14B8A6L,
                bluetoothColor = 0xFF6366F1L,
                flashlightColor = 0xFFF59E0BL,
                screenRecordingColor = 0xFFF43F5EL,
                timerColor = 0xFFFB923CL,
                stopwatchColor = 0xFF0EA5E9L
            ),
            enableAppShortcuts = false,
            shortcutPackages = listOf("com.android.chrome", "com.spotify.music"),
            showRecentApps = true,
            welcomeDialogShown = true,
            torchStrobeAcknowledged = true,
            showOnLockScreen = true,
            lockScreenPrivacy = "AppIconOnly",
            showNotificationActions = false,
            hideFromNotificationShade = false,
            liveActivitiesEnabled = false,
            navigationEnabled = false,
            disabledNotificationPackages = setOf("com.spam.app"),
            disabledSoundPackages = setOf("com.noisy.app"),
            disabledEvents = setOf("wifi", "battery_low"),
            hideWhenIdle = true,
            autoHidePill = true,
            autoHideTimeoutSeconds = 10,
            showInLandscape = true,
            showBluetoothBattery = false,
            showMusicLyrics = false,
            enableNotificationCooldown = true,
            notificationCooldownDurationMinutes = 5,
            notificationCooldownThreshold = 4,
            notificationCooldownExcludedPackages = setOf("com.priority.chat", "com.work.email"),
            autoExpandOnNotification = false,
            autoExpandOnLockScreen = false,
            enableShadow = true,
            shadowElevation = 18f,
            enableMusicArtworkBackground = false,
            enableNotificationBackdrop = false,
            deviceType = "CUSTOM",
            allowNetworkChecks = false,
            enableNotificationHistory = true,
            notificationHistoryRetentionHours = 48,
            developerModeEnabled = true,
            recordLogs = true,
            enableNotchMode = true,
            enableSwipeActions = false,
            swipeUpAction = "Collapse",
            swipeHoldUpAction = "None",
            swipeDownAction = "NotificationShade",
            swipeDownCollapsedAction = "DismissAll",
            swipeLeftAction = "PreviousEvent",
            swipeRightAction = "NextEvent",
            swipeHorizontalCollapsedAction = "None",
            enablePillSwipeActions = false,
            pillSwipeUpAction = "None",
            pillSwipeDownAction = "NotificationShade",
            pillSwipeLeftAction = "PreviousTrack",
            pillSwipeRightAction = "NextTrack",
            circlePosition = ColorIslandSettings.CIRCLE_POSITION_LEFT
        )

        val jsonString = original.toJson(appVersion = "7.0.0")
        val restored = ColorIslandSettings.fromJson(jsonString)

        assertEquals(original, restored)

        val metadata = ColorIslandSettings.parseBackupMetadata(jsonString)
        Assert.assertNotNull(metadata)
        assertEquals("7.0.0", metadata?.appVersion)
        assertEquals(ColorIslandSettings.BACKUP_FORMAT_VERSION, metadata?.formatVersion)
    }

    @Test
    fun swipeActionModelAndSerialization() {
        assertEquals(SwipeAction.DismissCurrent, SwipeAction.fromId("DismissCurrent"))
        assertEquals(SwipeAction.DismissAll, SwipeAction.fromId("dismissall"))
        assertEquals(SwipeAction.NextTrack, SwipeAction.fromId("NextTrack"))
        assertEquals(SwipeAction.PreviousTrack, SwipeAction.fromId("PreviousTrack"))
        assertEquals(SwipeAction.PlayPause, SwipeAction.fromId("PlayPause"))
        assertEquals(SwipeAction.NextNotification, SwipeAction.fromId("NextNotification"))
        assertEquals(SwipeAction.PreviousNotification, SwipeAction.fromId("PreviousNotification"))
        assertEquals(SwipeAction.None, SwipeAction.fromId("None"))
        assertEquals(SwipeAction.None, SwipeAction.fromId(null))
        assertEquals(SwipeAction.Expand, SwipeAction.fromId("UnknownAction", default = SwipeAction.Expand))

        val json = """
            {
                "settings": {
                    "enableSwipeActions": false,
                    "swipeUpAction": "None",
                    "swipeHoldUpAction": "Collapse",
                    "swipeDownAction": "None",
                    "swipeDownCollapsedAction": "NotificationShade",
                    "swipeLeftAction": "NextEvent",
                    "swipeRightAction": "PreviousEvent",
                    "swipeHorizontalCollapsedAction": "None",
                    "enablePillSwipeActions": false,
                    "pillSwipeUpAction": "None",
                    "pillSwipeDownAction": "FloatingWindow",
                    "pillSwipeLeftAction": "PlayPause",
                    "pillSwipeRightAction": "NextTrack"
                }
            }
        """.trimIndent()

        val settings = ColorIslandSettings.fromJson(json)
        assertEquals(false, settings.enableSwipeActions)
        assertEquals("None", settings.swipeUpAction)
        assertEquals("Collapse", settings.swipeHoldUpAction)
        assertEquals("None", settings.swipeDownAction)
        assertEquals("NotificationShade", settings.swipeDownCollapsedAction)
        assertEquals("NextEvent", settings.swipeLeftAction)
        assertEquals("PreviousEvent", settings.swipeRightAction)
        assertEquals("None", settings.swipeHorizontalCollapsedAction)
        assertEquals(false, settings.enablePillSwipeActions)
        assertEquals("None", settings.pillSwipeUpAction)
        assertEquals("FloatingWindow", settings.pillSwipeDownAction)
        assertEquals("PlayPause", settings.pillSwipeLeftAction)
        assertEquals("NextTrack", settings.pillSwipeRightAction)
    }

    @Test
    fun fromJsonWithFlatFormat() {
        val flatJson = """
            {
                "enabled": true,
                "width": 140.0,
                "height": 40.0,
                "xOffset": 10.0,
                "yOffset": 15.0,
                "cornerRadius": 24.0,
                "opacity": 0.9,
                "pillColor": 4278190080
            }
        """.trimIndent()

        val settings = ColorIslandSettings.fromJson(flatJson)
        assertEquals(true, settings.enabled)
        assertEquals(140f, settings.width)
        assertEquals(40f, settings.height)
        assertEquals(10f, settings.xOffset)
        assertEquals(15f, settings.yOffset)
        assertEquals(24f, settings.cornerRadius)
        assertEquals(0.9f, settings.opacity)
        assertEquals(4278190080L, settings.pillColor)
        assertEquals(ColorIslandSettings.Default.batteryColor, settings.batteryColor)
        assertEquals(ColorIslandSettings.Default.shortcutPackages, settings.shortcutPackages)
    }

    @Test
    fun fromJsonWithClampingAndInvalidValues() {
        val malformedJson = """
            {
                "settings": {
                    "width": 9999.0,
                    "height": -50.0,
                    "xOffset": 5000.0,
                    "yOffset": -100.0,
                    "cornerRadius": 500.0,
                    "opacity": 10.0,
                    "shadowElevation": 100.0,
                    "autoHideTimeoutSeconds": 999,
                    "lockScreenPrivacy": "INVALID_VALUE",
                    "pillColor": 0
                }
            }
        """.trimIndent()

        val settings = ColorIslandSettings.fromJson(malformedJson)
        assertEquals(ColorIslandSettings.MAX_WIDTH, settings.width)
        assertEquals(ColorIslandSettings.MIN_HEIGHT, settings.height)
        assertEquals(ColorIslandSettings.MAX_X_OFFSET, settings.xOffset)
        assertEquals(ColorIslandSettings.MIN_Y_OFFSET, settings.yOffset)
        assertEquals(ColorIslandSettings.MAX_CORNER_RADIUS, settings.cornerRadius)
        assertEquals(ColorIslandSettings.MAX_OPACITY, settings.opacity)
        assertEquals(ColorIslandSettings.MAX_SHADOW_ELEVATION, settings.shadowElevation)
        assertEquals(ColorIslandSettings.MAX_AUTO_HIDE_SECONDS, settings.autoHideTimeoutSeconds)
        assertEquals("FullContent", settings.lockScreenPrivacy)
        assertEquals(ColorIslandSettings.Default.pillColor, settings.pillColor)
    }

    @Test
    fun circlePositionAndDefaults() {
        val leftJson = """{"settings": {"circlePosition": "left"}}"""
        val settingsLeft = ColorIslandSettings.fromJson(leftJson)
        assertEquals(ColorIslandSettings.CIRCLE_POSITION_LEFT, settingsLeft.circlePosition)

        val rightJson = """{"settings": {"circlePosition": "right"}}"""
        val settingsRight = ColorIslandSettings.fromJson(rightJson)
        assertEquals(ColorIslandSettings.CIRCLE_POSITION_RIGHT, settingsRight.circlePosition)

        val invalidJson = """{"settings": {"circlePosition": "top_center"}}"""
        val settingsInvalid = ColorIslandSettings.fromJson(invalidJson)
        assertEquals(ColorIslandSettings.CIRCLE_POSITION_RIGHT, settingsInvalid.circlePosition)
    }

    @Test
    fun longPressDefaultsAndBackup() {
        assertEquals("TogglePill", ColorIslandSettings().longPressAction)
        assertEquals(
            SwipeAction.TogglePill,
            SwipeAction.fromId("TogglePill")
        )

        val off = ColorIslandSettings(longPressAction = "None")
        assertEquals("None", ColorIslandSettings.fromJson(off.toJson(appVersion = "1")).longPressAction)

        // a backup made before the setting existed keeps the default
        val old = """{"settings": {"enableSwipeActions": true}}"""
        assertEquals("TogglePill", ColorIslandSettings.fromJson(old).longPressAction)
    }

    @Test
    fun hapticStrengthRoundTrip() {
        assertEquals("normal", ColorIslandSettings.Default.hapticStrength)
        val restored = ColorIslandSettings.fromJson(ColorIslandSettings.Default.copy(hapticStrength = "strong").toJson())
        assertEquals("strong", restored.hapticStrength)
        val bad = ColorIslandSettings.fromJson("""{"settings": {"hapticStrength": "earthquake"}}""")
        assertEquals("normal", bad.hapticStrength)
        val old = ColorIslandSettings.fromJson("""{"settings": {"width": 100}}""")
        assertEquals("normal", old.hapticStrength)
    }

    @Test
    fun gestureSensitivityRoundTrip() {
        assertEquals("normal", ColorIslandSettings.Default.gestureSensitivity)
        val restored = ColorIslandSettings.fromJson(ColorIslandSettings.Default.copy(gestureSensitivity = "low").toJson())
        assertEquals("low", restored.gestureSensitivity)
        val bad = ColorIslandSettings.fromJson("""{"settings": {"gestureSensitivity": "twitchy"}}""")
        assertEquals("normal", bad.gestureSensitivity)
        val old = ColorIslandSettings.fromJson("""{"settings": {"width": 100}}""")
        assertEquals("normal", old.gestureSensitivity)
    }

    @Test
    fun badAnimSpeedAndOldBackups() {
        val bad = """{"settings": {"animSpeedPortrait": "warp", "animSpeedLandscape": ""}}"""
        val parsed = ColorIslandSettings.fromJson(bad)
        assertEquals("normal", parsed.animSpeedPortrait)
        assertEquals("normal", parsed.animSpeedLandscape)
        val old = ColorIslandSettings.fromJson("""{"settings": {"width": 100}}""")
        assertEquals(false, old.autoExpandDuringDnd)
        assertEquals(emptySet<String>(), old.noExpandPackages)
    }

    @Test
    fun animationSpeedFollowsOrientation() {
        val s = ColorIslandSettings.Default.copy(animSpeedPortrait = "snappy", animSpeedLandscape = "relaxed")
        assertEquals(AnimationSpeed.SNAPPY, s.animationSpeed(isLandscape = false))
        assertEquals(AnimationSpeed.RELAXED, s.animationSpeed(isLandscape = true))
    }

    @Test
    fun restoreDialogCanRebuildItsStateFromTheSavedJson() {
        val original = ColorIslandSettings.Default.copy(width = 130f, secondaryMergeMs = 2_500)
        val json = original.toJson("1.0")
        assertEquals(130f, ColorIslandSettings.fromJson(json).width)
        assertEquals(2_500, ColorIslandSettings.fromJson(json).secondaryMergeMs)
        assertEquals("1.0", ColorIslandSettings.parseBackupMetadata(json)?.appVersion)
    }
}

class ColorIslandSettingsTimingAndStyleTest {
    @Test
    fun timingDefaultsMatchOldValues() {
        val d = ColorIslandSettings.Default
        assertEquals(5_000, d.idleTimeoutMs)
        assertEquals(4_000, d.batteryWarningMs)
        assertEquals(1_800, d.secondaryMergeMs)
    }

    @Test
    fun timingRoundTripsThroughBackup() {
        val custom = ColorIslandSettings(
            idleTimeoutMs = 8_500,
            batteryWarningMs = 2_000,
            secondaryMergeMs = 700
        )
        val restored = ColorIslandSettings.fromJson(custom.toJson(appVersion = "1"))
        assertEquals(8_500, restored.idleTimeoutMs)
        assertEquals(2_000, restored.batteryWarningMs)
        assertEquals(700, restored.secondaryMergeMs)
    }

    @Test
    fun neverKeptSeparateFromValue() {
        val custom = ColorIslandSettings(idleTimeoutMs = 12_000, idleTimeoutNever = true)
        val restored = ColorIslandSettings.fromJson(custom.toJson(appVersion = "1"))
        assertEquals(true, restored.idleTimeoutNever)
        assertEquals(12_000, restored.idleTimeoutMs)
    }

    @Test
    fun oldBackupWithTheNeverStepBecomesTheNeverChip() {
        val legacy = ColorIslandSettings.fromJson("""{"settings": {"idleTimeoutMs": 30500}}""")
        assertEquals(true, legacy.idleTimeoutNever)
        assertEquals(ColorIslandSettings.Default.idleTimeoutMs, legacy.idleTimeoutMs)
        val normal = ColorIslandSettings.fromJson("""{"settings": {"idleTimeoutMs": 30000}}""")
        assertEquals(false, normal.idleTimeoutNever)
        assertEquals(30_000, normal.idleTimeoutMs)
    }

    @Test
    fun timingImportClamped() {
        val wild = """{"settings": {"idleTimeoutMs": 999999, "idleTimeoutNever": false, "batteryWarningMs": -5, "popupMs": 1, "secondaryMergeMs": 600000}}"""
        val clamped = ColorIslandSettings.fromJson(wild)
        assertEquals(ColorIslandSettings.MAX_IDLE_TIMEOUT_MS, clamped.idleTimeoutMs)
        assertEquals(false, clamped.idleTimeoutNever)
        assertEquals(ColorIslandSettings.MIN_BATTERY_WARNING_MS, clamped.batteryWarningMs)
        assertEquals(ColorIslandSettings.MAX_SECONDARY_MERGE_MS, clamped.secondaryMergeMs)

        val old = """{"settings": {"enableSwipeActions": true}}"""
        val fromOld = ColorIslandSettings.fromJson(old)
        assertEquals(ColorIslandSettings.Default.idleTimeoutMs, fromOld.idleTimeoutMs)
    }

    @Test
    fun animSpeedRulesDefaults() {
        val d = ColorIslandSettings.Default
        assertEquals("normal", d.animSpeedPortrait)
        assertEquals("normal", d.animSpeedLandscape)
        assertEquals(false, d.autoExpandDuringDnd)
        assertEquals(emptySet<String>(), d.noExpandPackages)
        assertEquals(emptySet<String>(), d.noAutoExpandPackages)
    }

    @Test
    fun animSpeedRulesRoundTrip() {
        val custom = ColorIslandSettings.Default.copy(
            animSpeedPortrait = "snappy",
            animSpeedLandscape = "relaxed",
            autoExpandDuringDnd = true,
            noExpandPackages = setOf("com.example.a"),
            noAutoExpandPackages = setOf("com.example.b", "com.example.c")
        )
        val restored = ColorIslandSettings.fromJson(custom.toJson())
        assertEquals("snappy", restored.animSpeedPortrait)
        assertEquals("relaxed", restored.animSpeedLandscape)
        assertEquals(true, restored.autoExpandDuringDnd)
        assertEquals(setOf("com.example.a"), restored.noExpandPackages)
        assertEquals(setOf("com.example.b", "com.example.c"), restored.noAutoExpandPackages)
    }

    @Test
    fun defaultAutoExpandEvents() {
        val d = ColorIslandSettings.Default
        assertEquals(emptySet<String>(), d.autoExpandPackages)
        assertEquals(IslandEvent.DEFAULT_NO_AUTO_EXPAND_IDS, d.noAutoExpandEvents)
        assertEquals(false, d.isEventAutoExpand("battery_plugged_in"))
        assertEquals(true, d.isEventAutoExpand("battery_low"))
    }

    @Test
    fun autoExpandRoundTrip() {
        val custom = ColorIslandSettings.Default.copy(
            autoExpandPackages = setOf("com.example.on"),
            noAutoExpandEvents = setOf("battery_plugged_in", "wifi")
        )
        val restored = ColorIslandSettings.fromJson(custom.toJson())
        assertEquals(setOf("com.example.on"), restored.autoExpandPackages)
        assertEquals(setOf("battery_plugged_in", "wifi"), restored.noAutoExpandEvents)
        assertEquals(false, restored.isEventAutoExpand("wifi"))
        assertEquals(true, restored.isEventAutoExpand("bluetooth"))
        assertEquals(true, restored.isEventAutoExpand("call"))
    }

    @Test
    fun legacyAutoExpandDefaults() {
        val old = JSONObject(ColorIslandSettings.Default.toJson())
        val settings = old.optJSONObject("settings") ?: old
        settings.remove("autoExpandPackages")
        settings.remove("noAutoExpandEvents")
        val restored = ColorIslandSettings.fromJson(old.toString())
        assertEquals(emptySet<String>(), restored.autoExpandPackages)
        assertEquals(IslandEvent.DEFAULT_NO_AUTO_EXPAND_IDS, restored.noAutoExpandEvents)
    }

    @Test
    fun appInBothAutoExpandSetsImportsOffUnknownIdsDropped() {
        val custom = ColorIslandSettings.Default.copy(
            autoExpandPackages = setOf("com.example.both", "com.example.on"),
            noAutoExpandPackages = setOf("com.example.both"),
            noAutoExpandEvents = setOf("wifi", "not_an_event")
        )
        val restored = ColorIslandSettings.fromJson(custom.toJson())
        assertEquals(setOf("com.example.on"), restored.autoExpandPackages)
        assertEquals(setOf("com.example.both"), restored.noAutoExpandPackages)
        assertEquals(setOf("wifi"), restored.noAutoExpandEvents)
    }

    // the media card's own blur and opacity
    @Test
    fun oldBackupMediaUsesShared() {
        val json = """{"opacity": 0.7, "expandedBlurEnabled": true, "expandedBlurRadius": 30.0}"""
        val settings = ColorIslandSettings.fromJson(json)
        assertEquals(0.7f, settings.mediaOpacity, 0.001f)
        assertEquals(true, settings.mediaBlurEnabled)
        assertEquals(30f, settings.mediaBlurRadius, 0.001f)
    }

    @Test
    fun mediaValuesRoundTripAndStaySeparateFromTheShared() {
        val original = ColorIslandSettings.Default.copy(
            opacity = 0.9f, mediaOpacity = 0.5f,
            expandedBlurEnabled = false, mediaBlurEnabled = true,
            expandedBlurRadius = 10f, mediaBlurRadius = 40f
        )
        val restored = ColorIslandSettings.fromJson(original.toJson(appVersion = "1"))
        assertEquals(0.5f, restored.mediaOpacity, 0.001f)
        assertEquals(0.9f, restored.opacity, 0.001f)
        assertEquals(true, restored.mediaBlurEnabled)
        assertEquals(false, restored.expandedBlurEnabled)
        assertEquals(40f, restored.mediaBlurRadius, 0.001f)
    }

    @Test
    fun badMediaValuesAreClamped() {
        val settings = ColorIslandSettings.fromJson("""{"mediaOpacity": 0.0, "mediaBlurRadius": 500.0}""")
        assertEquals(ColorIslandSettings.MIN_OPACITY, settings.mediaOpacity, 0.001f)
        assertEquals(ColorIslandSettings.MAX_EXPANDED_BLUR, settings.mediaBlurRadius, 0.001f)
    }

    @Test
    fun forMediaSwapsOnlyMusic() {
        val s = ColorIslandSettings.Default.copy(opacity = 1f, mediaOpacity = 0.6f, expandedBlurEnabled = false, mediaBlurEnabled = true)
        assertEquals(0.6f, s.forMedia().opacity, 0.001f)
        assertEquals(true, s.forMedia().expandedBlurEnabled)
        assertEquals(1f, s.forCard(false).opacity, 0.001f)
        assertEquals(0.6f, s.forCard(true).opacity, 0.001f)
    }

    @Test
    fun islandFont_roundTripsAndFallsBackToDefault() {
        val chosen = ColorIslandSettings.Default.copy(islandFont = ColorIslandSettings.FONT_POPPINS)
        val restored = ColorIslandSettings.fromJson(chosen.toJson(appVersion = "7.0.0"))
        assertEquals(ColorIslandSettings.FONT_POPPINS, restored.islandFont)

        val bad = ColorIslandSettings.fromJson(
            chosen.toJson(appVersion = "7.0.0").replace("\"islandFont\": \"poppins\"", "\"islandFont\": \"comic\"")
        )
        assertEquals(ColorIslandSettings.Default.islandFont, bad.islandFont)
    }

    @Test
    fun islandFont_customIds() {
        assertTrue(ColorIslandSettings.isValidFont(ColorIslandSettings.FONT_LORA))
        assertTrue(ColorIslandSettings.isValidFont("custom:My Font.ttf"))
        assertFalse(ColorIslandSettings.isValidFont("custom:../x.ttf"))
        assertFalse(ColorIslandSettings.isValidFont("custom:x.woff"))
        assertFalse(ColorIslandSettings.isValidFont("georgia"))
        assertFalse(ColorIslandSettings.isValidFont("sf_pro_auto"))

        val custom = ColorIslandSettings.Default.copy(islandFont = "custom:My Font.ttf")
        assertEquals("custom:My Font.ttf", ColorIslandSettings.fromJson(custom.toJson(appVersion = "7.0.0")).islandFont)
        val removed = ColorIslandSettings.fromJson(
            custom.toJson(appVersion = "7.0.0").replace("custom:My Font.ttf", "sf_pro_display")
        )
        assertEquals(ColorIslandSettings.Default.islandFont, removed.islandFont)
    }

    @Test
    fun fontMixDefaultsOff() {
        val d = ColorIslandSettings.Default
        assertEquals(false, d.fontMixEnabled)
        assertEquals("", d.fontMixLight)
        assertEquals("", d.fontMixRegular)
        assertEquals("", d.fontMixMedium)
    }

    @Test
    fun fontMixSurvivesABackupRoundTrip() {
        val s = ColorIslandSettings(
            fontMixEnabled = true,
            fontMixLight = "poppins",
            fontMixRegular = "custom:SF Pro Display Regular.otf",
            fontMixMedium = "inter_display"
        )
        val back = ColorIslandSettings.fromJson(s.toJson())
        assertEquals(true, back.fontMixEnabled)
        assertEquals("poppins", back.fontMixLight)
        assertEquals("custom:SF Pro Display Regular.otf", back.fontMixRegular)
        assertEquals("inter_display", back.fontMixMedium)
    }

    @Test
    fun fontMixDropsUnknownFontIdsFromABackup() {
        val s = ColorIslandSettings(fontMixEnabled = true, fontMixLight = "../../etc/passwd", fontMixRegular = "nonsense", fontMixMedium = "lora")
        val back = ColorIslandSettings.fromJson(s.toJson())
        assertEquals("", back.fontMixLight)
        assertEquals("", back.fontMixRegular)
        assertEquals("lora", back.fontMixMedium)
    }

    @Test
    fun oldBackupFontMixOff() {
        val old = ColorIslandSettings.fromJson(ColorIslandSettings().toJson())
        assertEquals(false, old.fontMixEnabled)
        assertEquals("", old.fontMixMedium)
    }

    @Test
    fun pulseSpeedImportBounds() {
        val old = ColorIslandSettings.fromJson("""{"settings": {"enableSwipeActions": true}}""")
        assertEquals(100, old.pulseHoldPercent)
        val low = ColorIslandSettings.fromJson("""{"settings": {"pulseHoldPercent": 5}}""")
        assertEquals(ColorIslandSettings.MIN_PULSE_HOLD_PERCENT, low.pulseHoldPercent)
        val high = ColorIslandSettings.fromJson("""{"settings": {"pulseHoldPercent": 9000}}""")
        assertEquals(ColorIslandSettings.MAX_PULSE_HOLD_PERCENT, high.pulseHoldPercent)
    }
}

class StatusBarSettingsPlanTest {
}

class LegacyDefaultsMigrationTest {
    @Test
    fun freshInstallKeepsNewDefaults() {
        val prefs = mutablePreferencesOf()
        applyLegacyDefaultsMigration(prefs)
        val settings = readSettings(prefs, teardropPhone = false)
        assertEquals(ColorIslandSettings.Default.showOnLockScreen, settings.showOnLockScreen)
        assertEquals(ColorIslandSettings.Default.hideFromNotificationShade, settings.hideFromNotificationShade)
        assertEquals(ColorIslandSettings.Default.islandFont, settings.islandFont)
    }

    @Test
    fun existingInstallPreservesPreviousDefaultsWithoutOverwritingCustomChoices() {
        val prefs = mutablePreferencesOf(
            SettingsKeys.WelcomeDialogShown to true,
            SettingsKeys.IslandFont to ColorIslandSettings.FONT_POPPINS
        )
        applyLegacyDefaultsMigration(prefs)
        val settings = readSettings(prefs, teardropPhone = false)
        assertFalse(settings.showOnLockScreen)
        assertTrue(settings.hideFromNotificationShade)
        assertEquals(ColorIslandSettings.FONT_POPPINS, settings.islandFont)
    }

    @Test
    fun legacyPopupMsMigratesToPulseHoldPercentAndRemovesOldKey() {
        val prefs = mutablePreferencesOf(SettingsKeys.PopupMs to 2_700)
        applyLegacyDefaultsMigration(prefs)
        assertFalse(prefs.contains(SettingsKeys.PopupMs))
        assertEquals(150, readSettings(prefs, teardropPhone = false).pulseHoldPercent)
    }

    @Test
    fun v1BackupPopupMsMapsToPulseHoldPercent() {
        val restored = ColorIslandSettings.fromJson("""{"settings": {"popupMs": 2700}}""")
        assertEquals(150, restored.pulseHoldPercent)
        val clamped = ColorIslandSettings.fromJson("""{"settings": {"popupMs": 5000}}""")
        assertEquals(ColorIslandSettings.MAX_PULSE_HOLD_PERCENT, clamped.pulseHoldPercent)
    }
}

class AutoClearAndScaleSettingsTest {
    @Test
    fun defaultsAndNormalizationAreBounded() {
        val d = ColorIslandSettings.Default
        assertEquals(0, d.notificationAutoClearSeconds)
        assertEquals(100, d.iconScalePercent)
        assertEquals(1f, d.iconScale, 0.001f)

        assertEquals(0, ColorIslandSettings.normalizeAutoClearSeconds(0))
        assertEquals(0, ColorIslandSettings.normalizeAutoClearSeconds(-5))
        assertEquals(ColorIslandSettings.MIN_NOTIF_AUTO_CLEAR_SECONDS,
            ColorIslandSettings.normalizeAutoClearSeconds(2))
        assertEquals(ColorIslandSettings.MAX_NOTIF_AUTO_CLEAR_SECONDS,
            ColorIslandSettings.normalizeAutoClearSeconds(999))

        assertEquals(ColorIslandSettings.MIN_ITEM_SCALE_PERCENT, ColorIslandSettings.normalizeScalePercent(10))
        assertEquals(ColorIslandSettings.MAX_ITEM_SCALE_PERCENT, ColorIslandSettings.normalizeScalePercent(300))

        // Pill glyph scale caps cleanly to pill height
        val tallPill = d.copy(height = 36f, iconScalePercent = 130)
        assertEquals(28.6f, tallPill.pillGlyphDp(22f), 0.01f)
        val maxPill = d.copy(height = 36f, iconScalePercent = 150)
        assertEquals(32f, maxPill.pillGlyphDp(22f), 0.01f)
    }

    @Test
    fun roundTripsAutoClearAndItemScalesThroughBackup() {
        val custom = ColorIslandSettings(
            notificationAutoClearSeconds = 45,
            iconScalePercent = 120
        )
        val restored = ColorIslandSettings.fromJson(custom.toJson())
        assertEquals(45, restored.notificationAutoClearSeconds)
        assertEquals(120, restored.iconScalePercent)

        val clamped = ColorIslandSettings.fromJson(
            """{"settings":{"notificationAutoClearSeconds":9999,"iconScalePercent":20}}"""
        )
        assertEquals(ColorIslandSettings.MAX_NOTIF_AUTO_CLEAR_SECONDS, clamped.notificationAutoClearSeconds)
        assertEquals(ColorIslandSettings.MIN_ITEM_SCALE_PERCENT, clamped.iconScalePercent)
    }
}
