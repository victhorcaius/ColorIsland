/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.di.ColorIslandRepositories
import com.victhorcaius.colorisland.model.IslandMode
import kotlinx.coroutines.delay

object HotspotUtil {
    private const val TETHERING_WIFI = 0
    private const val DIRECT_STOP_CHECK_MS = 2_500L

    /**
     * Reads the platform flag when the ROM allows it, otherwise goes by the Hotspot card the listener shows while the
     * hotspot notification is up
     */
    fun isOn(context: Context): Boolean {
        val byFlag = quietly {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            WifiManager::class.java.getMethod("isWifiApEnabled").invoke(wifi) as Boolean
        }
        if (byFlag != null) return byFlag
        return quietly(false) {
            ColorIslandRepositories.notificationRepository(context).notifications.value
                .any { it.mode == IslandMode.Hotspot }
        }
    }

    /** The platform's own call first; some phones ignore it, then the root shell does it. */
    fun turnOff(context: Context) {
        quietly(false) { Settings.System.canWrite(context) && stopTetheringDirect(context) }
        CoroutineScope(Dispatchers.IO).launch {
            delay(DIRECT_STOP_CHECK_MS)
            if (isOn(context)) ShellAccess.runShellForOutput("cmd wifi stop-softap")
        }
    }

    /**
     * Asks the platform to stop Wi-Fi tethering without showing anything. Android 11+ goes through TetheringManager,
     * older versions through ConnectivityManager; both accept WRITE_SETTINGS. True only means the call was made.
     */
    internal fun stopTetheringDirect(context: Context): Boolean = quietly(false) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = app.getSystemService("tethering") ?: return@quietly false
            manager.javaClass.getMethod("stopTethering", Int::class.javaPrimitiveType)
                .invoke(manager, TETHERING_WIFI)
        } else {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE)
            cm.javaClass.getMethod("stopTethering", Int::class.javaPrimitiveType)
                .invoke(cm, TETHERING_WIFI)
        }
        true
    }
}
