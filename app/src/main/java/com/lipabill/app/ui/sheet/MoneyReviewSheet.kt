package com.lipabill.app.ui.sheet

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lipabill.app.engage.SpendCategory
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
 * so dragging down, tapping outside, Back, or the close button returns with everything still
 * filled in. [detail] is "name · number · account"; the first part is the headline.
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
    feeEstimate: Double? = null,
    showCategory: Boolean = false,
    suggestedCategory: SpendCategory = SpendCategory.OTHER,
    pickedCategory: SpendCategory? = null,
    onCategoryPicked: (SpendCategory) -> Unit = {}
) {
    val parts = detail.split(" · ").filter { it.isNotBlank() }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.lipabill.app.metrics.AppMetrics.screen("money_review")
    }
    BottomUpSheet(onDismiss = onBack) { close ->
        SheetTitleBar(title = "Check your payment", onClose = { close(onBack) })
        Spacer(Modifier.height(Space.section))

        SheetGroup(label = if (actionVerb == "Send") "Sending to" else "Paying to") {
            Text(
                parts.firstOrNull() ?: "Recipient",
                style = HomeType.rowTitle,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .recordingPrivacyCover()
            )
            parts.drop(1).forEach { line ->
                Text(
                    line,
                    style = HomeType.caption,
                    color = Mute,
                    modifier = Modifier
                        .padding(bottom = 2.dp)
                        .recordingPrivacyCover()
                )
            }
        }
        Spacer(Modifier.height(Space.gap))

        SheetGroup(label = "Payment") {
            MoneyDetailRow("Amount", amountLabel, strong = feeEstimate == null)
            if (from != null) {
                MoneyDetailRow("From", from.badge) {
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
        }
        if (showCategory) {
            Spacer(Modifier.height(Space.gap))
            SheetGroup(label = "Category") {
                SpendCategoryChips(
                    selected = pickedCategory,
                    suggested = suggestedCategory,
                    onSelect = onCategoryPicked
                )
                Text(
                    "Optional. Saved for this payee next time.",
                    style = HomeType.caption,
                    color = Mute,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(Space.section))

        AccentWideButton(
            onClick = { close(onConfirm) },
            height = 52.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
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
