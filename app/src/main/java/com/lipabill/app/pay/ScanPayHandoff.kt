package com.lipabill.app.pay

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.parser.digitsOnly
import com.lipabill.app.data.parser.phonesMatch
import com.lipabill.app.ussd.PaymentWallet
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Remembers the last Scan to Pay hand-off until the Pay / Send sheet dials.
 * A dial only counts as "from a scan" when the user kept the scanned number and
 * amount; if they edited either on the Pay sheet, it is an ordinary payment.
 * In memory only: the dial follows the scan within minutes or not at all.
 */
object ScanPayHandoff {

    data class Armed(
        val type: TransactionType,
        val identifier: String,
        val amount: Double,
        val atMillis: Long
    )

    val TTL_MS: Long = TimeUnit.MINUTES.toMillis(15)
    private const val AMOUNT_EPS = 0.01

    private val ref = AtomicReference<Armed?>(null)

    fun arm(type: TransactionType, identifier: String, amount: Double, nowMillis: Long = System.currentTimeMillis()) {
        ref.set(Armed(type, identifier, amount, nowMillis))
    }

    fun clear() = ref.set(null)

    /** True (and forgets the hand-off) when [tx] is the scanned payment. */
    fun consumeIfMatches(tx: MpesaTransaction, amount: Double, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val armed = ref.get() ?: return false
        if (nowMillis - armed.atMillis > TTL_MS) {
            ref.compareAndSet(armed, null)
            return false
        }
        if (!matches(armed, tx, amount)) return false
        return ref.compareAndSet(armed, null)
    }

    internal fun matches(armed: Armed, tx: MpesaTransaction, amount: Double): Boolean {
        if (abs(armed.amount - amount) > AMOUNT_EPS) return false
        if (armed.type != tx.type) return false
        val dialed = tx.counterpartyPhone
        return if (armed.type == TransactionType.SENT) {
            phonesMatch(armed.identifier, dialed)
        } else {
            digitsOnly(dialed) == armed.identifier
        }
    }
}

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
