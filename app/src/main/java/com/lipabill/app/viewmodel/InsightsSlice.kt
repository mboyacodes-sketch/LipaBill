package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import java.time.LocalDate
import java.time.ZoneId

/**
 * The rows behind one Insights figure, handed to Home as a list.
 *
 * Carries the Insights period so Home shows the same payments the figure counted,
 * read from the full wallet rather than Home's paged window.
 */
data class InsightsSlice(
    /** Only this type, or any type when null. */
    val type: TransactionType? = null,
    /** Only this payee ([payeeKey]), money out only — the rows "Who got the most" and Regulars count. */
    val payeeKey: String? = null,
    /** Shown on the Home chip in place of the type. */
    val payeeName: String? = null,
    /** Inclusive local dates. Null on both ends means the whole history. */
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    /** "This month", "Last 7 days", … — null for the whole history. */
    val periodLabel: String? = null,
    val fuliza: Boolean = false
) {
    /** Home chip text, e.g. "Paybill · Last 7 days". */
    fun chipLabel(typeLabel: (TransactionType) -> String): String =
        listOfNotNull(
            payeeName?.takeIf { it.isNotBlank() } ?: type?.let(typeLabel),
            periodLabel ?: "All time"
        ).joinToString(" · ")
}

/**
 * Rows of [ledger] that [slice] names, newest first.
 * [ledger] must already be the Insights money picture (reversals netted, twins reconciled),
 * so counts match the figure that was tapped.
 */
fun sliceRows(
    ledger: List<MpesaTransaction>,
    slice: InsightsSlice,
    enabledSources: Set<MoneySource>,
    zone: ZoneId = ZoneId.systemDefault()
): List<MpesaTransaction> {
    return ledger
        .asSequence()
        .filter { slice.fuliza || enabledSources.isEmpty() || it.source in enabledSources }
        .filter { slice.type == null || it.type == slice.type }
        .filter { tx -> slice.payeeKey == null || (countsAsPayeeSpend(tx) && payeeKey(tx) == slice.payeeKey) }
        .filter { tx ->
            if (slice.from == null && slice.to == null) return@filter true
            val date = tx.localDate(zone)
            (slice.from == null || !date.isBefore(slice.from)) &&
                (slice.to == null || !date.isAfter(slice.to))
        }
        .sortedByDescending { it.timestampMillis }
        .toList()
}

/** Same rule as "Who got the most": money out to someone else, not cash-outs or savings. */
internal fun countsAsPayeeSpend(tx: MpesaTransaction): Boolean =
    !tx.ownTransfer &&
        tx.type.isOutgoing() &&
        tx.type != TransactionType.SAVINGS &&
        tx.type != TransactionType.WITHDRAW &&
        (tx.amount ?: 0.0) > 0.0
