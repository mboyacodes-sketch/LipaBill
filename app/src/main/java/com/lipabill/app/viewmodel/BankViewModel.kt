package com.lipabill.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lipabill.app.LipaBillApp
import com.lipabill.app.bank.AppProfile
import com.lipabill.app.bank.BankDirectory
import com.lipabill.app.bank.BankPayee
import com.lipabill.app.bank.BankTransferDraft
import com.lipabill.app.bank.KenyanBank
import com.lipabill.app.bank.LinkedBank
import com.lipabill.app.bank.accountTailFromSms
import com.lipabill.app.ussd.bank.AirtimeCheck
import com.lipabill.app.ussd.bank.AirtimeResult
import com.lipabill.app.ussd.bank.PesalinkSessionNotes
import com.lipabill.app.ussd.bank.startPesalink
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.ussd.RepeatOutcome
import com.lipabill.app.ussd.SimLine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

/** A bank in the Link grid: found in the user's SMS first. */
data class BankChoice(
    val bank: KenyanBank,
    val foundInMessages: Boolean,
    val linked: Boolean
)

/** One check on the "Connecting to KCB" sheet. */
data class LinkCheck(val title: String, val detail: String, val state: CheckState)

enum class CheckState { WAITING, RUNNING, DONE, WARNING, SKIPPED }

/** Where linking a bank has got to. */
sealed class LinkProgress {
    data object Idle : LinkProgress()
    data class Connecting(val bank: KenyanBank, val checks: List<LinkCheck>) : LinkProgress()
    /** More than one SIM: the user picks the number registered with the bank. */
    data class PickLine(val bank: KenyanBank, val checks: List<LinkCheck>, val lines: List<SimLine>, val accountTail: String?) : LinkProgress()
    /** Airtime looked too low (or unreadable) on the bank's SIM: top up and check again, or carry on. */
    data class LowAirtime(
        val bank: KenyanBank,
        val checks: List<LinkCheck>,
        val line: SimLine,
        val accountTail: String?,
        val amount: Double?,
        /** The network's reply when we couldn't read a balance from it. */
        val reply: String?
    ) : LinkProgress()
    /** Is this SIM set up for the bank's mobile banking? If not, register on its USSD first. */
    data class AskRegistered(
        val bank: KenyanBank,
        val checks: List<LinkCheck>,
        val line: SimLine,
        val accountTail: String?,
        /** The bank's USSD was opened for registering. */
        val opened: Boolean,
        val dialFailed: Boolean = false
    ) : LinkProgress()
    data class Connected(
        val bank: KenyanBank,
        val link: LinkedBank,
        val lineLabel: String,
        /** "KSh 23.50", "Low: KSh 2.00" or "Not checked". */
        val airtime: String
    ) : LinkProgress()
}

/** One step on the send timeline, with the time it happened. */
data class TimelineStep(val title: String, val detail: String, val atMillis: Long?, val done: Boolean)

/** A Pesalink send from tap to receipt. */
sealed class SendProgress {
    data object Idle : SendProgress()
    data class Running(
        val draft: BankTransferDraft,
        val startedAt: Long,
        val auditId: Long,
        val steps: List<TimelineStep>,
        /** The bank's debit SMS once it arrives. */
        val debit: MpesaTransaction? = null,
        /** The session ended badly; the user should check before trying again. */
        val problem: String? = null
    ) : SendProgress() {
        val finished: Boolean get() = debit != null || problem != null
    }
    data class Failed(val message: String) : SendProgress()
    /** Asking the network for the bank SIM's airtime before dialling. */
    data class CheckingAirtime(val draft: BankTransferDraft, val lineLabel: String) : SendProgress()
    /** Too little airtime on the bank SIM for its USSD. */
    data class NeedsAirtime(val draft: BankTransferDraft, val lineLabel: String, val amount: Double) : SendProgress()
}

class BankViewModel(private val app: LipaBillApp) : ViewModel() {

    val profile: StateFlow<AppProfile> = app.activeProfile
    val linked: StateFlow<List<LinkedBank>> = app.bankStore.linked
    val payees: StateFlow<List<BankPayee>> = app.bankStore.payees
    val simLines: StateFlow<List<SimLine>> = app.simLines

    /** Every bank with a USSD code; ones in the user's SMS come first. */
    val choices: StateFlow<List<BankChoice>> = combine(
        app.repository.observeSourceCounts(),
        app.bankStore.linked
    ) { counts, linked ->
        val linkedIds = linked.map { it.bankId }.toSet()
        BankDirectory.all
            .map { bank ->
                BankChoice(
                    bank = bank,
                    foundInMessages = (bank.source?.let { counts[it] } ?: 0) > 0,
                    linked = bank.id in linkedIds
                )
            }
            .sortedWith(compareByDescending<BankChoice> { it.foundInMessages }.thenBy { it.bank.name })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Newest balance per bank rail, from their SMS. */
    val balances: StateFlow<Map<MoneySource, Double>> = app.repository.observeLatestBalances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _link = MutableStateFlow<LinkProgress>(LinkProgress.Idle)
    val link: StateFlow<LinkProgress> = _link.asStateFlow()

    private val _send = MutableStateFlow<SendProgress>(SendProgress.Idle)
    val send: StateFlow<SendProgress> = _send.asStateFlow()

    fun setProfile(profile: AppProfile) = app.setProfile(profile)

    // --- Linking -------------------------------------------------------------------------

    /**
     * Runs the offline checks for [bank]: its SMS, then the SIM registered with it (always the
     * user's pick, even with one SIM), then that SIM's airtime, since bank USSD bills the line.
     */
    fun startLink(bank: KenyanBank) {
        viewModelScope.launch {
            var checks = listOf(
                LinkCheck("Looking for your ${bank.shortName} messages", "Reading SMS on this phone", CheckState.RUNNING),
                LinkCheck("SIM registered with ${bank.shortName}", "Bank USSD only works from that number", CheckState.WAITING),
                LinkCheck("Airtime on that SIM", "Bank USSD is charged to the SIM", CheckState.WAITING),
                LinkCheck("Mobile banking on that SIM", "${bank.shortName} ${bank.ussdCode} must be set up once", CheckState.WAITING),
                LinkCheck("Pesalink on ${bank.ussdCode}", "Checked on your first send", CheckState.WAITING)
            )
            _link.value = LinkProgress.Connecting(bank, checks)
            kotlinx.coroutines.delay(STEP_PAUSE_MS)

            val tail = bank.source?.let { source ->
                app.repository.recentBodies(source).firstNotNullOfOrNull(::accountTailFromSms)
            }
            val found = bank.source?.let { (app.repository.observeSourceCounts().first()[it] ?: 0) > 0 } == true
            checks = checks.toMutableList().also {
                it[0] = it[0].copy(
                    title = if (found) "Your ${bank.shortName} messages found" else "No ${bank.shortName} messages yet",
                    detail = when {
                        tail != null -> "Account ••$tail"
                        found -> "Account number not shown in them"
                        else -> "Your statements will show here once they arrive"
                    },
                    state = CheckState.DONE
                )
                it[1] = it[1].copy(state = CheckState.RUNNING)
            }
            val lines = app.simLines.value
            _link.value = LinkProgress.PickLine(bank, checks, lines, tail)
        }
    }

    /** The user said which SIM their bank account is tied to: check its airtime next. */
    fun pickLine(line: SimLine) {
        val state = _link.value as? LinkProgress.PickLine ?: return
        val checks = state.checks.toMutableList().also {
            it[1] = it[1].copy(title = "SIM registered with ${state.bank.shortName}", detail = line.label, state = CheckState.DONE)
        }
        checkAirtime(state.bank, checks, line, state.accountTail)
    }

    /** Low airtime: the user topped up, so ask the network again. */
    fun recheckAirtime() {
        val state = _link.value as? LinkProgress.LowAirtime ?: return
        checkAirtime(state.bank, state.checks, state.line, state.accountTail)
    }

    /** Link even though airtime looked low or couldn't be read. */
    fun linkAnyway() {
        val state = _link.value as? LinkProgress.LowAirtime ?: return
        askRegistered(state.bank, state.checks, state.accountTail, state.line)
    }

    private fun askRegistered(bank: KenyanBank, before: List<LinkCheck>, tail: String?, line: SimLine) {
        val checks = before.toMutableList().also { it[3] = it[3].copy(state = CheckState.RUNNING) }
        _link.value = LinkProgress.AskRegistered(bank, checks, line, tail, opened = false)
    }

    /** The user says this SIM already uses the bank's USSD (or just finished registering). */
    fun confirmRegistered() {
        val state = _link.value as? LinkProgress.AskRegistered ?: return
        val checks = state.checks.toMutableList().also {
            it[3] = it[3].copy(title = "Mobile banking set up", detail = "${state.bank.shortName} ${state.bank.ussdCode} on ${state.line.label}", state = CheckState.DONE)
        }
        viewModelScope.launch { finishLink(state.bank, checks, state.accountTail, state.line) }
    }

    /**
     * Opens the bank's USSD on the chosen SIM so the user registers there themselves (ID number,
     * new PIN, terms). LipaBill doesn't drive this: it's the bank's sign-up, not a payment.
     */
    fun openRegistration() {
        val state = _link.value as? LinkProgress.AskRegistered ?: return
        val opened = runCatching {
            com.lipabill.app.ussd.SimLineHelper.dialUssd(app, state.bank.ussdCode, state.line.subscriptionId)
        }.getOrDefault(false)
        _link.value = state.copy(opened = opened, dialFailed = !opened)
    }

    private fun checkAirtime(bank: KenyanBank, before: List<LinkCheck>, line: SimLine, tail: String?) {
        viewModelScope.launch {
            val running = before.toMutableList().also {
                it[2] = it[2].copy(title = "Checking airtime on ${line.label}", detail = "Asking the network, no internet needed", state = CheckState.RUNNING)
            }
            _link.value = LinkProgress.Connecting(bank, running)
            val result = AirtimeCheck.check(app, line)
            val checks = running.toMutableList()
            when (result) {
                is AirtimeResult.Balance -> {
                    checks[2] = checks[2].copy(
                        title = if (result.enough) "Airtime available" else "Low airtime",
                        detail = "${formatKsh(result.amount)} on ${line.label}",
                        state = if (result.enough) CheckState.DONE else CheckState.WARNING
                    )
                    if (result.enough) {
                        askRegistered(bank, checks, tail, line)
                    } else {
                        _link.value = LinkProgress.LowAirtime(bank, checks, line, tail, result.amount, null)
                    }
                }
                is AirtimeResult.Unreadable -> {
                    checks[2] = checks[2].copy(title = "Check your airtime", detail = "The network replied, but we couldn’t read a balance", state = CheckState.WARNING)
                    _link.value = LinkProgress.LowAirtime(bank, checks, line, tail, null, result.reply)
                }
                is AirtimeResult.Failed, AirtimeResult.Unsupported -> {
                    // Don't block linking on a check the network wouldn't answer.
                    checks[2] = checks[2].copy(
                        title = "Airtime not checked",
                        detail = "Keep some airtime on ${line.label} for ${bank.shortName} USSD",
                        state = CheckState.SKIPPED
                    )
                    askRegistered(bank, checks, tail, line)
                }
            }
        }
    }

    fun resetLink() {
        _link.value = LinkProgress.Idle
    }

    fun unlink(bankId: String) = app.bankStore.unlink(bankId)

    private suspend fun finishLink(bank: KenyanBank, before: List<LinkCheck>, tail: String?, line: SimLine) {
        val checks = before.toMutableList().also { it[4] = it[4].copy(state = CheckState.SKIPPED) }
        _link.value = LinkProgress.Connecting(bank, checks)
        kotlinx.coroutines.delay(STEP_PAUSE_MS)
        app.linkBank(bank.id, tail, line.subscriptionId)
        app.setProfile(AppProfile.BANK)
        val link = app.bankStore.linkedBank(bank.id) ?: return
        val airtimeCheck = checks[2]
        val airtime = when (airtimeCheck.state) {
            CheckState.DONE -> airtimeCheck.detail.substringBefore(" on ")
            CheckState.WARNING -> "Low: " + airtimeCheck.detail.substringBefore(" on ")
            else -> "Not checked"
        }
        _link.value = LinkProgress.Connected(bank, link, line.label, airtime)
    }

    // --- Sending -------------------------------------------------------------------------

    /** Dials the sender bank and follows the payment until its debit SMS arrives. */
    fun send(draft: BankTransferDraft, skipAirtimeCheck: Boolean = false) {
        val current = _send.value
        if (current is SendProgress.Running && !current.finished) return
        if (current is SendProgress.CheckingAirtime) return
        viewModelScope.launch {
            val linkedBank = app.bankStore.linkedBank(draft.sender.id)
            val line = linkedBank?.subscriptionId?.let { id -> app.simLines.value.firstOrNull { it.subscriptionId == id } }
            if (line == null && linkedBank != null && linkedBank.subscriptionId >= 0) {
                _send.value = SendProgress.Failed(
                    "The SIM you linked to ${draft.sender.shortName} isn’t in this phone. " +
                        "Put it back, or link ${draft.sender.shortName} again with the SIM you have."
                )
                return@launch
            }
            // Bank USSD is billed to the SIM: check airtime before dialling.
            if (!skipAirtimeCheck && line != null) {
                _send.value = SendProgress.CheckingAirtime(draft, line.label)
                val result = AirtimeCheck.check(app, line)
                if (result is AirtimeResult.Balance && !result.enough) {
                    _send.value = SendProgress.NeedsAirtime(draft, line.label, result.amount)
                    return@launch
                }
            }
            PesalinkSessionNotes.clear()
            val startedAt = System.currentTimeMillis()
            val auditId = app.repeatCoordinator.startPesalink(draft, linkedBank?.subscriptionId)
            if (auditId == null) {
                _send.value = SendProgress.Failed(
                    "Couldn’t open ${draft.sender.shortName} ${draft.sender.ussdCode}. " +
                        "Check LipaBill’s accessibility switch and your SIM, then try again."
                )
                return@launch
            }
            _send.value = SendProgress.Running(
                draft = draft,
                startedAt = startedAt,
                auditId = auditId,
                steps = timeline(draft, startedAt, sentAt = null, debit = null)
            )
            follow(draft, startedAt, auditId)
        }
    }

    fun resetSend() {
        _send.value = SendProgress.Idle
    }

    /** Saves the payee once the bank showed a name (from the confirm sheet) or the send finished. */
    fun rememberPayee(draft: BankTransferDraft, confirmedName: String?) {
        app.bankStore.rememberPayee(draft.recipient.id, draft.account, draft.payeeLabel, confirmedName)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun follow(draft: BankTransferDraft, startedAt: Long, auditId: Long) {
        val source = draft.sender.source
        val debits = if (source == null) {
            flowOf(emptyList())
        } else {
            app.repository.observeLedgerWindow(setOf(source), DEBIT_SCAN_ROWS)
        }
        viewModelScope.launch {
            combine(app.repeatRepository.observeById(auditId), debits) { attempt, rows ->
                attempt to rows.firstOrNull { matchesDebit(it, draft, startedAt) }
            }.collect { (attempt, debit) ->
                val running = _send.value as? SendProgress.Running ?: return@collect
                if (running.auditId != auditId) return@collect
                val pending = attempt == null || attempt.detail == "pending"
                val sentAt = if (!pending && attempt?.outcome == RepeatOutcome.COMPLETED_TO_PIN) {
                    running.steps.getOrNull(1)?.atMillis ?: System.currentTimeMillis()
                } else {
                    null
                }
                val problem = when {
                    pending || debit != null -> null
                    attempt?.outcome == RepeatOutcome.COMPLETED_TO_PIN -> null
                    attempt?.outcome == RepeatOutcome.USER_CANCELLED -> "You cancelled before it was sent."
                    attempt?.outcome == RepeatOutcome.ABORTED_MISMATCH && PesalinkSessionNotes.lastStop == "not_registered" ->
                        "${draft.sender.shortName} asked to register this SIM for mobile banking. Nothing was sent. " +
                            "Open ${draft.sender.ussdCode} to register, then try again."
                    attempt?.outcome == RepeatOutcome.ABORTED_MISMATCH && PesalinkSessionNotes.lastStop == "no_airtime" ->
                        "${draft.sender.shortName} said there isn’t enough airtime on this SIM. " +
                            "Nothing was sent. Top up airtime, then try again."
                    attempt?.outcome == RepeatOutcome.ABORTED_MISMATCH ->
                        "${draft.sender.shortName}’s menu looked different, so LipaBill stopped. " +
                            "Nothing was confirmed. Dial ${draft.sender.ussdCode} to send it yourself."
                    else -> "The ${draft.sender.shortName} menu closed early. Check your messages before trying again."
                }
                if (debit != null) rememberPayee(draft, null)
                _send.value = running.copy(
                    steps = timeline(draft, startedAt, sentAt, debit),
                    debit = debit,
                    problem = problem
                )
            }
        }
    }

    private fun timeline(
        draft: BankTransferDraft,
        startedAt: Long,
        sentAt: Long?,
        debit: MpesaTransaction?
    ): List<TimelineStep> = listOf(
        TimelineStep("Started", "Opened ${draft.sender.shortName} ${draft.sender.ussdCode}", startedAt, true),
        TimelineStep("Sent to ${draft.sender.shortName}", "Confirmed with your PIN", sentAt, sentAt != null || debit != null),
        TimelineStep(
            "Debited",
            if (debit != null) "${draft.sender.shortName} confirmed by SMS" else "Waiting for ${draft.sender.shortName}’s SMS",
            debit?.timestampMillis,
            debit != null
        ),
        TimelineStep(
            "On its way by Pesalink",
            "Instant: usually lands in seconds",
            debit?.timestampMillis,
            debit != null
        )
    )

    companion object {
        private const val STEP_PAUSE_MS = 450L
        private const val DEBIT_SCAN_ROWS = 15
        /** SMS clocks can be a little behind the dial. */
        private const val DEBIT_SKEW_MS = 120_000L

        /** The bank's SMS for this send: same amount, outgoing, after we dialled. */
        internal fun matchesDebit(tx: MpesaTransaction, draft: BankTransferDraft, startedAt: Long): Boolean =
            tx.timestampMillis >= startedAt - DEBIT_SKEW_MS &&
                tx.type.isOutgoing() &&
                tx.amount?.let { abs(it - draft.amount) < 0.051 } == true
    }
}
