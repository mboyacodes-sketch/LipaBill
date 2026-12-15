package com.lipabill.app.viewmodel

import androidx.lifecycle.ViewModel
import com.lipabill.app.ussd.UssdMenuBuilder
import com.lipabill.app.ussd.RepeatTransactionCoordinator
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.PaidVia
import com.lipabill.app.data.model.MoneySource
import androidx.lifecycle.viewModelScope
import com.lipabill.app.BuildConfig
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.parser.sanitizeAccountNumber
import com.lipabill.app.metrics.AppLog
import com.lipabill.app.pay.PayLink
import com.lipabill.app.pay.PayLinkQrFormat
import com.lipabill.app.pay.PayLinkResolver
import com.lipabill.app.payments.qr.KcbPayCode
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

/** Scan to Pay: scanned code → checked details → the M-Pesa menu, from this one sheet. */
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
        /** Earlier payments disagree with the code's name or number. Shown above Pay. */
        val nameWarning: String? = null,
        /** SIM / wallet readiness, same checks as the Pay sheet. */
        override val lines: PaymentLineSnapshot = InitialPaymentLines,
        override val sessionPickedSubscriptionId: Int? = null,
        /** Debug builds only: the saf.cx link, for the open-in-M-Pesa experiment. */
        val debugSafLink: String? = null,
        /** Debug builds only: the scanned text, for "Save this code". */
        val debugRaw: String? = null,
        /** Bumped when a locked scan should start over (a LipaBill code that didn't open). */
        val scanEpoch: Int = 0
    ) : PaymentLineState {
        val type: PayType get() = chosenType ?: qr?.type ?: PayType.UNKNOWN

        /** The account to send: from the code, else what the user typed. */
        val account: String? get() = qr?.accountRef ?: accountInput.trim().ifEmpty { null }

        /** Paybill needs an account; ask when the code doesn't carry one. */
        val needsAccount: Boolean get() = type == PayType.PAYBILL && qr?.accountRef == null
        val presetAmount: Boolean get() = qr?.amount != null

        /** The type badge is a picker whenever we aren't certain. */
        val typeEditable: Boolean
            get() = qr != null && qr.mpesaRoutable && qr.typeConfidence != TypeConfidence.CONFIRMED &&
                qr.type != PayType.AGENT_WITHDRAW

        /**
         * A guessed type needs one tap before Pay. A till read from Safaricom's own type code
         * goes straight through (seen on real codes); paybill, send money and "not sure" don't.
         */
        val needsTypeConfirm: Boolean
            get() = typeEditable && chosenType == null && qr?.type != PayType.TILL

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
    /** Drops a LipaBill-link lookup that finishes after the sheet was cleared. */
    private var resolveGeneration = 0
    private var resolvingSealed: String? = null

    /** Scanner calls this per value. True locks the scanner onto it. */
    fun offer(raw: String): Boolean {
        if (PayLink.isSealed(raw)) return offerSealed(raw)
        val result = MpesaQrDecoder.decode(raw, listOf(PayLinkQrFormat, KcbPayCode))
        if (BuildConfig.DEBUG) AppLog.d(TAG, "scan_result ${result::class.simpleName}")
        val qr = when (result) {
            is QrDecodeResult.Err -> {
                _ui.update { it.copy(scanMessage = messageFor(result.error)) }
                return false
            }
            is QrDecodeResult.Ok -> result.qr
        }
        return acceptQr(qr, raw, locked = false)
    }

    /**
     * My Codes till and paybill QRs are sealed LipaBill links. The scanner can't read
     * them offline; ask lipabill.app, then show the till, paybill, account and amount.
     * True locks the camera while that lookup runs.
     */
    private fun offerSealed(raw: String): Boolean {
        val token = raw.trim()
        if (_ui.value.qr != null || resolvingSealed == token) return true
        resolvingSealed = token
        val generation = ++resolveGeneration
        _ui.update {
            it.copy(
                scanMessage = "Opening this LipaBill code…",
                debugRaw = raw.takeIf { BuildConfig.DEBUG }
            )
        }
        viewModelScope.launch {
            val result = PayLinkResolver.resolve(token)
            if (generation != resolveGeneration) return@launch
            resolvingSealed = null
            when (result) {
                is PayLinkResolver.Result.Resolved ->
                    acceptQr(PayLinkQrFormat.toQr(result.target), raw, locked = true)
                PayLinkResolver.Result.Invalid -> _ui.update {
                    it.copy(
                        scanMessage = "This LipaBill code is invalid or has expired.",
                        scanEpoch = it.scanEpoch + 1
                    )
                }
                PayLinkResolver.Result.Unreachable -> _ui.update {
                    it.copy(
                        scanMessage = "This LipaBill code needs the internet. Try again when you’re online.",
                        scanEpoch = it.scanEpoch + 1
                    )
                }
            }
        }
        return true
    }

    private fun acceptQr(qr: MpesaQr, raw: String, locked: Boolean): Boolean {
        if (qr.currency != null && qr.currency != "KES") {
            _ui.update {
                it.copy(
                    scanMessage = "This code is for another country’s money, not Kenya shillings.",
                    scanEpoch = if (locked) it.scanEpoch + 1 else it.scanEpoch
                )
            }
            return false
        }
        _ui.value = UiState(
            lines = _ui.value.lines,
            qr = qr,
            debugSafLink = raw.trim().takeIf { BuildConfig.DEBUG && it.startsWith("http", ignoreCase = true) },
            debugRaw = raw.takeIf { BuildConfig.DEBUG }
        )
        loadHistory()
        return true
    }

    fun clear() {
        resolveGeneration++
        resolvingSealed = null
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

    fun setAccountInput(text: String) = _ui.update { it.copy(accountInput = sanitizeAccountNumber(text)) }

    fun clearScanMessage() = _ui.update { it.copy(scanMessage = null) }

    fun chooseType(type: PayType) {
        _ui.update { it.copy(chosenType = type) }
        loadHistory()
    }

    fun setAmountInput(text: String) = _ui.update { it.copy(amountInput = sanitizeAmountInput(text).take(9)) }

    /** Ready to dial: payable type, valid amount, phone / account present. */
    fun canPay(): Boolean = draft() != null

    /**
     * The payment as a ledger-shaped draft, same shape the Pay / Send sheets build,
     * so the shared dial steps, receipts and SMS matching treat it the same.
     */
    internal fun draft(nowMillis: Long = System.currentTimeMillis()): MpesaTransaction? {
        val state = _ui.value
        val qr = state.qr ?: return null
        if (!state.payable || state.needsTypeConfirm || state.amountCheck != MpesaLimits.Check.Ok) return null
        val amount = state.amountText.replace(",", "").toDouble()
        val source = state.activeWallet?.ledgerSource ?: MoneySource.MPESA
        val tx = when (state.type) {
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
        // Marks the pending payment as a scan, so its SMS gets the Scan to Pay tag.
        return tx?.copy(paidVia = PaidVia.SCAN_TO_PAY)
    }

    /** Builds the dial session. The draft is already marked as a scan for SMS matching. */
    suspend fun prepare(): RepeatTransactionCoordinator.PreparedRepeat? {
        val tx = draft() ?: return null
        val amount = tx.amount ?: return null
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

    /**
     * Debug builds only: saves the scanned code and what we read from it, to confirm the
     * guessed Paybill / Send Money / agent rules against real codes. Pull with
     * `adb pull /sdcard/Android/data/com.lipabill.app.debug/files/scan-samples`.
     * @return the saved file's name, or null.
     */
    fun saveDebugSample(): String? {
        if (!BuildConfig.DEBUG) return null
        val state = _ui.value
        val raw = state.debugRaw ?: return null
        val qr = state.qr ?: return null
        return runCatching {
            val dir = java.io.File(app.getExternalFilesDir(null), "scan-samples").apply { mkdirs() }
            val stamp = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            val file = java.io.File(dir, "scan-$stamp.txt")
            file.writeText(sampleText(raw, qr, state.chosenType))
            file.name
        }.onFailure { AppLog.w(TAG, "save_sample_failed", it) }.getOrNull()
    }

    private fun loadHistory() {
        val state = _ui.value
        val qr = state.qr ?: return
        val txType = transactionTypeFor(state.type)
        historyJob?.cancel()
        if (txType == null) {
            _ui.update { it.copy(history = null, nameWarning = null) }
            return
        }
        historyJob = viewModelScope.launch {
            val warning = if (state.type == PayType.TILL || state.type == PayType.PAYBILL) {
                runCatching { app.repository.scanNameFacts(txType, qr.creditParty, qr.merchantName) }
                    .onFailure { AppLog.w(TAG, "name_check_failed", it) }
                    .getOrNull()
                    ?.let { nameWarning(state.type, qr.creditParty, qr.merchantName, it.learnedName, it.numberForCodeName) }
            } else {
                null
            }
            _ui.update { it.copy(nameWarning = warning) }
            val found = runCatching {
                app.repository.scanHistory(txType, qr.creditParty, qr.merchantName)
            }.onFailure { AppLog.w(TAG, "history_failed", it) }.getOrNull() ?: return@launch
            val byName = found.byName
            val line = if (byName != null && found.name != null) {
                historyByNameLine(state.type, found.name, byName.count, byName.lastAmount, byName.lastAtMillis)
            } else {
                historyLine(state.type, found.byNumber.count, found.byNumber.lastAmount, found.byNumber.lastAtMillis)
            }
            _ui.update { it.copy(history = line) }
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

        /**
         * Matched by business name only: M-Pesa's messages don't say which till was paid,
         * so say we can't be sure it was this one.
         */
        internal fun historyByNameLine(type: PayType, name: String, count: Int, lastAmount: Double?, lastAt: Long?): String {
            val times = if (count == 1) "once" else "$count times"
            val last = lastAt?.let { at ->
                val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(dayMonth)
                lastAmount?.let { " · last KES ${"%,.0f".format(Locale.ENGLISH, it)} on $day" } ?: " · last on $day"
            }.orEmpty()
            val kind = if (type == PayType.PAYBILL) "paybill" else "till"
            return "You’ve paid $name $times$last · maybe on a different $kind"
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

        /** Bank / app names we can spot in a code's account label, e.g. "ke.co.equity". */
        private val ISSUER_NAMES = listOf(
            "equity" to "Equity", "kcb" to "KCB", "coop" to "Co-op Bank", "co-op" to "Co-op Bank",
            "ncba" to "NCBA", "absa" to "Absa", "stanbic" to "Stanbic", "family" to "Family Bank",
            "dtb" to "DTB", "imbank" to "I&M", "pesalink" to "PesaLink", "airtel" to "Airtel Money"
        )

        internal fun issuerName(issuer: String?): String? {
            val label = issuer?.lowercase(Locale.ROOT) ?: return null
            return ISSUER_NAMES.firstOrNull { (key, _) -> label.contains(key) }?.second
        }

        /** Why a code can't be paid here and what to do instead. */
        internal fun copyOnlyMessage(qr: MpesaQr): String {
            if (!qr.mpesaRoutable) {
                val who = issuerName(qr.issuer)
                return if (who != null) {
                    "This code is from $who, not M-Pesa. Pay it in the $who app, or copy the number."
                } else {
                    "This code is from another bank or app, not M-Pesa. Pay it in that app, or copy the number."
                }
            }
            return "LipaBill can’t pay this kind of code yet. Copy the number into M-Pesa instead."
        }

        /** Debug sample file: the raw code first, then what we decoded, then the user's pick. */
        internal fun sampleText(raw: String, qr: MpesaQr, userPick: PayType?): String = buildString {
            appendLine("raw=$raw")
            appendLine("type=${qr.type} confidence=${qr.typeConfidence} userPick=${userPick ?: "-"}")
            appendLine("creditParty=${qr.creditParty} account=${qr.accountRef ?: "-"} name=${qr.merchantName ?: "-"}")
            appendLine("amount=${qr.amount?.toPlainString() ?: "-"} currency=${qr.currency ?: "-"} dynamic=${qr.isDynamic}")
            appendLine("tags=${qr.rawTags}")
        }

        /**
         * A fake sticker over a shop's code is the usual QR scam. Two signs, from your own
         * past payments: M-Pesa named this number differently, or you've paid this business
         * name on another number. Null when nothing disagrees.
         */
        internal fun nameWarning(
            type: PayType,
            number: String,
            codeName: String?,
            learnedName: String?,
            numberForCodeName: String?
        ): String? {
            val kind = if (type == PayType.PAYBILL) "paybill" else "till"
            if (codeName != null && learnedName != null && !sameBusiness(codeName, learnedName)) {
                return "When you last paid this $kind, M-Pesa named it $learnedName, not $codeName. " +
                    "Check the name at the counter before you pay."
            }
            if (codeName != null && numberForCodeName != null && numberForCodeName != number) {
                return "You’ve paid $codeName on $kind $numberForCodeName before. This code is for " +
                    "$kind $number. That’s normal for a shop with branches; otherwise check with the shop."
            }
            return null
        }

        private val FILLER_WORDS = setOf(
            "ltd", "limited", "the", "and", "enterprise", "enterprises", "shop", "store", "stores",
            "services", "kenya", "company", "general", "supplies", "agencies", "ventures",
            "investments", "mpesa", "till", "paybill", "plc"
        )

        private fun foldWords(name: String): List<String> =
            name.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

        /**
         * Lenient on purpose: SMS names get cut short and shops add "LTD", so any shared
         * meaningful word, or one name starting the other, counts as the same business.
         */
        internal fun sameBusiness(a: String, b: String): Boolean {
            val wa = foldWords(a)
            val wb = foldWords(b)
            if (wa.isEmpty() || wb.isEmpty()) return true
            val ja = wa.joinToString(" ")
            val jb = wb.joinToString(" ")
            if (ja.startsWith(jb) || jb.startsWith(ja)) return true
            val meaningful = { w: String -> w.length >= 3 && w !in FILLER_WORDS }
            return wa.filter(meaningful).toSet().intersect(wb.filter(meaningful).toSet()).isNotEmpty()
        }

        internal fun messageFor(error: QrError): String = when (error) {
            QrError.Empty, QrError.Unsupported -> "That isn’t an M-Pesa pay code. Try another one."
            is QrError.BadCrc -> "This code looks damaged. Ask for a fresh one."
            QrError.MissingCrc, is QrError.Malformed -> "This code couldn’t be read. Try again, or ask for a fresh one."
            QrError.SealedLipaBillLink -> "This LipaBill link needs the internet. Open it from the chat instead."
            QrError.NoCreditParty -> "This code has no till, paybill or phone number in it."
            is QrError.Expired -> "This code has expired. Ask for a new one."
            is QrError.NotYetValid -> "This code can’t be used yet. Try again later."
        }
    }
}
