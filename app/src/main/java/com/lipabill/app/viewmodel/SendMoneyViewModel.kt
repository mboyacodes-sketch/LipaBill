package com.lipabill.app.viewmodel

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.repository.SendContact
import com.lipabill.app.ussd.PaymentManualDetails
import com.lipabill.app.ussd.RepeatTransactionCoordinator
import com.lipabill.app.ussd.UssdMenuBuilder
import com.lipabill.app.ui.util.appendAmountKey as applyAmountKey
import com.lipabill.app.ui.util.formatKesMoney
import com.lipabill.app.ui.util.sanitizeAmountInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class SendMoneyUiState(
    val contacts: List<SendContact> = emptyList(),
    val query: String = "",
    val selected: SendContact? = null,
    val amountInput: String = "",
    val amountValid: Boolean = false,
    val detailsValid: Boolean = false,
    val canSend: Boolean = false,
    override val lines: PaymentLineSnapshot = InitialPaymentLines,
    val dialStarted: Boolean = false,
    val statusMessage: String? = null,
    /** What the user should do next on the recipient step (null when ready). */
    val guidanceMessage: String? = null,
    /** Sends to the chosen person this calendar month. */
    val sentThisMonth: Int = 0,
    /** Fee on a past send of a similar size; null when unknown. */
    val feeEstimate: Double? = null,
    /** Sends this month per [phoneKey], for the recipient list. */
    val monthlyCounts: Map<String, Int> = emptyMap(),
    /**
     * SubscriptionId chosen via the From picker this sheet session.
     * Required before Confirm when [PaymentLineSnapshot.requiresExplicitLinePick].
     */
    val sessionPickedSubscriptionId: Int? = null
) : PaymentLineState

class SendMoneyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LipaBillApp
    private val coordinator = app.repeatCoordinator

    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<SendContact?>(null)
    private val amountInput = MutableStateFlow("")
    private val _gates = MutableStateFlow(SendMoneyUiState())

    private val txContacts = app.repository.observeSendContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Bounded recent sends — not the full wallet — for fee / monthly counts. */
    private val recentSends = app.repository.observeRecentSends()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Counted when sends change, not on every key press. */
    private val monthCounts = recentSends
        .map { monthlySendCounts(it, LocalDate.now(), ZoneId.systemDefault()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val uiState: StateFlow<SendMoneyUiState> = combine(
        combine(txContacts, query, selected, amountInput) { tx, q, sel, amount ->
            RecipientDraft(tx, q, sel, amount)
        },
        _gates,
        recentSends,
        monthCounts
    ) { draft, gates, past, counts ->
        val trimmed = draft.query.trim()
        val filtered = filterRecipientSearch(draft.tx, trimmed)
        val amountOk = RepeatTransactionViewModel.parseAmount(draft.amount) != null
        val detailsOk = draft.selected != null ||
            UssdMenuBuilder.normalizePhoneNumber(trimmed) != null
        val probeOk = detailsOk && buildProbe(draft.selected, trimmed) != null
        val phone = draft.selected?.normalizedPhone ?: UssdMenuBuilder.normalizePhoneNumber(trimmed)
        val parsedAmount = RepeatTransactionViewModel.parseAmount(draft.amount)
        val simReady = gates.needsPhoneStatePermission || gates.hasEligiblePaySim
        val lineReady = !gates.requiresExplicitLinePick ||
            gates.sessionPickedSubscriptionId != null
        gates.copy(
            contacts = filtered,
            query = draft.query,
            selected = draft.selected,
            amountInput = draft.amount,
            amountValid = amountOk,
            detailsValid = detailsOk,
            canSend = detailsOk && amountOk && probeOk && simReady && lineReady &&
                !gates.dialStarted,
            guidanceMessage = sendDetailsGuidance(
                query = trimmed,
                selected = draft.selected,
                contacts = filtered,
                detailsOk = detailsOk,
                missingPaySim = !gates.needsPhoneStatePermission && !gates.hasEligiblePaySim,
                missingPaySimMessage = gates.missingPaySimMessage,
                needsLinePick = gates.requiresExplicitLinePick &&
                    gates.sessionPickedSubscriptionId == null,
                linePickMessage = gates.explicitLinePickMessage
            ),
            sentThisMonth = phoneKey(phone)?.let { counts[it] } ?: 0,
            monthlyCounts = counts,
            feeEstimate = parsedAmount?.let { estimatedSendFee(past, it) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SendMoneyUiState())

    private fun sendDetailsGuidance(
        query: String,
        selected: SendContact?,
        contacts: List<SendContact>,
        detailsOk: Boolean,
        missingPaySim: Boolean = false,
        missingPaySimMessage: String = "",
        needsLinePick: Boolean = false,
        linePickMessage: String? = null
    ): String? {
        if (missingPaySim) {
            return missingPaySimMessage.ifBlank {
                "Insert a SIM for this wallet to send."
            }
        }
        if (needsLinePick) {
            return linePickMessage ?: "Pick which SIM pays."
        }
        if (detailsOk || selected != null) return null
        val label = query.take(28).let { if (query.length > 28) "$it…" else it }
        return when {
            query.isBlank() ->
                "Search a past send, choose a contact, or type a phone number."
            contacts.isEmpty() && query.any { it.isLetter() } ->
                "No past matches for \"$label\". Choose a contact, or type a phone number."
            contacts.isEmpty() ->
                "Enter a full phone number to continue."
            else ->
                "Pick a past send, choose a contact, or enter a full phone number."
        }
    }

    private data class RecipientDraft(
        val tx: List<SendContact>,
        val query: String,
        val selected: SendContact?,
        val amount: String
    )

    init {
        refreshGates()
    }

    fun refreshGates() {
        val ctx = getApplication<Application>()
        val lines = ctx.paymentLineSnapshot(coordinator, app.securePreferences)
        _gates.update { it.copy(lines = lines) }
    }

    /** Switch dialer primary to an on-device eligible MNO SIM. */
    fun selectPayLine(subscriptionId: Int) {
        val state = _gates.value
        setPreferredPayLine(
            app.securePreferences,
            state.region,
            state.simLines,
            subscriptionId
        ) ?: return
        _gates.update { it.copy(sessionPickedSubscriptionId = subscriptionId) }
        refreshGates()
    }

    /** Apply a sibling-line retry after insufficient funds on the other SIM. */
    fun applySiblingRetry(subscriptionId: Int) {
        selectPayLine(subscriptionId)
        _gates.update {
            it.copy(
                dialStarted = false,
                statusMessage = "Switched to the other line — confirm again."
            )
        }
    }

    fun setQuery(value: String) {
        query.value = value
        selected.value = null
    }

    fun select(contact: SendContact) {
        selected.value = contact
        query.value = contact.name ?: contact.normalizedPhone
    }

    fun clearSelection() {
        selected.value = null
        amountInput.value = ""
        query.value = ""
        _gates.update { it.copy(dialStarted = false, statusMessage = null) }
    }

    private val amountResume = AmountStepResume()

    /** Full reset when the sheet is dismissed. */
    fun resetSession() {
        clearSelection()
        amountResume.clear()
        com.lipabill.app.ussd.SiblingLineRetry.clear()
        _gates.update { it.copy(sessionPickedSubscriptionId = null) }
    }

    /**
     * Re-open Send on the amount step after the user cancels the M-Pesa PIN pad.
     */
    fun restoreAmountEntry(phone: String, name: String?, amountInput: String) {
        select(
            SendContact(
                transactionId = 0L,
                name = name,
                phone = phone,
                normalizedPhone = phone
            )
        )
        setAmountInput(amountInput)
        _gates.update { it.copy(dialStarted = false, statusMessage = null) }
        amountResume.mark()
    }

    fun consumeResumeOnAmountStep(): Boolean = amountResume.consume()

    fun setAmountInput(value: String) {
        amountInput.value = sanitizeAmountInput(value)
    }

    fun appendAmountKey(key: String) {
        amountInput.value = applyAmountKey(amountInput.value, key)
    }

    fun deleteAmountKey() {
        amountInput.value = amountInput.value.dropLast(1)
    }

    fun buildSyntheticTransaction(): MpesaTransaction? {
        val state = uiState.value
        val amount = RepeatTransactionViewModel.parseAmount(state.amountInput) ?: return null
        val phone = state.selected?.normalizedPhone
            ?: UssdMenuBuilder.normalizePhoneNumber(state.query)
            ?: return null
        val name = state.selected?.name
            ?: state.query.trim().takeIf { it.any { c -> c.isLetter() } && it != phone }
            ?: phone
        val now = System.currentTimeMillis()
        val sourceId = state.selected?.takeIf { !it.fromPhoneBook && it.transactionId > 0 }?.transactionId ?: 0L
        return manualPayment(
            kind = "SEND",
            type = TransactionType.SENT,
            amount = amount,
            name = name,
            phone = phone,
            id = sourceId,
            now = now,
            source = state.activeWallet?.ledgerSource ?: MoneySource.MPESA
        )
    }

    suspend fun prepare(): RepeatTransactionCoordinator.PreparedRepeat? =
        coordinator.preparePayment(buildSyntheticTransaction(), uiState.value.amountInput)

    fun startDial(prepared: RepeatTransactionCoordinator.PreparedRepeat): Boolean {
        refreshGates()
        val state = uiState.value
        if (state.requiresExplicitLinePick && state.sessionPickedSubscriptionId == null) {
            return false
        }
        val dialSubId = state.sessionPickedSubscriptionId ?: state.selectedSubscriptionId
        val started = coordinator.startPaymentDial(
            prepared,
            app.securePreferences,
            state.region,
            state.simLines,
            dialSubId,
            preferredSource = state.activeWallet?.ledgerSource
        ) ?: return false
        com.lipabill.app.ussd.SiblingLineRetry.noteTried(started.subscriptionId)
        _gates.update {
            it.copy(
                dialStarted = true,
                statusMessage = started.status,
                lines = it.lines.after(started),
                sessionPickedSubscriptionId = started.subscriptionId
            )
        }
        return true
    }

    fun logManualCopy() {
        viewModelScope.launch {
            val tx = buildSyntheticTransaction() ?: return@launch
            coordinator.recordManualCopy(tx)
        }
    }

    fun manualDetailsText(): String {
        val state = uiState.value
        val amount = RepeatTransactionViewModel.parseAmount(state.amountInput)
        val summary = confirmSummary()
        val phone = state.selected?.normalizedPhone
            ?: UssdMenuBuilder.normalizePhoneNumber(state.query)
        val name = state.selected?.name ?: phone
        return PaymentManualDetails.format(
            typeLabel = summary?.first ?: "Send",
            toLine = summary?.second
                ?: listOfNotNull(name, phone).distinct().joinToString(" "),
            amountLabel = summary?.third ?: amount?.let { formatKesMoney(it) },
            planDescription = PaymentManualDetails.planDescription(
                buildSyntheticTransaction(),
                amount
            ),
            simLabel = PaymentManualDetails.simLabel(state.simLines, state.selectedSubscriptionId)
        )
    }

    fun confirmSummary(): Triple<String, String, String>? {
        val state = uiState.value
        val amount = RepeatTransactionViewModel.parseAmount(state.amountInput) ?: return null
        val phone = state.selected?.normalizedPhone
            ?: UssdMenuBuilder.normalizePhoneNumber(state.query)
            ?: return null
        val name = state.selected?.name ?: phone
        val amountLabel = formatKesMoney(amount)
        return Triple("Send", listOfNotNull(name.takeIf { it != phone }, phone).joinToString(" · "), amountLabel)
    }

    private fun buildProbe(sel: SendContact?, query: String): MpesaTransaction? {
        val phone = sel?.normalizedPhone
            ?: UssdMenuBuilder.normalizePhoneNumber(query)
            ?: return null
        return MpesaTransaction(
            id = 0,
            code = "PROBE",
            type = TransactionType.SENT,
            amount = 1.0,
            counterpartyName = sel?.name,
            counterpartyPhone = phone,
            timestampMillis = System.currentTimeMillis(),
            balance = null,
            cost = null,
            rawBody = ""
        ).takeIf { UssdMenuBuilder.canRepeat(it) }
    }

    companion object {
        fun filterRecipientSearch(
            txContacts: List<SendContact>,
            query: String
        ): List<SendContact> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return txContacts
            return txContacts.filter { matchesQuery(it, trimmed) }
        }

        private fun matchesQuery(contact: SendContact, query: String): Boolean =
            contact.name?.contains(query, ignoreCase = true) == true ||
                contact.phone.contains(query, ignoreCase = true) ||
                contact.normalizedPhone.contains(query, ignoreCase = true)
    }
}
