package com.lipabill.app.bank

/**
 * A bank the user linked for Pesalink. Local only: the bank, the SIM that reaches it and
 * the last digits of the account as their SMS print them. No PIN, no full account number.
 */
data class LinkedBank(
    val bankId: String,
    /** Last digits as the bank's SMS show them ("4821"), or null when none were found. */
    val accountTail: String?,
    /** SIM subscription that dials the bank (the number registered with it), -1 = ask. */
    val subscriptionId: Int,
    val linkedAt: Long
) {
    val bank: KenyanBank? get() = BankDirectory.byId(bankId)

    fun encode(): String = listOf(bankId, accountTail.orEmpty(), subscriptionId, linkedAt).joinToString(SEP)

    companion object {
        private const val SEP = "|"

        fun decode(raw: String): LinkedBank? {
            val parts = raw.split(SEP)
            if (parts.size != 4) return null
            val id = parts[0].takeIf { BankDirectory.byId(it) != null } ?: return null
            return LinkedBank(
                bankId = id,
                accountTail = parts[1].takeIf { it.isNotBlank() },
                subscriptionId = parts[2].toIntOrNull() ?: -1,
                linkedAt = parts[3].toLongOrNull() ?: 0L
            )
        }

        fun decodeAll(raw: Set<String>): List<LinkedBank> =
            raw.mapNotNull(::decode).sortedBy { it.linkedAt }
    }
}

/**
 * Someone the user sends to by Pesalink: their bank, account number and the name the
 * sending bank showed on its confirm screen (kept so a changed name can be flagged).
 */
data class BankPayee(
    val recipientBankId: String,
    val account: String,
    val confirmedName: String?,
    val label: String,
    val lastSentAt: Long,
    val timesSent: Int
) {
    val key: String get() = "$recipientBankId:$account"

    val recipientBank: RecipientBank? get() = BankDirectory.recipientById(recipientBankId)

    fun encode(): String = listOf(
        recipientBankId, account, confirmedName.orEmpty(), label, lastSentAt, timesSent
    ).joinToString(SEP) { it.toString().replace(SEP, " ") }

    companion object {
        private const val SEP = "|"

        fun decode(raw: String): BankPayee? {
            val p = raw.split(SEP)
            if (p.size != 6) return null
            if (BankDirectory.recipientById(p[0]) == null || p[1].isBlank()) return null
            return BankPayee(
                recipientBankId = p[0],
                account = p[1],
                confirmedName = p[2].takeIf { it.isNotBlank() },
                label = p[3].ifBlank { p[1] },
                lastSentAt = p[4].toLongOrNull() ?: 0L,
                timesSent = p[5].toIntOrNull() ?: 0
            )
        }

        fun decodeAll(raw: Set<String>): List<BankPayee> =
            raw.mapNotNull(::decode).sortedByDescending { it.lastSentAt }
    }
}

/** Account digits only, as banks accept them (no spaces or dashes). */
fun normalizeAccountNumber(raw: String): String = raw.filter { it.isLetterOrDigit() }.uppercase()

/** A bank account number is 6 to 20 letters or digits once spaces are dropped. */
fun isPlausibleAccount(raw: String): Boolean = normalizeAccountNumber(raw).length in 6..20

/** "••4821" for an account tail, "" when unknown. */
fun maskedTail(tail: String?): String = tail?.let { "••$it" }.orEmpty()

private val ACCOUNT_TAIL = Regex(
    """(?i)\b(?:a/?c(?:count)?|acc(?:t|ount)?\.?|account\s+no\.?|account\s+number)\s*(?:no\.?|number)?\s*[:.]?\s*[*xX•#.\-]*\d*[*xX•]+(\d{3,4})\b"""
)
private val ACCOUNT_TAIL_ENDING = Regex("""(?i)\baccount\s+ending\s+(?:in\s+)?(\d{3,4})\b""")

/**
 * Last digits of the user's own account from a bank SMS ("A/C XXXX4821", "account ending
 * 4821", "Acct ****4821"). Null when the text shows no masked account.
 */
fun accountTailFromSms(body: String): String? =
    ACCOUNT_TAIL_ENDING.find(body)?.groupValues?.get(1)
        ?: ACCOUNT_TAIL.find(body)?.groupValues?.get(1)
