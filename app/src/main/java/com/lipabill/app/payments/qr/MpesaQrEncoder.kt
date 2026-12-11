package com.lipabill.app.payments.qr

/**
 * Model → EMV payload with CRC, in the same field order as real Safaricom till QRs.
 * Only types with a known tag-83 code can be encoded (today: TILL). See [PayTypeResolver].
 */
object MpesaQrEncoder {

    sealed interface Result {
        data class Ok(val payload: String) : Result
        data class Unencodable(val reason: String) : Result
    }

    private val CURRENCY_NUMERIC = mapOf("KES" to "404")

    fun encode(qr: MpesaQr): Result {
        val code = PayTypeResolver.MPESA_CODE_FOR_TYPE[qr.type]
            ?: return Result.Unencodable("no confirmed QR code for ${qr.type}")
        if (qr.creditParty.isEmpty() || !qr.creditParty.all(Char::isDigit)) {
            return Result.Unencodable("credit party must be digits")
        }

        val tags = LinkedHashMap<String, Any>()
        tags["00"] = "01"
        tags["01"] = if (qr.isDynamic) "12" else "11"
        tags["28"] = linkedMapOf<String, Any>("00" to PayTypeResolver.KE_QR_GUID, "01" to qr.creditParty)
        tags["52"] = "0000"
        tags["53"] = qr.currency?.let { CURRENCY_NUMERIC[it] ?: it } ?: "404"
        qr.amount?.let { tags["54"] = MpesaQrDecoder.normalizeAmount(it).toPlainString() }
        tags["58"] = "KE"
        qr.merchantName?.let { tags["59"] = it }
        tags["61"] = "00"
        val extra = linkedMapOf<String, Any>()
        qr.accountRef?.let { extra[PayTypeResolver.ACCOUNT_REF_SUBTAGS.first()] = it }
        extra["05"] = "01" // as on the real till QR; meaning unconfirmed
        tags["62"] = extra
        qr.createdAt?.let {
            tags["82"] = linkedMapOf<String, Any>("00" to PayTypeResolver.KE_QR_GUID, "01" to it.toString())
        }
        tags["83"] = linkedMapOf<String, Any>(
            "00" to PayTypeResolver.MPESA_GUID,
            "01" to code,
            "03" to "00000",
            "04" to "00000"
        )
        if (qr.validFrom != null || qr.validUntil != null) {
            val window = linkedMapOf<String, Any>("00" to QrValidity.GUID)
            qr.validFrom?.let { window[QrValidity.SUB_FROM] = it.toString() }
            qr.validUntil?.let { window[QrValidity.SUB_UNTIL] = it.toString() }
            tags[QrValidity.TAG] = window
        }

        return try {
            Result.Ok(EmvTlv.withCrc(EmvTlv.serialize(tags)))
        } catch (e: IllegalArgumentException) {
            Result.Unencodable(e.message ?: "field too long")
        }
    }
}
