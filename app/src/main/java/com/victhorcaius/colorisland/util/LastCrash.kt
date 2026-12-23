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
import android.util.Log
import com.victhorcaius.colorisland.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Why the process ended the last time it did so by mistake. It is kept on the phone, for the user to copy into a report. */
object LastCrash {
    private const val LINES = 24
    private const val LENGTH = 3_000

    private fun file(context: Context) = File(context.filesDir, "last_crash.txt")

    fun keep(context: Context, thread: Thread, error: Throwable) {
        val at = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val trace = Log.getStackTraceString(error).lineSequence().take(LINES).joinToString("\n").take(LENGTH)
        file(context).writeText("$at, ${BuildConfig.VERSION_NAME}, ${thread.name}\n$trace")
    }

    fun read(context: Context): String? = quietly { file(context).takeIf { it.exists() }?.readText() }
}
