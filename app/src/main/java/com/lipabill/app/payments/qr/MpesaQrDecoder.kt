package com.lipabill.app.payments.qr

import java.math.BigDecimal
import java.time.Instant
import java.time.format.DateTimeParseException

object MpesaQrDecoder {

    private val CURRENCY_LETTERS = mapOf("404" to "KES")

    /** Scanner text → model. Never throws. */
    fun decode(
        input: String?,
        extras: List<QrInputUnwrapper.ExtraFormat> = emptyList(),
        now: Instant = Instant.now()
    ): QrDecodeResult =
        try {
            when (val u = QrInputUnwrapper.unwrap(input, extras)) {
                is QrInputUnwrapper.Unwrapped.Emv -> decodeEmv(u.payload, now)
                is QrInputUnwrapper.Unwrapped.Decoded -> u.result
                is QrInputUnwrapper.Unwrapped.Err -> QrDecodeResult.Err(u.error)
            }
        } catch (e: RuntimeException) {
            QrDecodeResult.Err(QrError.Malformed("unexpected: ${e::class.simpleName}"))
        }

    fun decodeEmv(payload: String, now: Instant = Instant.now()): QrDecodeResult {
        crcError(payload)?.let { return QrDecodeResult.Err(it) }

        val tags = when (val parsed = EmvTlv.parse(payload)) {
            is EmvTlv.Parsed.Ok -> parsed.tags
            is EmvTlv.Parsed.Err -> return QrDecodeResult.Err(QrError.Malformed(parsed.reason))
        }
        if (EmvTlv.text(tags, "00") != "01") {
            return QrDecodeResult.Err(QrError.Malformed("payload format indicator is not 01"))
        }

        val resolved = PayTypeResolver.resolve(tags)
        val creditParty = resolved.creditParty ?: return QrDecodeResult.Err(QrError.NoCreditParty)

        val amount = when (val text = EmvTlv.text(tags, "54")) {
            null -> null
            else -> parseAmount(text) ?: return QrDecodeResult.Err(QrError.Malformed("bad amount"))
        }

        val validity = EmvTlv.sub(tags, QrValidity.TAG)
            .takeIf { EmvTlv.text(it, "00") == QrValidity.GUID }
        val validFrom = EmvTlv.text(validity, QrValidity.SUB_FROM)?.let(::parseInstant)
        val validUntil = EmvTlv.text(validity, QrValidity.SUB_UNTIL)?.let(::parseInstant)
        if (validUntil != null && now.isAfter(validUntil)) return QrDecodeResult.Err(QrError.Expired(validUntil))
        if (validFrom != null && now.isBefore(validFrom)) return QrDecodeResult.Err(QrError.NotYetValid(validFrom))

        return QrDecodeResult.Ok(
            MpesaQr(
                type = resolved.type,
                creditParty = creditParty,
                accountRef = resolved.accountRef,
                merchantName = EmvTlv.text(tags, "59")?.trim()?.takeIf { it.isNotEmpty() },
                amount = amount,
                currency = EmvTlv.text(tags, "53")?.let { CURRENCY_LETTERS[it] ?: it },
                isDynamic = EmvTlv.text(tags, "01") == "12",
                createdAt = EmvTlv.text(EmvTlv.sub(tags, "82"), "01")?.let(::parseInstant),
                rawTags = tags,
                typeConfidence = resolved.confidence,
                validFrom = validFrom,
                validUntil = validUntil,
                mpesaRoutable = resolved.mpesaRoutable,
                issuer = resolved.issuer
            )
        )
    }

    /** CRC must be the last field: `6304XXXX`, over everything before XXXX. */
    private fun crcError(payload: String): QrError? {
        if (payload.length < 8) return QrError.Malformed("too short")
        val marker = payload.length - 8
        if (payload.substring(marker, marker + 4) != EmvTlv.TAG_CRC + "04") return QrError.MissingCrc
        val actual = payload.takeLast(4).uppercase()
        val expected = EmvTlv.crc16(payload.dropLast(4))
        return if (actual == expected) null else QrError.BadCrc(expected = expected, actual = actual)
    }

    /** Positive, at most two decimals. Trailing zeros dropped so "350.00" == "350". */
    internal fun parseAmount(text: String): BigDecimal? {
        val value = text.trim().toBigDecimalOrNull() ?: return null
        if (value.signum() <= 0 || value.scale() > 2) return null
        return normalizeAmount(value)
    }

    /** "350.00" → 350, "12.50" → 12.5. Never scientific notation (scale stays ≥ 0). */
    fun normalizeAmount(value: BigDecimal): BigDecimal {
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() < 0) stripped.setScale(0) else stripped
    }

    private fun parseInstant(text: String): Instant? = try {
        Instant.parse(text)
    } catch (_: DateTimeParseException) {
        null
    }
}
