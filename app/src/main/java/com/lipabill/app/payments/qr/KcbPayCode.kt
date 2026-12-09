package com.lipabill.app.payments.qr

/**
 * KCB app "pay me" codes: plain text, not KE-QR, split on `_`:
 * `$P$` _ account _ amount (empty when the payer types it) _ phone,
 * e.g. `$P$_1220272604__254712345678`.
 *
 * TODO(kcb-qr): read from one real code (no amount). The amount slot is from that layout,
 *  not yet seen filled in. M-Pesa pays a KCB account through KCB's paybill [KCB_PAYBILL]
 *  with the account number as the account, so the code becomes that paybill payment.
 *  INFERRED, so the user confirms the type with one tap before Pay.
 */
object KcbPayCode : QrInputUnwrapper.ExtraFormat {

    const val PREFIX = "\$P\$"
    const val KCB_PAYBILL = "522522"
    const val NAME = "KCB account"

    private val ACCOUNT = Regex("""\d{6,16}""")
    private val PHONE = Regex("""\d{9,15}""")

    override fun tryDecode(raw: String): QrDecodeResult? {
        val parts = raw.trim().split('_')
        if (parts.first() != PREFIX || parts.size !in 2..4) return null
        val account = parts[1].takeIf { ACCOUNT.matches(it) } ?: return null
        val amountText = parts.getOrNull(2).orEmpty()
        val phone = parts.getOrNull(3).orEmpty()
        if (phone.isNotEmpty() && !PHONE.matches(phone)) return null
        val amount = if (amountText.isEmpty()) {
            null
        } else {
            // A KCB code with an amount we can't read must not open with a blank or wrong amount.
            MpesaQrDecoder.parseAmount(amountText)
                ?: return QrDecodeResult.Err(QrError.Malformed("bad KCB amount"))
        }
        return QrDecodeResult.Ok(
            MpesaQr(
                type = PayType.PAYBILL,
                creditParty = KCB_PAYBILL,
                accountRef = account,
                merchantName = NAME,
                amount = amount,
                currency = "KES",
                isDynamic = amount != null,
                createdAt = null,
                rawTags = mapOf("kcb" to account),
                typeConfidence = TypeConfidence.INFERRED
            )
        )
    }
}
