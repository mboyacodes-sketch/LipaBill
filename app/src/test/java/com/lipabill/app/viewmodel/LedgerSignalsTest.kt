package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.testTransaction
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerSignalsTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-11")

    private fun at(date: String, hour: Int = 12): Long =
        LocalDate.parse(date).atTime(hour, 0).toInstant(zone).toEpochMilli()

    private fun row(
        type: TransactionType,
        amount: Double,
        date: String,
        hour: Int = 12,
        balance: Double? = null,
        cost: Double? = null,
        source: MoneySource = MoneySource.MPESA,
        code: String = "$type$date$hour$amount"
    ) = testTransaction(
        code = code,
        type = type,
        amount = amount,
        timestampMillis = at(date, hour),
        balance = balance,
        cost = cost,
        source = source
    )

    private fun signals(txs: List<com.lipabill.app.data.model.MpesaTransaction>, region: AppRegion = AppRegion.KENYA) =
        ledgerSignals(txs, region, today, zone)

    @Test
    fun matchingBalancesProduceNoGap() {
        val found = signals(
            listOf(
                row(TransactionType.RECEIVED, 500.0, "2026-12-01", balance = 1_500.0),
                row(TransactionType.SENT, 100.0, "2026-12-02", balance = 1_400.0)
            )
        )
        assertTrue(found.none { it.title == "A payment may be missing" })
    }

    @Test
    fun balanceJumpIsFlagged() {
        val found = signals(
            listOf(
                row(TransactionType.RECEIVED, 1_000.0, "2026-12-01", balance = 2_000.0),
                row(TransactionType.SENT, 100.0, "2026-12-02", balance = 1_000.0)
            )
        )
        val gap = found.single { it.title == "A payment may be missing" }
        assertTrue(gap.detail.contains("KSh 900"))
        assertTrue(gap.detail.contains("lower"))
        assertTrue(gap.detail.contains("M-PESA"))
    }

    @Test
    fun feeSizedGapIsIgnored() {
        val found = signals(
            listOf(
                row(TransactionType.RECEIVED, 500.0, "2026-12-01", balance = 1_000.0),
                row(TransactionType.SENT, 100.0, "2026-12-02", balance = 880.0, cost = 10.0)
            )
        )
        assertTrue(found.none { it.title == "A payment may be missing" })
    }

    @Test
    fun gapUsesTheOpenRegion() {
        val found = signals(
            listOf(
                row(TransactionType.RECEIVED, 1_000.0, "2026-12-01", balance = 2_000.0, source = MoneySource.MPESA),
                row(TransactionType.SENT, 100.0, "2026-12-02", balance = 1_000.0, source = MoneySource.MPESA)
            ),
            region = AppRegion.ETHIOPIA
        )
        val gap = found.single { it.title == "A payment may be missing" }
        assertTrue(gap.detail.contains("Br 900"))
        assertTrue(!gap.detail.contains("KSh"))
    }

    @Test
    fun microNeedsEightEvents() {
        val seven = (1..7).map { day ->
            row(TransactionType.AIRTIME, 40.0, "2026-12-0$day", code = "air$day")
        }
        assertTrue(signals(seven).none { it.title == "Small spends add up" })

        val eight = seven + row(TransactionType.AIRTIME, 40.0, "2026-12-08", code = "air8")
        val burn = signals(eight).single { it.title == "Small spends add up" }
        assertTrue(burn.detail.contains("KSh 320"))
        assertTrue(burn.detail.contains("KSh 3,840"))
    }

    @Test
    fun paydaySpikeNeedsFortyPercentWithin72Hours() {
        val pay = row(TransactionType.RECEIVED, 10_000.0, "2026-12-01", hour = 8, code = "pay")
        val half = row(TransactionType.BUY_GOODS, 5_000.0, "2026-12-02", code = "half")
        val spike = signals(listOf(pay, half)).single { it.title.contains("within 3 days") }
        assertEquals("50% left within 3 days", spike.title)

        val quiet = row(TransactionType.BUY_GOODS, 3_000.0, "2026-12-02", code = "quiet")
        assertTrue(signals(listOf(pay, quiet)).none { it.title.contains("within 3 days") })

        val late = row(TransactionType.BUY_GOODS, 5_000.0, "2026-12-04", hour = 10, code = "late")
        assertTrue(signals(listOf(pay, late)).none { it.title.contains("within 3 days") })
    }

    @Test
    fun runwayOnlyInsideOneToFortyFiveDays() {
        val days = (0..13).map { offset ->
            val date = today.minusDays(offset.toLong()).toString()
            row(
                TransactionType.SENT,
                100.0,
                date,
                balance = if (offset == 0) 500.0 else null,
                code = "burn$offset"
            )
        }
        val soon = signals(days).single { it.title.startsWith("Balance runs out") }
        assertEquals("Balance runs out 16 Dec", soon.title)
        assertTrue(soon.detail.contains("5 days"))

        val far = days.map { if (it.balance != null) it.copy(balance = 10_000.0) else it }
        assertTrue(signals(far).none { it.title.startsWith("Balance runs out") })

        val gone = days.map { if (it.balance != null) it.copy(balance = 50.0) else it }
        assertTrue(signals(gone).none { it.title.startsWith("Balance runs out") })
    }

    @Test
    fun preBillWhenShortAndDueWithinTwoDays() {
        val cash = listOf(row(TransactionType.RECEIVED, 200.0, "2026-12-10", balance = 1_000.0))
        val rent = regular("Kenya Power", today.plusDays(1), 5_000.0)
        val found = ledgerSignals(cash, AppRegion.KENYA, today, zone, listOf(rent))
        val bill = found.single { it.title == "Kenya Power is close" }
        assertTrue(bill.detail.contains("tomorrow"))
        assertTrue(bill.detail.contains("KSh 5,000"))
        assertTrue(bill.detail.contains("KSh 1,000"))

        val later = rent.copy(nextDue = today.plusDays(3))
        assertTrue(
            ledgerSignals(cash, AppRegion.KENYA, today, zone, listOf(later))
                .none { it.title.contains("close") }
        )
        val covered = rent.copy(typicalAmount = 800.0)
        assertTrue(
            ledgerSignals(cash, AppRegion.KENYA, today, zone, listOf(covered))
                .none { it.title.contains("close") }
        )
        val weekly = rent.copy(cadence = Cadence.WEEKLY)
        assertTrue(
            ledgerSignals(cash, AppRegion.KENYA, today, zone, listOf(weekly))
                .none { it.title.contains("close") }
        )
    }

    @Test
    fun earlierSignalsCrowdOutMicroSpend() {
        val rows = mutableListOf(
            row(TransactionType.RECEIVED, 1_000.0, "2026-12-01", hour = 10, balance = 2_000.0, code = "open"),
            row(TransactionType.SENT, 100.0, "2026-12-02", hour = 10, balance = 1_000.0, code = "drop"),
            row(TransactionType.RECEIVED, 20_000.0, "2026-12-03", hour = 9, code = "pay"),
            row(TransactionType.SENT, 10_000.0, "2026-12-04", hour = 9, code = "rush")
        )
        listOf(
            "2026-11-28", "2026-11-29", "2026-11-30",
            "2026-12-03", "2026-12-05", "2026-12-06", "2026-12-07",
            "2026-12-08", "2026-12-09", "2026-12-10", "2026-12-11"
        ).forEach { date ->
            rows += row(TransactionType.SENT, 200.0, date, code = "day$date")
        }
        repeat(8) { index ->
            rows += row(TransactionType.AIRTIME, 50.0, "2026-12-05", hour = 8, code = "micro$index")
        }
        val rent = regular("Kenya Power", today.plusDays(1), 5_000.0)
        val found = ledgerSignals(rows, AppRegion.KENYA, today, zone, listOf(rent))
        assertEquals(4, found.size)
        assertEquals("A payment may be missing", found[0].title)
        assertEquals("Kenya Power is close", found[1].title)
        assertTrue(found[2].title.startsWith("Balance runs out"))
        assertTrue(found[3].title.contains("within 3 days"))
        assertTrue(found.none { it.title == "Small spends add up" })
    }

    @Test
    fun summaryKeepsSignalsOnTheMoneyPictureOnly() {
        val ledger = listOf(
            row(TransactionType.RECEIVED, 1_000.0, "2026-12-01", balance = 2_000.0),
            row(TransactionType.SENT, 100.0, "2026-12-02", balance = 1_000.0)
        )
        val range = AnalyticsRangeState(AnalyticsRange.THIS_MONTH, null, null, null)
        val money = buildAnalyticsSummary(ledger, range, WalletAccount.MPESA, InsightMarks())
        assertTrue(money.signals.any { it.title == "A payment may be missing" })
        val overdraft = buildAnalyticsSummary(ledger, range, WalletAccount.FULIZA, InsightMarks())
        assertTrue(overdraft.signals.isEmpty())
    }

    private fun regular(name: String, due: LocalDate, amount: Double) = RegularPayee(
        key = name,
        name = name,
        cadence = Cadence.MONTHLY,
        typicalAmount = amount,
        monthlyCost = amount,
        lastPaid = due.minusDays(30),
        nextDue = due,
        payments = 4
    )
}
