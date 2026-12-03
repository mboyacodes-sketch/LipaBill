package com.lipabill.app.ui.pay

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lipabill.app.ui.sheet.MoneyAmountHeroEntry

/**
 * Pay amount stage — same hero + breakdown chrome as Send.
 */
@Composable
internal fun PayAmountEntry(
    amountInput: String,
    amount: Double?,
    balance: Double?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    MoneyAmountHeroEntry(
        amountInput = amountInput,
        amount = amount,
        balance = balance,
        onFocus = onFocus,
        modifier = modifier,
        feeEstimate = null,
        feePendingLabel = "Shown after you confirm"
    )
}
