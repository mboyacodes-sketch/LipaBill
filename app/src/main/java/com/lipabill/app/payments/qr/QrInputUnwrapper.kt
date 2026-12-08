package com.lipabill.app.payments.qr

import java.net.URLDecoder

/**
 * Turns whatever a scanner returned into something [MpesaQrDecoder] can read.
 * Never throws.
 */
object QrInputUnwrapper {

    /** Longest input we look at. EMV payloads top out around 512 chars; links add a little. */
    const val MAX_INPUT = 2_048

    const val EMV_PREFIX = "000201"
    const val QR_CODE_SCHEME = "qr_code://"
    private const val ADJ_LABEL = "adj_label="

    sealed interface Unwrapped {
        data class Emv(val payload: String, val fromLink: Boolean) : Unwrapped
        /** Another format already turned it into a model (e.g. a LipaBill link). */
        data class Decoded(val result: QrDecodeResult) : Unwrapped
        data class Err(val error: QrError) : Unwrapped
    }

    /**
     * Extra formats outside this package (LipaBill links live in the app).
     * Return null when [raw] isn't yours.
     */
    fun interface ExtraFormat {
        fun tryDecode(raw: String): QrDecodeResult?
    }

    fun unwrap(input: String?, extras: List<ExtraFormat> = emptyList()): Unwrapped {
        val raw = input?.trim().orEmpty()
        if (raw.isEmpty()) return Unwrapped.Err(QrError.Empty)
        if (raw.length > MAX_INPUT) return Unwrapped.Err(QrError.Unsupported)

        if (raw.startsWith(EMV_PREFIX)) return Unwrapped.Emv(raw, fromLink = false)

        if (raw.startsWith(QR_CODE_SCHEME, ignoreCase = true)) {
            return emvOrUnsupported(raw.substring(QR_CODE_SCHEME.length), fromLink = true)
        }

        fromSafaricomLink(raw)?.let { return it }

        for (extra in extras) {
            val decoded = runCatching { extra.tryDecode(raw) }.getOrNull() ?: continue
            return Unwrapped.Decoded(decoded)
        }
        return Unwrapped.Err(QrError.Unsupported)
    }

    /** `https://saf.cx/XXXX?adj_label=qr_code%3A%2F%2F<payload>` — any host, the CRC guards the payload. */
    private fun fromSafaricomLink(raw: String): Unwrapped? {
        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val query = raw.substringAfter('?', missingDelimiterValue = "").substringBefore('#')
        val encoded = query.split('&')
            .firstOrNull { it.startsWith(ADJ_LABEL) }
            ?.removePrefix(ADJ_LABEL)
            ?: return null
        val decoded = try {
            URLDecoder.decode(encoded, "UTF-8")
        } catch (_: IllegalArgumentException) {
            return Unwrapped.Err(QrError.Malformed("bad link encoding"))
        }
        if (!decoded.startsWith(QR_CODE_SCHEME, ignoreCase = true)) return null
        return emvOrUnsupported(decoded.substring(QR_CODE_SCHEME.length), fromLink = true)
    }

    private fun emvOrUnsupported(payload: String, fromLink: Boolean): Unwrapped =
        if (payload.startsWith(EMV_PREFIX)) {
            Unwrapped.Emv(payload, fromLink)
        } else {
            Unwrapped.Err(QrError.Unsupported)
        }
}
