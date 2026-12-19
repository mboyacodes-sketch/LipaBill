package com.lipabill.app.bank

/** One Pesalink send the user reviewed: from their bank to an account at another. */
data class BankTransferDraft(
    val sender: KenyanBank,
    val recipient: RecipientBank,
    val account: String,
    val amount: Double,
    val reference: String?,
    val payeeLabel: String
) {
    /** Nothing to send without an amount and a plausible account. Limits are the bank's to enforce. */
    val isValid: Boolean get() = amount > 0.0 && isPlausibleAccount(account)
}

/** Why a bank send can't start, in words the user can act on. */
fun BankTransferDraft.problem(): String? = when {
    amount <= 0.0 -> "Enter an amount"
    !isPlausibleAccount(account) -> "Check the account number"
    else -> null
}
