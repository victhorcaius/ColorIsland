/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.di

import android.content.Context
import com.victhorcaius.colorisland.data.INotificationHistoryRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ColorIslandRepositoriesEntryPoint {
    fun settingsRepository(): ColorIslandSettingsRepository
    fun notificationRepository(): INotificationRepository
    fun notificationHistoryRepository(): INotificationHistoryRepository
}

object ColorIslandRepositories {
    fun settingsRepository(context: Context): ColorIslandSettingsRepository =
        entryPoint(context).settingsRepository()

    fun notificationRepository(context: Context): INotificationRepository =
        entryPoint(context).notificationRepository()

    fun historyRepository(context: Context): INotificationHistoryRepository =
        entryPoint(context).notificationHistoryRepository()

    private fun entryPoint(context: Context): ColorIslandRepositoriesEntryPoint =
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            ColorIslandRepositoriesEntryPoint::class.java
        )
}
