package com.lipabill.app.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Structured representation of a parsed money confirmation SMS.
 * Pure data — no Android framework types.
 *
 * @param id Room row id when loaded from DB (0 if not yet persisted).
 */
data class MpesaTransaction(
    val id: Long = 0,
    val code: String,
    val type: TransactionType,
    val amount: Double?,
    val counterpartyName: String?,
    val counterpartyPhone: String?,
    val timestampMillis: Long,
    val balance: Double?,
    val cost: Double?,
    /**
     * Full confirmation SMS text.
     * Used for share, re-parse, and merchant account enrichment.
     * TODO(privacy): Evaluate whether rawBody can be minimized in a future production privacy pass
     * (keep structured fields only if share/reparse can work without it).
     * Must not be logged or uploaded by app code.
     */
    val rawBody: String,
    val source: MoneySource = MoneySource.MPESA,
    /**
     * Read-time only (never stored): one leg of a transfer between the user's own accounts,
     * e.g. bank → M-PESA. Money pictures count it as neither spend nor income.
     */
    val ownTransfer: Boolean = false,
    /** Stored: how LipaBill started this payment ([PaidVia]). Null for ordinary SMS rows. */
    val paidVia: String? = null
)

/** Values for [MpesaTransaction.paidVia]. */
object PaidVia {
    const val SCAN_TO_PAY = "SCAN_TO_PAY"
}

/** Calendar day this transaction happened on, in [zone]. */
fun MpesaTransaction.localDate(zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()
