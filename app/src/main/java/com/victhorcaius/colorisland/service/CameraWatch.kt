/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import com.victhorcaius.colorisland.util.quietly

/**
 * Whether some app uses the front camera. Android tells every app which cameras are taken, not by whom, and no permission
 * is needed for it. Nothing is ever opened here.
 */
internal class CameraWatch(context: Context, private val handler: Handler, private val onChange: (Boolean) -> Unit) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val front = HashMap<String, Boolean>()
    private val taken = HashSet<String>()

    private val callback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(id: String) = set(id, true)
        override fun onCameraAvailable(id: String) = set(id, false)
    }

    private fun set(id: String, used: Boolean) {
        if (!front.getOrPut(id) { isFront(id) }) return
        val before = taken.isNotEmpty()
        if (used) taken += id else taken -= id
        if (taken.isNotEmpty() != before) onChange(!before)
    }

    private fun isFront(id: String): Boolean = quietly(false) {
        manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
    }

    fun start() {
        quietly { manager.registerAvailabilityCallback(callback, handler) }
    }

    fun stop() {
        quietly { manager.unregisterAvailabilityCallback(callback) }
    }
}
