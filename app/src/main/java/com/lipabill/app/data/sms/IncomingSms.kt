package com.lipabill.app.data.sms

/**
 * Joins multipart SMS parts from one broadcast so the parser sees the same
 * assembled body the inbox stores. GSM-7 concatenated messages split at 153
 * characters, which can cut a thousands-separated M-PESA balance in half.
 */
internal object IncomingSms {

    data class Part(
        val address: String,
        val body: String,
        val timestampMillis: Long
    )

    data class Assembled(
        val address: String,
        val body: String,
        val timestampMillis: Long
    )

    fun assemble(parts: List<Part>): List<Assembled> {
        if (parts.isEmpty()) return emptyList()
        val assembled = ArrayList<Assembled>()
        var address = parts[0].address
        val body = StringBuilder(parts[0].body)
        var timestamp = parts[0].timestampMillis
        for (index in 1 until parts.size) {
            val part = parts[index]
            if (part.address == address) {
                body.append(part.body)
            } else {
                assembled += Assembled(address, body.toString(), timestamp)
                address = part.address
                body.setLength(0)
                body.append(part.body)
                timestamp = part.timestampMillis
            }
        }
        assembled += Assembled(address, body.toString(), timestamp)
        return assembled
    }
}
