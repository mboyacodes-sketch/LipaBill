package com.lipabill.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.ui.engage.motionEnabled
import com.lipabill.app.ui.theme.LipaPalette
import com.lipabill.app.ui.theme.LocalLipaColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * "The Sash": the region's flag as a silk ribbon across the balance card's top-right corner.
 * Same geometry as iOS `FlagSash.swift` — change both together.
 *
 * - Stripes keep each flag's real order and proportions. Only Rwanda's sun is drawn (it sits
 *   in the fly corner on the real flag); other national emblems are left out on purpose.
 * - Thin gaps between stripes show the card, so black reads on the dark card and white
 *   stripes read as gaps on the light one.
 * - A radial fade keeps the ribbon inside ~150dp of the corner: never behind the balance.
 * - Unfurls once when shown; ripples once when the balance is revealed. Still when the
 *   system animator scale is off.
 */

@Immutable
private data class FlagStripe(val color: Color, val weight: Float)

@Immutable
private data class FlagSpec(val stripes: List<FlagStripe>, val sun: Boolean = false)

private fun AppRegion.flagSpec(): FlagSpec = when (this) {
    AppRegion.KENYA -> FlagSpec(
        listOf(
            FlagStripe(Color(0xFF141414), 6f),
            FlagStripe(Color.White, 1f),
            FlagStripe(Color(0xFFBB0000), 6f),
            FlagStripe(Color.White, 1f),
            FlagStripe(Color(0xFF006600), 6f)
        )
    )
    AppRegion.TANZANIA -> FlagSpec(
        listOf(
            FlagStripe(Color(0xFF1EB53A), 5f),
            FlagStripe(Color(0xFFFCD116), 1f),
            FlagStripe(Color(0xFF141414), 3f),
            FlagStripe(Color(0xFFFCD116), 1f),
            FlagStripe(Color(0xFF00A3DD), 5f)
        )
    )
    AppRegion.UGANDA -> FlagSpec(
        listOf(
            FlagStripe(Color(0xFF141414), 1f),
            FlagStripe(Color(0xFFFCDC04), 1f),
            FlagStripe(Color(0xFFD90000), 1f),
            FlagStripe(Color(0xFF141414), 1f),
            FlagStripe(Color(0xFFFCDC04), 1f),
            FlagStripe(Color(0xFFD90000), 1f)
        )
    )
    AppRegion.RWANDA -> FlagSpec(
        listOf(
            FlagStripe(RwandaBlue, 2f),
            FlagStripe(Color(0xFFFAD201), 1f),
            FlagStripe(Color(0xFF20603D), 1f)
        ),
        sun = true
    )
    AppRegion.ETHIOPIA -> FlagSpec(
        listOf(
            FlagStripe(Color(0xFF078930), 1f),
            FlagStripe(Color(0xFFFCDD09), 1f),
            FlagStripe(Color(0xFFDA121A), 1f)
        )
    )
}

private val RwandaBlue = Color(0xFF00A1DE)
private val RwandaSun = Color(0xFFE5BE01)

private const val SASH_ANGLE = 145f
private const val TWO_PI = (2 * PI).toFloat()

/**
 * Draw behind the balance card's content with `Modifier.matchParentSize()`.
 * Bump [rippleKey] to make the flag wave once (e.g. when the balance is revealed).
 */
@Composable
internal fun FlagSash(region: AppRegion, rippleKey: Int, modifier: Modifier = Modifier) {
    val motion = motionEnabled()
    val spec = remember(region) { region.flagSpec() }
    val progress = remember(region) { Animatable(if (motion) 0f else 1f) }
    val phase = remember { Animatable(0f) }
    LaunchedEffect(region, motion) {
        if (motion) progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        else progress.snapTo(1f)
    }
    LaunchedEffect(rippleKey) {
        // A whole extra wave each time: sin is periodic, so it ends where it started.
        if (rippleKey > 0 && motion) {
            phase.animateTo(phase.value + TWO_PI, tween(1200, easing = FastOutSlowInEasing))
        }
    }
    val dark = LocalLipaColors.current.ink == LipaPalette.Dark.ink
    Canvas(
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = if (dark) 0.32f else 0.4f
            }
            .clearAndSetSemantics {}
    ) {
        drawSash(spec, progress.value, phase.value)
        // Fade to nothing away from the corner so the balance always sits on clean card.
        drawRect(
            brush = Brush.radialGradient(
                0f to Color.Black,
                0.15f to Color.Black,
                1f to Color.Transparent,
                center = Offset(size.width, 0f),
                radius = 150.dp.toPx()
            ),
            blendMode = BlendMode.DstIn
        )
    }
}

private fun DrawScope.drawSash(spec: FlagSpec, progress: Float, phase: Float) {
    val thickness = 80.dp.toPx()
    val length = 230.dp.toPx()
    val end = length * progress
    if (end <= 0f) return
    val amp = 7.dp.toPx()
    val lambda = 120.dp.toPx()
    val gap = 0.6.dp.toPx()
    val step = 6.dp.toPx()
    val total = spec.stripes.fold(0f) { sum, s -> sum + s.weight }

    // Flutter grows toward the free end; the hoist (in the corner) stays straight.
    fun wave(x: Float): Float = amp * (x / length) * sin(TWO_PI * x / lambda - phase)

    translate(left = size.width + 8.dp.toPx(), top = -8.dp.toPx()) {
        rotate(degrees = SASH_ANGLE, pivot = Offset.Zero) {
            // Local +y points up-left after the rotation, so the flag's top stripe is drawn
            // last (highest y): the flag reads the right way up, never upside down.
            var top = -thickness / 2f
            var firstCenter = 0f
            spec.stripes.asReversed().forEachIndexed { index, stripe ->
                val h = thickness * stripe.weight / total
                if (index == spec.stripes.lastIndex) firstCenter = top + h / 2f
                val y0 = top + gap
                val y1 = top + h - gap
                val path = Path().apply {
                    moveTo(0f, y0 + wave(0f))
                    var x = 0f
                    while (x < end) {
                        x = min(x + step, end)
                        lineTo(x, y0 + wave(x))
                    }
                    while (x > 0f) {
                        lineTo(x, y1 + wave(x))
                        x = max(x - step, 0f)
                    }
                    lineTo(0f, y1 + wave(0f))
                    close()
                }
                drawPath(path, stripe.color)
                top += h
            }
            if (spec.sun && end > 44.dp.toPx()) {
                val sx = 44.dp.toPx()
                drawSun(Offset(sx, firstCenter + wave(sx)))
            }
        }
    }
}

/** Rwanda's sun: 24 rays, a blue ring, a gold disc. */
private fun DrawScope.drawSun(center: Offset) {
    val inner = 9.5.dp.toPx()
    val outer = 14.dp.toPx()
    for (i in 0 until 24) {
        val a = TWO_PI * i / 24f
        drawLine(
            color = RwandaSun,
            start = Offset(center.x + cos(a) * inner, center.y + sin(a) * inner),
            end = Offset(center.x + cos(a) * outer, center.y + sin(a) * outer),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(RwandaBlue, radius = inner, center = center)
    drawCircle(RwandaSun, radius = 7.5.dp.toPx(), center = center)
}
