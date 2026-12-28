package com.lipabill.app.engage

import com.lipabill.app.data.foldPayeeName
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.viewmodel.payeeKey
import com.lipabill.app.viewmodel.payeeMarkCandidates
import com.lipabill.app.viewmodel.phoneKey

/**
 * Keys that can identify the same payee across a typed Send/Pay draft and a later SMS.
 * Till and paybill numbers are shorter than a phone, so they also keep `till:` / `bill:` aliases.
 */
fun payCategoryKeys(tx: MpesaTransaction): Set<String> {
    val out = linkedSetOf<String>()
    payeeKey(tx)?.let { out += it }
    out += payeeMarkCandidates(tx)
    tx.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }?.let { out += foldPayeeName(it) }
    val digits = tx.counterpartyPhone?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }
    if (digits != null) {
        out += "tel:$digits"
        phoneKey(tx.counterpartyPhone)?.let { out += "tel:$it" }
        when (tx.type) {
            TransactionType.PAYBILL -> out += "bill:$digits"
            TransactionType.BUY_GOODS -> out += "till:$digits"
            TransactionType.POCHI -> out += "pochi:$digits"
            else -> Unit
        }
    }
    return out.filter { it.isNotBlank() }.toSet()
}

/** True when two ledger rows (or a draft and a stored payment) are the same payee. */
fun samePayee(a: MpesaTransaction, b: MpesaTransaction): Boolean {
    val left = payCategoryKeys(a)
    val right = payCategoryKeys(b)
    if (left.any { key -> right.any { it.equals(key, ignoreCase = true) } }) return true
    val da = a.counterpartyPhone?.filter { it.isDigit() }.orEmpty()
    val db = b.counterpartyPhone?.filter { it.isDigit() }.orEmpty()
    if (da.isNotEmpty() && da == db) return true
    val na = phoneKey(a.counterpartyPhone)
    val nb = phoneKey(b.counterpartyPhone)
    return na != null && na == nb
}

/** Earlier outgoing payments to this payee. */
fun priorPayeePayments(
    draft: MpesaTransaction,
    history: List<MpesaTransaction>
): List<MpesaTransaction> =
    history.filter { row ->
        row.type.isOutgoing() &&
            !row.ownTransfer &&
            row.type != TransactionType.FULIZA &&
            samePayee(draft, row)
    }

/**
 * Stored override for this payee, including till / paybill aliases written at payment time.
 */
fun spendOverrideCategory(
    tx: MpesaTransaction,
    payeeKey: String?,
    overrides: Map<String, String>
): SpendCategory? {
    if (overrides.isEmpty()) return null
    fun lookup(key: String): SpendCategory? {
        SpendCategory.fromId(overrides[key])?.let { return it }
        for ((storedKey, id) in overrides) {
            if (storedKey.equals(key, ignoreCase = true)) {
                SpendCategory.fromId(id)?.let { return it }
            }
        }
        return null
    }
    if (payeeKey != null) lookup(payeeKey)?.let { return it }
    for (key in payCategoryKeys(tx)) {
        lookup(key)?.let { return it }
    }
    return null
}

/**
 * True when this payee already has a usable category: a saved override, or a prior
 * payment whose auto label does not need a check (till Shopping, paybill Bills, food).
 */
fun payeeAlreadyCategorized(
    draft: MpesaTransaction,
    priors: List<MpesaTransaction>,
    overrides: Map<String, String>
): Boolean {
    if (spendOverrideCategory(draft, payeeKey(draft), overrides) != null) return true
    if (priors.any { spendOverrideCategory(it, payeeKey(it), overrides) != null }) return true
    return priors.any { !needsCategoryReview(it.type, it.counterpartyName) }
}

/**
 * Show the optional category chips on the payment check.
 * First payment always offers them. A repeat skips when the payee already has a category.
 * [repeatOf] is the original row on the Repeat screen.
 */
fun shouldShowPayCategoryPrompt(
    draft: MpesaTransaction,
    history: List<MpesaTransaction>,
    overrides: Map<String, String>,
    repeatOf: MpesaTransaction? = null
): Boolean {
    val priors = priorPayeePayments(draft, history).let { found ->
        if (repeatOf == null) found
        else (found + repeatOf).distinctBy { "${it.id}:${it.code}:${it.timestampMillis}" }
    }
    val isRepeat = repeatOf != null || priors.isNotEmpty()
    if (!isRepeat) return true
    return !payeeAlreadyCategorized(draft, priors, overrides)
}

/** Category Insights would use for this draft, including a saved override. */
fun suggestedPayCategory(
    draft: MpesaTransaction,
    overrides: Map<String, String>
): SpendCategory =
    spendOverrideCategory(draft, payeeKey(draft), overrides)
        ?: autoSpendCategory(draft.type, draft.counterpartyName)

/** Keys to write when the user picks a category on the payment check. */
fun payCategorySaveKeys(
    draft: MpesaTransaction,
    history: List<MpesaTransaction>,
    repeatOf: MpesaTransaction? = null
): Set<String> {
    val keys = payCategoryKeys(draft).toMutableSet()
    priorPayeePayments(draft, history).forEach { keys += payCategoryKeys(it) }
    if (repeatOf != null) keys += payCategoryKeys(repeatOf)
    return keys
}

/** Outgoing chips on Send / Pay. Income stays on receipts of money in. */
val payCategoryChoices: List<SpendCategory> =
    SpendCategory.editable.filter { it != SpendCategory.INCOME }
