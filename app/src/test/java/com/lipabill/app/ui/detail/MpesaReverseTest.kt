package com.lipabill.app.ui.detail

import com.lipabill.app.testTransaction
import com.lipabill.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaReverseTest {

    private val paidAt = 1_700_000_000_000L

    private fun tx(
        rawBody: String = "ABC123 Confirmed. Ksh100.00 sent to JOHN on 1/1/24 at 12:00 PM. New M-PESA balance is Ksh50.00.",
        timestampMillis: Long = paidAt
    ) = testTransaction(
        id = 1,
        counterpartyName = "JOHN",
        counterpartyPhone = "0712345678",
        timestampMillis = timestampMillis,
        balance = 50.0,
        cost = 0.0,
        rawBody = rawBody
    )

    @Test
    fun reverse_allowed_within_window() {
        assertTrue(canRequestMpesaReverse(tx(), nowMs = paidAt + 1_000))
        assertTrue(canRequestMpesaReverse(tx(), nowMs = paidAt + REVERSE_WINDOW_MS - 1))
    }

    @Test
    fun reverse_denied_at_or_past_window() {
        assertFalse(canRequestMpesaReverse(tx(), nowMs = paidAt + REVERSE_WINDOW_MS))
        assertFalse(canRequestMpesaReverse(tx(), nowMs = paidAt + REVERSE_WINDOW_MS + 60_000))
    }

    @Test
    fun reverse_denied_for_future_timestamp() {
        assertFalse(canRequestMpesaReverse(tx(), nowMs = paidAt - 1))
    }

    @Test
    fun reverse_denied_when_body_blank() {
        assertFalse(canRequestMpesaReverse(tx(rawBody = "  "), nowMs = paidAt + 1_000))
    }

    @Test
    fun reverse_denied_for_incoming() {
        val now = paidAt + 1_000
        listOf(
            TransactionType.RECEIVED,
            TransactionType.DEPOSIT,
            TransactionType.REVERSED
        ).forEach { type ->
            assertFalse(canRequestMpesaReverse(tx().copy(type = type), nowMs = now))
        }
    }

    @Test
    fun share_is_the_transaction_without_the_balance() {
        val raw = "UKNR735IGK Confirmed.You have received Ksh20,000.00 from CO-OPBANK CORPORATE M-PESA " +
            "PAYMENTS 5186899 on 23/11/26 at 3:14 PM New M-PESA balance is Ksh21,250.00. " +
            "Separate personal and business funds through Pochi la Biashara on *334#."
        assertEquals(
            "UKNR735IGK Confirmed.You have received Ksh20,000.00 from CO-OPBANK CORPORATE M-PESA " +
                "PAYMENTS 5186899 on 23/11/26 at 3:14 PM",
            shareTextFor(tx(rawBody = raw))
        )
    }

    @Test
    fun share_drops_the_full_stop_before_the_balance() {
        val raw = "REF99 Confirmed. Ksh50.00 sent to ANN 0712345678 on 2/2/24 at 8:00 PM. " +
            "New M-PESA balance is Ksh1,234.56. Transaction cost, Ksh7.00. " +
            "Amount you can transact within the day is 499,950.00."
        assertEquals(
            "REF99 Confirmed. Ksh50.00 sent to ANN 0712345678 on 2/2/24 at 8:00 PM",
            shareTextFor(tx(rawBody = raw))
        )
        assertEquals(
            "Paid KES 200.00 to SHOP",
            trimBeforeBalance("Paid KES 200.00 to SHOP. Avail. Bal: KES 3,100.00. Ref 123.")
        )
    }

    @Test
    fun share_stops_at_the_cost_when_there_is_no_balance() {
        assertEquals(
            "X1 Confirmed. Ksh5 paid to SHOP on 1/1/26 at 9:00 AM",
            trimBeforeBalance("X1 Confirmed. Ksh5 paid to SHOP on 1/1/26 at 9:00 AM. Transaction cost, Ksh0.00.")
        )
    }

    @Test
    fun share_keeps_messages_with_no_balance_whole() {
        val raw = "ABC1 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Interest charged Ksh1.00"
        assertEquals(raw, shareTextFor(tx(rawBody = "  $raw.  ")))
    }

    @Test
    fun share_falls_back_to_the_code_when_the_body_is_empty() {
        assertEquals("ABC123", shareTextFor(tx(rawBody = "")))
        assertEquals("ABC123", shareTextFor(tx(rawBody = "   ")))
    }
}
