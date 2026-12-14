package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import com.lipabill.app.engage.SpendCategory
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max
import kotlin.math.round

/**
 * Everything the Wrapped story cards show, for any stretch of days: a month or a year.
 * One model so monthly and yearly stories never disagree on the math.
 */
data class WrapCards(
    val from: LocalDate,
    val to: LocalDate,
    /** Days of [from]..[to] the ledger actually covers (it may start partway through). */
    val coveredDays: Int,
    // By the numbers
    val txnCount: Int,
    val activeDays: Int,
    val typeCounts: Map<TransactionType, Int>,
    /** Day with the most transactions, and how many. */
    val busiestDay: Pair<LocalDate, Int>?,
    // The flow
    /** Last known balances before [from]; 0 when none. */
    val broughtForward: Double = 0.0,
    val moneyIn: Double,
    val moneyOut: Double,
    /** Day the most money went out, and how much. */
    val heaviestOutDay: Pair<LocalDate, Double>?,
    // Quiet cost
    val fees: Double,
    val chargedTxnCount: Int,
    // Fuliza (null when there were no draws, e.g. Airtel- or bank-only ledgers)
    val fuliza: FulizaStat?,
    // People and spots
    val topPeople: List<CounterpartySpend>,
    val topSpots: List<CounterpartySpend>,
    val peopleTotal: Double,
    val biggestCategory: SpendCategory?,
    val biggestCategoryShare: Int,
    // Rhythm
    val bars: List<PeriodBar>,
    val busiestWeekday: DayOfWeek?,
    /** Payments made between midnight and 5 am. */
    val afterMidnight: Int,
    val biggestPayment: BiggestPayment?,
    /** Covered days with no money going out. */
    val quietDays: Int,
    // Same-length stretch just before, when the ledger covers it (for "vs last month").
    val moneyOutBefore: Double?,
    val feesBefore: Double?,
    /**
     * How long the largest clear inflow took to be half spent.
     * Null when nothing in the messages is large enough, or half of it never left.
     */
    val halfLife: HalfLife? = null,
    /**
     * Payday day-of-month against the day the lowest reported balance landed.
     * Null when either day is missing, or they are the same day.
     */
    val monthShape: MonthShape? = null,
    /** Weekday and part of day when the most money went out, when one slot stands out. */
    val clock: MoneyClock? = null,
    /**
     * Months where more went out than came in, and how many months had any flow.
     * Null on a week-by-week story, or when out never beat in.
     */
    val monthsOutAhead: Pair<Int, Int>? = null,
    /** Percent of money out that went to people, when that share is at least 10. */
    val peopleShare: Int? = null,
    /** Accounts that received money. The patterns card only mentions this at 2 or more. */
    val inflowRails: Int = 0,
    /** Savings moved in the same stretch Fuliza was drawn. */
    val savedAndBorrowed: Boolean = false,
    // Personality
    val personality: WrapPersonality
) {
    data class FulizaStat(val count: Int, val total: Double) {
        val average: Double get() = if (count > 0) total / count else 0.0
    }

    data class BiggestPayment(val name: String, val amount: Double, val date: LocalDate)

    /** [halfDays] and [threeQuarterDays] are days after [inflowDay]'s inflow, to one decimal. */
    data class HalfLife(
        val inflow: Double,
        val inflowDay: LocalDate,
        val halfDays: Double,
        val threeQuarterDays: Double?
    )

    /**
     * [payday] and [lowestDay] are days of the month (1..31).
     * [usual] is true when those days are the repeated ones across several months.
     */
    data class MonthShape(
        val payday: Int,
        val lowestDay: Int,
        val lowestBalance: Double,
        val usual: Boolean
    )

    data class MoneyClock(
        val weekday: DayOfWeek,
        val part: DayPart,
        /** Share of money out that landed in [weekday] + [part], 0..1. */
        val peakShare: Double,
        /** Share that landed on Saturday or Sunday, when that is at least 40%. */
        val weekendShare: Double?,
        /** Monday..Sunday × night, morning, afternoon, evening. 28 counts. */
        val counts: List<Int>
    )

    /** Opening + receipts − spends (fees included in out). */
    val net: Double get() = broughtForward + moneyIn - moneyOut

    /** Percent change in money out against the stretch before; null without one. */
    val outChange: Int? get() = moneyOutBefore?.takeIf { it >= 1.0 }?.let { (((moneyOut - it) / it) * 100).toInt() }

    val perDay: Double get() = if (coveredDays > 0) txnCount.toDouble() / coveredDays else 0.0

    /** Fees as a share of everything that went out, 0..1. Null when nothing went out. */
    val feeShareOfOut: Double? get() = if (moneyOut > 0.0) fees / moneyOut else null

    /** Index into [bars] of the heaviest money-out bar, or -1. */
    val peakBar: Int get() = bars.indices.maxByOrNull { bars[it].outflow }?.takeIf { bars[it].outflow > 0.0 } ?: -1

    /** True when the ledger starts after [from], so copy must not claim the whole stretch. */
    val partial: Boolean get() = coveredDays < (ChronoUnit.DAYS.between(from, to) + 1).toInt()
}

/** Money personality ids; titles and lines live in strings.xml as `wrap_personality_<id>`. */
enum class WrapPersonality(val id: String) {
    FULIZA_FREQUENT("fuliza_frequent"),
    FAMILY_ANCHOR("family_anchor"),
    FEE_HEAVY("fee_heavy"),
    QUIET_OPERATOR("quiet_operator"),
    EVERYDAY_MOVER("everyday_mover")
}


private fun MpesaTransaction.hour(zone: ZoneId): Int =
    Instant.ofEpochMilli(timestampMillis).atZone(zone).hour

/** The month a monthly Wrapped looks back on: last month (the current one is not over yet). */
fun wrappedMonth(today: LocalDate): YearMonth = YearMonth.from(today).minusMonths(1)

/** Cards for [month], compared with the month before it. */
fun buildMonthWrap(
    month: YearMonth,
    ledger: List<MpesaTransaction>,
    overrides: Map<String, String>,
    zone: ZoneId = ZoneId.systemDefault()
): WrapCards? {
    val before = month.minusMonths(1)
    return buildWrapCards(
        month.atDay(1), month.atEndOfMonth(), ledger, overrides, zone,
        previous = before.atDay(1) to before.atEndOfMonth()
    )
}

/** Fewest covered days for a year story; less than this is not a year. */
internal const val YEAR_WRAP_MIN_DAYS = 90

/**
 * The stretch a year Wrapped looks back on from [today]:
 * December → this year so far; January → last calendar year;
 * otherwise the last 12 complete months (a calendar year would be stale by mid-year).
 */
fun yearWrapWindow(today: LocalDate): Pair<LocalDate, LocalDate> = when (today.monthValue) {
    12 -> LocalDate.of(today.year, 1, 1) to today.minusDays(1)
    1 -> LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year - 1, 12, 31)
    else -> {
        val last = YearMonth.from(today).minusMonths(1)
        last.minusMonths(11).atDay(1) to last.atEndOfMonth()
    }
}

/** Cards for the year window; null when the ledger covers fewer than [YEAR_WRAP_MIN_DAYS] of it. */
fun buildYearWrap(
    today: LocalDate,
    ledger: List<MpesaTransaction>,
    overrides: Map<String, String>,
    zone: ZoneId = ZoneId.systemDefault()
): WrapCards? {
    val (from, to) = yearWrapWindow(today)
    return buildWrapCards(from, to, ledger, overrides, zone)
        ?.takeIf { it.coveredDays >= YEAR_WRAP_MIN_DAYS }
}

/** Hours counted as "after midnight": 00:00 to 04:59. */
internal val AFTER_MIDNIGHT_HOURS = 0 until 5

/**
 * Builds the cards for [from]..[to] (inclusive) from [ledger], which should already be
 * limited to the user's enabled rails. Fuliza rows may be mixed in; they feed the Fuliza
 * card only and never count as money in or out. Returns null when nothing happened.
 */
fun buildWrapCards(
    from: LocalDate,
    to: LocalDate,
    ledger: List<MpesaTransaction>,
    overrides: Map<String, String>,
    zone: ZoneId = ZoneId.systemDefault(),
    /** The stretch to compare against (e.g. the month before), used only when fully covered. */
    previous: Pair<LocalDate, LocalDate>? = null
): WrapCards? {
    val txs = moneyPictureLedger(ledger)
    val inWindow = txs.filter { val d = it.localDate(zone); !d.isBefore(from) && !d.isAfter(to) }
    if (inWindow.isEmpty()) return null

    val ledgerStart = txs.minOf { it.localDate(zone) }
    val coveredFrom = if (ledgerStart.isAfter(from)) ledgerStart else from
    val coveredDays = (ChronoUnit.DAYS.between(coveredFrom, to) + 1).toInt().coerceAtLeast(1)

    val byDate = inWindow.groupBy { it.localDate(zone) }
    val busiestDay = byDate.maxByOrNull { it.value.size }?.let { it.key to it.value.size }

    val broughtForward = openingBalanceBefore(txs, from, zone)
    val (moneyIn, moneyOut) = flowTotals(inWindow, WalletAccount.MPESA)
    val (inflowByDate, outflowByDate) = flowByDate(inWindow, zone, WalletAccount.MPESA)

    val fees = feeSummary(inWindow).total
    val charged = inWindow.count { it.type.isOutgoing() && (it.cost ?: 0.0) > 0.0 }

    val fulizaRows = inWindow.filter { it.type == TransactionType.FULIZA && (it.amount ?: 0.0) > 0.0 }
    val fuliza = fulizaRows.takeIf { it.isNotEmpty() }
        ?.let { WrapCards.FulizaStat(it.size, it.sumOf { tx -> tx.amount ?: 0.0 }) }

    val split = outgoingPayeeSplit(inWindow, limitPerKind = 5)

    val byCategory = spendByCategory(inWindow, overrides)
    val spent = byCategory.values.sum()
    val biggest = byCategory.maxByOrNull { it.value }

    val spendRows = inWindow.filter {
        !it.ownTransfer && countsAsSpendOutflow(it.type, it.counterpartyName, (it.amount ?: 0.0) > 0.0)
    }
    val biggestPayment = spendRows.maxByOrNull { it.amount ?: 0.0 }?.let {
        WrapCards.BiggestPayment(payeeName(it), it.amount ?: 0.0, it.localDate(zone))
    }

    val prior = previous?.takeIf { !ledgerStart.isAfter(it.first) }?.let { (pFrom, pTo) ->
        txs.filter { val d = it.localDate(zone); !d.isBefore(pFrom) && !d.isAfter(pTo) }
    }
    val quietDays = generateSequence(coveredFrom) { it.plusDays(1) }
        .takeWhile { !it.isAfter(to) }
        .count { (outflowByDate[it] ?: 0.0) < 1.0 }
    val bars = wrapBars(from, to, inflowByDate, outflowByDate)
    val peopleShare = if (moneyOut > 0.0 && split.peopleTotal / moneyOut >= 0.10) {
        ((split.peopleTotal / moneyOut) * 100).toInt()
    } else {
        null
    }

    val cards = WrapCards(
        from = from,
        to = to,
        coveredDays = coveredDays,
        txnCount = inWindow.size,
        activeDays = byDate.size,
        typeCounts = inWindow.groupingBy { it.type }.eachCount(),
        busiestDay = busiestDay,
        broughtForward = broughtForward,
        moneyIn = moneyIn,
        moneyOut = moneyOut,
        heaviestOutDay = busiestOutflow(outflowByDate, from, to),
        fees = fees,
        chargedTxnCount = charged,
        fuliza = fuliza,
        topPeople = split.people,
        topSpots = split.businesses,
        peopleTotal = split.peopleTotal,
        biggestCategory = biggest?.key,
        biggestCategoryShare = if (biggest != null && spent > 0.0) ((biggest.value / spent) * 100).toInt() else 0,
        bars = bars,
        busiestWeekday = inWindow.groupingBy { it.localDate(zone).dayOfWeek }.eachCount().maxByOrNull { it.value }?.key,
        afterMidnight = spendRows.count { it.hour(zone) in AFTER_MIDNIGHT_HOURS },
        biggestPayment = biggestPayment,
        quietDays = quietDays,
        moneyOutBefore = prior?.let { flowTotals(it, WalletAccount.MPESA).second },
        feesBefore = prior?.let { feeSummary(it).total },
        halfLife = halfOfInflow(inWindow, zone),
        monthShape = monthShape(inWindow, zone, from, to),
        clock = moneyClock(inWindow, zone),
        monthsOutAhead = monthsOutAhead(bars),
        peopleShare = peopleShare,
        inflowRails = inWindow.filter { inflowCandidate(it) }.map { it.source }.distinct().size,
        savedAndBorrowed = fuliza != null && inWindow.any { it.type == TransactionType.SAVINGS && (it.amount ?: 0.0) > 0.0 },
        personality = WrapPersonality.EVERYDAY_MOVER
    )
    return cards.copy(personality = wrapPersonality(cards))
}

/**
 * Rhythm bars: one per month for stretches longer than a month ([periodBars]),
 * otherwise one per Monday-to-Sunday week clipped to the stretch.
 */
internal fun wrapBars(
    from: LocalDate,
    to: LocalDate,
    inflowByDate: Map<LocalDate, Double>,
    outflowByDate: Map<LocalDate, Double>
): List<PeriodBar> {
    periodBars(from, to, inflowByDate, outflowByDate).takeIf { it.isNotEmpty() }?.let { return it }
    val firstMonday = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return generateSequence(firstMonday) { it.plusWeeks(1) }
        .takeWhile { !it.isAfter(to) }
        .mapIndexed { i, start ->
            val end = start.plusDays(6)
            fun inWeek(d: LocalDate) = !d.isBefore(max(start, from)) && !d.isAfter(minOf(end, to))
            PeriodBar(
                label = "W${i + 1}",
                inflow = inflowByDate.filterKeys(::inWeek).values.sum(),
                outflow = outflowByDate.filterKeys(::inWeek).values.sum()
            )
        }
        .toList()
}

private fun max(a: LocalDate, b: LocalDate): LocalDate = if (a.isAfter(b)) a else b

/**
 * First matching rule wins. Thresholds scale with the covered stretch so a month and a
 * year can both earn the same personality.
 */
fun wrapPersonality(c: WrapCards): WrapPersonality {
    val weeks = max(1.0, c.coveredDays / 7.0)
    val fulizaCount = c.fuliza?.count ?: 0
    if (fulizaCount >= 4 && fulizaCount >= weeks * 1.5) return WrapPersonality.FULIZA_FREQUENT

    val topPerson = c.topPeople.firstOrNull()?.total ?: 0.0
    if (c.moneyOut > 0.0 && c.peopleTotal > 0.0 &&
        topPerson / c.peopleTotal >= 0.4 && topPerson / c.moneyOut >= 0.15
    ) return WrapPersonality.FAMILY_ANCHOR

    if ((c.feeShareOfOut ?: 0.0) >= 0.01) return WrapPersonality.FEE_HEAVY

    if (c.activeDays.toDouble() / c.coveredDays < 0.4) return WrapPersonality.QUIET_OPERATOR

    return WrapPersonality.EVERYDAY_MOVER
}

/** Six-hour slices of the day. Night matches the after-midnight window and runs through 5 am. */
enum class DayPart(val label: String) {
    NIGHT("night"),
    MORNING("morning"),
    AFTERNOON("afternoon"),
    EVENING("evening");

    companion object {
        fun of(hour: Int): DayPart = when (hour) {
            in 0..5 -> NIGHT
            in 6..11 -> MORNING
            in 12..17 -> AFTERNOON
            else -> EVENING
        }
    }
}

/** One decimal, without a trailing ".0". */
internal fun formatWrapDays(days: Double): String {
    val rounded = round(days * 10.0) / 10.0
    val whole = rounded.toInt()
    return if (rounded == whole.toDouble()) whole.toString() else String.format(Locale.US, "%.1f", rounded)
}

/** Short lines for the patterns card. Empty when the messages do not support two of them. */
internal fun wrapPatternLines(c: WrapCards): List<String> = buildList {
    c.peopleShare?.let { add("$it% of what went out went to people.") }
    if (c.inflowRails >= 2) add("Money came in on ${c.inflowRails} accounts.")
    if (c.savedAndBorrowed) add("Money went into savings while Fuliza was drawn.")
    if (c.coveredDays >= 14 && c.quietDays * 2 >= c.coveredDays) {
        add("${c.quietDays} days nothing went out.")
    }
}.takeIf { it.size >= 2 }.orEmpty()

/** Index into [WrapCards.MoneyClock.counts]: Monday first, then night → evening. */
internal fun clockIndex(weekday: DayOfWeek, part: DayPart): Int =
    part.ordinal * 7 + (weekday.value - 1)

private fun inflowCandidate(tx: MpesaTransaction): Boolean {
    val amount = tx.amount ?: 0.0
    if (amount <= 0.0 || isOwnMoneyMove(tx)) return false
    return tx.type == TransactionType.RECEIVED || tx.type == TransactionType.DEPOSIT
}

/**
 * The inflow that can stand in for payday: the largest receipt, and at least 3× the
 * median of the others when there is more than one. An earlier one wins a tie, so the
 * stretch after it is the one we can measure.
 */
private fun dominantInflow(txs: List<MpesaTransaction>): MpesaTransaction? {
    val inflows = txs.filter { inflowCandidate(it) }
    if (inflows.isEmpty()) return null
    val largest = inflows.maxWith(Comparator { a, b ->
        val byAmount = (a.amount ?: 0.0).compareTo(b.amount ?: 0.0)
        if (byAmount != 0) byAmount else b.timestampMillis.compareTo(a.timestampMillis)
    })
    val others = inflows.filter { it.code != largest.code }.map { it.amount ?: 0.0 }
    if (others.isNotEmpty() && (largest.amount ?: 0.0) < median(others) * 3.0) return null
    return largest
}

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
}

private fun daysBetween(startMs: Long, endMs: Long): Double =
    round((endMs - startMs) / 86_400_000.0 * 10.0) / 10.0

private fun crossMillis(prevTs: Long, prevCum: Double, ts: Long, cum: Double, target: Double): Long {
    val span = cum - prevCum
    val frac = if (span <= 0.0) 1.0 else ((target - prevCum) / span).coerceIn(0.0, 1.0)
    return prevTs + ((ts - prevTs) * frac).toLong()
}

/**
 * Days until half (and three quarters) of [dominantInflow] had gone out.
 * Null when half never leaves, or it leaves in under a day.
 */
internal fun halfOfInflow(txs: List<MpesaTransaction>, zone: ZoneId): WrapCards.HalfLife? {
    val inflow = dominantInflow(txs) ?: return null
    val amount = inflow.amount ?: return null
    val start = inflow.timestampMillis
    val events = txs.mapNotNull { tx ->
        if (tx.timestampMillis <= start) return@mapNotNull null
        val out = flowContribution(tx)?.second ?: return@mapNotNull null
        if (out <= 0.0) null else tx.timestampMillis to out
    }.sortedBy { it.first }
    val halfTarget = amount * 0.5
    val threeTarget = amount * 0.75
    var cum = 0.0
    var prevCum = 0.0
    var prevTs = start
    var halfAt: Double? = null
    var threeAt: Double? = null
    for ((ts, out) in events) {
        cum += out
        if (halfAt == null && cum >= halfTarget) {
            halfAt = daysBetween(start, crossMillis(prevTs, prevCum, ts, cum, halfTarget))
        }
        if (threeAt == null && cum >= threeTarget) {
            threeAt = daysBetween(start, crossMillis(prevTs, prevCum, ts, cum, threeTarget))
        }
        prevCum = cum
        prevTs = ts
        if (halfAt != null && threeAt != null) break
    }
    val half = halfAt ?: return null
    if (half < 1.0) return null
    return WrapCards.HalfLife(amount, inflow.localDate(zone), half, threeAt?.takeIf { it >= half })
}

/** Lowest reported balance on the account that sent the most balance figures. Fuliza outstanding is not a wallet balance. */
private fun lowestBalanceTx(txs: List<MpesaTransaction>): MpesaTransaction? {
    val withBalance = txs.filter { it.type != TransactionType.FULIZA && it.balance != null }
    if (withBalance.isEmpty()) return null
    val source = withBalance.groupBy { it.source }
        .maxWithOrNull(compareBy<Map.Entry<MoneySource, List<MpesaTransaction>>> { it.value.size }.thenBy { it.key.name })
        ?.key ?: return null
    return withBalance.filter { it.source == source }
        .minWithOrNull(compareBy<MpesaTransaction> { it.balance ?: 0.0 }.thenByDescending { it.timestampMillis })
}

internal fun monthShape(
    txs: List<MpesaTransaction>,
    zone: ZoneId,
    from: LocalDate,
    to: LocalDate
): WrapCards.MonthShape? {
    val multiMonth = ChronoUnit.DAYS.between(from, to) + 1 > 31
    if (!multiMonth) {
        val inflow = dominantInflow(txs) ?: return null
        val low = lowestBalanceTx(txs) ?: return null
        val payday = inflow.localDate(zone).dayOfMonth
        val lowestDay = low.localDate(zone).dayOfMonth
        if (payday == lowestDay) return null
        return WrapCards.MonthShape(payday, lowestDay, low.balance ?: return null, usual = false)
    }
    val samples = txs.groupBy { YearMonth.from(it.localDate(zone)) }.values.mapNotNull { monthTxs ->
        val inflow = dominantInflow(monthTxs) ?: return@mapNotNull null
        val low = lowestBalanceTx(monthTxs) ?: return@mapNotNull null
        val payday = inflow.localDate(zone).dayOfMonth
        val lowestDay = low.localDate(zone).dayOfMonth
        if (payday == lowestDay) null else payday to lowestDay
    }
    if (samples.size < 2) return null
    val payday = uniqueMode(samples.map { it.first }) ?: return null
    val lowestDay = uniqueMode(samples.map { it.second }) ?: return null
    if (payday == lowestDay) return null
    val lowest = lowestBalanceTx(txs)?.balance ?: return null
    return WrapCards.MonthShape(payday, lowestDay, lowest, usual = true)
}

private fun uniqueMode(values: List<Int>): Int? {
    if (values.size < 2) return null
    val counts = values.groupingBy { it }.eachCount()
    val top = counts.maxOf { it.value }
    if (top < 2) return null
    return counts.filterValues { it == top }.keys.singleOrNull()
}

internal fun moneyClock(txs: List<MpesaTransaction>, zone: ZoneId): WrapCards.MoneyClock? {
    val spends = txs.mapNotNull { tx ->
        val out = flowContribution(tx)?.second ?: return@mapNotNull null
        if (out <= 0.0) null else tx to out
    }
    if (spends.size < 8) return null
    data class Cell(val weekday: DayOfWeek, val part: DayPart, val count: Int, val amount: Double)
    val cells = spends.groupBy { (tx, _) -> tx.localDate(zone).dayOfWeek to DayPart.of(tx.hour(zone)) }
        .map { (key, rows) -> Cell(key.first, key.second, rows.size, rows.sumOf { it.second }) }
    val peak = cells.maxWith(compareBy<Cell> { it.amount }.thenBy { it.count })
    if (peak.count < 4) return null
    val others = cells.filter { it.weekday != peak.weekday || it.part != peak.part }
    if (others.isNotEmpty()) {
        val otherAvg = others.sumOf { it.amount } / others.size
        if (peak.amount < otherAvg * 2.0) return null
    }
    val total = spends.sumOf { it.second }
    if (total <= 0.0 || peak.amount / total < 0.2) return null
    val weekend = spends.filter { (tx, _) ->
        val day = tx.localDate(zone).dayOfWeek
        day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
    }.sumOf { it.second }
    val counts = IntArray(28)
    for (cell in cells) counts[clockIndex(cell.weekday, cell.part)] = cell.count
    return WrapCards.MoneyClock(
        weekday = peak.weekday,
        part = peak.part,
        peakShare = peak.amount / total,
        weekendShare = (weekend / total).takeIf { it >= 0.4 },
        counts = counts.toList()
    )
}

/** Active month (or year) bars where outflow beat inflow. Weekly bars return null. */
internal fun monthsOutAhead(bars: List<PeriodBar>): Pair<Int, Int>? {
    // Weekly labels start with W. A stretch longer than two years is labelled by year, not month.
    if (bars.isEmpty() || bars.any { bar -> bar.label.startsWith("W") || bar.label.all(Char::isDigit) }) return null
    val active = bars.filter { it.inflow >= 1.0 || it.outflow >= 1.0 }
    if (active.size < 2) return null
    val ahead = active.count { it.outflow > it.inflow }
    if (ahead == 0) return null
    return ahead to active.size
}
