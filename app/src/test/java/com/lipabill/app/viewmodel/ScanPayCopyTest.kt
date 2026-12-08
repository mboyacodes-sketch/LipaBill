package com.lipabill.app.viewmodel

import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.QrError
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ScanPayCopyTest {

    private fun at(month: Int, day: Int): Long =
        LocalDate.of(2026, month, day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun history_line_reads_naturally() {
        assertEquals(
            "You’ve paid this till 4 times · last KES 350 on 2 Dec",
            ScanPayViewModel.historyLine(PayType.TILL, 4, 350.0, at(12, 2))
        )
        assertEquals(
            "You’ve paid this paybill once · last KES 1,200 on 9 Nov",
            ScanPayViewModel.historyLine(PayType.PAYBILL, 1, 1200.0, at(11, 9))
        )
        assertEquals(
            "You’ve sent money to this number 2 times · last KES 50 on 1 Jan",
            ScanPayViewModel.historyLine(PayType.SEND_MONEY, 2, 50.0, at(1, 1))
        )
        assertEquals("You haven’t paid this till before", ScanPayViewModel.historyLine(PayType.TILL, 0, null, null))
    }

    @Test
    fun error_copy_is_plain_and_never_blank() {
        val errors = listOf(
            QrError.Empty, QrError.Unsupported, QrError.MissingCrc, QrError.SealedLipaBillLink,
            QrError.NoCreditParty, QrError.BadCrc("AAAA", "BBBB"), QrError.Malformed("x")
        )
        for (e in errors) {
            val text = ScanPayViewModel.messageFor(e)
            assertFalse(text.isBlank())
            for (jargon in listOf("CRC", "EMV", "TLV", "USSD", "payload")) {
                assertFalse("$e: $text", text.contains(jargon, ignoreCase = true))
            }
        }
    }

    @Test
    fun only_till_paybill_and_send_map_to_ledger_types() {
        assertEquals(null, ScanPayViewModel.transactionTypeFor(PayType.AGENT_WITHDRAW))
        assertEquals(null, ScanPayViewModel.transactionTypeFor(PayType.UNKNOWN))
    }
}
