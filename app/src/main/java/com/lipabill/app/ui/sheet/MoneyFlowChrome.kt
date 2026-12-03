package com.lipabill.app.ui.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.lipabill.app.ui.permissions.PaymentAccessNeed
import com.lipabill.app.viewmodel.RepeatTransactionViewModel

/** Shared amount / feedback / CTA wiring for Pay and Send sheets. */
data class MoneyFlowChrome(
    val pendingAmount: Double?,
    val feedbackMessage: String?,
    val feedbackTone: SheetFeedbackTone,
    val primaryCta: MoneySheetPrimaryCta
)

@Composable
fun rememberMoneyFlowChrome(
    amountInput: String,
    amountValid: Boolean,
    detailsValid: Boolean,
    canConfirm: Boolean,
    dialStarted: Boolean,
    statusMessage: String?,
    detailsGuidance: String?,
    balance: Double?,
    paymentBlock: PaymentAccessNeed?,
    blockedDirective: String?,
    confirmLabel: String,
    fulizaCoversShortfall: Boolean = true,
    /** False on Pay/Send destination step so CTA reads Continue. */
    onAmountStep: Boolean = true
): MoneyFlowChrome {
    val pendingAmount = remember(amountInput) {
        RepeatTransactionViewModel.parseAmount(amountInput)
    }
    return remember(
        amountInput,
        amountValid,
        detailsValid,
        canConfirm,
        dialStarted,
        statusMessage,
        detailsGuidance,
        balance,
        paymentBlock,
        blockedDirective,
        confirmLabel,
        fulizaCoversShortfall,
        onAmountStep,
        pendingAmount
    ) {
        val exceedsBalance = amountExceedsBalance(balance, pendingAmount)
        val amountGuidance = amountStepGuidance(
            onAmountStep = onAmountStep,
            exceedsBalance = exceedsBalance,
            amountInput = amountInput,
            amountValid = amountValid,
            detailsGuidance = null,
            fulizaCoversShortfall = fulizaCoversShortfall
        )
        val feedback = moneySheetFeedback(
            blockedDirective = blockedDirective,
            status = statusMessage,
            guidance = when {
                !detailsValid -> detailsGuidance
                onAmountStep -> amountGuidance
                else -> detailsGuidance
            }
        )
        MoneyFlowChrome(
            pendingAmount = pendingAmount,
            feedbackMessage = feedback?.first,
            feedbackTone = feedback?.second ?: SheetFeedbackTone.Hint,
            primaryCta = moneySheetPrimaryCta(
                onAmountStep = onAmountStep,
                canConfirm = canConfirm,
                dialStarted = dialStarted,
                detailsValid = detailsValid,
                paymentBlock = paymentBlock,
                confirmLabel = confirmLabel
            )
        )
    }
}
