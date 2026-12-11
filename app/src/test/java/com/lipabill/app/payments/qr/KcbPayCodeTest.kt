package com.lipabill.app.payments.qr

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up numbers; same shape as a real KCB app code. */
class KcbPayCodeTest {

    private fun ok(raw: String): MpesaQr {
        val result = MpesaQrDecoder.decode(raw, listOf(KcbPayCode))
        check(result is QrDecodeResult.Ok) { "expected Ok, got $result" }
        return result.qr
    }

    @Test
    fun kcb_code_becomes_kcb_paybill_with_the_account() {
        val qr = ok("\$P\$_1100000001__254700000001")
        assertEquals(PayType.PAYBILL, qr.type)
        assertEquals(KcbPayCode.KCB_PAYBILL, qr.creditParty)
        assertEquals("1100000001", qr.accountRef)
        assertEquals("KCB account", qr.merchantName)
        assertEquals(TypeConfidence.INFERRED, qr.typeConfidence)
        assertNull(qr.amount)
    }

    @Test
    fun phone_and_amount_are_optional_and_spaces_are_trimmed() {
        assertEquals("1100000001", ok("  \$P\$_1100000001__  ").accountRef)
        assertEquals("1100000001", ok("\$P\$_1100000001").accountRef)
        assertEquals("1100000001", ok("\$P\$_1100000001__").accountRef)
    }

    @Test
    fun amount_slot_presets_the_amount() {
        val qr = ok("\$P\$_1100000001_500_254700000001")
        assertEquals(BigDecimal("500"), qr.amount)
        assertTrue(qr.isDynamic)
        assertEquals(BigDecimal("12.5"), ok("\$P\$_1100000001_12.50_254700000001").amount)
    }

    @Test
    fun unreadable_amount_is_an_error_not_a_blank_amount() {
        val result = MpesaQrDecoder.decode("\$P\$_1100000001_abc_254700000001", listOf(KcbPayCode))
        assertTrue(result is QrDecodeResult.Err)
    }

    @Test
    fun other_text_is_not_mistaken_for_a_kcb_code() {
        for (raw in listOf(
                "\$P\$_abc__254700000001", "P_1100000001__254700000001", "\$X\$_1100000001", "\$P\$_12",
                "\$P\$_1100000001__phone", "\$P\$_1100000001_1_254700000001_extra"
            )) {
            val result = MpesaQrDecoder.decode(raw, listOf(KcbPayCode))
            assertTrue(raw, result is QrDecodeResult.Err)
        }
    }
}
