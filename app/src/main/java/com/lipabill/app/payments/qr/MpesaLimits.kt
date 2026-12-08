package com.lipabill.app.payments.qr

import java.math.BigDecimal

/**
 * M-Pesa per-transaction limits for Scan to Pay amount entry.
 * Safaricom's published customer limits (KES); update here if they change.
 */
object MpesaLimits {
    val MIN_KES: BigDecimal = BigDecimal.ONE
    val MAX_KES: BigDecimal = BigDecimal(250_000)

    sealed interface Check {
        data object Ok : Check
        data object Empty : Check
        data object NotANumber : Check
        data object TooSmall : Check
        data object TooLarge : Check
    }

    /** Whole shillings only — the M-Pesa menu takes no cents. */
    fun check(input: String?): Check {
        val text = input?.trim().orEmpty().replace(",", "")
        if (text.isEmpty()) return Check.Empty
        val value = text.toBigDecimalOrNull() ?: return Check.NotANumber
        if (value.stripTrailingZeros().scale() > 0) return Check.NotANumber
        return when {
            value < MIN_KES -> Check.TooSmall
            value > MAX_KES -> Check.TooLarge
            else -> Check.Ok
        }
    }
}
