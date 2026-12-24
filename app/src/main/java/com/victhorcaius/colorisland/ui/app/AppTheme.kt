/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.victhorcaius.colorisland.island.LocalEffects

/** Colours of the app's own screens. Everything sits on glass, so there are inks and tints but no solid surfaces. */
@Immutable
internal data class AppColors(
    val dark: Boolean,
    val base: Color,
    val lagoon: Color,
    val sky: Color,
    val coral: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val pane: Color,
    val paneSunk: Color,
    val accent: Color,
    val onAccent: Color,
    val good: Color,
    val warn: Color,
    val bad: Color
)

private val Light = AppColors(
    dark = false,
    base = Color(0xFFEDF3F6),
    lagoon = Color(0xFF7FE3D0),
    sky = Color(0xFF9CC4FF),
    coral = Color(0xFFFFC0A3),
    ink = Color(0xFF0C1622),
    inkSoft = Color(0xFF0C1622).copy(alpha = 0.66f),
    inkFaint = Color(0xFF0C1622).copy(alpha = 0.14f),
    pane = Color.White.copy(alpha = 0.56f),
    paneSunk = Color(0xFF0C1622).copy(alpha = 0.055f),
    accent = Color(0xFF0B74E5),
    onAccent = Color.White,
    good = Color(0xFF0C8A5B),
    warn = Color(0xFFB25A00),
    bad = Color(0xFFC93636)
)

private val Dark = AppColors(
    dark = true,
    base = Color(0xFF070C13),
    lagoon = Color(0xFF0E8F83),
    sky = Color(0xFF1F55C9),
    coral = Color(0xFFB5523A),
    ink = Color(0xFFF1F6FA),
    inkSoft = Color(0xFFF1F6FA).copy(alpha = 0.68f),
    inkFaint = Color(0xFFF1F6FA).copy(alpha = 0.16f),
    pane = Color.White.copy(alpha = 0.085f),
    paneSunk = Color.White.copy(alpha = 0.07f),
    accent = Color(0xFF5CABFF),
    onAccent = Color(0xFF04101E),
    good = Color(0xFF45D69B),
    warn = Color(0xFFFFB45C),
    bad = Color(0xFFFF7B7B)
)

internal val LocalAppColors = staticCompositionLocalOf { Light }

internal object AppType {
    val title = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    val section = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
    val row = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val note = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val chip = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val tiny = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
internal fun AppTheme(themeMode: String, effects: Boolean = true, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val colors = if (!dark) Light else if (effects) Dark else Dark.copy(base = Color.Black)
    val context = LocalContext.current
    val view = LocalView.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val scheme = if (dark) darkColorScheme(primary = colors.accent, onPrimary = colors.onAccent, onSurface = colors.ink)
    else lightColorScheme(primary = colors.accent, onPrimary = colors.onAccent, onSurface = colors.ink)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalAppColors provides colors, LocalEffects provides effects, content = content)
    }
}
