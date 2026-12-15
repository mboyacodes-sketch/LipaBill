package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.Ticket
import com.lipabill.app.data.model.TicketStatus
import com.lipabill.app.data.tickets.intelligence.TodayStage
import com.lipabill.app.data.tickets.intelligence.TodayStages
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The single most important thing on Home right now. Nothing to say means no card. */
sealed interface HomeFocus {
    data class FulizaDue(val outstanding: Double, val daysAway: Long) : HomeFocus
    data class BillDue(val bill: RegularPayee, val daysAway: Long) : HomeFocus
    data class PassToday(val ticketId: Long, val title: String, val status: String) : HomeFocus
    data class SpendingFast(val budget: BudgetStatus) : HomeFocus
    data class Nudge(val nudge: HabitNudge) : HomeFocus
    data object CheckIn : HomeFocus
}

/** Days ahead that Fuliza or a bill is worth mentioning. */
private const val DUE_SOON_DAYS = 3L

/** Fuliza first, then bills, today's pass, spending pace, and last the weekly check-in. */
fun homeFocus(
    fulizaOutstanding: Double?,
    fulizaDue: LocalDate?,
    bills: List<RegularPayee>,
    tickets: List<Ticket>,
    budgets: List<BudgetStatus>,
    checkInReady: Boolean,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    habitNudge: HabitNudge? = null
): HomeFocus? {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    fun daysTo(date: LocalDate) = ChronoUnit.DAYS.between(today, date)

    // A long-past due date is usually an old text about a debt already cleared.
    if (fulizaDue != null && fulizaOutstanding != null && fulizaOutstanding >= 1.0) {
        val days = daysTo(fulizaDue)
        if (days in -DUE_SOON_DAYS..DUE_SOON_DAYS) {
            return HomeFocus.FulizaDue(fulizaOutstanding, days)
        }
    }
    bills
        .filter { daysTo(it.nextDue) in 0..DUE_SOON_DAYS }
        .minWithOrNull(compareBy<RegularPayee> { it.nextDue }.thenByDescending { it.typicalAmount })
        ?.let { return HomeFocus.BillDue(it, daysTo(it.nextDue)) }
    tickets
        .filter { it.isOnDay(zone, today) && it.effectiveStatus(nowMillis, zone) != TicketStatus.USED }
        .mapNotNull { t -> TodayStages.stageOf(t, nowMillis, zone)?.let { t to it } }
        .filter { (_, status) -> status.stage != TodayStage.FINISHED }
        .minByOrNull { (_, status) -> status.startMillis }
        ?.let { (ticket, status) -> return HomeFocus.PassToday(ticket.id, ticket.title, status.pill) }
    if (habitNudge != null && habitNudge !is HabitNudge.Pace) return HomeFocus.Nudge(habitNudge)
    budgets
        .filter { it.pace != BudgetPace.ON_TRACK }
        .maxByOrNull { it.usedFraction }
        ?.let { return HomeFocus.SpendingFast(it) }
    if (habitNudge is HabitNudge.Pace) return HomeFocus.Nudge(habitNudge)
    return if (checkInReady) HomeFocus.CheckIn else null
}

/** "today", "tomorrow", "in 2 days", or "was due yesterday" style timing. */
fun dueTiming(daysAway: Long): String = when {
    daysAway == 0L -> "is due today"
    daysAway == 1L -> "is due tomorrow"
    daysAway > 1L -> "is due in $daysAway days"
    daysAway == -1L -> "was due yesterday"
    else -> "was due ${-daysAway} days ago"
}
