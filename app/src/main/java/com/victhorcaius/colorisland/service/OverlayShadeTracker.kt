/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.accessibilityservice.AccessibilityService
import android.app.LocaleManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityWindowInfo
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.ShadeDetector
import com.victhorcaius.colorisland.util.ShadeTitles
import com.victhorcaius.colorisland.util.ShadeWindow
import com.victhorcaius.colorisland.util.runCatchingLogged

/**
 * From the accessibility window list
 * The service keeps the window-to-package lookup (own cache), so it comes in as [windowPackage]
 */
internal class OverlayShadeTracker(
    private val service: AccessibilityService,
    private val onChange: (Boolean) -> Unit,
    private val windowPackage: (AccessibilityWindowInfo) -> String?,
) {
    internal var shadeOpen = false
    private var shadeTitlesLocale: String? = null
    private var shadeTitlesCache: ShadeTitles = ShadeTitles.ENGLISH

    /** Blocking. Null when the list could not be read, then nothing is known anew. */
    internal fun read(
        locked: Boolean,
        windowList: List<AccessibilityWindowInfo>
    ): Boolean? {
        val windowsNow = runCatchingLogged(TAG, "Reading windows for the shade failed") {
            windowList.mapNotNull { w ->
                if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@mapNotNull null
                val pkg = windowPackage(w)
                if (pkg != ShadeDetector.SYSTEM_UI) return@mapNotNull null
                val bounds = Rect()
                w.getBoundsInScreen(bounds)
                ShadeWindow(
                    packageName = pkg,
                    title = w.title?.toString(),
                    isSystemType = true,
                    isActive = w.isActive,
                    isFocused = w.isFocused,
                    top = bounds.top,
                    bottom = bounds.bottom
                )
            }
        } ?: return null
        return ShadeDetector.isShadeOpen(
            windows = windowsNow,
            displayHeight = service.resources.displayMetrics.heightPixels,
            keyguardLocked = locked,
            titles = shadeTitles()
        )
    }

    /** What [read] found, on the main thread. */
    internal fun take(open: Boolean) {
        if (open == shadeOpen) return
        shadeOpen = open
        AppLogRecorder.i("Shade", "open=$open")
        onChange(open)
    }

    /** The screen went dark and took the shade with it; its window event may come late. */
    internal fun forget() {
        if (!shadeOpen) return
        shadeOpen = false
        onChange(false)
    }

    private fun shadeTitles(): ShadeTitles {
        // System UI speaks the language of the phone, whatever language this app was set to
        val languages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            service.getSystemService(LocaleManager::class.java).systemLocales
        } else Resources.getSystem().configuration.locales
        val locale = languages.toLanguageTags()
        if (locale == shadeTitlesLocale) return shadeTitlesCache
        val systemUi = ShadeDetector.SYSTEM_UI
        val res = try {
            service.createPackageContext(systemUi, 0)
                .createConfigurationContext(Configuration().apply { setLocales(languages) }).resources
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        fun read(name: String): String? {
            if (res == null) return null
            val id = res.getIdentifier(name, "string", systemUi)
            if (id == 0) return null
            val text = try {
                res.getString(id)
            } catch (_: Resources.NotFoundException) {
                return null
            }
            return text.trim { it == '.' || it.isWhitespace() }.takeIf { it.isNotBlank() }
        }
        val english = ShadeTitles.ENGLISH
        val titles = ShadeTitles(
            shade = listOfNotNull(
                read("accessibility_desc_notification_shade"),
                read("accessibility_desc_quick_settings")
            ) + english.shade,
            lockScreen = listOfNotNull(read("accessibility_desc_lock_screen")) + english.lockScreen
        )
        shadeTitlesLocale = locale
        shadeTitlesCache = titles
        return titles
    }

    private companion object {
        const val TAG = "ColorIslandOverlayService"
    }
}
