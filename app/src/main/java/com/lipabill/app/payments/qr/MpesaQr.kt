package com.lipabill.app.payments.qr

import java.math.BigDecimal
import java.time.Instant

/*
 * Scan to Pay — pure Kotlin. No Android, no app imports, so this package can be
 * ported line for line to Swift. A unit test fails the build if that changes.
 */

enum class PayType { TILL, PAYBILL, SEND_MONEY, AGENT_WITHDRAW, UNKNOWN }

/** How sure we are about [MpesaQr.type]. Anything below CONFIRMED is shown to the user as changeable. */
enum class TypeConfidence {
    /** The code says so in a format we fully understand (e.g. LipaBill's own links). */
    CONFIRMED,
    /** Read from a field whose meaning we have only seen on a few real codes. */
    INFERRED,
    /** No idea. The user must pick before paying. */
    NONE
}

data class MpesaQr(
    val type: PayType,
    /** Till, paybill business number, or MSISDN. Digits only. */
    val creditParty: String,
    /** Paybill account number, if present. */
    val accountRef: String?,
    /** Tag 59. */
    val merchantName: String?,
    /** Tag 54. Null means the payer types the amount. */
    val amount: BigDecimal?,
    /** Tag 53 mapped to ISO letters ("404" → "KES"); unknown codes stay numeric. */
    val currency: String?,
    /** Tag 01: "12" dynamic, "11" static. */
    val isDynamic: Boolean,
    /** Tag 82 sub 01, when it parses as an ISO instant. */
    val createdAt: Instant?,
    /** Full tag tree: values are String or nested Map<String, Any>. Debug only — never log in release. */
    val rawTags: Map<String, Any>,
    val typeConfidence: TypeConfidence = TypeConfidence.NONE,
    /** Validity window, see [QrValidity]. Null ends are open. */
    val validFrom: Instant? = null,
    val validUntil: Instant? = null,
    /**
     * False when the code belongs to another bank or app (no Safaricom M-Pesa section):
     * its number may be a bank account or a PesaLink route, so LipaBill only offers copy.
     */
    val mpesaRoutable: Boolean = true,
    /** Who issued a non-M-Pesa code, from its account section's label (e.g. "ke.co.equity"). */
    val issuer: String? = null
)

/**
 * Optional validity window (NotBefore / NotAfter), so an invoice or promo code stops
 * working after a date. Stored in an EMV "unreserved template" (tags 80–99), which
 * other apps should skip.
 *
 * TODO(interop-qr): the KE-QR standard may already define fields for this. Until we have
 *  that section, LipaBill uses its own template: tag [TAG], GUID [GUID], sub 01 = from,
 *  sub 02 = until, both ISO-8601 UTC. Other apps won't enforce it; LipaBill's scanner does.
 */
object QrValidity {
    const val TAG = "90"
    const val GUID = "app.lipabill"
    const val SUB_FROM = "01"
    const val SUB_UNTIL = "02"
}

sealed interface QrError {
    /** Nothing to read. */
    data object Empty : QrError
    /** Not an EMV payload, a saf.cx link, or a LipaBill link. */
    data object Unsupported : QrError
    /** A field runs past the end, a length isn't two digits, or a required field is missing. */
    data class Malformed(val reason: String) : QrError
    /** Tag 63 missing or not the last field. */
    data object MissingCrc : QrError
    data class BadCrc(val expected: String, val actual: String) : QrError
    /** LipaBill v4 link: only lipabill.app can open it, and Scan to Pay stays offline. */
    data object SealedLipaBillLink : QrError
    /** Parsed fine but has no till, paybill, or phone to pay. */
    data object NoCreditParty : QrError
    /** Past its [MpesaQr.validUntil]. */
    data class Expired(val at: Instant) : QrError
    /** Before its [MpesaQr.validFrom]. */
    data class NotYetValid(val from: Instant) : QrError
}

sealed interface QrDecodeResult {
    data class Ok(val qr: MpesaQr) : QrDecodeResult
    data class Err(val error: QrError) : QrDecodeResult
}

fun QrDecodeResult.qrOrNull(): MpesaQr? = (this as? QrDecodeResult.Ok)?.qr
