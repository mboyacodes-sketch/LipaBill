package com.lipabill.app.ui.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.engage.payCategorySaveKeys
import com.lipabill.app.engage.shouldShowPayCategoryPrompt
import com.lipabill.app.engage.suggestedPayCategory

/**
 * Optional category on the payment check. Collects the full wallet so a repeat
 * is not missed just because Home only holds a page of history.
 */
@Stable
class PayCategorySession internal constructor(
    val show: Boolean,
    val suggested: SpendCategory,
    val picked: SpendCategory?,
    val onPick: (SpendCategory) -> Unit,
    private val persistPicked: () -> Unit
) {
    fun persistIfPicked() = persistPicked()
}

@Composable
fun rememberPayCategorySession(
    draft: MpesaTransaction?,
    repeatOf: MpesaTransaction? = null
): PayCategorySession {
    val context = LocalContext.current
    val app = context.applicationContext as LipaBillApp
    val history by app.repository.observeWallet(fuliza = false)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val overrides by app.spendCategoryOverrides.collectAsStateWithLifecycle()
    var picked by remember(draft?.counterpartyPhone, draft?.counterpartyName, draft?.type, repeatOf?.id) {
        mutableStateOf<SpendCategory?>(null)
    }
    val show = draft != null && shouldShowPayCategoryPrompt(draft, history, overrides, repeatOf)
    val suggested = draft?.let { suggestedPayCategory(it, overrides) } ?: SpendCategory.OTHER
    return PayCategorySession(
        show = show,
        suggested = suggested,
        picked = picked,
        onPick = { picked = it },
        persistPicked = {
            val category = picked ?: return@PayCategorySession
            val tx = draft ?: return@PayCategorySession
            app.setSpendCategoryOverrides(
                payCategorySaveKeys(tx, history, repeatOf),
                category
            )
        }
    )
}
