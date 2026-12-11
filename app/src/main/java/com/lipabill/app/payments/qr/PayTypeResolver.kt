package com.lipabill.app.payments.qr

/**
 * The one place that turns a parsed KE-QR / M-Pesa tag tree into who gets paid and how.
 *
 * TODO(scan-to-pay): most of this is inferred, not confirmed. Each item below needs a real
 *  Safaricom QR of that kind to confirm:
 *  - Tag 83 sub 01 "02" = Buy Goods (till). Seen on one real static till QR. INFERRED.
 *  - Paybill, Send Money, and agent codes for tag 83 sub 01: UNKNOWN. Add them to [MPESA_TYPE_CODES]
 *    only once seen on a real code. Until then those QRs resolve to UNKNOWN and the user picks.
 *  - Where the paybill account number lives: probably tag 62 sub 01 (bill number) or sub 05
 *    (reference label). [ACCOUNT_REF_SUBTAGS] is the order we try. Note 62/05 = "01" on the till
 *    QR, so we only read an account for PAYBILL.
 *  - A credit party that is a Kenyan mobile number is treated as SEND_MONEY (INFERRED).
 */
object PayTypeResolver {

    data class Resolution(
        val type: PayType,
        val confidence: TypeConfidence,
        val creditParty: String?,
        val accountRef: String?,
        /** The code has Safaricom's M-Pesa section; anything else is another institution's. */
        val mpesaRoutable: Boolean = true,
        val issuer: String? = null
    )

    const val KE_QR_GUID = "ke.go.qr"
    const val MPESA_GUID = "m-pesa.com"
    const val MPESA_TEMPLATE_TAG = "83"
    const val MPESA_TYPE_SUBTAG = "01"
    const val ACCOUNT_SUBTAG = "01"

    /** Tag 83 sub 01 → type. Every entry here is still INFERRED. */
    val MPESA_TYPE_CODES: Map<String, PayType> = mapOf(
        "02" to PayType.TILL
    )

    /** Inverse for the encoder; only types we have a code for can be encoded. */
    val MPESA_CODE_FOR_TYPE: Map<PayType, String> =
        MPESA_TYPE_CODES.entries.associate { (code, type) -> type to code }

    val ACCOUNT_REF_SUBTAGS = listOf("01", "05")
    const val ADDITIONAL_DATA_TAG = "62"

    private val KENYAN_MOBILE = Regex("^(?:254|0)(?:7|1)\\d{8}$")

    fun resolve(tags: Map<String, Any>): Resolution {
        val creditParty = merchantAccount(tags)
        // Only Safaricom's own section makes it an M-Pesa code. `ke.go.qr` alone is shared by
        // every KE-QR institution, so a bank's code would otherwise be read as a till or phone.
        val mpesa = mpesaTemplate(tags)
        if (mpesa == null) {
            return Resolution(
                type = PayType.UNKNOWN,
                confidence = TypeConfidence.NONE,
                creditParty = creditParty,
                accountRef = null,
                mpesaRoutable = false,
                issuer = issuerLabel(tags)
            )
        }
        val code = EmvTlv.text(mpesa, MPESA_TYPE_SUBTAG)
        val mapped = code?.let { MPESA_TYPE_CODES[it] }

        val (type, confidence) = when {
            mapped != null -> mapped to TypeConfidence.INFERRED
            creditParty != null && KENYAN_MOBILE.matches(creditParty) ->
                PayType.SEND_MONEY to TypeConfidence.INFERRED
            else -> PayType.UNKNOWN to TypeConfidence.NONE
        }
        return Resolution(
            type = type,
            confidence = confidence,
            creditParty = creditParty,
            accountRef = if (type == PayType.PAYBILL) accountRef(tags) else null
        )
    }

    /** First merchant-account template (26–51): prefer the KE-QR GUID, else any with digits in sub 01. */
    fun merchantAccount(tags: Map<String, Any>): String? {
        val templates = (26..51).mapNotNull { n -> EmvTlv.sub(tags, n.toString()) }
        val preferred = templates.firstOrNull { EmvTlv.text(it, "00") == KE_QR_GUID } ?: templates.firstOrNull()
        val raw = EmvTlv.text(preferred, ACCOUNT_SUBTAG) ?: return null
        return raw.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    fun accountRef(tags: Map<String, Any>): String? {
        val extra = EmvTlv.sub(tags, ADDITIONAL_DATA_TAG) ?: return null
        return ACCOUNT_REF_SUBTAGS.firstNotNullOfOrNull { sub ->
            EmvTlv.text(extra, sub)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    /** Tag 83 labelled `m-pesa.com`. An unlabelled tag 83 doesn't count. */
    private fun mpesaTemplate(tags: Map<String, Any>): Map<String, Any>? {
        val t = EmvTlv.sub(tags, MPESA_TEMPLATE_TAG) ?: return null
        return t.takeIf { EmvTlv.text(it, "00").equals(MPESA_GUID, ignoreCase = true) }
    }

    /** The label of the first account section that isn't the shared KE-QR one, if any. */
    private fun issuerLabel(tags: Map<String, Any>): String? =
        (26..51).asSequence()
            .mapNotNull { n -> EmvTlv.text(EmvTlv.sub(tags, n.toString()), "00") }
            .firstOrNull { !it.equals(KE_QR_GUID, ignoreCase = true) }
}
