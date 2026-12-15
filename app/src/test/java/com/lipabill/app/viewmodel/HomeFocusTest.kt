package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.Ticket
import com.lipabill.app.engage.SpendCategory
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFocusTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-03")
    private val now = today.atTime(9, 0).toInstant(zone).toEpochMilli()

    private fun bill(name: String, due: LocalDate, amount: Double = 15000.0) = RegularPayee(
        key = name, name = name, cadence = Cadence.MONTHLY, typicalAmount = amount,
        monthlyCost = amount, lastPaid = due.minusDays(30), nextDue = due, payments = 4
    )

    private val pass = Ticket(
        id = 42, title = "Concert", venue = "Arena", notes = null, barcodeValue = "X1",
        startsAtMillis = today.atTime(19, 0).toInstant(zone).toEpochMilli()
    )
    private val fast = BudgetStatus(SpendCategory.FOOD, 5000.0, 4500.0, 9000.0, 28, BudgetPace.WATCH)

    private fun focus(
        owed: Double? = null,
        due: LocalDate? = null,
        bills: List<RegularPayee> = emptyList(),
        tickets: List<Ticket> = emptyList(),
        budgets: List<BudgetStatus> = emptyList(),
        checkIn: Boolean = false
    ) = homeFocus(owed, due, bills, tickets, budgets, checkIn, now, zone)

    @Test
    fun nothing_to_say_shows_no_card() {
        assertNull(focus())
        assertNull(focus(bills = listOf(bill("Rent", today.plusDays(4)))))
        assertNull(focus(bills = listOf(bill("Rent", today.minusDays(1)))))
        assertNull(focus(budgets = listOf(fast.copy(pace = BudgetPace.ON_TRACK))))
    }

    @Test
    fun most_important_thing_wins() {
        val bills = listOf(bill("Rent", today.plusDays(2)))
        assertTrue(focus(100.0, today, bills, listOf(pass), listOf(fast), true) is HomeFocus.FulizaDue)
        assertTrue(focus(null, null, bills, listOf(pass), listOf(fast), true) is HomeFocus.BillDue)
        val todayPass = focus(tickets = listOf(pass), budgets = listOf(fast), checkIn = true)
        assertEquals(42L, (todayPass as HomeFocus.PassToday).ticketId)
        assertTrue(focus(budgets = listOf(fast), checkIn = true) is HomeFocus.SpendingFast)
        assertEquals(HomeFocus.CheckIn, focus(checkIn = true))
    }

    @Test
    fun old_or_cleared_fuliza_is_left_out() {
        assertNull(focus(100.0, today.minusDays(4)))
        assertNull(focus(0.0, today))
    }

    @Test
    fun soonest_bill_is_shown() {
        val f = focus(bills = listOf(bill("Rent", today.plusDays(3)), bill("KPLC", today.plusDays(1))))
        assertEquals("KPLC", (f as HomeFocus.BillDue).bill.name)
    }

    @Test
    fun due_timing_reads_plainly() {
        assertEquals("is due today", dueTiming(0))
        assertEquals("is due tomorrow", dueTiming(1))
        assertEquals("is due in 2 days", dueTiming(2))
        assertEquals("was due yesterday", dueTiming(-1))
    }
}
