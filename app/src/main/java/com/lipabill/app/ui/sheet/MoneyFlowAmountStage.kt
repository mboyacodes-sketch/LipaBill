package com.lipabill.app.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.ui.util.formatMoneyInputDisplay

/** Amber note for Fuliza cover; dark text keeps it readable in both themes. */
private val FulizaNoteFill = Color(0xFFFDF0DC)
private val FulizaNoteInk = Color(0xFF5C3205)

@Composable
fun MoneyFlowSheetHeader(title: String) {
    Text(
        title,
        style = HomeType.section,
        fontWeight = FontWeight.Bold,
        color = Ink,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Shared cost / remaining line used by Send amount breakdown. */
@Composable
fun MoneyBreakdownLine(
    label: String,
    value: String,
    strong: Boolean = false,
    valueColor: Color = Ink,
    /** Balance-derived values stay covered while screen recording; costs and totals show. */
    private: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = HomeType.caption, color = Mute, modifier = Modifier.weight(1f))
        Text(
            value,
            style = HomeType.caption,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor,
            modifier = Modifier.recordingPrivacyCover(private)
        )
    }
}

/**
 * Amber Fuliza cover note. Pass [shortfall] for the “about KSh …” line;
 * omit it for the short caption used on the classic amount pad.
 */
@Composable
fun FulizaShortfallNote(
    shortfall: Double? = null,
    modifier: Modifier = Modifier
) {
    if (shortfall != null && shortfall <= 0.0) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FulizaNoteFill)
            .padding(Space.card),
        horizontalArrangement = Arrangement.spacedBy(Space.block)
    ) {
        Icon(
            Icons.Outlined.Bolt,
            contentDescription = null,
            tint = FulizaNoteInk,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = if (shortfall != null) {
                "Fuliza covers the rest of this payment: about ${formatKsh(shortfall)} " +
                    "plus a 1% access fee."
            } else {
                "Fuliza covers the rest of this payment"
            },
            style = HomeType.caption,
            color = FulizaNoteInk,
            modifier = Modifier.recordingPrivacyCover(shortfall != null)
        )
    }
}

/**
 * Shared Send/Pay amount hero: centered amount, cost/remaining breakdown, Fuliza note.
 * Pass [feeEstimate] null when the rail shows cost later in USSD (Pay).
 */
@Composable
fun MoneyAmountHeroEntry(
    amountInput: String,
    amount: Double?,
    balance: Double?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    feeEstimate: Double? = null,
    feePendingLabel: String = "Shown by M-PESA"
) {
    val amountOrZero = amount ?: 0.0
    val fee = feeEstimate ?: 0.0
    val total = amountOrZero + fee
    val shortfall = if (amount != null && balance != null && total > balance) total - balance else null
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.section)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onFocus)
                .padding(vertical = Space.block),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.gap)
        ) {
            Text(
                "Enter amount",
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "KSh",
                    style = HomeType.section,
                    color = Mute,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatMoneyInputDisplay(amountInput).ifEmpty { "0" },
                    style = SheetHeroAmountStyle,
                    fontWeight = FontWeight.Bold,
                    color = if (amountInput.isEmpty()) Mute else Ink,
                    maxLines = 1
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Canvas)
                .padding(Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.block)
        ) {
            MoneyBreakdownLine(
                label = "Transaction cost",
                value = feeEstimate?.let { "about ${formatKsh(it)}" } ?: feePendingLabel
            )
            MoneyBreakdownLine(label = "Total", value = formatKsh(total))
            if (balance != null) {
                val remaining = balance - total
                MoneyBreakdownLine(
                    label = "Remaining balance",
                    value = formatKsh(remaining.coerceAtLeast(0.0)),
                    strong = true,
                    valueColor = if (remaining < 0) Expense else Ink,
                    private = true
                )
            }
        }

        if (shortfall != null && shortfall > 0.0) {
            FulizaShortfallNote(shortfall = shortfall)
        }
    }
}
