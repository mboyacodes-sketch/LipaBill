package com.lipabill.app.payments.qr

import java.math.BigDecimal
import java.net.URLEncoder
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaQrDecoderTest {

    private val premierCafe =
        "00020101021128230008ke.go.qr010749923425204000053034045802KE5916PREMIER 001 CAFE" +
            "610200620605020182400008ke.go.qr01242026-07-22T20:24:18.786Z" +
            "83380010m-pesa.com0102020305000000405000006304C2E8"

    private fun ok(input: String): MpesaQr {
        val result = MpesaQrDecoder.decode(input)
        check(result is QrDecodeResult.Ok) { "expected Ok, got $result" }
        return result.qr
    }

    private fun err(input: String?): QrError {
        val result = MpesaQrDecoder.decode(input)
        check(result is QrDecodeResult.Err) { "expected Err, got $result" }
        return result.error
    }

    @Test
    fun crc_of_real_vector_matches() {
        assertEquals("C2E8", EmvTlv.crc16(premierCafe.dropLast(4)))
    }

    @Test
    fun real_static_till_vector_decodes() {
        val qr = ok(premierCafe)
        assertEquals(PayType.TILL, qr.type)
        assertEquals(TypeConfidence.INFERRED, qr.typeConfidence)
        assertEquals("4992342", qr.creditParty)
        assertEquals("PREMIER 001 CAFE", qr.merchantName)
        assertNull(qr.amount)
        assertNull(qr.accountRef)
        assertEquals("KES", qr.currency)
        assertFalse(qr.isDynamic)
        assertEquals(Instant.parse("2026-07-22T20:24:18.786Z"), qr.createdAt)
    }

    @Test
    fun nested_templates_are_parsed_into_maps() {
        val tags = ok(premierCafe).rawTags
        assertEquals(mapOf("00" to "ke.go.qr", "01" to "4992342"), tags["28"])
        assertEquals(mapOf("05" to "01"), tags["62"])
        assertEquals(
            mapOf("00" to "m-pesa.com", "01" to "02", "03" to "00000", "04" to "00000"),
            tags["83"]
        )
        // Non-template tags stay strings even when they look like fields.
        assertEquals("0000", tags["52"])
    }

    @Test
    fun bad_crc_is_rejected_with_both_values() {
        val tampered = premierCafe.replace("4992342", "4992343")
        val error = err(tampered)
        assertTrue(error is QrError.BadCrc)
        error as QrError.BadCrc
        assertEquals("C2E8", error.actual)
        assertEquals(EmvTlv.crc16(tampered.dropLast(4)), error.expected)
    }

    @Test
    fun lowercase_crc_is_accepted() {
        assertEquals("4992342", ok(premierCafe.dropLast(4) + "c2e8").creditParty)
    }

    @Test
    fun truncated_payload_is_rejected_not_crashed() {
        // Cut mid-way: CRC tag gone.
        assertEquals(QrError.MissingCrc, err(premierCafe.take(60)))
        // Valid CRC, but tag 59 claims 20 chars and only 13 remain.
        val error = err(EmvTlv.withCrc("000201" + "5920SHORT"))
        assertTrue("got $error", error is QrError.Malformed)
        assertTrue(err("000201") is QrError.Malformed)
        assertTrue(EmvTlv.parse("5916PREMIER") is EmvTlv.Parsed.Err)
        assertTrue(EmvTlv.parse("59") is EmvTlv.Parsed.Err)
    }

    @Test
    fun non_numeric_length_is_malformed() {
        val error = err(EmvTlv.withCrc("000201" + "01X211"))
        assertTrue("got $error", error is QrError.Malformed)
    }

    @Test
    fun saf_cx_wrapper_is_unwrapped() {
        val encoded = URLEncoder.encode("qr_code://$premierCafe", "UTF-8")
        val qr = ok("https://saf.cx/AbC123?adj_label=$encoded&utm=x")
        assertEquals("4992342", qr.creditParty)
        assertEquals("PREMIER 001 CAFE", qr.merchantName)
    }

    @Test
    fun saf_cx_with_percent_20_spaces_is_unwrapped() {
        val encoded = "qr_code%3A%2F%2F" + premierCafe.replace(" ", "%20")
        assertEquals("PREMIER 001 CAFE", ok("https://saf.cx/X?adj_label=$encoded").merchantName)
    }

    @Test
    fun saf_cx_with_broken_escape_is_malformed() {
        val error = err("https://saf.cx/X?adj_label=qr_code%3A%2F%2F%ZZ")
        assertTrue(error is QrError.Malformed)
    }

    @Test
    fun bare_qr_code_scheme_is_unwrapped() {
        assertEquals("4992342", ok("qr_code://$premierCafe").creditParty)
    }

    @Test
    fun unknown_tags_are_kept_and_ignored() {
        // Add tag 60 (city) and a template 90 we don't know, then re-CRC.
        val body = premierCafe.dropLast(8)
            .replace("5802KE", "5802KE6007NAIROBI") +
            EmvTlv.field("90", EmvTlv.field("00", "example.org") + EmvTlv.field("07", "xyz")) +
            EmvTlv.field("99", "not fields")
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.TILL, qr.type)
        assertEquals("NAIROBI", qr.rawTags["60"])
        assertEquals(mapOf("00" to "example.org", "07" to "xyz"), qr.rawTags["90"])
        // A template that isn't fields stays a string instead of failing the whole code.
        assertEquals("not fields", qr.rawTags["99"])
    }

    @Test
    fun unknown_mpesa_type_code_is_unknown_not_guessed() {
        val body = premierCafe.dropLast(8).replace("0102020305", "0102990305")
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.UNKNOWN, qr.type)
        assertEquals(TypeConfidence.NONE, qr.typeConfidence)
        assertEquals("4992342", qr.creditParty)
        assertNull(qr.accountRef)
    }

    @Test
    fun paybill_without_a_type_code_uses_the_bill_number_as_the_account() {
        val body = "000201010211" +
            EmvTlv.field("28", EmvTlv.field("00", "ke.go.qr") + EmvTlv.field("01", "888880")) +
            "5204000053034045802KE" +
            EmvTlv.field("62", EmvTlv.field("01", "ACC12345")) +
            EmvTlv.field("83", EmvTlv.field("00", "m-pesa.com"))
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.PAYBILL, qr.type)
        assertEquals(TypeConfidence.INFERRED, qr.typeConfidence)
        assertEquals("888880", qr.creditParty)
        assertEquals("ACC12345", qr.accountRef)
    }

    @Test
    fun unknown_type_code_still_keeps_the_bill_number() {
        val body = "000201010211" +
            EmvTlv.field("28", EmvTlv.field("00", "ke.go.qr") + EmvTlv.field("01", "888880")) +
            "5204000053034045802KE" +
            EmvTlv.field("62", EmvTlv.field("01", "ACC12345")) +
            EmvTlv.field("83", EmvTlv.field("00", "m-pesa.com") + EmvTlv.field("01", "99"))
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.UNKNOWN, qr.type)
        assertEquals("888880", qr.creditParty)
        assertEquals("ACC12345", qr.accountRef)
    }

    @Test
    fun till_marker_without_a_type_code_is_a_till_not_an_account() {
        val body = "000201010211" +
            EmvTlv.field("28", EmvTlv.field("00", "ke.go.qr") + EmvTlv.field("01", "4992342")) +
            "5204000053034045802KE" +
            EmvTlv.field("62", EmvTlv.field("05", "01")) +
            EmvTlv.field("83", EmvTlv.field("00", "m-pesa.com"))
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.TILL, qr.type)
        assertEquals("4992342", qr.creditParty)
        assertNull(qr.accountRef)
    }

    @Test
    fun unsupported_inputs_are_typed_errors() {
        assertEquals(QrError.Empty, err(null))
        assertEquals(QrError.Empty, err("   "))
        assertEquals(QrError.Unsupported, err("hello"))
        assertEquals(QrError.Unsupported, err("https://example.com/pay?x=1"))
        assertEquals(QrError.Unsupported, err("WIFI:S:home;T:WPA;P:secret;;"))
        assertEquals(QrError.Unsupported, err("x".repeat(QrInputUnwrapper.MAX_INPUT + 1)))
    }

    @Test
    fun code_without_merchant_account_has_no_credit_party() {
        val body = "000201010211" + "5204000053034045802KE"
        assertEquals(QrError.NoCreditParty, err(EmvTlv.withCrc(body)))
    }

    @Test
    fun bad_amount_is_rejected() {
        val body = premierCafe.dropLast(8).replace("5303404", "53034045404-100")
        assertTrue(err(EmvTlv.withCrc(body)) is QrError.Malformed)
    }

    @Test
    fun phone_credit_party_is_inferred_send_money() {
        val body = "000201010211" +
            EmvTlv.field("28", EmvTlv.field("00", "ke.go.qr") + EmvTlv.field("01", "254712345678")) +
            "5204000053034045802KE" +
            EmvTlv.field("83", EmvTlv.field("00", "m-pesa.com"))
        val qr = ok(EmvTlv.withCrc(body))
        assertEquals(PayType.SEND_MONEY, qr.type)
        assertEquals(TypeConfidence.INFERRED, qr.typeConfidence)
        assertTrue(qr.mpesaRoutable)
    }

    @Test
    fun another_institutions_code_is_not_payable_through_mpesa() {
        // A bank's KE-QR code: its own account section, no Safaricom M-Pesa section.
        val bank = "000201010211" +
            EmvTlv.field("29", EmvTlv.field("00", "ke.co.equity") + EmvTlv.field("01", "0123456789012")) +
            "5204000053034045802KE5912SAMPLE STORE"
        val qr = ok(EmvTlv.withCrc(bank))
        assertEquals(false, qr.mpesaRoutable)
        assertEquals(PayType.UNKNOWN, qr.type)
        assertEquals("ke.co.equity", qr.issuer)
        assertEquals("0123456789012", qr.creditParty)

        // Shared KE-QR label and a phone number, but no M-Pesa section: still not ours to pay.
        val shared = "000201010211" +
            EmvTlv.field("28", EmvTlv.field("00", "ke.go.qr") + EmvTlv.field("01", "254712345678")) +
            "5204000053034045802KE"
        val phoneOnly = ok(EmvTlv.withCrc(shared))
        assertEquals(false, phoneOnly.mpesaRoutable)
        assertEquals(PayType.UNKNOWN, phoneOnly.type)
        assertEquals(null, phoneOnly.issuer)

        // The real Safaricom till code stays payable.
        assertTrue(ok(premierCafe).mpesaRoutable)
    }

    @Test
    fun amounts_parse_strictly() {
        assertEquals(BigDecimal("350"), MpesaQrDecoder.parseAmount("350.00"))
        assertEquals(BigDecimal("12.5"), MpesaQrDecoder.parseAmount("12.50"))
        assertNull(MpesaQrDecoder.parseAmount("0"))
        assertNull(MpesaQrDecoder.parseAmount("1.234"))
        assertNull(MpesaQrDecoder.parseAmount("abc"))
    }
}
