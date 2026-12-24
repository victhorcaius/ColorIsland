/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.ui.app

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.victhorcaius.colorisland.island.LocalEffects
import com.victhorcaius.colorisland.util.quietly

// Liquid glass: soft light behind everything, panes that let it through, and lenses that bend what lies under them

/** The light behind the panes: lagoon, sky and coral. */
@Composable
internal fun GlassLight(modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    if (!LocalEffects.current) return Box(modifier.fillMaxSize().background(c.base))
    Box(modifier.fillMaxSize().background(c.base).drawWithCache {
        val w = size.width
        val h = size.height
        val strength = if (c.dark) 0.62f else 0.85f
        fun glow(color: Color, x: Float, y: Float, r: Float) = Brush.radialGradient(
            0f to color.copy(alpha = strength),
            0.55f to color.copy(alpha = strength * 0.42f),
            1f to Color.Transparent,
            center = Offset(w * x, h * y),
            radius = w * r
        )
        val glows = listOf(
            glow(c.sky, 0.98f, 0.04f, 1.05f),
            glow(c.lagoon, 0.02f, 0.30f, 0.95f),
            glow(c.coral, 0.96f, 0.62f, 0.80f),
            glow(c.sky, 0.10f, 0.98f, 0.95f)
        )
        onDrawBehind { glows.forEach { drawRect(it) } }
    })
}

/** The rim of a pane: lit from the upper left, a faint second light at the lower right. */
internal fun Modifier.glassRim(radius: Dp, colors: AppColors): Modifier = drawWithContent {
    drawContent()
    val outline = RoundedCornerShape(radius).createOutline(size, layoutDirection, this)
    val top = if (colors.dark) 0.34f else 0.95f
    drawOutline(
        outline,
        Brush.linearGradient(
            0f to Color.White.copy(alpha = top),
            0.35f to Color.White.copy(alpha = top * 0.22f),
            0.72f to Color.White.copy(alpha = top * 0.10f),
            1f to Color.White.copy(alpha = top * 0.55f),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        ),
        style = Stroke(1.1.dp.toPx())
    )
}

/** A pane for a group of settings. */
@Composable
internal fun GlassPane(
    modifier: Modifier = Modifier,
    radius: Dp = 26.dp,
    tint: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val c = LocalAppColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(tint ?: c.pane)
            .drawBehind {
                // light that falls in from above
                val reach = minOf(size.height, 90.dp.toPx())
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (c.dark) 0.06f else 0.35f), Color.Transparent),
                        endY = reach
                    ),
                    size = Size(size.width, reach)
                )
            }
            .glassRim(radius, c),
        content = content
    )
}

/** What lies under the lenses, recorded while it is drawn. */
internal class LensSource(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)

    /** Nobody looks through a lens without effects. */
    var used by mutableStateOf(true)
}

@Composable
internal fun rememberLensSource(): LensSource {
    val layer = rememberGraphicsLayer()
    val effects = LocalEffects.current
    return remember(layer) { LensSource(layer) }.also { SideEffect { it.used = effects } }
}

internal fun Modifier.lensSource(source: LensSource): Modifier = this
    .onGloballyPositioned { source.origin = it.positionInRoot() }
    .drawWithContent {
        if (!source.used) return@drawWithContent drawContent()
        source.layer.record { this@drawWithContent.drawContent() }
        drawLayer(source.layer)
    }

private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float rim;
uniform float bend;

float edge(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 xy) {
    float2 half_ = size * 0.5;
    float2 p = xy - half_;
    float inside = -edge(p, half_, radius);
    float t = clamp(1.0 - inside / rim, 0.0, 1.0);
    float2 n = float2(
        edge(p + float2(1.0, 0.0), half_, radius) - edge(p - float2(1.0, 0.0), half_, radius),
        edge(p + float2(0.0, 1.0), half_, radius) - edge(p - float2(0.0, 1.0), half_, radius));
    float len = max(length(n), 0.0001);
    float2 shift = n / len * (t * t * bend);
    half4 c = content.eval(xy - shift);
    c.r = content.eval(xy - shift * 1.10).r;
    c.b = content.eval(xy - shift * 0.90).b;
    return c;
}
"""

@RequiresApi(Build.VERSION_CODES.S)
private fun lensEffect(size: Size, radiusPx: Float, rimPx: Float, blurPx: Float): RenderEffect {
    val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return blur
    return quietly(blur) {
        val shader = RuntimeShader(LENS).apply {
            setFloatUniform("size", size.width, size.height)
            setFloatUniform("radius", radiusPx)
            setFloatUniform("rim", rimPx)
            setFloatUniform("bend", rimPx * 0.9f)
        }
        RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), blur)
    }
}

/** A pane of thick glass over moving content: blurs what is under it and bends it at the rim. */
@Composable
internal fun LensPane(
    source: LensSource,
    modifier: Modifier = Modifier,
    radius: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val c = LocalAppColors.current
    if (!LocalEffects.current) return Box(
        modifier.clip(RoundedCornerShape(radius)).background(if (c.dark) Color(0xFF14181D) else Color(0xFFFAFCFD)).glassRim(radius, c), content = content
    )
    val density = LocalDensity.current
    var place by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Size.Zero) }
    val effect = remember(size, density, radius) {
        if (size.minDimension <= 0f || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null
        else with(density) { lensEffect(size, radius.toPx(), 18.dp.toPx(), 9.dp.toPx()) }.asComposeRenderEffect()
    }
    val shape = RoundedCornerShape(radius)
    Box(modifier.onGloballyPositioned {
        place = it.positionInRoot()
        size = Size(it.size.width.toFloat(), it.size.height.toFloat())
    }) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    renderEffect = effect
                    this.shape = shape
                    clip = true
                }
                .drawBehind {
                    drawRect(c.base)
                    // Without the blur what is below would only be in the way of the text
                    if (effect != null) translate(source.origin.x - place.x, source.origin.y - place.y) { drawLayer(source.layer) }
                }
        )
        Box(
            Modifier.matchParentSize()
                .clip(shape)
                .background(if (c.dark) Color(0xFF0F1823).copy(alpha = 0.64f) else Color(0xFFF7FAFC).copy(alpha = 0.66f))
                .glassRim(radius, c)
        )
        content()
    }
}
