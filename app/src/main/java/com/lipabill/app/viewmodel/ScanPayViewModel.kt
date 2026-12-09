package com.lipabill.app.viewmodel

import androidx.lifecycle.ViewModel
import com.lipabill.app.ussd.UssdMenuBuilder
import com.lipabill.app.ussd.RepeatTransactionCoordinator
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.MoneySource
import androidx.lifecycle.viewModelScope
import com.lipabill.app.BuildConfig
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.parser.sanitizeAccountNumber
import com.lipabill.app.metrics.AppLog
import com.lipabill.app.pay.PayLinkQrFormat
import com.lipabill.app.pay.ScanPayHandoff
import com.lipabill.app.payments.qr.MpesaLimits
import com.lipabill.app.payments.qr.MpesaQr
import com.lipabill.app.payments.qr.MpesaQrDecoder
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.QrDecodeResult
import com.lipabill.app.payments.qr.QrError
import com.lipabill.app.payments.qr.TypeConfidence
import com.lipabill.app.ui.util.sanitizeAmountInput
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Scan to Pay: scanned code → checked details → hand-off to the existing Pay / Send sheet. */
class ScanPayViewModel(private val app: LipaBillApp) : ViewModel() {

    data class UiState(
        val qr: MpesaQr? = null,
        /** Why the last scanned code can't be used. Shown on the scanner. */
        val scanMessage: String? = null,
        /** What the user picked when the code's type wasn't certain. */
        val chosenType: PayType? = null,
        val amountInput: String = "",
        /** Paybill account typed by the user when the code has none. */
        val accountInput: String = "",
        val history: String? = null,
        /** SIM / wallet readiness, same checks as the Pay sheet. */
        override val lines: PaymentLineSnapshot = InitialPaymentLines,
        override val sessionPickedSubscriptionId: Int? = null,
        /** Debug builds only: the saf.cx link, for the open-in-M-Pesa experiment. */
        val debugSafLink: String? = null
    ) : PaymentLineState {
        val type: PayType get() = chosenType ?: qr?.type ?: PayType.UNKNOWN

        /** The account to send: from the code, else what the user typed. */
        val account: String? get() = qr?.accountRef ?: accountInput.trim().ifEmpty { null }

        /** Paybill needs an account; ask when the code doesn't carry one. */
        val needsAccount: Boolean get() = type == PayType.PAYBILL && qr?.accountRef == null
        val presetAmount: Boolean get() = qr?.amount != null

        /** The type badge is a picker whenever we aren't certain. */
        val typeEditable: Boolean
            get() = qr != null && qr.typeConfidence != TypeConfidence.CONFIRMED &&
                qr.type != PayType.AGENT_WITHDRAW

        /** Till / paybill / send money can go to the Pay flow; the rest is copy-only. */
        val payable: Boolean get() = type in PAYABLE

        val amountText: String
            get() = qr?.amount?.let { MpesaQrDecoder.normalizeAmount(it).toPlainString() } ?: amountInput

        val amountCheck: MpesaLimits.Check get() = MpesaLimits.check(amountText)
    }

    private val coordinator = app.repeatCoordinator
    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    private var historyJob: Job? = null

    /** Scanner calls this per value. True locks the scanner onto it. */
    fun offer(raw: String): Boolean {
        val result = MpesaQrDecoder.decode(raw, listOf(PayLinkQrFormat))
        if (BuildConfig.DEBUG) AppLog.d(TAG, "scan_result ${result::class.simpleName}")
        val qr = when (result) {
            is QrDecodeResult.Err -> {
                _ui.update { it.copy(scanMessage = messageFor(result.error)) }
                return false
            }
            is QrDecodeResult.Ok -> result.qr
        }
        if (qr.currency != null && qr.currency != "KES") {
            _ui.update { it.copy(scanMessage = "This code is for another country’s money, not Kenya shillings.") }
            return false
        }
        _ui.value = UiState(
            lines = _ui.value.lines,
            qr = qr,
            debugSafLink = raw.trim().takeIf { BuildConfig.DEBUG && it.startsWith("http", ignoreCase = true) }
        )
        loadHistory()
        return true
    }

    fun clear() {
        historyJob?.cancel()
        _ui.value = UiState(lines = _ui.value.lines)
        refreshGates()
    }

    /** Same SIM / access snapshot the Pay sheet uses. */
    fun refreshGates() {
        val lines = app.paymentLineSnapshot(coordinator, app.securePreferences)
        _ui.update { it.copy(lines = lines) }
    }

    fun lineState(): PaymentLineState = _ui.value

    fun selectLine(subscriptionId: Int) {
        val state = _ui.value
        setPreferredPayLine(app.securePreferences, state.region, state.simLines, subscriptionId) ?: return
        _ui.update { it.copy(sessionPickedSubscriptionId = subscriptionId) }
        refreshGates()
    }

    fun typeAccountChar(ch: String) = _ui.update {
        it.copy(accountInput = sanitizeAccountNumber(it.accountInput + ch))
    }

    fun deleteAccountChar() = _ui.update { it.copy(accountInput = it.accountInput.dropLast(1)) }

    fun clearScanMessage() = _ui.update { it.copy(scanMessage = null) }

    fun chooseType(type: PayType) {
        _ui.update { it.copy(chosenType = type) }
        loadHistory()
    }

    fun typeAmountChar(ch: String) = _ui.update {
        it.copy(amountInput = sanitizeAmountInput(it.amountInput + ch).take(9))
    }

    fun deleteAmountChar() = _ui.update { it.copy(amountInput = it.amountInput.dropLast(1)) }

    /** Ready to dial: payable type, valid amount, phone / account present. */
    fun canPay(): Boolean = draft() != null

    /**
     * The payment as a ledger-shaped draft, same shape the Pay / Send sheets build,
     * so the shared dial steps, receipts and SMS matching treat it the same.
     */
    internal fun draft(nowMillis: Long = System.currentTimeMillis()): MpesaTransaction? {
        val state = _ui.value
        val qr = state.qr ?: return null
        if (!state.payable || state.amountCheck != MpesaLimits.Check.Ok) return null
        val amount = state.amountText.replace(",", "").toDouble()
        val source = state.activeWallet?.ledgerSource ?: MoneySource.MPESA
        return when (state.type) {
            PayType.TILL -> manualPayment(
                kind = "TILL", type = TransactionType.BUY_GOODS, amount = amount,
                name = qr.merchantName ?: "Till ${qr.creditParty}", phone = qr.creditParty,
                now = nowMillis, source = source
            )
            PayType.PAYBILL -> {
                val account = state.account?.let { sanitizeAccountNumber(it).trim() }?.ifEmpty { null } ?: return null
                manualPayment(
                    kind = "PB", type = TransactionType.PAYBILL, amount = amount,
                    name = qr.merchantName ?: "Paybill ${qr.creditParty}", phone = qr.creditParty,
                    rawBody = "Account $account", now = nowMillis, source = source
                )
            }
            PayType.SEND_MONEY -> {
                val phone = UssdMenuBuilder.normalizePhoneNumber(qr.creditParty) ?: return null
                manualPayment(
                    kind = "SEND", type = TransactionType.SENT, amount = amount,
                    name = qr.merchantName ?: phone, phone = phone,
                    now = nowMillis, source = source
                )
            }
            PayType.AGENT_WITHDRAW, PayType.UNKNOWN -> null
        }
    }

    /** Builds the dial session and marks it as a scan for SMS matching. */
    suspend fun prepare(): RepeatTransactionCoordinator.PreparedRepeat? {
        val tx = draft() ?: return null
        val amount = tx.amount ?: return null
        ScanPayHandoff.arm(tx.type, tx.counterpartyPhone.orEmpty(), amount)
        if (BuildConfig.DEBUG) AppLog.d(TAG, "dial type=${tx.type} amount=$amount")
        return coordinator.prepareSession(tx, amount)
    }

    fun startDial(prepared: RepeatTransactionCoordinator.PreparedRepeat): Boolean {
        refreshGates()
        val state = _ui.value
        val started = coordinator.startSheetDial(
            prepared,
            app.securePreferences,
            state,
            preferredSource = state.activeWallet?.ledgerSource
        ) ?: return false
        _ui.update { it.copy(lines = it.lines.after(started), sessionPickedSubscriptionId = started.subscriptionId) }
        return true
    }

    /** Title, detail, amount label for the debug walkthrough. */
    fun confirmSummary(): Triple<String, String, String>? {
        val tx = draft() ?: return null
        return Triple(label(_ui.value.type), listOfNotNull(tx.counterpartyName, tx.counterpartyPhone).joinToString(" · "),
            "KES ${"%,.0f".format(Locale.ENGLISH, tx.amount ?: 0.0)}")
    }

    private fun loadHistory() {
        val state = _ui.value
        val qr = state.qr ?: return
        val txType = transactionTypeFor(state.type)
        historyJob?.cancel()
        if (txType == null) {
            _ui.update { it.copy(history = null) }
            return
        }
        historyJob = viewModelScope.launch {
            val row = runCatching {
                app.repository.paidHistory(txType, qr.creditParty, listOfNotNull(qr.merchantName))
            }.onFailure { AppLog.w(TAG, "history_failed", it) }.getOrNull() ?: return@launch
            _ui.update { it.copy(history = historyLine(state.type, row.count, row.lastAmount, row.lastAtMillis)) }
        }
    }

    companion object {
        private const val TAG = "LipaBill.ScanPay"
        private val PAYABLE = setOf(PayType.TILL, PayType.PAYBILL, PayType.SEND_MONEY)
        private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

        fun transactionTypeFor(type: PayType): TransactionType? = when (type) {
            PayType.TILL -> TransactionType.BUY_GOODS
            PayType.PAYBILL -> TransactionType.PAYBILL
            PayType.SEND_MONEY -> TransactionType.SENT
            PayType.AGENT_WITHDRAW, PayType.UNKNOWN -> null
        }

        fun label(type: PayType): String = when (type) {
            PayType.TILL -> "Till"
            PayType.PAYBILL -> "Paybill"
            PayType.SEND_MONEY -> "Send money"
            PayType.AGENT_WITHDRAW -> "Agent withdrawal"
            PayType.UNKNOWN -> "Not sure"
        }

        internal fun historyLine(type: PayType, count: Int, lastAmount: Double?, lastAt: Long?): String {
            val what = when (type) {
                PayType.TILL -> "this till"
                PayType.PAYBILL -> "this paybill"
                else -> "this number"
            }
            val verb = if (type == PayType.SEND_MONEY) "sent money to" else "paid"
            if (count <= 0 || lastAt == null) {
                return if (type == PayType.SEND_MONEY) {
                    "You haven’t sent money to $what before"
                } else {
                    "You haven’t paid $what before"
                }
            }
            val times = if (count == 1) "once" else "$count times"
            val day = Instant.ofEpochMilli(lastAt).atZone(ZoneId.systemDefault()).format(dayMonth)
            val last = lastAmount?.let { " · last KES ${"%,.0f".format(Locale.ENGLISH, it)} on $day" } ?: " · last on $day"
            return "You’ve $verb $what $times$last"
        }

        internal fun messageFor(error: QrError): String = when (error) {
            QrError.Empty, QrError.Unsupported -> "That isn’t an M-Pesa pay code. Try another one."
            is QrError.BadCrc -> "This code looks damaged. Ask for a fresh one."
            QrError.MissingCrc, is QrError.Malformed -> "This code couldn’t be read. Try again, or ask for a fresh one."
            QrError.SealedLipaBillLink -> "This LipaBill link needs the internet. Open it from the chat instead."
            QrError.NoCreditParty -> "This code has no till, paybill or phone number in it."
        }
    }
}
