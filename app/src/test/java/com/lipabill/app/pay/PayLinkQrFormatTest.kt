package com.lipabill.app.pay

import com.lipabill.app.payments.qr.MpesaQrDecoder
import com.lipabill.app.payments.qr.MpesaLimits
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.QrDecodeResult
import com.lipabill.app.payments.qr.QrError
import com.lipabill.app.payments.qr.TypeConfidence
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayLinkQrFormatTest {

    private val extras = listOf(PayLinkQrFormat)

    private fun ok(raw: String) =
        (MpesaQrDecoder.decode(raw, extras) as QrDecodeResult.Ok).qr

    @Test
    fun request_screen_till_link_decodes_offline() {
        val link = requireNotNull(
            PayLink.encode(PayLink.Kind.TILL, "4992342", amountShillings = 350, v4Key = null)
        )
        val qr = ok(link.shareUrl)
        assertEquals(PayType.TILL, qr.type)
        assertEquals(TypeConfidence.CONFIRMED, qr.typeConfidence)
        assertEquals("4992342", qr.creditParty)
        assertEquals(BigDecimal(350), qr.amount)
        assertTrue(qr.isDynamic)
    }

    @Test
    fun request_screen_paybill_link_keeps_account() {
        val link = requireNotNull(
            PayLink.encode(PayLink.Kind.PAYBILL, "888880", account = "ACC123", v4Key = null)
        )
        val qr = ok(link.shareUrl)
        assertEquals(PayType.PAYBILL, qr.type)
        assertEquals("ACC123", qr.accountRef)
    }

    @Test
    fun request_screen_phone_link_is_send_money() {
        val link = requireNotNull(PayLink.encode("0712345678", v4Key = null))
        assertEquals(PayType.SEND_MONEY, ok(link.shareUrl).type)
    }

    @Test
    fun sealed_link_is_a_typed_error_not_a_network_call() {
        val key = requireNotNull(
            PayLinkV4.ServerKey.fromHex(
                200,
                "04b6eba43cb779dd59328c611962ec0ec8c6a1b7efbfc60d97023895a89275355fcd3232a0115c72f00c02cc92d265e19a50ab8f31e3ec3f7a27d72c1c53825a6b"
            )
        )
        val link = requireNotNull(PayLink.encode(PayLink.Kind.TILL, "4992342", v4Key = key))
        val result = MpesaQrDecoder.decode(link.shareUrl, extras)
        assertEquals(QrDecodeResult.Err(QrError.SealedLipaBillLink), result)
    }

    @Test
    fun amount_limits() {
        assertEquals(MpesaLimits.Check.Ok, MpesaLimits.check("350"))
        assertEquals(MpesaLimits.Check.Ok, MpesaLimits.check("250,000"))
        assertEquals(MpesaLimits.Check.TooLarge, MpesaLimits.check("250001"))
        assertEquals(MpesaLimits.Check.TooSmall, MpesaLimits.check("0"))
        assertEquals(MpesaLimits.Check.NotANumber, MpesaLimits.check("10.50"))
        assertEquals(MpesaLimits.Check.Empty, MpesaLimits.check(" "))
    }
}
