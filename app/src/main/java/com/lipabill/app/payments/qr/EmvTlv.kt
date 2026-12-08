package com.lipabill.app.payments.qr

/**
 * EMVCo Merchant-Presented Mode tag/length/value fields.
 * Each field: 2-char tag, 2-digit length, value. Lengths count characters.
 */
object EmvTlv {
    const val TAG_CRC = "63"

    /** Tags whose value is itself a list of fields. */
    fun isTemplate(tag: String): Boolean {
        val n = tag.toIntOrNull() ?: return false
        return n in 26..51 || n == 62 || n in 80..99
    }

    sealed interface Parsed {
        data class Ok(val tags: Map<String, Any>) : Parsed
        data class Err(val reason: String) : Parsed
    }

    /**
     * Reads [payload] into an ordered map. Template values become nested maps;
     * a template that doesn't parse as fields is kept as its plain string.
     */
    fun parse(payload: String, nested: Boolean = false): Parsed {
        val out = LinkedHashMap<String, Any>()
        var i = 0
        while (i < payload.length) {
            if (i + 4 > payload.length) return Parsed.Err("truncated header at $i")
            val tag = payload.substring(i, i + 2)
            val lenText = payload.substring(i + 2, i + 4)
            if (!tag.all { it.isDigit() }) return Parsed.Err("bad tag at $i")
            if (!lenText.all { it.isDigit() }) return Parsed.Err("bad length for tag $tag")
            val len = lenText.toInt()
            val start = i + 4
            val end = start + len
            if (end > payload.length) return Parsed.Err("tag $tag runs past the end")
            val value = payload.substring(start, end)
            out[tag] = if (!nested && isTemplate(tag)) {
                when (val inner = parse(value, nested = true)) {
                    is Parsed.Ok -> inner.tags
                    is Parsed.Err -> value
                }
            } else {
                value
            }
            i = end
        }
        return Parsed.Ok(out)
    }

    /** Writes fields in map order. Values are String or nested maps (one level). */
    fun serialize(tags: Map<String, Any>): String = buildString {
        for ((tag, value) in tags) {
            val text = when (value) {
                is String -> value
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    serialize(value as Map<String, Any>)
                }
                else -> error("unsupported value for tag $tag")
            }
            append(field(tag, text))
        }
    }

    fun field(tag: String, value: String): String {
        require(tag.length == 2 && tag.all { it.isDigit() }) { "bad tag $tag" }
        require(value.length <= 99) { "tag $tag value too long" }
        return tag + value.length.toString().padStart(2, '0') + value
    }

    /** CRC-16/CCITT-FALSE: poly 0x1021, init 0xFFFF, no reflection, no final xor. */
    fun crc16(data: String): String {
        var crc = 0xFFFF
        for (b in data.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
        }
        return crc.toString(16).uppercase().padStart(4, '0')
    }

    /** Appends `6304` and its CRC to a payload that has no CRC yet. */
    fun withCrc(body: String): String {
        val head = body + TAG_CRC + "04"
        return head + crc16(head)
    }

    @Suppress("UNCHECKED_CAST")
    fun sub(tags: Map<String, Any>, tag: String): Map<String, Any>? = tags[tag] as? Map<String, Any>

    fun text(tags: Map<String, Any>?, tag: String): String? = tags?.get(tag) as? String
}
