package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.testTransaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class InsightsSliceTest {

    private val zone = ZoneOffset.UTC

    private fun at(day: Int) =
        LocalDate.of(2026, 12, day).atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L

    private val ledger = listOf(
        testTransaction(id = 1, code = "A1", type = TransactionType.PAYBILL, counterpartyName = "KPLC", timestampMillis = at(2)),
        testTransaction(id = 2, code = "A2", type = TransactionType.PAYBILL, counterpartyName = "KPLC", timestampMillis = at(20)),
        testTransaction(
            id = 3, code = "A3", type = TransactionType.PAYBILL, counterpartyName = "Equity",
            timestampMillis = at(21), source = MoneySource.AIRTEL_MONEY
        ),
        testTransaction(id = 4, code = "A4", type = TransactionType.SENT, counterpartyName = "Mary", counterpartyPhone = "0711000111", timestampMillis = at(22)),
        testTransaction(id = 5, code = "A5", type = TransactionType.RECEIVED, counterpartyName = "Mary", counterpartyPhone = "0711000111", timestampMillis = at(23)),
        testTransaction(id = 6, code = "A6", type = TransactionType.WITHDRAW, counterpartyName = "Agent", timestampMillis = at(24))
    )
    private val enabled = setOf(MoneySource.MPESA, MoneySource.AIRTEL_MONEY)

    @Test
    fun type_slice_keeps_the_insights_period_and_reads_newest_first() {
        val rows = sliceRows(
            ledger,
            InsightsSlice(type = TransactionType.PAYBILL, from = LocalDate.of(2026, 12, 15), to = LocalDate.of(2026, 12, 31)),
            enabled,
            zone
        )
        assertEquals(listOf(3L, 2L), rows.map { it.id })
    }

    @Test
    fun disabled_sources_are_left_out() {
        val rows = sliceRows(ledger, InsightsSlice(type = TransactionType.PAYBILL), setOf(MoneySource.MPESA), zone)
        assertEquals(listOf(2L, 1L), rows.map { it.id })
    }

    @Test
    fun payee_slice_lists_only_money_out_to_that_payee() {
        val key = payeeKey(ledger[3])!!
        val rows = sliceRows(ledger, InsightsSlice(payeeKey = key, payeeName = "Mary"), enabled, zone)
        // The money Mary sent back is not part of what she got.
        assertEquals(listOf(4L), rows.map { it.id })
    }

    @Test
    fun payee_slice_matches_who_got_the_most_count() {
        val top = outgoingPayeeSplit(ledger).businesses.first { it.name == "KPLC" }
        val rows = sliceRows(ledger, InsightsSlice(payeeKey = top.key), enabled, zone)
        assertEquals(top.count, rows.size)
    }

    @Test
    fun chip_label_names_type_or_payee_and_period() {
        val slice = InsightsSlice(type = TransactionType.PAYBILL, periodLabel = "Last 7 days")
        assertEquals("Paybill · Last 7 days", slice.chipLabel { "Paybill" })
        assertEquals("KPLC · All time", InsightsSlice(payeeKey = "kplc", payeeName = "KPLC").chipLabel { "x" })
    }
}
