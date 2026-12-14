package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.testTransaction
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RailSignalsTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-11")

    private fun at(date: String, hour: Int = 12, minute: Int = 0): Long =
        LocalDate.parse(date).atTime(hour, minute).toInstant(zone).toEpochMilli()

    private fun row(
        source: MoneySource,
        type: TransactionType,
        amount: Double,
        date: String,
        hour: Int = 12,
        minute: Int = 0,
        name: String? = null,
        cost: Double? = null,
        code: String = "$source$type$date$hour$minute$amount$name"
    ) = testTransaction(
        code = code,
        type = type,
        amount = amount,
        counterpartyName = name,
        timestampMillis = at(date, hour, minute),
        balance = null,
        cost = cost,
        source = source
    )

    private fun signals(txs: List<com.lipabill.app.data.model.MpesaTransaction>) =
        railSignals(txs, AppRegion.KENYA, today, zone)

    private fun hop(day: String = "2026-12-10", payAmount: Double = 4_800.0, payHour: Int = 12, bankFee: Double? = 50.0, payFee: Double? = 40.0) = listOf(
        row(MoneySource.EQUITY, TransactionType.SENT, 5_000.0, day, hour = 10, name = "M-PESA", cost = bankFee, code = "bank$day"),
        row(MoneySource.MPESA, TransactionType.RECEIVED, 5_000.0, day, hour = 10, minute = 5, name = "Equity", code = "in$day"),
        row(MoneySource.MPESA, TransactionType.PAYBILL, payAmount, day, hour = payHour, name = "KPLC", cost = payFee, code = "bill$day")
    )

    @Test
    fun bankToWalletThenABillAddsBothFees() {
        val found = signals(hop()).single { it.title == "Fees on the way to a bill" }
        assertTrue(found.detail.contains("Equity"))
        assertTrue(found.detail.contains("M-PESA"))
        assertTrue(found.detail.contains("KSh 90"))
        assertTrue(found.detail.contains("before a bill"))
    }

    @Test
    fun aBillHoursLaterOrMuchSmallerIsNotTheHop() {
        assertTrue(signals(hop(payHour = 18)).none { it.title == "Fees on the way to a bill" })
        assertTrue(signals(hop(payAmount = 1_000.0)).none { it.title == "Fees on the way to a bill" })
        assertTrue(signals(hop(bankFee = 0.0, payFee = 0.0)).none { it.title == "Fees on the way to a bill" })
    }

    @Test
    fun aBankCopyOfTheSamePaymentIsNotAHop() {
        val twin = listOf(
            row(MoneySource.EQUITY, TransactionType.PAYBILL, 2_000.0, "2026-12-10", hour = 10, name = "M-PESA", cost = 30.0, code = "banktwin"),
            row(MoneySource.MPESA, TransactionType.PAYBILL, 2_000.0, "2026-12-10", hour = 10, minute = 2, name = "NAIVAS", cost = 10.0, code = "wallettwin")
        )
        assertTrue(signals(twin).none { it.title == "Fees on the way to a bill" })
    }

    @Test
    fun paydayThatLeavesTheBankWithinAWeek() {
        val moved = listOf(
            row(MoneySource.EQUITY, TransactionType.RECEIVED, 60_000.0, "2026-12-01", hour = 9, name = "EMPLOYER", code = "pay"),
            row(MoneySource.EQUITY, TransactionType.SENT, 30_000.0, "2026-12-02", hour = 10, name = "M-PESA", cost = 20.0, code = "out"),
            row(MoneySource.MPESA, TransactionType.RECEIVED, 30_000.0, "2026-12-02", hour = 10, minute = 5, name = "Equity", code = "landed")
        )
        val found = signals(moved).single { it.title == "Payday moved to a wallet" }
        assertTrue(found.detail.contains("KSh 30,000"))
        assertTrue(found.detail.contains("KSh 60,000"))
        assertTrue(found.detail.contains("Equity"))
        assertTrue(found.detail.contains("M-PESA"))
        assertTrue(found.detail.contains("1 Dec"))

        val recent = listOf(
            row(MoneySource.EQUITY, TransactionType.RECEIVED, 60_000.0, "2026-12-08", hour = 9, name = "EMPLOYER", code = "soon"),
            row(MoneySource.EQUITY, TransactionType.SENT, 40_000.0, "2026-12-09", hour = 10, name = "M-PESA", code = "soonout"),
            row(MoneySource.MPESA, TransactionType.RECEIVED, 40_000.0, "2026-12-09", hour = 10, minute = 5, name = "Equity", code = "soonin")
        )
        assertTrue(signals(recent).none { it.title == "Payday moved to a wallet" })
    }

    @Test
    fun cashOutFeesWhenTheTwoRailsDiffer() {
        val rows = listOf(
            row(MoneySource.MPESA, TransactionType.WITHDRAW, 1_000.0, "2026-12-08", hour = 10, cost = 30.0, code = "a1"),
            row(MoneySource.MPESA, TransactionType.WITHDRAW, 1_000.0, "2026-12-08", hour = 16, cost = 30.0, code = "a2"),
            row(MoneySource.EQUITY, TransactionType.WITHDRAW, 1_000.0, "2026-12-09", hour = 10, cost = 50.0, code = "b1"),
            row(MoneySource.EQUITY, TransactionType.WITHDRAW, 1_000.0, "2026-12-09", hour = 16, cost = 50.0, code = "b2")
        )
        val found = signals(rows).single { it.title == "Cash-out fees differ" }
        assertTrue(found.detail.contains("about the same"))
        assertTrue(found.detail.contains("KSh 30"))
        assertTrue(found.detail.contains("KSh 50"))
    }

    @Test
    fun cashOutFeesNameTheSmallerAndLargerAmounts() {
        val rows = listOf(
            row(MoneySource.MPESA, TransactionType.WITHDRAW, 800.0, "2026-12-08", hour = 10, cost = 28.0, code = "s1"),
            row(MoneySource.MPESA, TransactionType.WITHDRAW, 800.0, "2026-12-08", hour = 16, cost = 28.0, code = "s2"),
            row(MoneySource.EQUITY, TransactionType.WITHDRAW, 8_000.0, "2026-12-09", hour = 10, cost = 35.0, code = "l1"),
            row(MoneySource.EQUITY, TransactionType.WITHDRAW, 8_000.0, "2026-12-09", hour = 16, cost = 35.0, code = "l2")
        )
        val found = signals(rows).single { it.title == "Cash-out fees differ" }
        assertTrue(found.detail.contains("Smaller M-PESA"))
        assertTrue(found.detail.contains("Larger Equity"))
    }

    @Test
    fun earningRailAndSpendingRail() {
        val rows = listOf(
            row(MoneySource.EQUITY, TransactionType.RECEIVED, 8_000.0, "2026-12-02", name = "EMPLOYER", code = "in"),
            row(MoneySource.MPESA, TransactionType.PAYBILL, 6_000.0, "2026-12-03", name = "KPLC", code = "out")
        )
        val found = signals(rows).single()
        assertEquals("Two rails, two jobs", found.title)
        assertTrue(found.detail.contains("Equity received KSh 8,000"))
        assertTrue(found.detail.contains("M-PESA paid out KSh 6,000"))
    }

    @Test
    fun airtimeShareOfMoneyIn() {
        val rows = mutableListOf(
            row(MoneySource.MPESA, TransactionType.RECEIVED, 10_000.0, "2026-12-01", name = "EMPLOYER", code = "wage")
        )
        repeat(4) { index ->
            rows += row(MoneySource.MPESA, TransactionType.AIRTIME, 250.0, "2026-12-0${index + 2}", code = "air$index")
        }
        val found = signals(rows).single { it.title == "Airtime's share" }
        assertTrue(found.detail.contains("10%"))
        assertTrue(found.detail.contains("KSh 1,000"))
        assertTrue(found.detail.contains("KSh 10,000"))
    }

    @Test
    fun aTransferOntoTheWalletIsNotIncome() {
        val rows = listOf(
            row(MoneySource.EQUITY, TransactionType.SENT, 100_000.0, "2026-12-02", hour = 10, name = "M-PESA", code = "push"),
            row(MoneySource.MPESA, TransactionType.RECEIVED, 100_000.0, "2026-12-02", hour = 10, minute = 5, name = "Equity", code = "pull"),
            row(MoneySource.MPESA, TransactionType.AIRTIME, 250.0, "2026-12-03", code = "a1"),
            row(MoneySource.MPESA, TransactionType.AIRTIME, 250.0, "2026-12-04", code = "a2"),
            row(MoneySource.MPESA, TransactionType.AIRTIME, 250.0, "2026-12-05", code = "a3"),
            row(MoneySource.MPESA, TransactionType.AIRTIME, 250.0, "2026-12-06", code = "a4")
        )
        assertTrue(signals(rows).none { it.title == "Airtime's share" })
    }

    @Test
    fun theFeeTheMoveAndTheCashOutComeFirst() {
        val rows = mutableListOf<com.lipabill.app.data.model.MpesaTransaction>()
        rows += row(MoneySource.EQUITY, TransactionType.RECEIVED, 60_000.0, "2026-12-01", hour = 9, name = "EMPLOYER", code = "pay")
        rows += row(MoneySource.EQUITY, TransactionType.SENT, 30_000.0, "2026-12-02", hour = 10, name = "M-PESA", cost = 20.0, code = "salaryout")
        rows += row(MoneySource.MPESA, TransactionType.RECEIVED, 30_000.0, "2026-12-02", hour = 10, minute = 5, name = "Equity", code = "salaryin")
        rows += hop()
        rows += row(MoneySource.MPESA, TransactionType.WITHDRAW, 1_000.0, "2026-12-08", hour = 10, cost = 30.0, code = "w1")
        rows += row(MoneySource.MPESA, TransactionType.WITHDRAW, 1_000.0, "2026-12-08", hour = 16, cost = 30.0, code = "w2")
        rows += row(MoneySource.EQUITY, TransactionType.WITHDRAW, 1_000.0, "2026-12-09", hour = 10, cost = 50.0, code = "e1")
        rows += row(MoneySource.EQUITY, TransactionType.WITHDRAW, 1_000.0, "2026-12-09", hour = 16, cost = 50.0, code = "e2")
        repeat(4) { index ->
            rows += row(MoneySource.MPESA, TransactionType.AIRTIME, 1_200.0, "2026-12-0${index + 3}", hour = 8, code = "air$index")
        }
        val found = signals(rows)
        assertEquals(3, found.size)
        assertEquals("Fees on the way to a bill", found[0].title)
        assertEquals("Payday moved to a wallet", found[1].title)
        assertEquals("Cash-out fees differ", found[2].title)
    }

    @Test
    fun summaryKeepsRailSignalsOnTheMoneyPictureOnly() {
        val clock = ZoneId.systemDefault()
        val day = LocalDate.now(clock).minusDays(1)
        fun stamp(hour: Int, minute: Int) = day.atTime(hour, minute).atZone(clock).toInstant().toEpochMilli()
        val ledger = listOf(
            testTransaction(code = "BANK", type = TransactionType.SENT, amount = 5_000.0, counterpartyName = "M-PESA", timestampMillis = stamp(10, 0), cost = 50.0, source = MoneySource.EQUITY),
            testTransaction(code = "IN", type = TransactionType.RECEIVED, amount = 5_000.0, counterpartyName = "Equity", timestampMillis = stamp(10, 5), source = MoneySource.MPESA),
            testTransaction(code = "BILL", type = TransactionType.PAYBILL, amount = 4_800.0, counterpartyName = "KPLC", timestampMillis = stamp(12, 0), cost = 40.0, source = MoneySource.MPESA)
        )
        val range = AnalyticsRangeState(AnalyticsRange.THIS_MONTH, null, null, null)
        val money = buildAnalyticsSummary(ledger, range, WalletAccount.MPESA, InsightMarks())
        assertTrue(money.railSignals.any { it.title == "Fees on the way to a bill" })
        val overdraft = buildAnalyticsSummary(ledger, range, WalletAccount.FULIZA, InsightMarks())
        assertTrue(overdraft.railSignals.isEmpty())
    }
}
