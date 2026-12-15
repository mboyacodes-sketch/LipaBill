package com.lipabill.app.ui.sheet

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

/**
 * How many sheets are asking for the home to blur. The blur is the platform
 * [RenderEffect] on this window — the same idea as the iPhone material.
 * Cross-window blur cannot run here: the activity is capture-protected, so a
 * dialog is not allowed to blur the window behind it.
 */
@Stable
class BackdropBlurController {
    /** Each open sheet, keyed by itself, with a check that it is really still on screen. */
    private val holders = linkedMapOf<Any, () -> Boolean>()

    var requests by mutableIntStateOf(0)
        private set

    /** Same holder twice counts once, so an extra acquire can never leave the blur stuck. */
    fun acquire(holder: Any, isShowing: () -> Boolean = { true }) {
        holders[holder] = isShowing
        sync()
    }

    fun release(holder: Any) {
        holders.remove(holder)
        sync()
    }

    /**
     * Safety net: drops any holder whose window is gone without telling us (a dialog
     * killed with the process, a callback that never ran). Called when the app resumes.
     */
    fun prune() {
        holders.entries.removeAll { (_, showing) -> !runCatching(showing).getOrDefault(false) }
        sync()
    }

    private fun sync() {
        requests = holders.size
        com.lipabill.app.metrics.AppLog.d(LOG_TAG, "blur requests=$requests")
    }

    private companion object {
        /** Debug builds only (AppLog): a leaked request leaves the home blurred. */
        const val LOG_TAG = "LipaBlur"
    }
}

private val LocalBackdropBlur = staticCompositionLocalOf<BackdropBlurController?> { null }

private val BlurRadius = 16.dp
/** Light wash over the blur, the way a system material tints the glass. */
private val WashLight = Color(0x33F4F1EA)
private val WashDark = Color(0x331C1B19)

/**
 * Blurs [content] while a sheet holds [controller]. The effect is created once
 * and left alone — the radius is not animated.
 */
@Composable
fun ProvideSystemBackdrop(
    controller: BackdropBlurController,
    dark: Boolean,
    content: @Composable () -> Unit
) {
    val blurring = controller.requests > 0
    CompositionLocalProvider(LocalBackdropBlur provides controller) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().systemContentBlur(blurring)) {
                content()
            }
            if (blurring && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
            } else if (blurring) {
                Box(Modifier.fillMaxSize().background(if (dark) WashDark else WashLight))
            }
        }
    }
}

@Composable
private fun Modifier.systemContentBlur(enabled: Boolean): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val radius = with(LocalDensity.current) { BlurRadius.toPx() }
    val effect = remember(radius) { platformBlur(radius) }
    if (!enabled) return this
    return this.graphicsLayer { renderEffect = effect }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun platformBlur(radiusPx: Float) =
    RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()

/**
 * Call inside a dialog or sheet. Asks the activity to blur, and drops the
 * dialog dim so that blur is what you see.
 */
@Composable
internal fun BlurAppBehind() {
    val controller = LocalBackdropBlur.current
    val holder = remember { Any() }
    DisposableEffect(controller, holder) {
        controller?.acquire(holder)
        onDispose { controller?.release(holder) }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        fun clearDim() {
            val window = view.dialogWindow() ?: return
            window.setDimAmount(0f)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        clearDim()
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = clearDim()
            override fun onViewDetachedFromWindow(v: View) = Unit
        }
        view.addOnAttachStateChangeListener(listener)
        onDispose { view.removeOnAttachStateChangeListener(listener) }
    }
}

private fun View.dialogWindow(): android.view.Window? {
    var node: Any? = this
    while (node is View) {
        if (node is DialogWindowProvider) return node.window
        node = node.parent
    }
    return null
}
