package com.lipabill.app.ui.sheet

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

/** How strongly the app behind a sheet is blurred. */
private const val BlurBehindDp = 24f
internal const val BlurFadeMillis = 280
/** Window updates per fade (about 6 instead of one per frame). */
private const val BlurSteps = 6

/**
 * Blurs whatever sits behind [window] (the app under a sheet or popup).
 * Needs Android 12+. When the phone has blur turned off (battery saver, or
 * "reduce transparency"), nothing changes and the usual dimming still shows.
 */
internal class BlurBehind(private val window: Window) {
    private val maxPx = (BlurBehindDp * window.context.resources.displayMetrics.density).roundToInt()
    private var currentPx = -1

    /**
     * 0 = sharp, 1 = fully blurred. Moves in [BlurSteps] steps: each change re-lays out the
     * window, so updating every frame would compete with the sheet's own slide.
     */
    fun set(fraction: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val step = (fraction.coerceIn(0f, 1f) * BlurSteps).roundToInt()
        val px = maxPx * step / BlurSteps
        if (px == currentPx) return
        currentPx = px
        if (px > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
        window.attributes = window.attributes.also { it.blurBehindRadius = px }
    }
}

/**
 * Call inside a dialog or sheet's content. Fades the blur in when [visible]
 * and out as the sheet slides away.
 */
@Composable
internal fun BlurAppBehind(visible: Boolean = true) {
    val view = LocalView.current
    val window = remember(view) { view.dialogWindow() } ?: return
    val blur = remember(window) { BlurBehind(window) }
    val fraction = remember(window) { Animatable(0f) }
    LaunchedEffect(window, visible) {
        fraction.animateTo(if (visible) 1f else 0f, tween(BlurFadeMillis)) {
            blur.set(value)
        }
    }
}

private fun View.dialogWindow(): Window? {
    var node: Any? = this
    while (node is View) {
        if (node is DialogWindowProvider) return node.window
        node = node.parent
    }
    return null
}
