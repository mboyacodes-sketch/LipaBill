package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import com.lipabill.app.ui.util.formatWholeMoney
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Short, on-device readings from the SMS ledger. Each one is a fact the messages
 * can support. Insights already shows fees, people versus shops, and safe to spend,
 * so those are not repeated here.
 */
data class LedgerSignal(val title: String, val detail: String)

internal val signalDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

fun ledgerSignals(
    txs: List<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId,
    regulars: List<RegularPayee> = emptyList()
): List<LedgerSignal> {
    if (txs.isEmpty()) return emptyList()
    val balances = latestBalances(txs)
    val liquid = balances.values.sum()
    val out = ArrayList<LedgerSignal>(4)
    syncGap(txs, zone, region)?.let { out += it }
    preBill(regulars, liquid, today, region)?.let { out += it }
    runway(txs, liquid, today, zone, region)?.let { out += it }
    paydaySpike(txs, today, zone, region)?.let { out += it }
    if (out.size < 4) microBurn(txs, today, zone, region)?.let { out += it }
    return out.take(4)
}

/** Newest balance message per account. One currency, because the ledger is one country. */
private fun latestBalances(txs: List<MpesaTransaction>): Map<MoneySource, Double> {
    val best = HashMap<MoneySource, MpesaTransaction>()
    for (tx in txs) {
        if (tx.balance == null) continue
        val prev = best[tx.source]
        if (prev == null || tx.timestampMillis > prev.timestampMillis) best[tx.source] = tx
    }
    return best.mapValues { it.value.balance!! }
}

/**
 * The balance on a message should equal the previous balance, plus or minus this
 * payment and its fee. A larger jump means a message is missing.
 */
private fun syncGap(txs: List<MpesaTransaction>, zone: ZoneId, region: AppRegion): LedgerSignal? {
    var latest: Gap? = null
    val bySource = txs.filter { it.balance != null && it.amount != null && !isOwnMoneyMove(it) }
        .groupBy { it.source }
    for ((source, rows) in bySource) {
        val ordered = rows.sortedBy { it.timestampMillis }
        for (i in 1 until ordered.size) {
            val prev = ordered[i - 1]
            val cur = ordered[i]
            if (cur.type == TransactionType.REVERSED || cur.type == TransactionType.UNKNOWN) continue
            if (cur.type == TransactionType.FULIZA) continue
            val amount = cur.amount ?: continue
            val prevBalance = prev.balance ?: continue
            val now = cur.balance ?: continue
            val fee = cur.cost?.coerceAtLeast(0.0) ?: 0.0
            val signed = if (cur.type.isOutgoing()) -amount else amount
            val expected = prevBalance + signed - fee
            val gap = now - expected
            // A gap the size of the fee is the fee counted twice, not a missing message.
            if (abs(gap) <= max(1.0, fee + 1.0)) continue
            val found = Gap(source, cur.localDate(zone), gap, cur.timestampMillis)
            if (latest == null || found.millis > latest.millis) latest = found
        }
    }
    val gap = latest ?: return null
    val way = if (gap.amount > 0) "higher" else "lower"
    return LedgerSignal(
        title = "A payment may be missing",
        detail = "On ${gap.day.format(signalDay)} the ${gap.source.label} balance was " +
            "${signalMoney(region, abs(gap.amount))} $way than the previous message allows."
    )
}

private data class Gap(
    val source: MoneySource,
    val day: LocalDate,
    val amount: Double,
    val millis: Long
)

private fun preBill(
    regulars: List<RegularPayee>,
    liquid: Double,
    today: LocalDate,
    region: AppRegion
): LedgerSignal? {
    val soon = regulars
        .filter { billLikeComingUp(it) }
        .filter { due ->
            val days = ChronoUnit.DAYS.between(today, due.nextDue)
            days in 0..2 && liquid < due.typicalAmount
        }
        .minByOrNull { it.nextDue }
        ?: return null
    val whenLabel = when (ChronoUnit.DAYS.between(today, soon.nextDue).toInt()) {
        0 -> "today"
        1 -> "tomorrow"
        else -> "in 2 days"
    }
    return LedgerSignal(
        title = "${soon.name} is close",
        detail = "It usually takes about ${signalMoney(region, soon.typicalAmount)} and looks due $whenLabel. " +
            "The messages show ${signalMoney(region, liquid)}."
    )
}

private fun runway(
    txs: List<MpesaTransaction>,
    liquid: Double,
    today: LocalDate,
    zone: ZoneId,
    region: AppRegion
): LedgerSignal? {
    if (liquid <= 0.0) return null
    val start = today.minusDays(13)
    var spent = 0.0
    for (tx in txs) {
        val day = tx.localDate(zone)
        if (day.isBefore(start) || day.isAfter(today)) continue
        if (!countsAsSpendOutflow(tx.type, tx.counterpartyName, (tx.amount ?: 0.0) > 0.0)) continue
        if (tx.ownTransfer) continue
        spent += tx.amount ?: 0.0
    }
    if (spent <= 0.0) return null
    val daily = spent / 14.0
    val days = (liquid / daily).toInt()
    if (days !in 1..45) return null
    val date = today.plusDays(days.toLong())
    return LedgerSignal(
        title = "Balance runs out ${date.format(signalDay)}",
        detail = "The last 14 days averaged ${signalMoney(region, daily)} a day. " +
            "At that pace ${signalMoney(region, liquid)} lasts $days days."
    )
}

private fun paydaySpike(
    txs: List<MpesaTransaction>,
    today: LocalDate,
    zone: ZoneId,
    region: AppRegion
): LedgerSignal? {
    val inflows = txs.filter {
        !isOwnMoneyMove(it) &&
            (it.type == TransactionType.RECEIVED || it.type == TransactionType.DEPOSIT) &&
            (it.amount ?: 0.0) > 0.0 &&
            !it.localDate(zone).isBefore(today.minusDays(45))
    }
    val pay = inflows.maxByOrNull { it.amount ?: 0.0 } ?: return null
    val payAmount = pay.amount ?: return null
    val others = inflows.mapNotNull { it.amount }.filter { it < payAmount }
    val typical = if (others.isEmpty()) 0.0 else others.sorted()[others.size / 2]
    if (others.isNotEmpty() && payAmount < typical * 3) return null
    val from = pay.timestampMillis
    val until = from + 72L * 60L * 60L * 1000L
    var out = 0.0
    for (tx in txs) {
        if (tx.timestampMillis < from || tx.timestampMillis > until) continue
        if (!countsAsSpendOutflow(tx.type, tx.counterpartyName, (tx.amount ?: 0.0) > 0.0)) continue
        if (tx.ownTransfer) continue
        out += tx.amount ?: 0.0
    }
    if (out <= 0.0) return null
    val pct = ((out / payAmount) * 100).roundToInt()
    if (pct < 40) return null
    return LedgerSignal(
        title = "$pct% left within 3 days",
        detail = "${signalMoney(region, payAmount)} came in on ${pay.localDate(zone).format(signalDay)}. " +
            "${signalMoney(region, out)} went out in the next 72 hours."
    )
}

private fun microBurn(
    txs: List<MpesaTransaction>,
    today: LocalDate,
    zone: ZoneId,
    region: AppRegion
): LedgerSignal? {
    val cap = 500.0 * region.unitsPerKes
    val start = today.minusDays(29)
    var sum = 0.0
    var count = 0
    for (tx in txs) {
        val day = tx.localDate(zone)
        if (day.isBefore(start) || day.isAfter(today)) continue
        val amount = tx.amount ?: continue
        if (amount <= 0.0 || amount >= cap) continue
        val micro = tx.type == TransactionType.AIRTIME ||
            tx.type == TransactionType.BUY_GOODS ||
            tx.type == TransactionType.POCHI
        if (!micro || isOwnMoneyMove(tx)) continue
        sum += amount
        count++
    }
    if (count < 8 || sum <= 0.0) return null
    return LedgerSignal(
        title = "Small spends add up",
        detail = "$count payments under ${signalMoney(region, cap)} came to ${signalMoney(region, sum)} this month. " +
            "Kept up, that is about ${signalMoney(region, sum * 12)} a year."
    )
}

internal fun signalMoney(region: AppRegion, amount: Double): String = formatWholeMoney(amount, region)
