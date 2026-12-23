/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.data

import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.util.AppComponents
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Names that outlive a release without going through the settings DataStore: the notification history
 * database, the SharedPreferences files, the debug log and font folders, the broadcast actions that pending
 * intents already handed to the system carry, the manifest component names, and the event ids saved inside
 * settings and backups. Renaming any of them silently drops the user's data or breaks an intent that is already
 * scheduled, so each is pinned here to the literal value. Changing 1 needs a migration first.
 *
 * Preference keys and the backup JSON are covered by [PersistedKeysTest] and [SettingsBackupCompatTest].
 * Like those, this reads source files, so it needs no Android classes.
 */
class PersistedContractsTest {

    private val mainSource = "src/main/java/com/victhorcaius/colorisland"

    private val stringConstant = Regex("""const val (\w+) = "([^"]*)"""")

    private fun constantsIn(relativePath: String): Map<String, String> {
        val file = File("$mainSource/$relativePath")
        assertTrue("missing source file $relativePath", file.exists())
        return stringConstant.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun assertConstants(relativePath: String, expected: Map<String, String>) {
        val actual = constantsIn(relativePath)
        for ((name, value) in expected) {
            assertEquals("$relativePath: $name", value, actual[name])
        }
    }

    @Test
    fun persistedStorageNames() {
        assertConstants("island/Hole.kt", mapOf("STORE" to "hole", "KEY" to "place"))
        assertConstants("util/Setup.kt", mapOf("DONE" to "done", "NO_MODULE" to "without_module", "BOOT" to "boot"))
        assertConstants("util/RootShell.kt", mapOf("PREFS" to "root_shell", "KEY_WANTED" to "wanted"))
        assertConstants("util/AppLogRecorder.kt", mapOf("STATE_PREFS" to "colorisland_log_state"))

        assertConstants("util/AppLogRecorder.kt", mapOf("LOG_FILE_NAME" to "colorisland_debug_log.txt"))
    }

    @Test
    fun intentActionsKeepTheirStrings() {
        assertConstants(
            "util/NotificationViewInspector.kt",
            mapOf("ACTION_CLICK" to "com.victhorcaius.colorisland.action.PRESS_NOTIFICATION_VIEW")
        )
        assertConstants(
            "util/DemoEvents.kt",
            mapOf("NOOP_ACTION" to "com.victhorcaius.colorisland.action.DEMO_NOOP")
        )
    }

    @Test
    fun componentsDeclaredInManifest() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val classNames = listOf(
            AppComponents.MAIN_ACTIVITY,
            AppComponents.OVERLAY_SERVICE,
            AppComponents.LISTENER_SERVICE
        )
        for (className in classNames) {
            val relative = className.removePrefix("com.victhorcaius.colorisland")
            assertTrue("$className is not declared in AndroidManifest.xml as \"$relative\"",
                manifest.contains("android:name=\"$relative\""))
        }
    }

    @Test
    fun savedEventIdsAreThePinnedOnes() {
        val golden = File("src/test/resources/persisted_event_ids.txt")
            .readLines().filter { it.isNotBlank() }.toSet()
        val actual = IslandEvent.entries.map { it.id }.toSet()
        assertEquals("event ids removed or renamed; saved settings still hold them", emptySet<String>(), golden - actual)
        assertEquals("new event ids missing from persisted_event_ids.txt", emptySet<String>(), actual - golden)
    }
}
