/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.content.Context
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.util.ConnectivityEventMonitor
import com.victhorcaius.colorisland.util.DeviceStateEventMonitor
import com.victhorcaius.colorisland.util.HotspotStateMonitor
import com.victhorcaius.colorisland.util.TransferSpeedMonitor
import com.victhorcaius.colorisland.util.VolumeEventMonitor
import com.victhorcaius.colorisland.util.WiredDeviceEventMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

internal class OverlayEventMonitors(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: INotificationRepository,
    private val settings: () -> ColorIslandSettings,
    private val shadeOpen: StateFlow<Boolean>,
    private val awake: StateFlow<Boolean>,
    private val isVolumeCardExpanded: () -> Boolean = { false }
) {
    private var connectivity: ConnectivityEventMonitor? = null
    private var wiredDevice: WiredDeviceEventMonitor? = null
    private var deviceState: DeviceStateEventMonitor? = null
    private var hotspot: HotspotStateMonitor? = null
    private var transferSpeed: TransferSpeedMonitor? = null
    private var volume: VolumeEventMonitor? = null

    fun start() {
        connectivity = ConnectivityEventMonitor(
            context = context,
            scope = scope,
            repository = repository,
            settingsProvider = settings,
            shadeOpen = shadeOpen
        ).also { it.start() }

        hotspot = HotspotStateMonitor(
            context = context,
            scope = scope,
            repository = repository,
            settingsProvider = settings,
            awake = awake
        ).also { it.start() }

        wiredDevice = WiredDeviceEventMonitor(
            context = context,
            scope = scope,
            repository = repository,
            settingsProvider = settings
        ).also { it.start() }

        deviceState = DeviceStateEventMonitor(
            context = context,
            scope = scope,
            repository = repository,
            settingsProvider = settings,
            shadeOpen = shadeOpen
        ).also { it.start() }

        volume = VolumeEventMonitor(
            context = context,
            scope = scope,
            repository = repository,
            settingsProvider = settings,
            shadeOpen = shadeOpen,
            isVolumeCardExpanded = isVolumeCardExpanded
        ).also { it.start() }

        transferSpeed = TransferSpeedMonitor(
            context = context,
            scope = scope,
            repository = repository,
            awake = awake,
            enabled = {
                val s = settings()
                s.enabled &&
                    (s.isEventEnabled(IslandEvent.DOWNLOAD.id) ||
                        s.isEventEnabled(IslandEvent.UPLOAD.id))
            }
        ).also { it.start() }
    }

    fun onVolumeKeyPressed(keyCode: Int) {
        volume?.onVolumeKeyPressed(keyCode)
    }

    fun stop() {
        connectivity?.stop()
        connectivity = null
        wiredDevice?.stop()
        wiredDevice = null
        deviceState?.stop()
        deviceState = null
        hotspot?.stop()
        hotspot = null
        transferSpeed?.stop()
        transferSpeed = null
        volume?.stop()
        volume = null
    }
}
