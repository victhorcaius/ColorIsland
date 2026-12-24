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
import android.os.Process
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What an island needs to move evenly and an ordinary background service does not get by itself: Android runs a freshly
 * installed app from half translated code until some night, and gives the threads that draw the app in front the right of way.
 */
object Smoothness {
    private const val TAG = "Smoothness"
    private const val STORE = "smoothness"
    private const val KEY = "translated"

    /**
     * For the thread it is called on and the one that draws, as Android does it for the app in front. It takes that back
     * whenever the app has been in front and is left again, so this is said before each movement; it costs next to nothing.
     */
    fun raiseThreads() {
        quietly { Process.setThreadPriority(PRIORITY) }
        renderThread()?.let { quietly { Process.setThreadPriority(it, PRIORITY) } }
    }

    /** There is one for the whole app and it stays. */
    @Volatile private var drawing: Int? = null

    /** Null as long as nothing has been drawn. */
    fun renderThread(): Int? = drawing ?: quietly {
        File("/proc/self/task").listFiles()?.firstOrNull { quietly { File(it, "comm").readText().trim() } == "RenderThread" }?.name?.toInt()
    }.also { drawing = it }

    /**
     * Has Android translate the whole app at once, one time for each version. True when that has just been done: the
     * running process does not have the new code yet, only the next one will.
     */
    suspend fun translate(context: Context): Boolean = withContext(Dispatchers.IO) {
        val name = context.packageName
        val version = quietly { context.packageManager.getPackageInfo(name, 0).lastUpdateTime } ?: return@withContext false
        val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        if (store.getLong(KEY, 0L) == version || !ShellAccess.hasPermission()) return@withContext false
        val before = ShellAccess.runShellForOutput("dumpsys package $name").getOrNull().orEmpty()
        if (translated(before)) {
            store.edit().putLong(KEY, version).apply()
            return@withContext false
        }
        val answer = ShellAccess.runShellForOutput(command(name))
        AppLogRecorder.i(TAG, "translated: ${answer.getOrElse { it.toString() }.trim().take(200)}")
        val done = answer.getOrNull()?.contains("Success") == true
        if (done) store.edit().putLong(KEY, version).commit()
        done
    }

    internal fun command(packageName: String) = "cmd package compile -m speed -f $packageName"

    internal fun translated(dump: String): Boolean = Regex("""\[status=(speed|everything)]""").containsMatchIn(dump)

    private const val PRIORITY = Process.THREAD_PRIORITY_VIDEO
}
