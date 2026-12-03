package com.lipabill.app.ui.receipt

import com.lipabill.app.ussd.RepeatOutcome

enum class PaymentResultTag { WAITING, SUCCESS, FAILED, CANCELLED, UNSURE }

data class PaymentResult(
    val tag: PaymentResultTag,
    val title: String,
    val message: String,
    val statusLabel: String,
    /** Only when the first attempt is known not to have paid, so nobody pays twice. */
    val canRetry: Boolean = false
)

/** Plain-English result for the payment sheet. A matched confirmation or failure SMS wins. */
fun paymentResult(
    confirmed: Boolean,
    failedBySms: Boolean,
    outcome: RepeatOutcome?,
    detail: String?,
    walletName: String,
    waitedLong: Boolean
): PaymentResult = when {
    failedBySms -> PaymentResult(
        PaymentResultTag.FAILED,
        "Payment failed",
        "Your message from $walletName says this payment didn’t go through.",
        "Failed",
        canRetry = true
    )
    confirmed -> PaymentResult(
        PaymentResultTag.SUCCESS,
        "Payment successful",
        "Paid from $walletName",
        "Completed"
    )
    outcome == RepeatOutcome.ABORTED_ERROR && detail == "insufficient_funds" -> PaymentResult(
        PaymentResultTag.FAILED,
        "Not enough money",
        "Your $walletName balance is too low for this payment. Top up or use another wallet.",
        "Failed",
        canRetry = true
    )
    outcome == RepeatOutcome.USER_CANCELLED && detail != "pending" -> PaymentResult(
        PaymentResultTag.CANCELLED,
        "Payment cancelled",
        "You stopped this payment.",
        "Cancelled",
        // "confirm_no" is an explicit No to the wallet. Other cancels may race the PIN.
        canRetry = detail == "confirm_no"
    )
    // These can happen after the PIN was sent, so the money may have moved.
    outcome == RepeatOutcome.ABORTED_MISMATCH || outcome == RepeatOutcome.ABORTED_ERROR -> PaymentResult(
        PaymentResultTag.UNSURE,
        "Payment not confirmed",
        "It may have gone through. Check your $walletName messages before you try again.",
        "Not confirmed"
    )
    outcome == RepeatOutcome.COMPLETED_TO_PIN && waitedLong -> PaymentResult(
        PaymentResultTag.WAITING,
        "Still waiting",
        "The message from $walletName is taking a while. Don’t pay again until it arrives.",
        "Waiting"
    )
    outcome == RepeatOutcome.COMPLETED_TO_PIN -> PaymentResult(
        PaymentResultTag.WAITING,
        "Checking your payment",
        "Waiting for the message from $walletName.",
        "Waiting"
    )
    else -> PaymentResult(
        PaymentResultTag.WAITING,
        "Payment started",
        "Enter your PIN when asked.",
        "Waiting"
    )
}
