/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** The app is made for ColorOS 14 and 15, and for OxygenOS and realme UI, which are the same system under another name. */
object PhoneCheck {
    /** Each ColorOS belongs to one Android, so its own version, which every maker writes in another way, tells nothing more. */
    private val ANDROID = 34..35
    private val MAKERS = setOf("oppo", "oneplus", "realme")
    private val ROM_KEYS = listOf("ro.build.version.oplusrom", "ro.build.version.opporom")

    fun fits(): Boolean = fits(Build.VERSION.SDK_INT, Build.MANUFACTURER.orEmpty(), ROM_KEYS.firstNotNullOfOrNull { property(it) })

    internal fun fits(sdk: Int, maker: String, rom: String?): Boolean =
        sdk in ANDROID && (!rom.isNullOrBlank() || maker.lowercase() in MAKERS)

    @SuppressLint("PrivateApi")
    private fun property(name: String): String? = quietly {
        val value = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            .invoke(null, name) as? String
        value?.takeIf { it.isNotBlank() }
    }
}

/** What the setup has to remember between two starts of the app. */
object SetupMemory {
    private const val PREFS = "setup"
    private const val DONE = "done"
    private const val NOTES = "notes_read"
    private const val NO_MODULE = "without_module"
    private const val RESTARTED = "restarted_at"
    private const val RESTART_GAP_MS = 25_000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun done(context: Context): Boolean = prefs(context).getBoolean(DONE, false)
    fun setDone(context: Context) = prefs(context).edit().putBoolean(DONE, true).apply()

    /** The notes that follow the setup have been read. */
    fun notesRead(context: Context): Boolean = prefs(context).getBoolean(NOTES, false)
    fun setNotesRead(context: Context, value: Boolean) = prefs(context).edit().putBoolean(NOTES, value).apply()

    fun withoutModule(context: Context): Boolean = prefs(context).getBoolean(NO_MODULE, false)
    fun setWithoutModule(context: Context, value: Boolean) = prefs(context).edit().putBoolean(NO_MODULE, value).apply()

    /** Whether the app may start itself anew to pick up root: once, not in a circle. */
    fun mayRestart(context: Context): Boolean {
        val last = prefs(context).getLong(RESTARTED, 0L)
        val now = SystemClock.elapsedRealtime()
        return last == 0L || now < last || now - last > RESTART_GAP_MS
    }

    fun restart(activity: Activity) {
        prefs(activity).edit().putLong(RESTARTED, SystemClock.elapsedRealtime()).commit()
        RestartActivity.restart(activity)
    }
}

/** Reminds, without insisting, that the phone should start again after a change to what root or the module does. */
object RestartHint {
    private const val PREFS = "restart_hint"
    private const val BOOT = "boot"

    private val _needed = MutableStateFlow(false)
    val needed: StateFlow<Boolean> = _needed

    private fun boot(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /** The reminder ends by itself with the restart it asks for. */
    fun load(context: Context) {
        val marked = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(BOOT, -1)
        _needed.value = marked >= 0 && marked == boot(context)
    }

    fun mark(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(BOOT, boot(context)).apply()
        _needed.value = true
    }

    fun later(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(BOOT).apply()
        _needed.value = false
    }
}

object Restart {
    /** False when neither root nor the module could do it. */
    suspend fun phone(): Boolean = withContext(Dispatchers.IO) {
        RootAccess.runShellForOutput("svc power reboot || reboot").isSuccess || ModuleLink.reboot()
    }

    suspend fun systemUi(): Boolean = withContext(Dispatchers.IO) {
        ModuleLink.restartSystemUi() || RootAccess.runShellForOutput("pkill -f com.android.systemui").isSuccess
    }
}

/** Other apps the setup deals with. */
object NeighbourApps {
    private val ROOT_MANAGERS = listOf(
        "me.weishu.kernelsu", "com.rifsxd.ksunext", "com.sukisu.ultra", "com.resukisu.resukisu",
        "me.bmax.apatch", "com.topjohnwu.magisk"
    )
    private val FORERUNNERS = listOf("com.agupta07505.smartisland.root", "com.agupta07505.smartisland")

    fun rootManager(context: Context): String? =
        ROOT_MANAGERS.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }

    /** An island that would be drawn over this one. */
    fun forerunner(context: Context): String? = FORERUNNERS.firstOrNull {
        quietly(false) { context.packageManager.getPackageInfo(it, 0); true }
    }

    fun open(context: Context, packageName: String): Boolean = quietly(false) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }

    fun askToUninstall(context: Context, packageName: String) {
        runCatchingLogged("NeighbourApps", "Uninstall page not opened") {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
