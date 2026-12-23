/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.util

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import com.victhorcaius.colorisland.R
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val TAG = "UtilityActions"

object UtilityBridge {
    @Volatile var collapse: (() -> Unit)? = null
    @Volatile var globalAction: ((Int) -> Boolean)? = null

    /** Opens the package in a floating window; returns whether it was started. */
    @Volatile var openFloating: ((String) -> Boolean)? = null

    /** Opens a system page (an intent) in a floating window. */
    @Volatile var openIntentFloating: ((Intent) -> Boolean)? = null

    /** The flashlight tile switched the torch: the island follows at the tap, not when the camera confirms. */
    @Volatile var torchToggled: ((Boolean) -> Unit)? = null

    fun clear() {
        torchToggled = null
        collapse = null
        globalAction = null
        openFloating = null
        openIntentFloating = null
    }
}

/** The few system switches that sit on a card (Bluetooth, battery saver). */
object UtilityActions {
    private val exceptionHandler = CoroutineExceptionHandler { _, error ->
        AppLogRecorder.e(TAG, "Unhandled utility coroutine failure", error)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val main = Handler(Looper.getMainLooper())

    fun launch(block: suspend () -> Unit) {
        scope.launch {
            runSuspendCatchingLogged(TAG, "Utility async action failed") { block() }
        }
    }

    @Volatile var torchOn: Boolean = false
        private set
    @Volatile private var torchCallbackRegistered = false

    fun bluetoothEnabled(context: Context): Boolean = quietly(false) {
        (context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
            .adapter?.isEnabled == true
    }

    fun toggleBluetooth(context: Context) {
        val app = context.applicationContext
        if (RootAccess.hasPermission()) {
            val verb = if (bluetoothEnabled(app)) "disable" else "enable"
            shell("svc bluetooth $verb || cmd bluetooth_manager $verb")
        } else {
            openPage(app, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun batterySaverEnabled(context: Context): Boolean = quietly(false) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    }

    fun toggleBatterySaver(context: Context) {
        val app = context.applicationContext
        if (RootAccess.hasPermission()) {
            val on = if (batterySaverEnabled(app)) 0 else 1
            shell(
                "cmd power set-mode $on 2>&1; " +
                    "settings put global low_power_sticky $on 2>&1; " +
                    "settings put global low_power $on 2>&1"
            )
        } else {
            openPage(app, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        }
    }

    /** Starts following the torch so [torchOn] is right before the first tap. */
    fun watchTorch(context: Context) {
        if (torchCallbackRegistered) return
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatchingLogged(TAG, "Could not follow the torch") {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { torchOn = enabled }
            }, main)
            torchCallbackRegistered = true
        }
    }

    private fun shell(command: String) {
        scope.launch { RootAccess.runShellForOutput(command) }
    }

    private fun openPage(context: Context, intent: Intent) {
        val started = UtilityBridge.openIntentFloating?.invoke(Intent(intent)) == true ||
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (started) {
            UtilityBridge.collapse?.invoke()
            return
        }
        main.post { Toast.makeText(context, R.string.utility_action_failed, Toast.LENGTH_SHORT).show() }
    }
}
