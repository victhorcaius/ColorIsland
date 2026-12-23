/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.FontMix
import com.victhorcaius.colorisland.model.FontSlot
import com.victhorcaius.colorisland.util.CustomFonts
import java.util.concurrent.ConcurrentHashMap

internal data class IslandFontOption(val id: String, val label: String, val note: String, val family: FontFamily)

// Fonts of the phone only: the ones that used to come with the app had no Vietnamese letters
internal val IslandFontOptions: List<IslandFontOption> = listOf(
    IslandFontOption(ColorIslandSettings.FONT_SYSTEM, "System", "Your phone's own font", FontFamily.Default),
    IslandFontOption(ColorIslandSettings.FONT_SERIF, "Serif", "The phone's serif font", FontFamily.Serif),
    IslandFontOption(ColorIslandSettings.FONT_LORA, "Lora", "A warm, readable serif", FontFamily.Serif),
    IslandFontOption(ColorIslandSettings.FONT_INTER_DISPLAY, "Inter Display", "A clean, modern sans",
        FontFamily.Default),
    IslandFontOption(ColorIslandSettings.FONT_POPPINS, "Poppins", "Round, geometric sans", FontFamily.Default),
    IslandFontOption(ColorIslandSettings.FONT_MONOSPACE, "Monospace", "Fixed width, like code", FontFamily.Monospace)
)

internal fun islandFontFamily(id: String): FontFamily =
    (IslandFontOptions.firstOrNull { it.id == id }
        ?: IslandFontOptions.first { it.id == ColorIslandSettings.Default.islandFont }).family

private class CachedCustomFamily(val lastModified: Long, val length: Long, val family: FontFamily)

private val customFamilies = ConcurrentHashMap<String, CachedCustomFamily>()

internal fun islandFontFamily(context: Context, id: String): FontFamily {
    if (!CustomFonts.isCustomId(id)) return islandFontFamily(id)
    val file = CustomFonts.fileFor(context, id) ?: return FontFamily.Default
    val cached = customFamilies[id]
    if (cached != null && cached.lastModified == file.lastModified()
        && cached.length == file.length()) return cached.family
    val typeface = CustomFonts.typeface(context, id) ?: return FontFamily.Default
    val family = FontFamily(androidx.compose.ui.text.font.Typeface(typeface))
    customFamilies[id] = CachedCustomFamily(file.lastModified(), file.length(), family)
    return family
}

/**
 * Android Typeface behind a font id, for drawing text into a bitmap (the LED dot style turns any font into dots, see
 * LedRaster)
 */
internal fun islandTypeface(context: Context, id: String): Typeface {
    if (CustomFonts.isCustomId(id)) return CustomFonts.typeface(context, id) ?: Typeface.DEFAULT_BOLD
    return when (id) {
        ColorIslandSettings.FONT_SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        ColorIslandSettings.FONT_MONOSPACE -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        else -> Typeface.DEFAULT_BOLD
    }
}

internal fun forgetCustomFontFamily(id: String) {
    customFamilies.remove(id)
}

private fun slotFont(context: Context, id: String, slot: FontSlot, weight: Int): Font {
    val label = FontWeight(weight)
    if (CustomFonts.isCustomId(id)) {
        val file = CustomFonts.fileFor(context, id)
        if (file != null && CustomFonts.typeface(context, id) != null) return Font(file, label)
    }
    val name = if (id == ColorIslandSettings.FONT_SERIF) "serif" else if (id == ColorIslandSettings.FONT_MONOSPACE) "monospace" else "sans-serif"
    return Font(DeviceFontFamilyName(name), label)
}

/**
 * Island's font family when fonts are mixed: normal and lighter text uses the Light slot's font, medium and semi-bold
 * the Regular slot's, bold and heavier the Medium slot's
 */
internal fun mixedFontFamily(context: Context, islandFont: String, light: String, regular: String,
        medium: String): FontFamily {
    val fonts = FontSlot.entries.flatMap { slot ->
        val id = FontMix.effectiveId(FontMix.idOf(slot, light, regular, medium), islandFont)
        slot.weights.map { weight -> slotFont(context, id, slot, weight) }
    }
    return FontFamily(fonts)
}

internal fun islandTextFamily(context: Context, settings: ColorIslandSettings): FontFamily =
    if (FontMix.isActive(settings.fontMixEnabled, settings.fontMixLight, settings.fontMixRegular,
        settings.fontMixMedium)) {
        mixedFontFamily(context, settings.islandFont, settings.fontMixLight, settings.fontMixRegular,
            settings.fontMixMedium)
    } else {
        islandFontFamily(context, settings.islandFont)
    }
