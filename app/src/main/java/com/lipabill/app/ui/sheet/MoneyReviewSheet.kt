package com.lipabill.app.ui.sheet

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.AccentWideButton
import com.lipabill.app.ui.components.WalletMark
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatKesMoney
import com.lipabill.app.ussd.PaymentWallet

/**
 * Payment check in the same floating card as a Home receipt. The amount page stays behind it,
 * so dragging down, tapping outside, or Back returns with everything still filled in.
 * [detail] is "name · number · account"; the first part is the headline.
 */
@Composable
fun MoneyReviewSheet(
    amountLabel: String,
    detail: String,
    actionVerb: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    from: PaymentWallet? = null,
    amount: Double? = null,
    feeEstimate: Double? = null
) {
    val parts = detail.split(" · ").filter { it.isNotBlank() }
    BottomUpSheet(onDismiss = onBack) { close ->
        Text("Check the details", style = HomeType.caption, color = Mute)
        Spacer(Modifier.height(Space.tight))
        Text(
            amountLabel,
            style = SheetHeroAmountStyle,
            fontWeight = FontWeight.Bold,
            color = Ink,
            maxLines = 1
        )
        Spacer(Modifier.height(Space.tight))
        Text(
            parts.firstOrNull() ?: "Recipient",
            style = HomeType.section,
            color = Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.recordingPrivacyCover()
        )
        parts.drop(1).forEach { line ->
            Spacer(Modifier.height(Space.tight))
            Text(
                line,
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.recordingPrivacyCover()
            )
        }
        Spacer(Modifier.height(Space.section))
        MoneyDashedDivider()
        Spacer(Modifier.height(Space.gap))
        if (from != null) {
            MoneyDetailRow("Paying from", from.badge) {
                WalletMark(from.ledgerSource, size = 20.dp)
            }
        }
        MoneyDetailRow(
            "Fee",
            feeEstimate?.let { "about ${formatKesMoney(it)}" } ?: "Shown after you pay"
        )
        if (amount != null && feeEstimate != null) {
            MoneyDetailRow("Total", "about ${formatKesMoney(amount + feeEstimate)}", strong = true)
        }
        Spacer(Modifier.height(Space.section))
        AccentWideButton(onClick = { close(onConfirm) }, height = 52.dp) {
            Text("$actionVerb $amountLabel", style = HomeType.rowTitle, maxLines = 1)
        }
        Spacer(Modifier.height(Space.gap))
        Text(
            "Next, you’ll enter your PIN on LipaBill’s secure keypad.",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center
        )
    }
}
