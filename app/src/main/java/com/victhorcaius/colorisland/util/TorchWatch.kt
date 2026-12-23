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
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.model.say

/** The flashlight on the island while it is on, whoever switched it on. */
class TorchWatch(
    private val context: Context,
    private val repository: INotificationRepository,
    private val settings: () -> ColorIslandSettings
) {
    private val handler = Handler(Looper.getMainLooper())
    private val camera = context.getSystemService(CameraManager::class.java)
    private var shown = false
    private var wanted = false

    /** A strobe or a camera's flash flips it many times a second: only a light that stays counts. */
    private val settle = Runnable {
        if (wanted == shown) return@Runnable
        shown = wanted
        if (shown) post() else repository.removeNotification(KEY)
    }

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchCamera(camera)) return
            wanted = enabled
            handler.removeCallbacks(settle)
            handler.postDelayed(settle, if (enabled) SETTLE_ON_MS else SETTLE_OFF_MS)
        }
    }

    fun start() {
        runCatchingLogged(TAG, "Flashlight not watched") { camera.registerTorchCallback(callback, handler) }
    }

    fun stop() {
        handler.removeCallbacks(settle)
        runCatchingLogged(TAG, "Flashlight still watched") { camera.unregisterTorchCallback(callback) }
        repository.removeNotification(KEY)
        shown = false
    }

    private fun post() {
        val now = settings()
        if (!now.enabled || !now.isEventEnabled(IslandEvent.FLASHLIGHT.id)) return
        repository.postNotification(
            IslandNotification(
                key = KEY, packageName = "com.android.systemui", appName = say("Đèn pin", "Flashlight"),
                title = say("Đang bật đèn pin", "Flashlight on"), text = "", mode = IslandMode.Flashlight,
                timeMillis = System.currentTimeMillis(), actionIntents = listOf(IslandNotificationAction(say("Tắt", "Turn off"), null))
            )
        )
    }

    companion object {
        private const val TAG = "TorchWatch"
        const val KEY = "system_flashlight"
        private const val SETTLE_ON_MS = 180L
        private const val SETTLE_OFF_MS = 260L

        private fun torchCamera(camera: CameraManager): String? = quietly {
            camera.cameraIdList.firstOrNull {
                camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }

        fun turnOff(context: Context) {
            val camera = context.getSystemService(CameraManager::class.java)
            runCatchingLogged(TAG, "Flashlight not switched off") { torchCamera(camera)?.let { camera.setTorchMode(it, false) } }
        }
    }
}
