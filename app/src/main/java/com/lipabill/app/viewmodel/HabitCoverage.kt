package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.engage.autoSpendCategory
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import kotlin.math.roundToInt

/**
 * The habit layer on top of the ledger: what to hold back, which fees were actually
 * seen, whether this cycle is running hot, and the one prompt worth showing today.
 * Pure functions. Nothing here moves money.
 */

data class HabitCover(
    val incomeDay: Int? = null,
    /** ISO date of the last completed daily pulse. */
    val lastPulseDay: String? = null,
    /** Nudge ids already answered or dismissed for their cycle. */
    val dismissed: Set<String> = emptySet(),
    /** Phone keys (last 9 digits) the user said are their own. */
    val ownNumbers: Set<String> = emptySet(),
    /** `goalId|epochMillis|amount` — an intention, not a deposit. */
    val sweepIntentions: Set<String> = emptySet()
)

enum class FeeKind { TRANSFER, WITHDRAW, FULIZA, BANK, OTHER }

enum class FeeState { PARSED, WAIVED, UNKNOWN }

/** One prompt. Home shows at most this, and only when nothing more urgent is due. */
sealed interface HabitNudge {
    val id: String
    val title: String
    val detail: String

    data class Pulse(val pending: Int, val unlabeled: Int) : HabitNudge {
        override val id = "pulse"
        override val title = if (unlabeled > 0) "$pending payments to check. $unlabeled need a label." else "$pending payments to check."
        override val detail = "About a minute."
    }

    data class PayYourself(
        val creditCode: String,
        val credit: Double,
        val goalName: String,
        val suggested: Double
    ) : HabitNudge {
        override val id = "pay:$creditCode"
        override val title = "Salary is in. Move ${suggested.roundToInt()} to $goalName before it mixes with the rest?"
        override val detail = "This does not move the money. It waits for the savings transfer."
    }

    data class Pace(val spent: Double, val typical: Double, override val id: String) : HabitNudge {
        override val title = "Spending is ahead of your usual pace."
        override val detail = "By this point in recent cycles you had spent about ${typical.roundToInt()}. You are at ${spent.roundToInt()}."
    }

    data class Fees(val weekTotal: Double, val count: Int, val unknown: Int, override val id: String) : HabitNudge {
        override val title = "This week's charges: ${weekTotal.roundToInt()} across $count transfers."
        override val detail = if (unknown > 0) {
            "$unknown payments had no fee on the message, so this is a minimum. One bigger send usually costs less than several small ones."
        } else {
            "One bigger send usually costs less than several small ones."
        }
    }

    data class Windfall(
        val creditCode: String,
        val inflow: Double,
        val suggested: Double,
        val goalName: String
    ) : HabitNudge {
        override val id = "windfall:$creditCode"
        override val title = "A ${inflow.roundToInt()} transfer came in that doesn't look like salary."
        override val detail = "Put ${suggested.roundToInt()} on $goalName? Nothing moves until a real savings transfer lands."
    }

    data class Surplus(val category: String, val gap: Double, val goalName: String, override val id: String) : HabitNudge {
        override val title = "$category finished ${gap.roundToInt()} under the limit."
        override val detail = "Leave it, or park it on $goalName when you next move savings."
    }
}

data class HistoryPace(
    val spent: Double,
    val typical: Double,
    val elapsedFraction: Double,
    val hot: Boolean
)

data class MonthReset(
    val win: String,
    val leak: String,
    val suggestion: String
)

fun nextIncomeDate(today: LocalDate, incomeDay: Int): LocalDate {
    val day = incomeDay.coerceIn(1, 31)
    fun on(month: YearMonth) = month.atDay(day.coerceAtMost(month.lengthOfMonth()))
    val thisMonth = on(YearMonth.from(today))
    return if (thisMonth.isAfter(today)) thisMonth else on(YearMonth.from(today).plusMonths(1))
}

/** Confirmed bills reserve the largest of the last three payments. Guesses keep the typical amount. */
fun reservedBillAmount(regular: RegularPayee, confirmed: Boolean): Double {
    if (!confirmed) return regular.typicalAmount
    val recent = regular.recentAmounts.takeLast(3).filter { it > 0.0 }
    return if (recent.isEmpty()) regular.typicalAmount else recent.max()
}

fun goalHoldsBack(goal: SavingsGoal): Boolean = goal.reserveInSafeToSpend ?: (goal.deadline != null)

/**
 * Amount to keep out of safe-to-spend for this goal until the window ends.
 * An explicit per-cycle reserve wins. Otherwise a deadline goal holds the weekly
 * rate times the weeks left until payday, and never more than the room left.
 */
fun goalHold(progress: GoalProgress, daysUntilWindowEnd: Int): Double {
    if (!goalHoldsBack(progress.goal) || progress.done) return 0.0
    val room = (progress.goal.target - progress.saved).coerceAtLeast(0.0)
    if (room <= 0.0) return 0.0
    progress.goal.reservedPerCycle?.takeIf { it > 0.0 }?.let { return minOf(it, room) }
    val perWeek = progress.perWeekNeeded ?: return 0.0
    val weeks = (daysUntilWindowEnd / 7.0).coerceAtLeast(1.0)
    return minOf(perWeek * weeks, room)
}

fun markOwnNumbers(txs: List<MpesaTransaction>, ownNumbers: Set<String>): List<MpesaTransaction> {
    if (ownNumbers.isEmpty()) return txs
    val keys = ownNumbers.mapNotNull { phoneKey(it) }.toSet()
    if (keys.isEmpty()) return txs
    return txs.map { tx ->
        val phone = phoneKey(tx.counterpartyPhone) ?: phoneKey(tx.counterpartyName)
        if (phone != null && phone in keys) tx.copy(ownTransfer = true) else tx
    }
}

fun feeState(tx: MpesaTransaction): FeeState? {
    if (tx.type == TransactionType.REVERSED || tx.ownTransfer) return null
    val counts = tx.type.isOutgoing() || tx.type == TransactionType.FULIZA
    if (!counts || (tx.amount ?: 0.0) <= 0.0) return null
    return when {
        tx.cost == null -> FeeState.UNKNOWN
        tx.cost <= 0.0 -> FeeState.WAIVED
        else -> FeeState.PARSED
    }
}

fun feeKind(tx: MpesaTransaction): FeeKind = when (tx.type) {
    TransactionType.WITHDRAW -> FeeKind.WITHDRAW
    TransactionType.FULIZA -> FeeKind.FULIZA
    TransactionType.SENT, TransactionType.POCHI -> FeeKind.TRANSFER
    TransactionType.DEPOSIT -> FeeKind.BANK
    else -> FeeKind.OTHER
}

/** Person-to-person and cash-out stay unlabelled until the user answers. Strong bill sends do not. */
fun isUnreviewedPersonOrCash(type: TransactionType, name: String?): Boolean {
    if (type == TransactionType.WITHDRAW) return true
    if (type != TransactionType.SENT && type != TransactionType.POCHI) return false
    return autoSpendCategory(type, name) == SpendCategory.PEOPLE
}

private fun isPaceSpend(tx: MpesaTransaction): Boolean =
    !tx.ownTransfer &&
        tx.type != TransactionType.REVERSED &&
        tx.type.isOutgoing() &&
        tx.type != TransactionType.SAVINGS &&
        tx.type != TransactionType.FULIZA &&
        tx.type != TransactionType.WITHDRAW &&
        (tx.amount ?: 0.0) > 0.0

private fun spentBetween(
    txs: List<MpesaTransaction>,
    start: LocalDate,
    end: LocalDate,
    zone: ZoneId
): Double = txs.sumOf { tx ->
    if (!isPaceSpend(tx)) return@sumOf 0.0
    val day = tx.localDate(zone)
    if (day.isBefore(start) || day.isAfter(end)) 0.0 else tx.amount ?: 0.0
}

fun historyPace(
    txs: List<MpesaTransaction>,
    today: LocalDate,
    cycleStart: LocalDate,
    cycleEnd: LocalDate,
    zone: ZoneId
): HistoryPace? {
    val length = (ChronoUnit.DAYS.between(cycleStart, cycleEnd) + 1).toInt().coerceAtLeast(1)
    val elapsed = (ChronoUnit.DAYS.between(cycleStart, today) + 1).toInt().coerceIn(1, length)
    val fraction = elapsed.toDouble() / length
    val spentNow = spentBetween(txs, cycleStart, today, zone)
    val priors = (1..3).map { step ->
        val start = cycleStart.minusDays(step.toLong() * length)
        val sliceEnd = start.plusDays((elapsed - 1).toLong())
        val fullEnd = start.plusDays((length - 1).toLong())
        val hadActivity = txs.any { tx ->
            val day = tx.localDate(zone)
            !day.isBefore(start) && !day.isAfter(fullEnd)
        }
        if (!hadActivity) null else spentBetween(txs, start, sliceEnd, zone)
    }.filterNotNull()
    if (priors.size < 2) return null
    val sorted = priors.sorted()
    val typical = sorted[sorted.size / 2]
    val hot = fraction in 0.30..0.80 && typical >= 1.0 && spentNow > typical * 1.25
    return HistoryPace(spentNow, typical, fraction, hot)
}

private fun isIncomeCredit(tx: MpesaTransaction): Boolean =
    !tx.ownTransfer &&
        tx.type != TransactionType.REVERSED &&
        (tx.type == TransactionType.RECEIVED || tx.type == TransactionType.DEPOSIT) &&
        (tx.amount ?: 0.0) > 0.0

private val PAYROLL = listOf("payroll", "salary", "salaries", "wages", "payslip", "pay slip", "stipend")

fun looksLikeSalary(
    tx: MpesaTransaction,
    payday: LocalDate?,
    incomeDay: Int?,
    today: LocalDate,
    zone: ZoneId
): Boolean {
    if (!isIncomeCredit(tx)) return false
    val day = tx.localDate(zone)
    val name = tx.counterpartyName?.lowercase().orEmpty()
    if (PAYROLL.any { name.contains(it) }) return day == today
    val nearPayday = payday != null && kotlin.math.abs(ChronoUnit.DAYS.between(day, payday)) <= 2
    val nearIncome = incomeDay != null && kotlin.math.abs(day.dayOfMonth - incomeDay) <= 2
    return (nearPayday || nearIncome) && day == today
}

data class SweepSuggestion(val goal: GoalProgress, val amount: Double)

fun sweepSuggestion(credit: Double, goals: List<GoalProgress>, fraction: Double): SweepSuggestion? {
    val open = goals.filter { !it.done && (it.goal.target - it.saved) > 1.0 }
    val goal = open.firstOrNull { it.goal.paydaySweep == "fixed" || it.goal.paydaySweep == "percent" }
        ?: open.firstOrNull { it.goal.deadline != null }
        ?: open.firstOrNull()
        ?: return null
    val raw = when (goal.goal.paydaySweep) {
        "fixed" -> goal.goal.sweepAmount ?: (credit * fraction)
        "percent" -> credit * ((goal.goal.sweepPercent ?: (fraction * 100)) / 100.0)
        else -> credit * fraction
    }
    val amount = raw.coerceIn(1.0, (goal.goal.target - goal.saved).coerceAtLeast(0.0))
    if (amount < 1.0 || credit < 1.0) return null
    return SweepSuggestion(goal, amount)
}

fun goalAwaitingSweep(goalId: String, intentions: Set<String>, ledger: Iterable<MpesaTransaction>): Boolean =
    intentions.any { raw ->
        val parts = raw.split('|')
        if (parts.size < 2 || parts[0] != goalId) return@any false
        val at = parts[1].toLongOrNull() ?: return@any false
        ledger.none { it.type == TransactionType.SAVINGS && it.timestampMillis >= at && (it.amount ?: 0.0) > 0.0 }
    }

fun weeklyRate(progress: GoalProgress, ledger: List<MpesaTransaction>, today: LocalDate, zone: ZoneId): Double? {
    progress.perWeekNeeded?.let { return it }
    val since = progress.goal.createdAtMillis
    val transfers = ledger.filter {
        it.type == TransactionType.SAVINGS && it.timestampMillis >= since && (it.amount ?: 0.0) > 0.0
    }
    if (transfers.isEmpty()) return null
    val weeks = (ChronoUnit.DAYS.between(
        java.time.Instant.ofEpochMilli(since).atZone(zone).toLocalDate(),
        today
    ) / 7.0).coerceAtLeast(1.0)
    val rate = transfers.sumOf { it.amount ?: 0.0 } / weeks
    return rate.takeIf { it >= 1.0 }
}

/** Whole days this amount represents on the first goal that has a real weekly rate. */
fun goalDayImpact(
    amount: Double,
    goals: List<GoalProgress>,
    ledger: List<MpesaTransaction>,
    today: LocalDate,
    zone: ZoneId
): Pair<String, Int>? {
    if (amount < 1.0) return null
    for (progress in goals) {
        if (progress.done) continue
        val rate = weeklyRate(progress, ledger, today, zone) ?: continue
        val days = (amount / (rate / 7.0)).roundToInt()
        if (days >= 1) return progress.goal.name to days
    }
    return null
}

fun monthReset(
    budgets: List<BudgetStatus>,
    now: Map<SpendCategory, Double>,
    before: Map<SpendCategory, Double>,
    fees: Double,
    moneyOut: Double,
    goals: List<GoalProgress>,
    quietDays: Int
): MonthReset? {
    if (now.isEmpty() && before.isEmpty() && budgets.isEmpty()) return null
    val under = budgets.filter { it.spent < it.limit * 0.9 && it.spent > 0.0 }.maxByOrNull { it.limit - it.spent }
    val win = when {
        under != null -> "You kept ${under.category.label} under the line, with ${(under.limit - under.spent).roundToInt()} still in it."
        quietDays >= 8 -> "$quietDays quieter days with no spend."
        else -> "You have a full month of history to look at."
    }
    val jump = (now.keys + before.keys).map { category ->
        category to ((now[category] ?: 0.0) - (before[category] ?: 0.0))
    }.filter { it.second > 1.0 }.maxByOrNull { it.second }
    val feeLeak = moneyOut > 0.0 && fees / moneyOut >= 0.08
    val leak = when {
        feeLeak -> "Fees took ${(fees / moneyOut * 100).roundToInt()}% of what went out."
        jump != null -> "${jump.first.label} was up ${jump.second.roundToInt()} on the month before."
        else -> "No single category ran away."
    }
    val twice = budgets.firstOrNull { budget ->
        val earlier = before[budget.category] ?: 0.0
        earlier > budget.limit && budget.spent > budget.limit
    }
    val behind = goals.firstOrNull { !it.done && it.perWeekNeeded != null }
    val suggestion = when {
        twice != null -> {
            val higher = maxOf(twice.spent, before[twice.category] ?: 0.0)
            val next = (higher * 1.10).roundToInt()
            "Try a ${twice.category.label} limit of $next, about 10% above the higher of the last two months."
        }
        feeLeak -> "Try a week with no cash-out fee. Fewer, larger withdrawals usually cost less."
        behind != null -> "Set aside ${behind.perWeekNeeded!!.roundToInt()} a week for ${behind.goal.name}."
        else -> "Leave the limits as they are this month."
    }
    return MonthReset(win, leak, suggestion)
}

fun pickHabitNudge(
    txs: List<MpesaTransaction>,
    today: LocalDate,
    zone: ZoneId,
    goals: List<GoalProgress>,
    budgets: List<BudgetStatus>,
    payday: LocalDate?,
    incomeDay: Int?,
    cycleStart: LocalDate,
    cycleEnd: LocalDate,
    cover: HabitCover,
    overrides: Map<String, String>
): HabitNudge? {
    val pulseId = "pulse:$today"
    if (pulseId !in cover.dismissed && cover.lastPulseDay != today.toString()) {
        val yesterday = today.minusDays(1)
        val fresh = txs.filter { tx ->
            val day = tx.localDate(zone)
            !day.isBefore(yesterday) && !day.isAfter(today) && tx.type != TransactionType.REVERSED
        }
        if (fresh.isNotEmpty()) {
            val unlabeled = fresh.count { tx ->
                val key = payeeKey(tx)
                val marked = key != null && overrides.containsKey(key)
                !marked && isUnreviewedPersonOrCash(tx.type, tx.counterpartyName)
            }
            return HabitNudge.Pulse(fresh.size.coerceAtMost(5), unlabeled)
        }
    }

    val salary = txs
        .filter { looksLikeSalary(it, payday, incomeDay, today, zone) }
        .maxByOrNull { it.amount ?: 0.0 }
    if (salary != null && "pay:${salary.code}" !in cover.dismissed) {
        sweepSuggestion(salary.amount ?: 0.0, goals, 0.10)?.let { suggestion ->
            return HabitNudge.PayYourself(salary.code, salary.amount ?: 0.0, suggestion.goal.goal.name, suggestion.amount)
        }
    }

    historyPace(txs, today, cycleStart, cycleEnd, zone)?.takeIf { it.hot }?.let { pace ->
        val budgetHot = budgets.any { it.pace != BudgetPace.ON_TRACK }
        if (!budgetHot && "pace:${YearMonth.from(today)}" !in cover.dismissed) {
            return HabitNudge.Pace(pace.spent, pace.typical, "pace:${YearMonth.from(today)}")
        }
    }

    val weekFields = WeekFields.ISO
    val weekId = "fees:${today.get(weekFields.weekBasedYear())}-W${today.get(weekFields.weekOfWeekBasedYear())}"
    if (weekId !in cover.dismissed) {
        val weekStart = today.with(weekFields.dayOfWeek(), 1)
        val weekTx = txs.filter { tx ->
            val day = tx.localDate(zone)
            !day.isBefore(weekStart) && !day.isAfter(today)
        }
        val parsed = weekTx.filter { feeState(it) == FeeState.PARSED }
        val weekTotal = parsed.sumOf { it.cost ?: 0.0 }
        val unknown = weekTx.count { feeState(it) == FeeState.UNKNOWN }
        val median = (1..4).map { step ->
            val start = weekStart.minusWeeks(step.toLong())
            val end = start.plusDays(6)
            txs.filter { tx ->
                val day = tx.localDate(zone)
                !day.isBefore(start) && !day.isAfter(end) && feeState(tx) == FeeState.PARSED
            }.sumOf { it.cost ?: 0.0 }
        }.sorted().let { it[it.size / 2] }
        if (parsed.size >= 3 && weekTotal >= 1.0 && median >= 1.0 && weekTotal >= median * 1.5) {
            return HabitNudge.Fees(weekTotal, parsed.size, unknown, weekId)
        }
    }

    val windfall = txs
        .filter { tx ->
            tx.localDate(zone) == today && isIncomeCredit(tx) && !looksLikeSalary(tx, payday, incomeDay, today, zone)
        }
        .maxByOrNull { it.amount ?: 0.0 }
    if (windfall != null && "windfall:${windfall.code}" !in cover.dismissed) {
        val everyday = txs.filter { isIncomeCredit(it) && it.code != windfall.code }.mapNotNull { it.amount }.sorted()
        val typical = if (everyday.isEmpty()) 0.0 else everyday[everyday.size / 2]
        val amount = windfall.amount ?: 0.0
        if (typical >= 1.0 && amount >= typical * 2) {
            sweepSuggestion(amount, goals, 0.30)?.let { suggestion ->
                return HabitNudge.Windfall(windfall.code, amount, suggestion.amount, suggestion.goal.goal.name)
            }
        }
    }

    if (today == cycleEnd && "surplus:${YearMonth.from(today)}" !in cover.dismissed) {
        val gap = budgets
            .filter { it.spent > 0.0 && it.spent < it.limit * 0.9 && (it.limit - it.spent) >= 1.0 }
            .maxByOrNull { it.limit - it.spent }
        val goal = goals.firstOrNull { !it.done }
        if (gap != null && goal != null) {
            return HabitNudge.Surplus(
                gap.category.label,
                gap.limit - gap.spent,
                goal.goal.name,
                "surplus:${YearMonth.from(today)}"
            )
        }
    }
    return null
}

/** Cycle that safe-to-spend is already using: payday window, income day, or the calendar month. */
fun cycleBounds(today: LocalDate, payday: LocalDate?, incomeDay: Int?): Pair<LocalDate, LocalDate> {
    val end = payday ?: incomeDay?.let { nextIncomeDate(today, it) } ?: YearMonth.from(today).atEndOfMonth()
    val start = when {
        payday != null -> {
            val prev = payday.minusMonths(1)
            if (prev.isBefore(today) || prev == today) prev.plusDays(1) else today.withDayOfMonth(1)
        }
        incomeDay != null -> end.minusMonths(1).plusDays(1)
        else -> today.withDayOfMonth(1)
    }
    val safeStart = if (start.isAfter(today)) today.withDayOfMonth(1) else start
    return safeStart to end
}
