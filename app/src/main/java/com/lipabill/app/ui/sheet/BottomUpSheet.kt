package com.lipabill.app.ui.sheet

import androidx.compose.material3.rememberBottomSheetState
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.LipaPalette
import com.lipabill.app.ui.theme.LocalLipaColors
import com.lipabill.app.ui.theme.Space
import kotlinx.coroutines.launch

/** Space between a floating sheet and the screen edges. */
internal val FloatingSheetGap = 24.dp
/** Space between the card edge and what is inside it. */
private val FloatingSheetInset = 28.dp
internal val FloatingSheetShape = RoundedCornerShape(28.dp)

/**
 * The card is nearly the same colour as the blurred home, and the hairline is
 * too close to both to read as an edge. This stroke sits on the card in both themes.
 */
private val SheetEdgeWidth = 1.5.dp
private val SheetEdgeLight = Color(0xFFB7AFA3)
private val SheetEdgeDark = Color(0xFF8E9CAF)

/**
 * Floating sheet: rises from the bottom as a card with space around every edge, only as tall
 * as its content, and goes back down on a drag, a tap outside, or Back. [content] gets `close`, which slides the sheet away
 * first and then runs the given action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomUpSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit
) {
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val scope = rememberCoroutineScope()
    // One action per close: a double tap must never run it (e.g. a payment) twice.
    val closing = remember { AtomicBoolean(false) }
    val close: (() -> Unit) -> Unit = { then ->
        if (closing.compareAndSet(false, true)) {
            scope.launch {
                try {
                    // Throws if a drag takes over, so the action only runs once fully closed.
                    state.hide()
                    if (!state.isVisible) then()
                } finally {
                    closing.set(false)
                }
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        // The sheet itself is invisible; the card inside leaves a gap on every side.
        containerColor = Color.Transparent,
        contentColor = Ink,
        // The home is already blurred in this window. A scrim would paint over it.
        scrimColor = Color.Transparent,
        shape = RectangleShape,
        dragHandle = null
    ) {
        // Blur only while the sheet is on its way in or showing. A sheet slid away with
        // close {} can stay composed until its caller removes it; it must not keep the blur.
        if (state.targetValue != SheetValue.Hidden) {
            BlurAppBehind()
        }
        val edge = if (LocalLipaColors.current.ink == LipaPalette.Dark.ink) {
            SheetEdgeDark
        } else {
            SheetEdgeLight
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = FloatingSheetGap)
                .padding(bottom = FloatingSheetGap)
                .border(SheetEdgeWidth, edge, FloatingSheetShape)
                .clip(FloatingSheetShape)
                .background(CardWhite)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FloatingSheetInset)
                .padding(bottom = Space.section),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 14.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Hairline)
            )
            content(close)
        }
    }
}
