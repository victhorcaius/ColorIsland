/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Process
import kotlin.concurrent.thread

/**
 * Looks for root from a process that has just started. KernelSU decides about root when a process starts, so one that
 * was already running when the user allowed the app cannot tell. Runs in the `:probe` process and ends it afterwards
 */
class RootProbeProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != METHOD) return null
        val context = context ?: return null
        val pool = RootSessionPool(keep = 0) { throw java.io.IOException("probe only") }
        val (session, attempts) = RootLauncher.find(RootLauncher.ways(context), TIMEOUT_MS, pool = pool)
        session?.close()
        thread(name = "probe-end", isDaemon = true) {
            // After the answer is on its way: the next look has to come from a new process again
            Thread.sleep(END_DELAY_MS)
            Process.killProcess(Process.myPid())
        }
        return Bundle().apply {
            putBoolean(KEY_ROOT, session != null)
            putStringArrayList(KEY_ATTEMPTS, ArrayList(attempts.map { it.toString() }))
        }
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

    internal class Result(val root: Boolean, val attempts: List<String>)

    internal companion object {
        private const val METHOD = "probe"
        private const val KEY_ROOT = "root"
        private const val KEY_ATTEMPTS = "attempts"
        private const val TIMEOUT_MS = 20_000L
        private const val END_DELAY_MS = 150L

        /** Blocking. Null when the probe itself could not run. */
        fun ask(context: Context): Result? = quietly {
            // Unstable: this process must not go down with the probe
            context.contentResolver.acquireUnstableContentProviderClient("${context.packageName}.rootprobe")?.use {
                val answer = it.call(METHOD, null, null) ?: return@use null
                Result(answer.getBoolean(KEY_ROOT), answer.getStringArrayList(KEY_ATTEMPTS).orEmpty())
            }
        }
    }
}

/**
 * Starts the app anew: ends the old process and opens the app in a fresh one. Runs in its own `:restart` process, which
 * shows nothing and goes away
 */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val old = intent.getIntExtra(EXTRA_PID, 0)
        if (old > 0 && old != Process.myPid()) Process.killProcess(old)
        window.decorView.postDelayed({
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            finish()
            window.decorView.postDelayed({ Process.killProcess(Process.myPid()) }, LEAVE_MS)
        }, SETTLE_MS)
    }

    companion object {
        private const val EXTRA_PID = "pid"
        private const val SETTLE_MS = 200L
        private const val LEAVE_MS = 600L

        fun restart(activity: Activity) {
            activity.startActivity(
                Intent(activity, RestartActivity::class.java)
                    .putExtra(EXTRA_PID, Process.myPid())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        }
    }
}
