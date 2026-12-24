/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/** What the setup has to remember between two starts of the app. */
object SetupMemory {
    private const val PREFS = "setup"
    private const val DONE = "done"
    private const val NOTES = "notes_read"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun done(context: Context): Boolean = prefs(context).getBoolean(DONE, false)
    fun setDone(context: Context) = prefs(context).edit().putBoolean(DONE, true).apply()

    /** The notes that follow the setup have been read. */
    fun notesRead(context: Context): Boolean = prefs(context).getBoolean(NOTES, false)
    fun setNotesRead(context: Context, value: Boolean) = prefs(context).edit().putBoolean(NOTES, value).apply()
}

/** Other apps the setup deals with. */
object NeighbourApps {
    private val FORERUNNERS = listOf(
        "com.victhorcaius.colorisland", "com.agupta07505.smartisland.root", "com.agupta07505.smartisland"
    )

    /** An island that would be drawn over this one. */
    fun forerunner(context: Context): String? = FORERUNNERS.firstOrNull {
        quietly(false) { context.packageManager.getPackageInfo(it, 0); true }
    }

    fun askToUninstall(context: Context, packageName: String) {
        runCatchingLogged("NeighbourApps", "Uninstall page not opened") {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
