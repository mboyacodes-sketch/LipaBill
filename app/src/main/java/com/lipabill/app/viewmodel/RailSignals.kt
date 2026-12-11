package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Facts that need both a bank message and a wallet message. A bank app never sees the
 * till payment, and M-Pesa never sees the bank fee, so neither one can say these.
 * Exchange-rate markups, money-market yields, and loan products the texts do not name
 * are left out.
 */
fun railSignals(
    txs: List<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): List<LedgerSignal> {
    if (txs.isEmpty()) return emptyList()
    val own = ownTransferLegs(txs)
    val out = ArrayList<LedgerSignal>(3)
    doubleFee(txs, region, today, zone)?.let { out += it }
    salaryToWallet(txs, own, region, today, zone)?.let { out += it }
    cashOutFees(txs, region, today, zone)?.let { out += it }
    if (out.size < 3) earningAndSpendingRails(txs, own, region, today, zone)?.let { out += it }
    if (out.size < 3) airtimeShare(txs, own, region, today, zone)?.let { out += it }
    return out.take(3)
}

/** A wallet bill soon after a bank-to-wallet transfer. The fee is both legs added. */
private const val HOP_WINDOW_MS = 6L * 60L * 60L * 1000L

private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L

private fun ownTransferLegs(txs: List<MpesaTransaction>): Set<MpesaTransaction> =
    findCrossRailPairs(txs)
        .filter { it.kind == CrossRailPair.Kind.OWN_TRANSFER }
        .flatMap { listOf(it.keep, it.other) }
        .toSet()

private data class BankToWallet(val bank: MpesaTransaction, val walletIn: MpesaTransaction)

private fun bankToWalletMoves(txs: List<MpesaTransaction>): List<BankToWallet> =
    findCrossRailPairs(txs).mapNotNull { pair ->
        if (pair.kind != CrossRailPair.Kind.OWN_TRANSFER) return@mapNotNull null
        val legs = listOf(pair.keep, pair.other)
        val bank = legs.firstOrNull { !it.source.isWallet && it.type.isOutgoing() } ?: return@mapNotNull null
        val walletIn = legs.firstOrNull { it.source.isWallet && !it.type.isOutgoing() } ?: return@mapNotNull null
        BankToWallet(bank, walletIn)
    }

private fun doubleFee(
    txs: List<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): LedgerSignal? {
    val moves = bankToWalletMoves(txs).sortedBy { it.walletIn.timestampMillis }
    val used = HashSet<MpesaTransaction>()
    data class Hop(val bank: MoneySource, val wallet: MoneySource, val fee: Double)
    val hops = mutableListOf<Hop>()
    for (move in moves) {
        val day = move.bank.localDate(zone)
        if (day.isBefore(today.minusDays(29)) || day.isAfter(today)) continue
        val moved = move.walletIn.amount ?: continue
        val pay = txs.asSequence()
            .filter { it !in used }
            .filter { it.source == move.walletIn.source }
            .filter { it.type == TransactionType.PAYBILL || it.type == TransactionType.BUY_GOODS }
            .filter { !it.ownTransfer && !isOwnMoneyMove(it) }
            .filter { pay ->
                val amount = pay.amount ?: return@filter false
                val wait = pay.timestampMillis - move.walletIn.timestampMillis
                wait in 1..HOP_WINDOW_MS && amount >= moved * 0.5 && amount <= moved * 1.01
            }
            .minByOrNull { it.timestampMillis }
            ?: continue
        val fee = (move.bank.cost?.coerceAtLeast(0.0) ?: 0.0) + (pay.cost?.coerceAtLeast(0.0) ?: 0.0)
        if (fee <= 0.0) continue
        used += pay
        hops += Hop(move.bank.source, move.walletIn.source, fee)
    }
    val total = hops.sumOf { it.fee }
    if (hops.isEmpty() || total < 10.0 * region.unitsPerKes) return null
    val bank = dominant(hops) { it.bank }
    val wallet = dominant(hops) { it.wallet }
    val bankName = if (bank.second >= 0.7) bank.first.label else "your bank"
    val walletName = if (wallet.second >= 0.7) wallet.first.label else "a mobile wallet"
    val whenPaid = if (hops.size == 1) "before a bill" else "before paying bills"
    return LedgerSignal(
        title = "Fees on the way to a bill",
        detail = "Moving cash from $bankName to $walletName $whenPaid cost you " +
            "${signalMoney(region, total)} in fees this month."
    )
}

/** The rail that appears most often, and its share of [hops]. */
private fun <T> dominant(hops: List<T>, key: (T) -> MoneySource): Pair<MoneySource, Double> {
    val by = hops.groupBy(key)
    val top = by.maxBy { it.value.size }
    return top.key to top.value.size.toDouble() / hops.size
}

private fun salaryToWallet(
    txs: List<MpesaTransaction>,
    own: Set<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): LedgerSignal? {
    val floor = 5_000.0 * region.unitsPerKes
    val inflows = txs.filter { isInflow(it, own) && !it.localDate(zone).isBefore(today.minusDays(45)) }
    val pay = inflows.maxByOrNull { it.amount ?: 0.0 } ?: return null
    if (pay.source.isWallet) return null
    val payAmount = pay.amount ?: return null
    if (payAmount < floor) return null
    val others = inflows.mapNotNull { it.amount }.filter { it < payAmount }
    val typical = if (others.isEmpty()) 0.0 else others.sorted()[others.size / 2]
    if (others.isNotEmpty() && payAmount < typical * 3) return null
    if (pay.localDate(zone).plusDays(7).isAfter(today)) return null
    val until = pay.timestampMillis + WEEK_MS
    val moved = bankToWalletMoves(txs).filter {
        it.bank.source == pay.source &&
            it.bank.timestampMillis > pay.timestampMillis &&
            it.bank.timestampMillis <= until
    }
    val totalMoved = moved.sumOf { it.walletIn.amount ?: 0.0 }
    if (totalMoved < payAmount * 0.4) return null
    val byWallet = moved.groupBy { it.walletIn.source }
    val top = byWallet.maxBy { group -> group.value.sumOf { it.walletIn.amount ?: 0.0 } }
    val topSum = top.value.sumOf { it.walletIn.amount ?: 0.0 }
    val dest = if (topSum >= totalMoved * 0.7) top.key.label else "mobile wallets"
    return LedgerSignal(
        title = "Payday moved to a wallet",
        detail = "${signalMoney(region, totalMoved)} of the ${signalMoney(region, payAmount)} that landed in " +
            "${pay.source.label} on ${pay.localDate(zone).format(signalDay)} moved to $dest within 7 days."
    )
}

private fun cashOutFees(
    txs: List<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): LedgerSignal? {
    val rows = txs.filter {
        it.type == TransactionType.WITHDRAW &&
            (it.amount ?: 0.0) > 0.0 &&
            (it.cost ?: 0.0) > 0.0 &&
            inLastDays(it, today, zone, 30)
    }
    val wallet = rows.filter { it.source.isWallet }
    val bank = rows.filter { !it.source.isWallet }
    if (wallet.size < 2 || bank.size < 2) return null
    val walletFee = wallet.sumOf { it.cost ?: 0.0 } / wallet.size
    val bankFee = bank.sumOf { it.cost ?: 0.0 } / bank.size
    val gap = abs(walletFee - bankFee)
    val bigger = max(walletFee, bankFee)
    if (bigger <= 0.0 || gap / bigger < 0.15 || gap < 5.0 * region.unitsPerKes) return null
    val walletAmount = wallet.sumOf { it.amount ?: 0.0 } / wallet.size
    val bankAmount = bank.sumOf { it.amount ?: 0.0 } / bank.size
    val walletName = wallet.groupBy { it.source }.maxBy { it.value.size }.key.label
    val bankName = bank.groupBy { it.source }.maxBy { it.value.size }.key.label
    val similar = max(walletAmount, bankAmount) <= minOf(walletAmount, bankAmount) * 2.0
    val detail = if (similar) {
        "$walletName withdrawals of about ${signalMoney(region, walletAmount)} averaged " +
            "${signalMoney(region, walletFee)} in fees. $bankName withdrawals of about the same averaged " +
            "${signalMoney(region, bankFee)}."
    } else {
        val (smallName, smallAmount, smallFee, largeName, largeAmount, largeFee) =
            if (walletAmount <= bankAmount) {
                Six(walletName, walletAmount, walletFee, bankName, bankAmount, bankFee)
            } else {
                Six(bankName, bankAmount, bankFee, walletName, walletAmount, walletFee)
            }
        "Smaller $smallName withdrawals of about ${signalMoney(region, smallAmount)} averaged " +
            "${signalMoney(region, smallFee)} in fees. Larger $largeName withdrawals of about " +
            "${signalMoney(region, largeAmount)} averaged ${signalMoney(region, largeFee)}."
    }
    return LedgerSignal(title = "Cash-out fees differ", detail = detail)
}

private data class Six(
    val smallName: String,
    val smallAmount: Double,
    val smallFee: Double,
    val largeName: String,
    val largeAmount: Double,
    val largeFee: Double
)

private fun earningAndSpendingRails(
    txs: List<MpesaTransaction>,
    own: Set<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): LedgerSignal? {
    val income = HashMap<MoneySource, Double>()
    val spend = HashMap<MoneySource, Double>()
    for (tx in txs) {
        if (!inLastDays(tx, today, zone, 30)) continue
        val amount = tx.amount ?: continue
        if (amount <= 0.0) continue
        if (isInflow(tx, own)) income[tx.source] = (income[tx.source] ?: 0.0) + amount
        if (isSpend(tx, own)) spend[tx.source] = (spend[tx.source] ?: 0.0) + amount
    }
    val inTotal = income.values.sum()
    val outTotal = spend.values.sum()
    if (inTotal <= 0.0 || outTotal <= 0.0) return null
    val topIn = income.maxBy { it.value }
    val topOut = spend.maxBy { it.value }
    if (topIn.key == topOut.key) return null
    if (topIn.value < inTotal * 0.6 || topOut.value < outTotal * 0.6) return null
    return LedgerSignal(
        title = "Two rails, two jobs",
        detail = "${topIn.key.label} received ${signalMoney(region, topIn.value)} this month. " +
            "${topOut.key.label} paid out ${signalMoney(region, topOut.value)}."
    )
}

private fun airtimeShare(
    txs: List<MpesaTransaction>,
    own: Set<MpesaTransaction>,
    region: AppRegion,
    today: LocalDate,
    zone: ZoneId
): LedgerSignal? {
    var airtime = 0.0
    var count = 0
    var income = 0.0
    for (tx in txs) {
        if (!inLastDays(tx, today, zone, 30)) continue
        val amount = tx.amount ?: continue
        if (amount <= 0.0) continue
        if (tx.type == TransactionType.AIRTIME && !isOwnMoneyMove(tx)) {
            airtime += amount
            count++
        }
        if (isInflow(tx, own)) income += amount
    }
    if (count < 4 || income <= 0.0 || airtime < income * 0.08) return null
    val pct = ((airtime / income) * 100).roundToInt()
    return LedgerSignal(
        title = "Airtime's share",
        detail = "Airtime took ${signalMoney(region, airtime)} this month, $pct% of the " +
            "${signalMoney(region, income)} that came in."
    )
}

private fun isInflow(tx: MpesaTransaction, own: Set<MpesaTransaction>): Boolean =
    tx !in own &&
        !isOwnMoneyMove(tx) &&
        (tx.type == TransactionType.RECEIVED || tx.type == TransactionType.DEPOSIT) &&
        (tx.amount ?: 0.0) > 0.0

private fun isSpend(tx: MpesaTransaction, own: Set<MpesaTransaction>): Boolean =
    tx !in own &&
        countsAsSpendOutflow(tx.type, tx.counterpartyName, (tx.amount ?: 0.0) > 0.0) &&
        !tx.ownTransfer

private fun inLastDays(tx: MpesaTransaction, today: LocalDate, zone: ZoneId, days: Long): Boolean {
    val day = tx.localDate(zone)
    return !day.isBefore(today.minusDays(days - 1)) && !day.isAfter(today)
}
