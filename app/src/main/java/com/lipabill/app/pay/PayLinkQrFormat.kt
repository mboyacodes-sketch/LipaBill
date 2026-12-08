package com.lipabill.app.pay

import com.lipabill.app.payments.qr.MpesaQr
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.QrDecodeResult
import com.lipabill.app.payments.qr.QrError
import com.lipabill.app.payments.qr.QrInputUnwrapper
import com.lipabill.app.payments.qr.TypeConfidence

/**
 * LipaBill's own Request-screen QR (`https://lipabill.app/p/{code}`) for Scan to Pay.
 * v1–v3 open offline. Sealed v4 links need lipabill.app, so Scan to Pay reports them
 * instead of going online.
 */
object PayLinkQrFormat : QrInputUnwrapper.ExtraFormat {

    override fun tryDecode(raw: String): QrDecodeResult? {
        PayLink.parse(raw)?.let { return QrDecodeResult.Ok(toQr(it)) }
        if (PayLink.isSealed(raw)) return QrDecodeResult.Err(QrError.SealedLipaBillLink)
        return null
    }

    fun toQr(target: PayLink.Target): MpesaQr = MpesaQr(
        type = when (target.kind) {
            PayLink.Kind.PHONE -> PayType.SEND_MONEY
            PayLink.Kind.TILL -> PayType.TILL
            PayLink.Kind.PAYBILL -> PayType.PAYBILL
        },
        creditParty = target.identifier,
        accountRef = target.account,
        merchantName = null,
        amount = target.amountShillings?.toBigDecimal(),
        currency = "KES",
        isDynamic = target.amountShillings != null,
        createdAt = null,
        rawTags = mapOf("format" to "lipabill-paylink", "kind" to target.kind.name),
        typeConfidence = TypeConfidence.CONFIRMED
    )
}
