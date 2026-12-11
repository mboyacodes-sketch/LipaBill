package com.lipabill.app.payments.qr

import com.lipabill.app.resolveRepoFile
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaQrEncoderTest {

    private val premierCafe =
        "00020101021128230008ke.go.qr010749923425204000053034045802KE5916PREMIER 001 CAFE" +
            "610200620605020182400008ke.go.qr01242026-07-22T20:24:18.786Z" +
            "83380010m-pesa.com0102020305000000405000006304C2E8"

    private fun encode(qr: MpesaQr): String {
        val result = MpesaQrEncoder.encode(qr)
        check(result is MpesaQrEncoder.Result.Ok) { "expected Ok, got $result" }
        return result.payload
    }

    private fun decode(payload: String): MpesaQr {
        val result = MpesaQrDecoder.decode(payload)
        check(result is QrDecodeResult.Ok) { "expected Ok, got $result" }
        return result.qr
    }

    private fun till(amount: BigDecimal? = null, createdAt: Instant? = null) = MpesaQr(
        type = PayType.TILL,
        creditParty = "4992342",
        accountRef = null,
        merchantName = "PREMIER 001 CAFE",
        amount = amount,
        currency = "KES",
        isDynamic = amount != null,
        createdAt = createdAt,
        rawTags = emptyMap(),
        typeConfidence = TypeConfidence.INFERRED
    )

    @Test
    fun re_encoding_the_real_vector_gives_the_same_bytes() {
        assertEquals(premierCafe, encode(decode(premierCafe)))
    }

    @Test
    fun dynamic_qr_with_amount_round_trips() {
        val model = till(amount = BigDecimal("350"))
        val payload = encode(model)
        assertTrue(payload.contains("5403350"))
        assertTrue(payload.startsWith("000201010212"))

        val decoded = decode(payload)
        assertEquals(model, decoded.copy(rawTags = emptyMap()))
        assertTrue(decoded.isDynamic)
        assertEquals(BigDecimal("350"), decoded.amount)
        // Full equality, raw tag tree included, once it has been through the decoder.
        assertEquals(decoded, decode(encode(decoded)))
    }

    @Test
    fun decimal_amount_round_trips() {
        val model = till(amount = BigDecimal("1250.5"))
        assertEquals(model, decode(encode(model)).copy(rawTags = emptyMap()))
    }

    @Test
    fun static_qr_with_timestamp_round_trips() {
        val model = till(createdAt = Instant.parse("2026-07-22T20:24:18.786Z"))
        assertEquals(model, decode(encode(model)).copy(rawTags = emptyMap()))
    }

    @Test
    fun saf_cx_wrapped_encoder_output_round_trips() {
        val model = till(amount = BigDecimal("99"))
        val link = "https://saf.cx/Q1?adj_label=" +
            java.net.URLEncoder.encode("qr_code://" + encode(model), "UTF-8")
        assertEquals(model, decode(link).copy(rawTags = emptyMap()))
    }

    @Test
    fun types_without_a_confirmed_code_are_not_encoded() {
        for (type in listOf(PayType.PAYBILL, PayType.SEND_MONEY, PayType.AGENT_WITHDRAW, PayType.UNKNOWN)) {
            val result = MpesaQrEncoder.encode(till().copy(type = type))
            assertTrue("$type", result is MpesaQrEncoder.Result.Unencodable)
        }
    }

    @Test
    fun non_digit_credit_party_is_not_encoded() {
        assertTrue(MpesaQrEncoder.encode(till().copy(creditParty = "49A")) is MpesaQrEncoder.Result.Unencodable)
    }

    @Test
    fun validity_window_round_trips_and_is_enforced() {
        val from = Instant.parse("2026-12-09T00:00:00Z")
        val until = Instant.parse("2026-12-16T00:00:00Z")
        val payload = encode(till(amount = BigDecimal("500")).copy(validFrom = from, validUntil = until))
        assertTrue(payload.contains("90"))

        val inside = MpesaQrDecoder.decode(payload, now = Instant.parse("2026-12-10T12:00:00Z"))
        check(inside is QrDecodeResult.Ok) { "expected Ok, got $inside" }
        assertEquals(from, inside.qr.validFrom)
        assertEquals(until, inside.qr.validUntil)
        assertEquals("4992342", inside.qr.creditParty)

        val late = MpesaQrDecoder.decode(payload, now = Instant.parse("2026-12-16T00:00:01Z"))
        assertEquals(QrDecodeResult.Err(QrError.Expired(until)), late)
        val early = MpesaQrDecoder.decode(payload, now = Instant.parse("2026-12-08T23:59:59Z"))
        assertEquals(QrDecodeResult.Err(QrError.NotYetValid(from)), early)
    }

    @Test
    fun no_window_adds_nothing_and_old_codes_never_expire() {
        assertFalse(EmvTlv.parse(encode(till())).let { (it as EmvTlv.Parsed.Ok).tags.containsKey(QrValidity.TAG) })
        val farFuture = MpesaQrDecoder.decode(premierCafe, now = Instant.parse("2099-01-01T00:00:00Z"))
        assertTrue(farFuture is QrDecodeResult.Ok)
    }

    @Test
    fun another_apps_template_90_is_not_read_as_a_window() {
        val foreign = EmvTlv.withCrc(
            premierCafe.dropLast(8) + "9036" + "0008other.qr" + "0120" + "2000-01-01T00:00:00Z"
        )
        val result = MpesaQrDecoder.decode(foreign, now = Instant.parse("2026-12-10T00:00:00Z"))
        check(result is QrDecodeResult.Ok) { "expected Ok, got $result" }
        assertEquals(null, result.qr.validUntil)
    }

    @Test
    fun payments_qr_package_has_no_android_or_app_imports() {
        val dir = resolveRepoFile("app/src/main/java/com/lipabill/app/payments/qr")
            ?: error("payments/qr source folder not found")
        val files = dir.listFiles { f -> f.extension == "kt" }.orEmpty()
        assertTrue(files.isNotEmpty())
        for (file in files) {
            val imports = file.readLines().filter { it.startsWith("import ") }
            for (line in imports) {
                assertFalse("${file.name}: $line", line.startsWith("import android"))
                assertFalse("${file.name}: $line", line.startsWith("import androidx"))
                assertFalse(
                    "${file.name}: $line",
                    line.startsWith("import com.lipabill") &&
                        !line.startsWith("import com.lipabill.app.payments.qr")
                )
            }
        }
    }
}
