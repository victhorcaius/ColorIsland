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
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Process
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.SettingsSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The island ColorOS has itself. It lies in a package of its own with nothing else in it, which system UI loads as a plugin,
 * and the debugging shell may switch a package off for the user. System UI lets go of the plugin by itself then, and takes it
 * again as soon as the package is back on. That is the case when this island is off, and when the app goes.
 */
object StockIsland {
    private const val TAG = "StockIsland"
    internal const val PACKAGE = "com.oplus.systemui.plugins"
    private const val PLUGIN = "$PACKAGE.seedling.plugin.SeedlingPluginService"
    private const val CHECKS = 8

    private val _refused = MutableStateFlow(false)

    /** The phone did not let the shell do it. */
    val refused: StateFlow<Boolean> = _refused

    /** Whether this phone has it, and nothing else would go with it. */
    fun there(context: Context): Boolean = info(context)?.let { isAlone(it.services.orEmpty().map { s -> s.name }) } == true

    /** Another version of the system may keep more than the island in there: then hands off. */
    internal fun isAlone(services: List<String>): Boolean = services.filter { it.startsWith("$PACKAGE.") } == listOf(PLUGIN)

    fun isOff(context: Context): Boolean = info(context)?.applicationInfo?.enabled == false

    @Suppress("DEPRECATION")
    private fun info(context: Context): PackageInfo? = quietly {
        context.packageManager.getPackageInfo(PACKAGE, PackageManager.GET_SERVICES or PackageManager.MATCH_DISABLED_COMPONENTS)
    }

    fun start(context: Context, settings: SettingsSource, scope: CoroutineScope) {
        if (!there(context)) return
        scope.launch(Dispatchers.IO) {
            runSuspendCatchingLogged(TAG, "Stock island not looked after") {
                combine(
                    settings.settings.map { it.enabled && it.stockIslandOff }, ShellLink.report.map { it.state == ShellLink.State.Ready }
                ) { off, ready -> off to ready }.distinctUntilChanged().collect { (off, ready) -> if (ready) set(context, off) }
            }
        }
    }

    private suspend fun set(context: Context, off: Boolean) {
        // Who switched it off in another way does not get it back from here
        if (isOff(context) == off || !off && !ShellLink.isDueAtTheEnd(context, command(false))) {
            _refused.value = false
            return
        }
        if (off) ShellLink.atTheEnd(context, command(false), true)
        val answer = ShellAccess.runShellForOutput(command(off))
        for (i in 0 until CHECKS) if (isOff(context) != off) delay(250L)
        val done = isOff(context) == off
        if (done != off) ShellLink.atTheEnd(context, command(false), false)
        _refused.value = !done
        AppLogRecorder.i(TAG, "stock island ${if (off) "off" else "on"}: ${if (done) "done" else answer.toString().take(300)}")
    }

    internal fun command(off: Boolean): String {
        val user = Process.myUid() / 100_000
        return if (off) "pm disable-user --user $user $PACKAGE" else "pm enable --user $user $PACKAGE"
    }
}
