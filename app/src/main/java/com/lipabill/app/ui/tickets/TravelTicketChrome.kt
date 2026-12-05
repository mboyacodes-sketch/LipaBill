package com.lipabill.app.ui.tickets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.theme.CardWhite

/** Side notches painted in [notchColor], with a dashed cut line between them. */
@Composable
fun NotchTicketPerforation(
    notchColor: Color,
    dashColor: Color,
    bandHeight: Dp = 20.dp,
    dashInset: Dp = 14.dp
) {
    val radius = bandHeight / 2
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(bandHeight)
            .background(CardWhite)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = -radius)
                .size(bandHeight)
                .clip(CircleShape)
                .background(notchColor)
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = radius)
                .size(bandHeight)
                .clip(CircleShape)
                .background(notchColor)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.Center)
                .padding(horizontal = dashInset)
        ) {
            drawLine(
                color = dashColor,
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            )
        }
    }
}
