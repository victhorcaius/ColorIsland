/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import com.victhorcaius.colorisland.util.AppComponents
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.RootAccess
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import com.victhorcaius.colorisland.util.shellQuote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sees to it that the service that draws the island runs. When the app's process has ended, Android keeps the service
 * switched on in its settings, but ColorOS does not always bind it again, and then there is no island although everything
 * looks well. Switched off and on once it is bound anew.
 */
object OverlayCare {
    private const val TAG = "OverlayCare"
    private const val GAP_MS = 400L

    /** How long the system gets to do it by itself, and the waits between the tries after that. */
    private val waits = longArrayOf(4_000L, 8_000L, 20_000L, 60_000L, 300_000L)

    /** A process that ends again and again is not to be brought back for ever. */
    private const val MANY = 5
    private const val MANY_WITHIN_MS = 600_000L
    private const val STORE = "overlay_care"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    /** What the island does right now, for a bug report. */
    var tell: () -> String = { "-" }

    private var app: Context? = null
    private var wanted: suspend () -> Boolean = { false }
    private var job: Job? = null

    /** The system has bound the service, or let it go. */
    fun connected(on: Boolean) {
        _running.value = on
        if (!on) look()
    }

    fun start(context: Context, islandOn: suspend () -> Boolean) {
        app = context.applicationContext
        wanted = islandOn
        job?.cancel()
        job = null
        look()
    }

    /** Cheap to call. [asked]: the user has opened the app, so it is worth another try whatever was before. */
    @Synchronized
    fun look(asked: Boolean = false) {
        val context = app ?: return
        if (_running.value) return
        if (asked) store(context).edit().clear().apply() else if (job?.isActive == true) return
        job?.cancel()
        job = scope.launch {
            runSuspendCatchingLogged(TAG, "Overlay service not looked after") {
                for (wait in waits) {
                    if (withTimeoutOrNull(wait) { running.first { it } } != null) return@runSuspendCatchingLogged
                    if (!wanted() || !mayTry(context)) return@runSuspendCatchingLogged
                    AppLogRecorder.w(TAG, "overlay service is on but not bound, switching it off and on")
                    renew(context)
                }
            }
        }
    }

    private fun mayTry(context: Context): Boolean {
        val store = store(context)
        val now = System.currentTimeMillis()
        val times = store.getString("times", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.filter { now - it in 0..MANY_WITHIN_MS }
        if (times.size >= MANY) return false
        store.edit().putString("times", (times + now).joinToString(",")).commit()
        return true
    }

    private fun store(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    private suspend fun renew(context: Context) {
        val resolver = context.contentResolver
        val name = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val others = others(quietly { Settings.Secure.getString(resolver, name) }, ComponentName(context.packageName, AppComponents.OVERLAY_SERVICE))
        val all = (others + "${context.packageName}/${AppComponents.OVERLAY_SERVICE}").joinToString(":")
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {
            val done = quietly(false) {
                Settings.Secure.putString(resolver, name, others.joinToString(":"))
                delay(GAP_MS)
                Settings.Secure.putString(resolver, name, all)
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                true
            }
            if (done) return
        }
        // After a start the root shell needs a moment
        val until = SystemClock.elapsedRealtime() + ROOT_MS
        while (!RootAccess.hasPermission() && SystemClock.elapsedRealtime() < until) delay(300L)
        RootAccess.runShellForOutput(command(context.packageName, others.joinToString(":"), all))
            .onFailure { AppLogRecorder.w(TAG, "overlay service not renewed", it) }
    }

    internal fun others(list: String?, mine: ComponentName): List<String> =
        list.orEmpty().split(':').filter { it.isNotBlank() && it != "null" && ComponentName.unflattenFromString(it) != mine }

    internal fun command(packageName: String, others: String, all: String): String = listOf(
        if (others.isEmpty()) "settings delete secure enabled_accessibility_services"
        else "settings put secure enabled_accessibility_services ${shellQuote(others)}",
        "sleep 0.4",
        "settings put secure enabled_accessibility_services ${shellQuote(all)}",
        "settings put secure accessibility_enabled 1",
        // So that it goes without a shell the next time
        "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS",
        "true"
    ).joinToString("; ")

    private const val ROOT_MS = 6_000L
}
