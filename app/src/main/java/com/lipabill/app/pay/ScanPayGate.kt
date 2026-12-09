package com.lipabill.app.pay

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.ussd.PaymentWallet

/**
 * Where Scan to Pay is offered: Kenya with M-Pesa on. Send / Pay must be possible too
 * (same rule as the Home Send / Pay buttons). One rule for Home, the Pay sheet, and the
 * launcher shortcut.
 */
object ScanPayGate {
    fun isAvailable(
        region: AppRegion,
        enabled: Set<MoneySource>
    ): Boolean {
        if (region != AppRegion.KENYA || !region.canSendPay) return false
        if (MoneySource.MPESA !in enabled) return false
        return PaymentWallet.forRegion(region).any { it.ledgerSource in enabled }
    }
}
