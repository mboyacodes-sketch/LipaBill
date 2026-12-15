package com.lipabill.app.viewmodel

import com.lipabill.app.data.foldMerchantName
import com.lipabill.app.data.foldPayeeName as foldPayeeKey
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.localDate
import com.lipabill.app.engage.CategoryMatcher
import com.lipabill.app.engage.CategoryRules
import com.lipabill.app.ui.util.formatKsh
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToLong

/** "original transaction QK12ABC34D in favour of ... has been reversed". */
private val REVERSED_ORIGINAL = Regex(
    "(?:original|reversal\\s+of)\\s+transaction\\s+([A-Z0-9]{8,12})",
    RegexOption.IGNORE_CASE
)

/** Code of the payment a reversal undid. Null for anything that is not a reversal. */
fun reversedOriginalCode(tx: MpesaTransaction): String? {
    if (tx.type != TransactionType.REVERSED) return null
    return REVERSED_ORIGINAL.find(tx.rawBody)?.groupValues?.get(1)?.uppercase(Locale.US)
}

/** Codes of payments that a reversal in [txs] undid. */
fun reversedCodes(txs: Iterable<MpesaTransaction>): Set<String> =
    txs.mapNotNullTo(HashSet()) { reversedOriginalCode(it) }

/**
 * Drops reversals and the payments they undid. Money that came back is neither
 * spend nor income, so it must not inflate either side of the picture.
 */
fun withoutReversals(txs: List<MpesaTransaction>): List<MpesaTransaction> {
    val undone = reversedCodes(txs)
    return txs.filter { tx ->
        tx.type != TransactionType.REVERSED && tx.code.uppercase(Locale.US) !in undone
    }
}

/** Drops reversals and the payments in [undone] (codes from [reversedOriginalCode] of stored reversals). */
fun withoutReversedOriginals(txs: List<MpesaTransaction>, undone: Set<String>): List<MpesaTransaction> =
    if (undone.isEmpty()) txs
    else txs.filter { it.code.uppercase(Locale.US) !in undone }

/**
 * Money moving between the user's own pots: into M-Shwari / Lock Savings and back out,
 * and Fuliza draws that the payment they funded already counts. None of it is income or spend.
 */
fun isOwnMoneyMove(type: TransactionType, counterpartyName: String?): Boolean = when (type) {
    TransactionType.SAVINGS, TransactionType.FULIZA -> true
    TransactionType.DEPOSIT -> counterpartyName?.startsWith("M-Shwari", ignoreCase = true) == true
    else -> false
}

fun isOwnMoneyMove(tx: MpesaTransaction): Boolean =
    tx.ownTransfer || isOwnMoneyMove(tx.type, tx.counterpartyName)

/**
 * Wallet outflow that Insights quiet days / calendars and Habits quiet weeks share:
 * not savings/Fuliza/own deposits; positive outgoing amount.
 */
fun countsAsSpendOutflow(type: TransactionType, counterpartyName: String?, amountPositive: Boolean): Boolean =
    amountPositive && type.isOutgoing() && !isOwnMoneyMove(type, counterpartyName)

data class FeeSummary(
    val total: Double = 0.0,
    val withdrawCount: Int = 0,
    val withdrawFees: Double = 0.0,
    /** Fuliza access fees. The draw itself is not spend. */
    val fulizaFees: Double = 0.0,
    /** Payments whose message named no fee, so [total] is a floor. */
    val unknownCount: Int = 0
) {
    val frictionTotal: Double get() = total + fulizaFees
}

/**
 * Transaction costs on money that went out, plus Fuliza access fees.
 * A missing fee is counted in [FeeSummary.unknownCount], never treated as zero.
 * An explicit zero is a waiver.
 */
fun feeSummary(txs: Iterable<MpesaTransaction>): FeeSummary {
    var total = 0.0
    var withdrawCount = 0
    var withdrawFees = 0.0
    var fulizaFees = 0.0
    var unknownCount = 0
    for (tx in txs) {
        val state = feeState(tx) ?: continue
        when (state) {
            FeeState.UNKNOWN -> unknownCount++
            FeeState.WAIVED -> Unit
            FeeState.PARSED -> {
                val cost = tx.cost ?: 0.0
                if (tx.type == TransactionType.FULIZA) {
                    fulizaFees += cost
                } else {
                    total += cost
                    if (tx.type == TransactionType.WITHDRAW) {
                        withdrawCount++
                        withdrawFees += cost
                    }
                }
            }
        }
    }
    return FeeSummary(total, withdrawCount, withdrawFees, fulizaFees, unknownCount)
}

/**
 * Stable key for the same payee across SMS wording.
 * Prefers a canonical phone so named and phone-only sends collapse; otherwise a folded
 * merchant name (placeholders and branch suffixes stripped).
 */
fun payeeKey(tx: MpesaTransaction): String? {
    phoneKey(tx.counterpartyPhone)?.let { return "tel:$it" }
    val name = tx.counterpartyName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    phoneKey(name)?.let { return "tel:$it" }
    return foldPayeeName(name)
}

/** Same identity as [payeeKey] for DAO link rows (no full transaction needed). */
fun payeeKey(name: String?, phone: String?): String? {
    phoneKey(phone)?.let { return "tel:$it" }
    val trimmed = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    phoneKey(trimmed)?.let { return "tel:$it" }
    return foldPayeeName(trimmed)
}

/** Ids whose folded payee identity matches [key] (case-insensitive). */
fun idsMatchingPayeeKey(
    rows: List<com.lipabill.app.data.local.dao.PayeeLinkRow>,
    key: String
): List<Long> {
    if (key.isBlank()) return emptyList()
    return rows.mapNotNull { row ->
        val rowKey = payeeKey(row.counterpartyName, row.counterpartyPhone) ?: return@mapNotNull null
        if (rowKey.equals(key, ignoreCase = true)) row.id else null
    }
}

/** Stable merchant key; lives in data, re-exported so Insights tests keep calling this package. */
fun foldPayeeName(raw: String): String = foldPayeeKey(raw)

/**
 * Keys that may have been stored for essentials/watched before phone-first identity.
 * Lets an older "landlord" mark still match a now phone-keyed regular.
 */
fun payeeMarkCandidates(tx: MpesaTransaction, key: String = payeeKey(tx).orEmpty()): Set<String> =
    payeeMarkCandidates(tx.counterpartyName, tx.counterpartyPhone, key)

/** Same candidate set for Habits / challenge rows that only carry name + phone. */
fun payeeMarkCandidates(
    name: String?,
    phone: String?,
    key: String = payeeKey(name, phone).orEmpty()
): Set<String> {
    val out = linkedSetOf<String>()
    if (key.isNotEmpty()) out += key
    foldMerchantName(name)?.let { out += it }
    name?.let { out += foldPayeeName(it) }
    phoneKey(phone)?.let { out += "tel:$it" }
    phone?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }?.let { out += "tel:$it" }
    return out
}

/** True when any stored mark key overlaps [payeeMarkCandidates] for this party. */
fun markedPayee(name: String?, phone: String?, marks: Set<String>): Boolean =
    marks.isNotEmpty() && payeeMarkCandidates(name, phone).any { it in marks }

private fun marked(candidates: Set<String>, marks: Set<String>): Boolean =
    marks.isNotEmpty() && candidates.any { it in marks }

internal fun payeeName(tx: MpesaTransaction): String =
    tx.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
        ?: tx.counterpartyPhone?.trim()?.takeIf { it.isNotEmpty() }
        ?: "Unknown"

/**
 * Shop, bill or company — not a person you Send Money to.
 * Same rules as Coming Up regulars; Insights uses this to split people vs business spend.
 */
fun isBusinessPayee(tx: MpesaTransaction): Boolean {
    if (tx.type == TransactionType.AIRTIME) return true
    val key = payeeKey(tx) ?: return tx.type == TransactionType.PAYBILL ||
        tx.type == TransactionType.BUY_GOODS
    return isBusinessLikeRegular(payeeName(tx), key, tx.type)
}

enum class Cadence(val days: Int, val label: String) {
    WEEKLY(7, "Weekly"),
    FORTNIGHTLY(14, "Every 2 weeks"),
    MONTHLY(30, "Monthly"),
    QUARTERLY(91, "Every 3 months")
}

data class RegularPayee(
    val key: String,
    val name: String,
    val cadence: Cadence,
    val typicalAmount: Double,
    val monthlyCost: Double,
    val lastPaid: LocalDate,
    val nextDue: LocalDate,
    val payments: Int,
    val essential: Boolean = false,
    val watched: Boolean = false,
    /** Day totals, oldest first. Confirmed bills reserve the max of the last three. */
    val recentAmounts: List<Double> = emptyList()
)

/** Payees that can be regular bills. Airtime is habit noise, not a bill. */
private val REGULAR_TYPES = setOf(
    TransactionType.SENT,
    TransactionType.PAYBILL,
    TransactionType.BUY_GOODS,
    TransactionType.POCHI
)

/**
 * Clear corporate / bill cues for Send Money and Pochi.
 * Place names like "kenya" / "nairobi" alone are not enough — they appear in personal names.
 */
private val STRONG_BUSINESS_TOKENS = setOf(
    "ltd", "limited", "plc", "llc", "inc", "corp", "company", "holdings",
    "bank", "insurance", "assurance", "sacco", "cooperative", "co-operative",
    "safaricom", "airtel", "telkom",
    "kplc", "nwasco", "sewerage",
    // "water" / "power" / "church" alone hit personal names (Mary Water) — use phrases.
    "dstv", "gotv", "showmax", "netflix", "zuku", "jamii", "faiba", "liquid",
    "paybill", "till", "supermarket", "mall", "hotel", "hospital", "clinic",
    "school", "academy", "university", "college", "ministry",
    "landlord", "rent", "estate", "apartments", "housing", "homes", "properties"
)

/** Phrases matched anywhere in the folded name. */
private val BUSINESS_PHRASES = listOf(
    "kenya power", "nairobi water", "water and sewerage", "water company",
    "power company", "co-operative", "real estate", "baptist church", "catholic church",
    "ack church", "pcea", "full gospel"
)

/** Single-token brands that look like a name otherwise. */
private val BUSINESS_BRANDS = setOf(
    "netflix", "showmax", "dstv", "gotv", "zuku", "faiba", "jumia", "glovo",
    // Ride brands as exact tokens only — "little jane" must not become a bill.
    "uber", "bolt", "little cab", "startimes", "azam", "canal", "youtube", "spotify",
    "google", "apple", "microsoft", "amazon", "paypal", "m-pesa", "mpesa"
)

/** Tokens that look like a bill/subscription — not a variable till basket. */
private val BILL_LIKE_TOKENS = STRONG_BUSINESS_TOKENS - setOf(
    "mall", "hotel", "supermarket", "till", "clinic", "hospital"
)

/**
 * Short-history (two-day) regulars are for Paybill / clear bill cues, not BUY_GOODS tills
 * whose amounts wobble with the basket.
 */
fun isStrongBillLike(name: String, key: String, type: TransactionType): Boolean {
    if (type == TransactionType.PAYBILL) return true
    if (key.startsWith("bill:")) return true
    val folded = foldMerchantName(name) ?: name.trim().lowercase(Locale.US)
    if (folded.isEmpty()) return false
    if (BUSINESS_BRANDS.any { folded == it || folded.startsWith("$it ") }) return true
    if (BUSINESS_PHRASES.any { folded.contains(it) }) return true
    val tokens = folded.split(Regex("[\\s./\\-_]+")).filter { it.isNotBlank() }
    return tokens.any { it in BILL_LIKE_TOKENS }
}

/**
 * Coming-up / regulars should surface bills and subscriptions (usually month to month),
 * not family and friends. Till and Paybill are always businesses. Send Money / Pochi
 * need a clear corporate cue (Ltd, landlord, brand, known utility) — a phone number,
 * a digit in the name, or "Kenya"/"Nairobi" alone is not enough.
 */
fun isBusinessLikeRegular(
    name: String,
    key: String,
    type: TransactionType
): Boolean {
    if (type == TransactionType.PAYBILL || type == TransactionType.BUY_GOODS) return true
    if (key.startsWith("bill:") || key.startsWith("till:")) return true
    val folded = foldMerchantName(name) ?: name.trim().lowercase(Locale.US)
    if (folded.isEmpty()) return false
    if (BUSINESS_BRANDS.any { folded == it || folded.startsWith("$it ") }) return true
    if (BUSINESS_PHRASES.any { folded.contains(it) }) return true
    val tokens = folded.split(Regex("[\\s./\\-_]+")).filter { it.isNotBlank() }
    return tokens.any { it in STRONG_BUSINESS_TOKENS }
}

private fun cadenceFor(medianDays: Long): Cadence? = when (medianDays) {
    in 4L..10L -> Cadence.WEEKLY
    in 11L..20L -> Cadence.FORTNIGHTLY
    in 21L..45L -> Cadence.MONTHLY
    in 75L..105L -> Cadence.QUARTERLY
    else -> null
}

private fun List<Double>.median(): Double {
    val sorted = sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
}

private fun amountsStable(amounts: List<Double>, typical: Double): Boolean {
    if (amounts.isEmpty() || typical <= 0.0) return false
    val slack = max(typical * 0.15, 50.0)
    return amounts.all { abs(it - typical) <= slack }
}

/**
 * Bills and standing payments: the same business payee, a similar amount, on a steady rhythm
 * across the whole ledger. People you send money to are left out — Coming up is for
 * subscriptions and scheduled business payments (usually month to month). Several payments
 * on one day count as one. Three+ distinct days is the normal path: most gaps close to the
 * typical gap and most amounts close to the typical amount (a shop with changing baskets is
 * a habit, not a regular). Two days still qualify when the gap maps to a cadence and the
 * amounts stay close (short SMS history). Needs a payment recent enough that the rhythm has
 * not stopped. Most expensive per month first.
 */
fun detectRegulars(
    txs: Iterable<MpesaTransaction>,
    zone: ZoneId,
    today: LocalDate,
    essentials: Set<String> = emptySet(),
    watched: Set<String> = emptySet(),
    minPayments: Int = 3
): List<RegularPayee> {
    val byPayee = txs
        .filter { it.type in REGULAR_TYPES && !it.ownTransfer && (it.amount ?: 0.0) > 0.0 }
        .groupBy { payeeKey(it) }
    val regulars = mutableListOf<RegularPayee>()
    for ((key, payments) in byPayee) {
        if (key == null) continue
        val ordered = payments.sortedBy { it.timestampMillis }
        // Prefer a named SMS over a later phone-only row for display + legacy marks.
        val named = ordered.lastOrNull { !it.counterpartyName.isNullOrBlank() } ?: ordered.last()
        val displayName = payeeName(named)
        if (!isBusinessLikeRegular(displayName, key, named.type)) continue
        val byDay = ordered
            .groupBy { it.localDate(zone) }
            .mapValues { (_, list) -> list.sumOf { it.amount ?: 0.0 } }
            .toSortedMap()
        val dates = byDay.keys.toList()
        if (dates.size < 2) continue
        val amounts = byDay.values.toList()
        val typical = amounts.median()
        val gaps = dates.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }
        val typicalGap = gaps.map { it.toDouble() }.median().roundToLong()
        val cadence = cadenceFor(typicalGap) ?: continue
        val shortHistory = dates.size < minPayments
        if (shortHistory) {
            // Two similar pays on a known rhythm still count when history is thin —
            // but only for Paybill / strong bill cues, not variable till baskets.
            if (dates.size != 2 || !amountsStable(amounts, typical)) continue
            if (!isStrongBillLike(displayName, key, named.type)) continue
        } else {
            val tolerance = max(2.0, typicalGap * 0.35)
            val steady = gaps.count { abs(it - typicalGap) <= tolerance }
            if (steady < ceil(gaps.size * 2.0 / 3.0)) continue
            // BUY_GOODS baskets vary; require near-stable amounts. Bills keep the wider slack.
            val amountSlack = if (named.type == TransactionType.BUY_GOODS) 0.15 else 0.4
            val amountTolerance = max(50.0, typical * amountSlack)
            val similar = amounts.count { abs(it - typical) <= amountTolerance }
            if (similar < ceil(amounts.size * 2.0 / 3.0)) continue
        }
        val lastPaid = dates.last()
        if (ChronoUnit.DAYS.between(lastPaid, today) > typicalGap * 2 + 3) continue
        val markKeys = ordered.flatMapTo(linkedSetOf()) { payeeMarkCandidates(it, key) }
        regulars += RegularPayee(
            key = key,
            name = displayName,
            cadence = cadence,
            typicalAmount = typical,
            monthlyCost = typical * (365.25 / 12.0) / cadence.days,
            lastPaid = lastPaid,
            nextDue = lastPaid.plusDays(typicalGap),
            payments = dates.size,
            essential = marked(markKeys, essentials),
            watched = marked(markKeys, watched),
            recentAmounts = amounts.takeLast(3)
        )
    }
    return regulars.sortedByDescending { it.monthlyCost }
}

fun regularCadenceCopy(regular: RegularPayee, today: LocalDate): String {
    val due = regular.nextDue
    val timing = when {
        due.isBefore(today) -> "was due ${busiestDayLabel(due)}"
        due == today -> "due today"
        else -> "next ~${busiestDayLabel(due)}"
    }
    return "${regular.cadence.label} · $timing"
}

data class SpendingHabit(
    val name: String,
    /** Separate days with a payment there. */
    val visits: Int,
    val total: Double
)

/** Shops and merchants. People, airtime and cash are not habits to pause. */
private val HABIT_TYPES = setOf(
    TransactionType.BUY_GOODS,
    TransactionType.POCHI,
    TransactionType.PAYBILL
)

/** Fewer visits still count as a habit on short analytics ranges. */
fun habitMinVisits(dayCount: Long): Int = when {
    dayCount <= 14L -> 2
    else -> 3
}

/**
 * The shop visited on the most separate days in the period, outside the regular bills,
 * payees marked essential ([exclude]) and everyday essentials like groceries and power.
 */
fun topHabit(
    txs: Iterable<MpesaTransaction>,
    zone: ZoneId,
    exclude: Set<String> = emptySet(),
    minVisits: Int = 3
): SpendingHabit? =
    txs
        .filter { it.type in HABIT_TYPES && (it.amount ?: 0.0) > 0.0 }
        .filterNot { CategoryMatcher.matches(CategoryRules.everydayEssentials, it.counterpartyName) }
        .groupBy { payeeKey(it) }
        .filterKeys { it != null && it !in exclude }
        .map { (_, list) ->
            SpendingHabit(
                name = payeeName(list.maxBy { it.timestampMillis }),
                visits = list.map { it.localDate(zone) }
                    .distinct()
                    .size,
                total = list.sumOf { it.amount ?: 0.0 }
            )
        }
        .filter { it.visits >= minVisits }
        .maxWithOrNull(compareBy<SpendingHabit> { it.visits }.thenBy { it.total })

/** "You kept KES X more than the period before." Null when there is nothing to compare. */
fun keptHeadline(net: Double, previousNet: Double, hasPrior: Boolean): String? {
    if (!hasPrior) return null
    val diff = net - previousNet
    return when {
        abs(diff) < 1.0 -> "You kept about the same as the period before."
        diff > 0 -> "You kept ${formatKsh(diff)} more than the period before."
        else -> "You kept ${formatKsh(-diff)} less than the period before."
    }
}

data class InsightBadge(
    val id: String,
    val name: String,
    val mark: String,
    val earned: Boolean
)

const val BADGE_FEE_CUT = "fee_cut"
const val BADGE_QUIET_30 = "quiet_30"
const val BADGE_REGULARS_REVIEWED = "regulars_reviewed"

/**
 * Badges for things that actually help: paying less in fees than the stretch before,
 * 30 days in a row with no money out, and deciding on every regular payee.
 * Anything in [earned] stays earned.
 */
fun insightBadges(
    fees: Double,
    previousFees: Double,
    hasPrior: Boolean,
    quietStreak: Int,
    regulars: List<RegularPayee>,
    earned: Set<String>
): List<InsightBadge> {
    val feeCut = BADGE_FEE_CUT in earned || (hasPrior && previousFees > 0.0 && fees < previousFees)
    val quiet = BADGE_QUIET_30 in earned || quietStreak >= 30
    val decided = regulars.count { it.essential || it.watched }
    val reviewed = BADGE_REGULARS_REVIEWED in earned ||
        (regulars.isNotEmpty() && decided == regulars.size)
    return listOf(
        InsightBadge(BADGE_FEE_CUT, "First fee cut", if (feeCut) "1st" else "—", feeCut),
        InsightBadge(BADGE_QUIET_30, "30 quiet days", if (quiet) "30" else "${quietStreak.coerceAtMost(30)}/30", quiet),
        InsightBadge(
            BADGE_REGULARS_REVIEWED,
            "Reviewed all regulars",
            when {
                reviewed -> "All"
                regulars.isEmpty() -> "—"
                else -> "$decided/${regulars.size}"
            },
            reviewed
        )
    )
}

data class PeriodBar(
    val label: String,
    val inflow: Double,
    val outflow: Double
)

private val monthLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
private val monthYearLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", Locale.US)

/**
 * Money in and out per **calendar month** for stretches longer than a month, or per year when
 * the stretch covers more than two years. Empty for short stretches (the day grid covers those).
 *
 * Each bar is a whole YearMonth (1st → end). When [from]/[to] clips a month (e.g. mid-month
 * start on a rolling 90-day pill), only days inside the filter contribute — the bar label is
 * still the calendar month, never a rolling 30-day chunk.
 */
fun periodBars(
    from: LocalDate,
    to: LocalDate,
    inflowByDate: Map<LocalDate, Double>,
    outflowByDate: Map<LocalDate, Double>
): List<PeriodBar> {
    if (ChronoUnit.DAYS.between(from, to) + 1 <= 31) return emptyList()
    val first = YearMonth.from(from)
    val last = YearMonth.from(to)
    val months = ChronoUnit.MONTHS.between(first, last) + 1
    fun inRange(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)
    if (months > 24) {
        return (from.year..to.year).map { year ->
            PeriodBar(
                label = year.toString(),
                inflow = inflowByDate.filterKeys { it.year == year && inRange(it) }.values.sum(),
                outflow = outflowByDate.filterKeys { it.year == year && inRange(it) }.values.sum()
            )
        }
    }
    val spansYears = first.year != last.year
    return generateSequence(first) { it.plusMonths(1) }
        .takeWhile { !it.isAfter(last) }
        .map { month ->
            PeriodBar(
                label = month.format(if (spansYears) monthYearLabel else monthLabel),
                inflow = inflowByDate.filterKeys { YearMonth.from(it) == month && inRange(it) }.values.sum(),
                outflow = outflowByDate.filterKeys { YearMonth.from(it) == month && inRange(it) }.values.sum()
            )
        }
        .toList()
}

/**
 * The last [count] calendar months of money out, ending on [end]'s month.
 * The last bar is the month being looked at. Short stretches still get this
 * chart; [periodBars] stays empty until the selected range itself is longer than a month.
 */
fun recentSpendMonths(
    outflowByDate: Map<LocalDate, Double>,
    end: LocalDate,
    count: Int = 6
): List<PeriodBar> {
    val last = YearMonth.from(end)
    val months = count.coerceIn(1, 12)
    return (months - 1 downTo 0).map { back ->
        val month = last.minusMonths(back.toLong())
        PeriodBar(
            label = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
            inflow = 0.0,
            outflow = outflowByDate.filterKeys { YearMonth.from(it) == month }.values.sum()
        )
    }
}

/** Average money out per day to payees [matches] picks, over the [days] before [beforeMillis]. */
fun averageDailySpend(
    txs: Iterable<MpesaTransaction>,
    beforeMillis: Long,
    days: Int = 28,
    matches: (MpesaTransaction) -> Boolean
): Double {
    val since = beforeMillis - days * 24L * 60L * 60L * 1000L
    val total = txs
        .filter {
            it.timestampMillis in since until beforeMillis &&
                !isOwnMoneyMove(it) &&
                countsAsSpendOutflow(it.type, it.counterpartyName, (it.amount ?: 0.0) > 0.0) &&
                matches(it)
        }
        .sumOf { (it.amount ?: 0.0) + (it.cost ?: 0.0) }
    return total / days
}
