package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.localDate
import com.lipabill.app.engage.RecurringChoice
import com.lipabill.app.engage.RecurringPatterns
import com.lipabill.app.ui.util.displayLabel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class AnalyticsRangeState(
    val range: AnalyticsRange,
    val year: Int?,
    val customStart: LocalDate?,
    val customEnd: LocalDate?
)

internal fun buildAnalyticsSummary(
    ledger: List<MpesaTransaction>,
    rangeState: AnalyticsRangeState,
    account: WalletAccount,
    marks: InsightMarks,
    overrides: Map<String, String> = emptyMap()
): AnalyticsSummary {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val mpesa = account == WalletAccount.MPESA
    // Reversals netted and cross-rail twins / own transfers reconciled so money in/out
    // never double-count a bank copy of a wallet payment.
    val txs = if (mpesa) moneyPictureLedger(ledger) else ledger
    val availableYears = txs
        .map { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).year }
        .distinct()
        .sortedDescending()

    val selectedYear = rangeState.year
        ?: availableYears.firstOrNull()
        ?: today.year

    val (from, to, label) = resolveBounds(
        range = rangeState.range,
        today = today,
        year = selectedYear,
        customStart = rangeState.customStart,
        customEnd = rangeState.customEnd
    )

    // Date once per row — filtered + prior period share this walk.
    val datedTxs = txs.map { tx ->
        tx to tx.localDate(zone)
    }
    val filtered = datedTxs.mapNotNull { (tx, date) ->
        tx.takeIf { !date.isBefore(from) && !date.isAfter(to) }
    }

    val (income, expense) = flowTotals(filtered, account)
    val broughtForward = if (mpesa) openingBalanceBefore(txs, from, zone) else 0.0
    val prior = previousAnalyticsBounds(rangeState.range, from, to)
    val previousTxs = if (prior == null) {
        emptyList()
    } else {
        val (prevFrom, prevTo) = prior
        datedTxs.mapNotNull { (tx, date) ->
            tx.takeIf { !date.isBefore(prevFrom) && !date.isAfter(prevTo) }
        }
    }
    val ledgerStart = txs.minOfOrNull {
        it.localDate(zone)
    }
    // Compare only when the ledger covers the whole stretch before; a half-recorded
    // prior period makes every "+300% vs prior" and "kept more" wrong.
    val comparable = prior != null && ledgerStart != null && !ledgerStart.isAfter(prior.first)
    val (prevIncome, prevExpense) = if (prior == null) {
        0.0 to 0.0
    } else {
        flowTotals(previousTxs, account)
    }
    val prevBrought = if (mpesa && prior != null) {
        openingBalanceBefore(txs, prior.first, zone)
    } else {
        0.0
    }

    val byType = filtered
        .groupBy { it.type }
        .map { (type, list) ->
            TypeBreakdown(
                type = type,
                label = type.displayLabel(),
                count = list.size,
                total = list.sumOf { it.amount ?: 0.0 }
            )
        }
        .sortedByDescending { it.total }

    val payeeSplit = if (account == WalletAccount.MPESA) {
        outgoingPayeeSplit(filtered)
    } else {
        OutgoingPayeeSplit(emptyList(), emptyList(), 0.0, 0.0)
    }
    val counterparties = (payeeSplit.people + payeeSplit.businesses)
        .sortedByDescending { it.total }
        .take(5)
    val (inflowByDate, outflowByDate) = flowByDate(txs, zone, account)
    val outflowDates = outflowByDate.filter { it.value > 0.005 }.keys
    val dayCount = ChronoUnit.DAYS.between(from, to) + 1
    // Days before the first text are unknown, not quiet.
    val coveredFrom = if (ledgerStart != null && ledgerStart.isAfter(from)) ledgerStart else from
    val quietDays = if (ledgerStart == null || ledgerStart.isAfter(to)) {
        0
    } else {
        quietDaysInRange(coveredFrom, to, outflowDates)
    }
    val priorQuietDays = prior?.takeIf { comparable }?.let { (prevFrom, prevTo) ->
        quietDaysInRange(prevFrom, prevTo, outflowDates)
    }
    val quietStreak = if (txs.isNotEmpty()) {
        quietStreakEnding(to, outflowDates, ledgerStart)
    } else {
        0
    }
    val busiest = busiestOutflow(outflowByDate, from, to)
    val fees = if (mpesa) feeSummary(filtered) else FeeSummary()
    val coveredDays = (ChronoUnit.DAYS.between(coveredFrom, to) + 1).coerceAtLeast(1)
    val confirmedRecurring = marks.recurringChoices
        .filterValues { it == RecurringChoice.Confirmed }
        .keys
    // One detectRegulars pass → ranked regulars + questionnaire patterns.
    val detectedRegulars = if (mpesa) {
        detectRegulars(
            txs,
            zone,
            today,
            marks.essential,
            marks.watched + confirmedRecurring
        )
    } else {
        emptyList()
    }
    val regulars = RecurringPatterns.applyChoices(detectedRegulars, marks.recurringChoices)
    val recurringPatterns = RecurringPatterns.patternsFromRegulars(
        detectedRegulars,
        marks.recurringChoices
    )
    val potentialRecurring = RecurringPatterns.potential(recurringPatterns)
    val changeRows = if (mpesa) {
        RecurringPatterns.filterChanges(
            RecurringPatterns.suppressNewChargesAlreadyPotential(
                regularChanges(txs, today, zone),
                potentialRecurring
            ),
            marks.recurringChoices
        )
    } else {
        emptyList()
    }
    val habit = if (mpesa) {
        topHabit(
            filtered,
            zone,
            exclude = regulars.mapTo(HashSet()) { it.key } + marks.essential,
            minVisits = habitMinVisits(dayCount)
        )
    } else {
        null
    }
    val kept = if (mpesa) {
        keptHeadline(
            net = broughtForward + income - expense,
            previousNet = prevBrought + prevIncome - prevExpense,
            hasPrior = comparable
        )
    } else {
        null
    }
    // Prefer a business that dominated spend; otherwise the largest person share.
    val storyLead = listOfNotNull(
        payeeSplit.businesses.firstOrNull(),
        payeeSplit.people.firstOrNull()
    ).maxByOrNull { it.total }
    val topShare = if (storyLead != null && expense > 0.0) storyLead.total / expense else null
    val story = moneyStory(
        fuliza = account == WalletAccount.FULIZA,
        hasLedger = txs.isNotEmpty(),
        quietDays = quietDays,
        quietStreak = quietStreak,
        priorQuietDays = priorQuietDays,
        expense = expense,
        income = income,
        previousExpense = prevExpense,
        comparable = comparable,
        topName = storyLead?.name,
        topShare = topShare,
        busiestLabel = busiest?.let { busiestDayLabel(it.first) },
        endsToday = to == today
    )

    val categorySpend = if (mpesa) spendByCategory(filtered, overrides) else emptyMap()

    return AnalyticsSummary(
        incomeTotal = income,
        expenseTotal = expense,
        broughtForward = broughtForward,
        dayCount = dayCount,
        byType = byType,
        topCounterparties = counterparties,
        topPeople = payeeSplit.people,
        topBusinesses = payeeSplit.businesses,
        peopleSpendTotal = payeeSplit.peopleTotal,
        businessSpendTotal = payeeSplit.businessTotal,
        txnCount = filtered.size,
        range = rangeState.range,
        selectedYear = if (rangeState.range == AnalyticsRange.YEAR) selectedYear else rangeState.year,
        availableYears = availableYears,
        customStart = rangeState.customStart,
        customEnd = rangeState.customEnd,
        periodFrom = from,
        periodTo = to,
        rangeLabel = label,
        hasLedger = txs.isNotEmpty(),
        storyHeadline = story.headline,
        storyDetail = story.detail,
        storyNamesPayee = story.namesPayee,
        quietDays = quietDays,
        quietStreak = quietStreak,
        busiestLabel = busiest?.let { busiestDayLabel(it.first) },
        busiestTotal = busiest?.second ?: 0.0,
        pulse = if (shouldShowPulse(dayCount)) {
            // Month grid for the period's end month; only days inside [from, to] stay active.
            // Due marks match Coming Up: bill-like cadences only, not weekly shops.
            monthPulseCalendar(
                month = YearMonth.from(to),
                today = today,
                inflowByDate = inflowByDate,
                outflowByDate = outflowByDate,
                regulars = regulars.filter(::billLikeComingUp),
                activeFrom = from,
                activeTo = to
            )
        } else {
            emptyList()
        },
        inflowByDate = inflowByDate,
        outflowByDate = outflowByDate,
        keptHeadline = kept,
        fees = fees,
        regulars = regulars,
        habit = habit,
        // Same netting as totals / quiet days — do not list undone + reversal pairs.
        periodTransactions = filtered,
        heroLabel = buildString {
            append(formatPeriodSpan(from, to))
            append(" · ")
            append(coveredDays)
            append(if (coveredDays == 1L) " day" else " days")
        },
        badges = if (mpesa) {
            insightBadges(
                fees = fees.total,
                previousFees = feeSummary(previousTxs).total,
                hasPrior = comparable,
                quietStreak = quietStreak,
                regulars = regulars,
                earned = marks.earnedBadges
            )
        } else {
            emptyList()
        },
        periodBars = periodBars(coveredFrom, to, inflowByDate, outflowByDate),
        isReady = true,
        regularChanges = changeRows,
        priceTrends = if (mpesa) {
            RecurringPatterns.filterTrends(priceTrends(txs, today, zone), marks.recurringChoices)
        } else {
            emptyList()
        },
        spendSlices = categorySpend
            .filter { it.value > 0.5 }
            .entries
            .sortedByDescending { it.value }
            .map { SpendSlice(it.key, it.value) },
        categoryChanges = if (mpesa && comparable) {
            categoryChanges(categorySpend, spendByCategory(previousTxs, overrides))
        } else {
            emptyList()
        },
        potentialRecurring = potentialRecurring,
        signals = if (mpesa) ledgerSignals(txs, ActiveRegion.current, today, zone, regulars) else emptyList(),
        railSignals = if (mpesa) railSignals(txs, ActiveRegion.current, today, zone) else emptyList()
    )
}

private fun resolveBounds(
    range: AnalyticsRange,
    today: LocalDate,
    year: Int,
    customStart: LocalDate?,
    customEnd: LocalDate?
): Triple<LocalDate, LocalDate, String> = when (range) {
    AnalyticsRange.THIS_MONTH -> {
        val from = today.withDayOfMonth(1)
        Triple(from, today, "This month · ${formatPeriodSpan(from, today)}")
    }
    AnalyticsRange.DAYS_7 -> {
        val from = today.minusDays(6)
        Triple(from, today, "Last 7 days · ${formatPeriodSpan(from, today)}")
    }
    AnalyticsRange.DAYS_30 -> {
        val from = today.minusDays(29)
        Triple(from, today, "Last 30 days · ${formatPeriodSpan(from, today)}")
    }
    AnalyticsRange.DAYS_90 -> {
        val from = today.minusDays(89)
        Triple(from, today, "Last 90 days · ${formatPeriodSpan(from, today)}")
    }
    AnalyticsRange.THIS_YEAR -> Triple(
        LocalDate.of(today.year, 1, 1),
        today,
        "Year ${today.year}"
    )
    AnalyticsRange.YEAR -> Triple(
        LocalDate.of(year, 1, 1),
        LocalDate.of(year, 12, 31).coerceAtMost(today),
        "Year $year"
    )
    AnalyticsRange.CUSTOM -> {
        val start = customStart ?: today.minusDays(29)
        val end = customEnd ?: today
        Triple(start, end, formatPeriodSpan(start, end))
    }
    AnalyticsRange.ALL -> Triple(LocalDate.of(2010, 1, 1), today, "All time")
}

/**
 * One row's contribution to money in / money out. Own-account moves contribute only an
 * outgoing fee; spends include amount+fee; income is the amount received. Null = skip.
 */
internal fun flowContribution(tx: MpesaTransaction): Pair<Double, Double>? {
    val amount = tx.amount ?: 0.0
    val fee = (tx.cost ?: 0.0).coerceAtLeast(0.0)
    if (isOwnMoneyMove(tx)) {
        return if (tx.type.isOutgoing() && fee > 0.0) 0.0 to fee else null
    }
    if (tx.type.isOutgoing()) {
        val out = amount.coerceAtLeast(0.0) + fee
        return if (out > 0.0) 0.0 to out else null
    }
    return if (amount > 0.0) amount to 0.0 else null
}

internal fun flowByDate(
    txs: List<MpesaTransaction>,
    zone: ZoneId,
    account: WalletAccount
): Pair<Map<LocalDate, Double>, Map<LocalDate, Double>> {
    val inflow = mutableMapOf<LocalDate, Double>()
    val outflow = mutableMapOf<LocalDate, Double>()
    for (tx in txs) {
        val date = tx.localDate(zone)
        if (account == WalletAccount.FULIZA) {
            outflow[date] = (outflow[date] ?: 0.0) + (tx.amount ?: 0.0)
            continue
        }
        val (inn, out) = flowContribution(tx) ?: continue
        if (inn > 0.0) inflow[date] = (inflow[date] ?: 0.0) + inn
        if (out > 0.0) outflow[date] = (outflow[date] ?: 0.0) + out
    }
    return inflow to outflow
}

/**
 * Money: in vs out across the enabled wallets and banks.
 * Fuliza: amount drawn vs access fees. Outstanding stays on the balance, not in these totals.
 */
internal fun flowTotals(
    txs: Iterable<MpesaTransaction>,
    account: WalletAccount
): Pair<Double, Double> {
    if (account == WalletAccount.FULIZA) {
        var drawn = 0.0
        var fees = 0.0
        for (tx in txs) {
            drawn += tx.amount ?: 0.0
            fees += tx.cost ?: 0.0
        }
        return drawn to fees
    }
    var income = 0.0
    var expense = 0.0
    for (tx in txs) {
        val (inn, out) = flowContribution(tx) ?: continue
        income += inn
        expense += out
    }
    return income to expense
}

