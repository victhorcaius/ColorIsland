/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland

import android.app.Application
import android.content.res.Configuration
import android.os.Build
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.service.OverlayCare
import com.victhorcaius.colorisland.shelf.Shelf
import com.victhorcaius.colorisland.util.AppLanguage
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.BarLink
import com.victhorcaius.colorisland.util.DoNotDisturbState
import com.victhorcaius.colorisland.util.LastCrash
import com.victhorcaius.colorisland.util.LyricOffsets
import com.victhorcaius.colorisland.util.StockIsland
import com.victhorcaius.colorisland.util.isOverlayAccessibilityServiceEnabled
import com.victhorcaius.colorisland.util.quietly
import dagger.hilt.android.HiltAndroidApp
import java.lang.reflect.Method
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import org.lsposed.hiddenapibypass.HiddenApiBypass

@HiltAndroidApp
class ColorIslandApp : Application() {
    @Inject lateinit var settingsRepository: ColorIslandSettingsRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // A process the system restarted keeps recording from its first line, before settings load
        AppLogRecorder.restore(this)
        AppLanguage.start(this)
        DoNotDisturbState.init(this)
        LyricOffsets.start(this)
        installCrashLogger()
        bypassHiddenApis()
        Shelf.start(this)
        ShellLink.start(this)
        BarLink.start(this, settingsRepository, appScope)
        StockIsland.start(this, settingsRepository, appScope)
        OverlayCare.start(this) {
            val settings = settingsRepository.settings.first()
            // Whoever switched the service off in Android itself is only overruled when the app is to be kept running
            settings.enabled && (settings.keepAlive || isOverlayAccessibilityServiceEnabled())
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.start(this)
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            quietly { LastCrash.keep(this, thread, error) }
            quietly { AppLogRecorder.recordCrash(thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun bypassHiddenApis() {
        // Hidden API restrictions only exist on API 28+, and HiddenApiBypass requires API 28
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

        // Maintained library first; the hand-written reflection below stays as a fallback
        val exempted = quietly(false) {
            HiddenApiBypass.addHiddenApiExemptions("L")
        }
        if (exempted) return
        try {
            val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
            val getDeclaredMethod = Class::class.java.getDeclaredMethod(
                "getDeclaredMethod",
                String::class.java,
                arrayOf<Class<*>>().javaClass
            )

            val vmRuntimeClass = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
            val getRuntime = getDeclaredMethod.invoke(vmRuntimeClass, "getRuntime", null) as Method
            val setHiddenApiExemptions = getDeclaredMethod.invoke(
                vmRuntimeClass,
                "setHiddenApiExemptions",
                arrayOf(arrayOf<String>().javaClass)
            ) as Method

            val vmRuntime = getRuntime.invoke(null)
            setHiddenApiExemptions.invoke(vmRuntime, arrayOf("L") as Any)
        } catch (e: Exception) {
            AppLogRecorder.e("ColorIslandApp", "hidden API bypass failed", e)
        }
    }
}
