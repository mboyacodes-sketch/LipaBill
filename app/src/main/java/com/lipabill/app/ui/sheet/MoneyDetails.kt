package com.lipabill.app.ui.sheet

import android.content.Context
import com.lipabill.app.ui.util.copyPlainText
import androidx.compose.foundation.layout.size
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute

/** Label left, value right. Shared by the payment check and result sheets. */
@Composable
fun MoneyDetailRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    valueColor: Color = Ink,
    valueStyle: TextStyle = HomeType.body,
    /** Covered while the screen is recorded. */
    private: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            style = HomeType.body,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            color = if (strong) Ink else Mute
        )
        Text(
            value,
            style = valueStyle,
            fontWeight = if (strong) FontWeight.Bold else (valueStyle.fontWeight ?: FontWeight.Medium).takeIf { it > FontWeight.Medium } ?: FontWeight.Medium,
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .recordingPrivacyCover(private)
        )
        trailing?.invoke(this)
    }
}

@Composable
fun MoneyDashedDivider(modifier: Modifier = Modifier) {
    val color = Hairline
    Canvas(
        modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
        )
    }
}

/** Large, spaced-out characters so a code can be read aloud or typed without squinting. */
@Composable
@ReadOnlyComposable
fun receiptCodeStyle(): TextStyle =
    HomeType.greeting.copy(letterSpacing = 1.2.sp)

fun copyTransactionId(context: Context, code: String) {
    val ok = context.copyPlainText("LipaBill", code)
    Toast.makeText(
        context,
        if (ok) "Transaction ID copied" else "Couldn’t copy right now",
        Toast.LENGTH_SHORT
    ).show()
}
