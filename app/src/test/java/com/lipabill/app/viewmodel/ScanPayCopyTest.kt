package com.lipabill.app.viewmodel

import com.lipabill.app.payments.qr.MpesaQr
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.TypeConfidence
import com.lipabill.app.payments.qr.QrError
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
            QrError.NoCreditParty, QrError.BadCrc("AAAA", "BBBB"), QrError.Malformed("x"),
            QrError.Expired(java.time.Instant.EPOCH), QrError.NotYetValid(java.time.Instant.EPOCH)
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

    @Test
    fun same_business_is_lenient_about_short_and_suffixed_names() {
        assertTrue(ScanPayViewModel.sameBusiness("PREMIER 001 CAFE", "Premier 001 Cafe Ltd"))
        assertTrue(ScanPayViewModel.sameBusiness("PREMIER 001 CAFE LIMITED", "PREMIER 001 CA"))
        assertTrue(ScanPayViewModel.sameBusiness("Mama Njeri Groceries", "NJERI GROCERIES ENTERPRISES"))
        assertFalse(ScanPayViewModel.sameBusiness("PREMIER 001 CAFE", "JOHN KAMAU"))
        assertFalse(ScanPayViewModel.sameBusiness("ABC SHOP LTD", "XYZ SHOP LTD"))
    }

    @Test
    fun name_warning_when_past_payments_disagree() {
        assertNull(ScanPayViewModel.nameWarning(PayType.TILL, "4992342", "PREMIER CAFE", "PREMIER CAFE LTD", null))
        assertNull(ScanPayViewModel.nameWarning(PayType.TILL, "4992342", "PREMIER CAFE", null, null))
        assertNull(ScanPayViewModel.nameWarning(PayType.TILL, "4992342", null, "JOHN KAMAU", "1234567"))

        val renamed = ScanPayViewModel.nameWarning(PayType.TILL, "4992342", "PREMIER CAFE", "JOHN KAMAU", null)!!
        assertTrue(renamed, renamed.contains("JOHN KAMAU") && renamed.contains("PREMIER CAFE"))

        val moved = ScanPayViewModel.nameWarning(PayType.PAYBILL, "222222", "KPLC", null, "888880")!!
        assertTrue(moved, moved.contains("paybill 888880") && moved.contains("paybill 222222"))

        for (text in listOf(renamed, moved)) {
            for (jargon in listOf("QR", "USSD", "ledger")) assertFalse(text, text.contains(jargon))
        }
    }

    private fun code(type: PayType, confidence: TypeConfidence) = MpesaQr(
        type = type, creditParty = "4992342", accountRef = null, merchantName = "PREMIER CAFE",
        amount = null, currency = "KES", isDynamic = false, createdAt = null, rawTags = emptyMap(),
        typeConfidence = confidence
    )

    @Test
    fun guessed_types_need_a_tap_but_a_safaricom_till_does_not() {
        fun state(type: PayType, confidence: TypeConfidence, chosen: PayType? = null) =
            ScanPayViewModel.UiState(qr = code(type, confidence), chosenType = chosen)

        assertFalse(state(PayType.TILL, TypeConfidence.INFERRED).needsTypeConfirm)
        assertFalse(state(PayType.TILL, TypeConfidence.CONFIRMED).needsTypeConfirm)
        assertTrue(state(PayType.SEND_MONEY, TypeConfidence.INFERRED).needsTypeConfirm)
        assertTrue(state(PayType.UNKNOWN, TypeConfidence.NONE).needsTypeConfirm)
        assertFalse(state(PayType.SEND_MONEY, TypeConfidence.INFERRED, chosen = PayType.SEND_MONEY).needsTypeConfirm)
        assertFalse(state(PayType.PAYBILL, TypeConfidence.CONFIRMED).needsTypeConfirm)
    }

    @Test
    fun history_by_name_says_it_may_be_another_till() {
        val line = ScanPayViewModel.historyByNameLine(PayType.TILL, "PREMIER 001 CAFE", 51, 350.0, at(12, 2))
        assertEquals("You’ve paid PREMIER 001 CAFE 51 times · last KES 350 on 2 Dec · maybe on a different till", line)
        assertEquals(
            "You’ve paid KPLC once · last KES 1,000 on 9 Nov · maybe on a different paybill",
            ScanPayViewModel.historyByNameLine(PayType.PAYBILL, "KPLC", 1, 1000.0, at(11, 9))
        )
    }

    @Test
    fun debug_sample_keeps_raw_code_and_what_we_read() {
        val text = ScanPayViewModel.sampleText("000201XYZ", code(PayType.SEND_MONEY, TypeConfidence.INFERRED), PayType.PAYBILL)
        assertTrue(text.startsWith("raw=000201XYZ\n"))
        assertTrue(text.contains("type=SEND_MONEY confidence=INFERRED userPick=PAYBILL"))
        assertTrue(text.contains("creditParty=4992342"))
    }

    @Test
    fun other_institutions_codes_are_copy_only_and_say_whose_they_are() {
        val bank = code(PayType.UNKNOWN, TypeConfidence.NONE).copy(mpesaRoutable = false, issuer = "ke.co.equity")
        val state = ScanPayViewModel.UiState(qr = bank)
        assertFalse(state.payable)
        assertFalse(state.typeEditable)
        assertEquals(
            "This code is from Equity, not M-Pesa. Pay it in the Equity app, or copy the number.",
            ScanPayViewModel.copyOnlyMessage(bank)
        )
        val unknown = bank.copy(issuer = "org.example")
        assertTrue(ScanPayViewModel.copyOnlyMessage(unknown).startsWith("This code is from another bank or app"))
        // An M-Pesa code of an unknown type still lets the user pick.
        assertTrue(ScanPayViewModel.UiState(qr = code(PayType.UNKNOWN, TypeConfidence.NONE)).typeEditable)
    }
}
