/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.island

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.LyricLine
import com.victhorcaius.colorisland.util.Textures
import kotlin.math.roundToInt

/**
 * Everything the island can show, drawn once right after a start, where nobody sees it. What is drawn for the first time
 * makes the graphics chip put together its programs, the letters and the layers for it, and that takes several frames;
 * without this it would happen in the middle of the first movement of each kind.
 *
 * The window has to be as high as for an open card meanwhile, for what is outside of it is not drawn at all.
 */
@Composable
internal fun Rehearsal(frame: IslandFrame, look: IslandLook, world: IslandWorld, actions: CardActions, onDone: () -> Unit) {
    val quiet = remember(look) { IslandLook(lyrics = false, strip = look.strip, stripTwo = look.stripTwo, effects = look.effects) }
    val cards = remember { rehearsed() }
    val blob = remember(frame) { Blob(frame) }
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (step < cards.size * FRAMES) {
            val now = withFrameNanos { it }
            // A slow phone gets through in the same time with fewer frames, but at least one of each kind
            val far = step + ((now - last) / FRAME_NS).toInt().coerceAtLeast(1)
            last = now
            step = far.coerceAtMost((step / HALF + 1) * HALF)
        }
        onDone()
    }
    val card = cards[(step / FRAMES).coerceAtMost(cards.lastIndex)]
    // First as while it moves, out of a blur, and then as at rest
    val moves = step % FRAMES < HALF
    CompositionLocalProvider(
        LocalDensity provides Density(frame.density, LocalDensity.current.fontScale.coerceIn(0.9f, 1.1f)),
        LocalAwake provides true, LocalSpin provides look.spin, LocalEffects provides look.effects
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = UNSEEN }) {
            key(card.key) {
                Box(
                    Modifier.placedAt(frame.cardLeft, frame.cardTop).drawBehind {
                        val e = Extent(0f, 0f, size.width, size.height, frame.cardRadius)
                        if (look.effects) glassBody(e, if (moves) 0.5f else 1f, null, Ink.Blue, Light(Offset(size.width / 2f, size.height / 2f), 1f))
                        else blackBody(e, 1f)
                    }
                ) {
                    CardFace(card, rememberStage(frame, quiet, world, actions), Modifier.graphicsLayer {
                        compositingStrategy = if (moves) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        val r = (HALF - step % FRAMES) * 0.8f * density
                        renderEffect = if (moves && look.effects) BlurEffect(r, r, TileMode.Decal) else null
                    })
                }
                CapsuleFace(card, frame, false, Modifier.centredAt(frame.centreX, frame.capsuleY))
            }
            if (look.strip) LyricStrip(cards.first(), true, look.stripTwo, blob, frame, 0.4f) { Words }
            if (look.effects) LensGlow(true, Eye(frame.centreX, frame.centreY, frame.hole.size), frame.density)
        }
    }
}

/** At 120 frames a second all of it takes about a second. */
private const val FRAMES = 24
private const val HALF = FRAMES / 2
private const val FRAME_NS = 8_300_000L

/** Every letter there is in the languages of the app, so that they are ready in this size, too. */
private const val LETTERS = "AĂÂBCDĐEÊGHIKLMNOÔƠPQRSTUƯVXY aăâbcdđeêghiklmnoôơpqrstuưvxy 0123456789 áàảãạấầẩẫậắằẳẵặéèẻẽẹếềểễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ"

private val Words = (0L..3L).map { LyricLine(it * 500L, LETTERS.substring(it.toInt() * 14, it.toInt() * 14 + 14)) }

private fun rehearsed(): List<IslandNotification> {
    val picture = Bitmap.createBitmap(Textures.LARGE, Textures.LARGE, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4477AA.toInt()) }
    val now = System.currentTimeMillis()
    fun card(mode: IslandMode) = IslandNotification(
        key = "rehearsal $mode", packageName = "", appName = "Aa", title = LETTERS.take(24), text = LETTERS, timeMillis = now, mode = mode, icon = picture,
        largeIcon = picture
    )
    return listOf(
        card(IslandMode.Music).copy(mediaPositionMs = 0L, mediaDurationMs = 60_000L, mediaIsPlaying = true),
        card(IslandMode.Notification),
        card(IslandMode.Timer).copy(timerRemainingSeconds = 300L, timerTotalMs = 600_000L),
        card(IslandMode.IncomingCall).copy(callStatusText = "Aa"),
        card(IslandMode.DownloadUpload).copy(progress = 40, progressMax = 100),
        card(IslandMode.Shelf).copy(progress = 1, progressMax = 5)
    ).onEach(Textures::ahead)
}
