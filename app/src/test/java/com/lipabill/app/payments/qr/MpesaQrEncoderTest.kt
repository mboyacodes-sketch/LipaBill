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
