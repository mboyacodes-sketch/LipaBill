package com.lipabill.app.bank

import com.lipabill.app.data.prefs.SecurePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Active profile, linked banks and saved Pesalink payees, kept in encrypted preferences. */
class BankStore(private val prefs: SecurePreferences) {

    private val _profile = MutableStateFlow(AppProfile.fromKey(prefs.activeProfile))
    val profile: StateFlow<AppProfile> = _profile.asStateFlow()

    private val _linked = MutableStateFlow(LinkedBank.decodeAll(prefs.linkedBanks))
    val linked: StateFlow<List<LinkedBank>> = _linked.asStateFlow()

    private val _payees = MutableStateFlow(BankPayee.decodeAll(prefs.bankPayees))
    val payees: StateFlow<List<BankPayee>> = _payees.asStateFlow()

    fun setProfile(profile: AppProfile) {
        if (profile == _profile.value) return
        prefs.activeProfile = profile.name
        _profile.value = profile
    }

    /** Links [bankId], replacing an earlier link to the same bank. */
    fun link(bankId: String, accountTail: String?, subscriptionId: Int, now: Long = System.currentTimeMillis()) {
        val next = _linked.value.filterNot { it.bankId == bankId } +
            LinkedBank(bankId, accountTail, subscriptionId, now)
        publishLinked(next)
    }

    fun unlink(bankId: String) = publishLinked(_linked.value.filterNot { it.bankId == bankId })

    fun linkedBank(bankId: String): LinkedBank? = _linked.value.firstOrNull { it.bankId == bankId }

    /**
     * Saves or updates [payee] after a send, counting it and keeping the name the bank
     * confirmed. A blank [confirmedName] keeps the one already saved.
     */
    fun rememberPayee(
        recipientBankId: String,
        account: String,
        label: String,
        confirmedName: String?,
        now: Long = System.currentTimeMillis()
    ): BankPayee {
        val normalized = normalizeAccountNumber(account)
        val existing = _payees.value.firstOrNull { it.recipientBankId == recipientBankId && it.account == normalized }
        val payee = BankPayee(
            recipientBankId = recipientBankId,
            account = normalized,
            confirmedName = confirmedName?.takeIf { it.isNotBlank() } ?: existing?.confirmedName,
            label = label.ifBlank { existing?.label ?: normalized },
            lastSentAt = now,
            timesSent = (existing?.timesSent ?: 0) + 1
        )
        val next = _payees.value.filterNot { it.key == payee.key } + payee
        prefs.bankPayees = next.map { it.encode() }.toSet()
        _payees.value = next.sortedByDescending { it.lastSentAt }
        return payee
    }

    fun forgetPayee(key: String) {
        val next = _payees.value.filterNot { it.key == key }
        prefs.bankPayees = next.map { it.encode() }.toSet()
        _payees.value = next
    }

    private fun publishLinked(next: List<LinkedBank>) {
        prefs.linkedBanks = next.map { it.encode() }.toSet()
        _linked.value = next.sortedBy { it.linkedAt }
    }
}
