/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.service.SystemServiceRecovery
import com.victhorcaius.colorisland.ui.app.AppRoot
import com.victhorcaius.colorisland.util.AppLanguage
import com.victhorcaius.colorisland.util.AppScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The app's only screen: the setup first, the island's settings once it is done. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsRepository: ColorIslandSettingsRepository
    @Inject lateinit var notificationRepository: INotificationRepository

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.speaking(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        setContent { AppRoot(settingsRepository, notificationRepository) }
    }

    override fun onStart() {
        super.onStart()
        AppScreen.set(true)
    }

    override fun onStop() {
        AppScreen.set(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        SystemServiceRecovery.requestRecovery(this)
    }
}
