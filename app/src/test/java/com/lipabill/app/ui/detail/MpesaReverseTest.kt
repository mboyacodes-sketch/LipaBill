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
    fun share_stops_after_the_balance() {
        val raw = "REF99 Confirmed. Ksh50.00 sent to ANN 0712345678 on 2/2/24 at 8:00 PM. " +
            "New M-PESA balance is Ksh1,234.56. Transaction cost, Ksh7.00. " +
            "Amount you can transact within the day is 499,950.00. Download new M-PESA app"
        assertEquals(
            "REF99 Confirmed. Ksh50.00 sent to ANN 0712345678 on 2/2/24 at 8:00 PM. " +
                "New M-PESA balance is Ksh1,234.56.",
            shareTextFor(tx(rawBody = raw))
        )
    }

    @Test
    fun share_handles_balance_without_spaces_or_cents() {
        assertEquals(
            "X1 Confirmed. Ksh5 paid to SHOP. New M-PESA balance is Ksh 900.",
            trimAfterBalance("X1 Confirmed. Ksh5 paid to SHOP. New M-PESA balance is Ksh 900.Transaction cost, Ksh0.00.")
        )
        assertEquals(
            "Paid KES 200.00 to SHOP. Avail. Bal: KES 3,100.00.",
            trimAfterBalance("Paid KES 200.00 to SHOP. Avail. Bal: KES 3,100.00. Ref 123. Call 0700000000")
        )
    }

    @Test
    fun share_keeps_messages_with_no_balance_whole() {
        val raw = "ABC1 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Interest charged Ksh1.00."
        assertEquals(raw, shareTextFor(tx(rawBody = "  $raw  ")))
    }

    @Test
    fun share_falls_back_to_the_code_when_the_body_is_empty() {
        assertEquals("ABC123", shareTextFor(tx(rawBody = "")))
        assertEquals("ABC123", shareTextFor(tx(rawBody = "   ")))
    }
}
