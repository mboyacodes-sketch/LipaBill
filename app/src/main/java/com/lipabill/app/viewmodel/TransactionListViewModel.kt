package com.lipabill.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.localDate
import com.lipabill.app.data.sms.hasMpesaSmsPermission
import com.lipabill.app.metrics.AppMetrics
import com.lipabill.app.metrics.SetupBlocker
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.pay.ScanPayGate
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.repository.LinkedPayeeRenameResult
import com.lipabill.app.data.repository.EngagementRepository
import com.lipabill.app.engage.ChallengeTemplates
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.engage.resolveSpendCategory
import com.lipabill.app.engage.spendOverrideCategory
import com.lipabill.app.ui.util.formatActivityTime
import com.lipabill.app.ui.util.inCategoryOrder
import com.lipabill.app.ussd.PaymentWallet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Home balance and transaction list. Fuliza is a second ledger, not a payment method. */
enum class WalletAccount(
    val chipLabel: String,
    val balanceCaption: String,
    val balancePrefix: String,
    val ledgerTitle: String,
    val metricsTitle: String,
    val inflowLabel: String,
    val outflowLabel: String,
    val emptyHistoryTitle: String,
    val emptyHistoryDetail: String
) {
    /** Primary ledger (M-Pesa balance; other wallets/banks mix into history). */
    MPESA(
        chipLabel = "M-PESA",
        balanceCaption = "Available balance",
        balancePrefix = "Available",
        ledgerTitle = "Transactions",
        metricsTitle = "Insights",
        inflowLabel = "Income",
        outflowLabel = "Expenses",
        emptyHistoryTitle = "Nothing here yet",
        emptyHistoryDetail = "Pull down to load payment messages from the wallets and banks you chose."
    ),
    FULIZA(
        chipLabel = "Fuliza",
        balanceCaption = "Fuliza outstanding",
        balancePrefix = "Outstanding",
        ledgerTitle = "Fuliza",
        metricsTitle = "Fuliza insights",
        inflowLabel = "Drawn",
        outflowLabel = "Access fees",
        emptyHistoryTitle = "No Fuliza messages yet",
        emptyHistoryDetail = "Fuliza confirmations from M-PESA show here."
    );

    /** Figure for the account that is selected. Null when there is no history. */
    fun displayedBalance(mpesaBalance: Double?, fulizaOutstanding: Double?): Double? = when (this) {
        MPESA -> mpesaBalance
        FULIZA -> fulizaOutstanding
    }

    /**
     * Send and Pay ride on M-PESA. Fuliza is the overdraft that covers a shortfall,
     * so a zero M-PESA balance, or a Fuliza balance we have already seen, can still start.
     */
    fun canFundPayment(mpesaBalance: Double?, fulizaOutstanding: Double?): Boolean =
        mpesaBalance != null || fulizaOutstanding != null

    /** Why Send and Pay are off when neither balance has arrived yet. */
    fun unfundedPaymentMessage(mpesaBalance: Double?, fulizaOutstanding: Double?): String =
        "Send and Pay need your M-PESA balance, and none of your messages show it yet."
}

enum class AnalyticsRange {
    /** Calendar month in progress: 1st → today. Default Insights filter. */
    THIS_MONTH,
    /** Rolling windows — only when the user picks them; not used for “month”. */
    DAYS_7,
    DAYS_30,
    DAYS_90,
    THIS_YEAR,
    YEAR,
    /**
     * User-picked dates, or a past calendar month from the pulse swipe
     * (then always 1st → last day of that month).
     */
    CUSTOM,
    ALL
}

data class TypeBreakdown(
    val type: TransactionType,
    val label: String,
    val count: Int,
    val total: Double
)

data class AnalyticsSummary(
    val incomeTotal: Double = 0.0,
    val expenseTotal: Double = 0.0,
    /** Last known balances before the period; 0 when none. */
    val broughtForward: Double = 0.0,
    val dayCount: Long = 1L,
    val byType: List<TypeBreakdown> = emptyList(),
    /** Categorized spend in the period, largest first. Unlabeled money is not in this list. */
    val spendSlices: List<SpendSlice> = emptyList(),
    val topCounterparties: List<CounterpartySpend> = emptyList(),
    /** Top people (Send Money / person-like), separate from [topBusinesses]. */
    val topPeople: List<CounterpartySpend> = emptyList(),
    /** Top shops, bills and companies in the period. */
    val topBusinesses: List<CounterpartySpend> = emptyList(),
    val peopleSpendTotal: Double = 0.0,
    val businessSpendTotal: Double = 0.0,
    val txnCount: Int = 0,
    val range: AnalyticsRange = AnalyticsRange.THIS_MONTH,
    val selectedYear: Int? = null,
    val availableYears: List<Int> = emptyList(),
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
    /** Inclusive bounds for the selected period (named months for the UI). */
    val periodFrom: LocalDate? = null,
    val periodTo: LocalDate? = null,
    val rangeLabel: String = "This month",
    val hasLedger: Boolean = false,
    val storyHeadline: String = "",
    val storyDetail: String? = null,
    val storyNamesPayee: Boolean = false,
    val quietDays: Int = 0,
    val quietStreak: Int = 0,
    val busiestLabel: String? = null,
    val busiestTotal: Double = 0.0,
    /** Current-month pulse grid; the UI pages other months from the flow maps. */
    val pulse: List<PulseCell> = emptyList(),
    /** Whole-ledger in/out by day so past months on the calendar prefill correctly. */
    val inflowByDate: Map<LocalDate, Double> = emptyMap(),
    val outflowByDate: Map<LocalDate, Double> = emptyMap(),
    val keptHeadline: String? = null,
    val fees: FeeSummary = FeeSummary(),
    val regulars: List<RegularPayee> = emptyList(),
    val habit: SpendingHabit? = null,
    /** Every row in the period, reversals included, for PDF statement export. */
    val periodTransactions: List<MpesaTransaction> = emptyList(),
    /** "12 Oct – 10 Nov 2026 · 30 days", counting only days the ledger covers. */
    val heroLabel: String = "",
    val badges: List<InsightBadge> = emptyList(),
    /** Month or year bars for stretches longer than a month. */
    val periodBars: List<PeriodBar> = emptyList(),
    /**
     * False on the [analyticsSummary] placeholder until the first aggregate finishes.
     * Insights uses this for [com.lipabill.app.ui.components.InsightsSkeleton].
     */
    val isReady: Boolean = false,
    /** Spend categories that moved most against the previous period (empty when not comparable). */
    val categoryChanges: List<CategoryChange> = emptyList(),
    /** Regular bills that rose, are new or stopped (whole history, not just this period). */
    val regularChanges: List<RegularChange> = emptyList(),
    /** Average visit at usual merchants, now against before. */
    val priceTrends: List<PriceTrend> = emptyList(),
    /** Pending “Potential recurring payment” rows (confirm / dismiss). */
    val potentialRecurring: List<com.lipabill.app.engage.RecurringPattern> = emptyList(),
    /**
     * On-device readings the messages can support and Insights does not already show:
     * a missing payment, a bill due before the balance covers it, how long the balance
     * lasts, the 72 hours after a large inflow, and small spends over a year.
     */
    val signals: List<LedgerSignal> = emptyList(),
    /**
     * Readings that need a bank message and a wallet message together: the fee for
     * moving cash before a bill, payday leaving the bank, cash-out fees, which rail
     * receives and which spends, and airtime's share of money in.
     */
    val railSignals: List<LedgerSignal> = emptyList()
)

/** Choices the user made about payees and badges, kept in secure prefs. */
data class InsightMarks(
    val essential: Set<String> = emptySet(),
    val watched: Set<String> = emptySet(),
    val earnedBadges: Set<String> = emptySet(),
    val recurringChoices: Map<String, com.lipabill.app.engage.RecurringChoice> = emptyMap()
)

/** The challenge Insights shows: active, or ended in the last few days. */
data class InsightChallenge(
    val title: String,
    val kind: ChallengeCardKind,
    val day: Int,
    val totalDays: Int,
    /** Usual spend avoided so far. Null when the challenge is not about spending. */
    val kept: Double?,
    val startDate: LocalDate,
    /** Row that broke a skip challenge — opens the receipt from Insights. */
    val breakingTransactionId: Long? = null,
    /** Room row id — Done dismisses the completed card (same prefs as Habits). */
    val challengeId: Long = 0L
)

/** Outcome of editing a payee name and/or spend category on a receipt. */
data class PayeeEditResult(
    val linkedCount: Int,
    val renamedCount: Int
)

data class TransactionListUiState(
    val grouped: List<DayGroup> = emptyList(),
    val isScanning: Boolean = false,
    val scanMessage: String? = null,
    val hasSmsPermission: Boolean = false,
    val latestBalance: Double? = null,
    val fulizaOutstanding: Double? = null,
    /** Due date from the latest Fuliza draw text. */
    val fulizaDue: LocalDate? = null,
    val account: WalletAccount = WalletAccount.MPESA,
    /** Enabled mobile-money wallets the balance pill can switch between. */
    val balanceWallets: List<MoneySource> = emptyList(),
    /** Wallets the home tray can switch between. The selected one is [balanceWallet]. */
    val walletCards: List<WalletCardUi> = emptyList(),
    /** Source whose balance the pill shows. */
    val balanceWallet: MoneySource? = null,
    /** Source Send & Pay will dial (preferred SIM), when known. */
    val dialWallet: MoneySource? = null,
    /** Newest balance per source. */
    val walletBalances: Map<MoneySource, Double> = emptyMap(),
    val analytics: AnalyticsSummary = AnalyticsSummary(),
    val searchQuery: String = "",
    val typeFilter: TransactionType? = null,
    val availableTypes: List<TransactionType> = emptyList(),
    val sourceFilter: MoneySource? = null,
    val availableSources: List<MoneySource> = emptyList(),
    /** Rows handed over from an Insights figure. Home lists these instead of its window. */
    val insightsSlice: InsightsSlice? = null,
    val showSendPay: Boolean = true,
    /** Scan to Pay: Kenya with M-Pesa on, same place Send/Pay are offered. */
    val showScanPay: Boolean = false,
    val showFuliza: Boolean = true,
    /** payeeKey → SpendCategory.id from secure prefs. */
    val spendCategoryOverrides: Map<String, String> = emptyMap(),
    /**
     * True until the SMS catch-up finishes. Insights still uses this.
     * Home does not — the catch-up is slower than the first page of history.
     */
    val isLoading: Boolean = true,
    /** False until [observeLatestBalances] has answered. An empty map before that is not "no balance". */
    val balancesLoaded: Boolean = false,
    /** False until the first Home history page has arrived from the database. */
    val historyReady: Boolean = false
) {
    fun shownBalance(): Double? = account.displayedBalance(latestBalance, fulizaOutstanding)

    /** Any wallet balance funds Send/Pay: the pill may be on a second SIM with no balance yet. */
    private val anyWalletBalance: Double?
        get() = latestBalance ?: walletBalances.entries.firstOrNull { it.key.isWallet }?.value

    /**
     * Send and Pay stay tappable while the balance read is still in flight.
     * They turn off only after that read finds no wallet balance and no Fuliza outstanding.
     */
    fun canFundPayment(): Boolean {
        if (!showSendPay) return false
        if (!balancesLoaded) return true
        return account.canFundPayment(anyWalletBalance, fulizaOutstanding)
    }

    fun unfundedPaymentMessage(): String =
        account.unfundedPaymentMessage(anyWalletBalance, fulizaOutstanding)
}

/** One Home feed row with display fields computed off the composition path. */
data class FeedRow(
    val tx: MpesaTransaction,
    val spendCategory: SpendCategory? = null,
    val timeLabel: String = ""
) {
    val id: Long get() = tx.id
}

data class DayGroup(
    val label: String,
    val date: LocalDate,
    val items: List<FeedRow>
)

class TransactionListViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LipaBillApp
    private val repo = app.repository

    fun observeTransaction(id: Long): kotlinx.coroutines.flow.Flow<MpesaTransaction?> =
        repo.observeById(id)

    suspend fun resolveReceiptId(id: Long?, code: String?): Long? =
        repo.resolveReceiptId(id, code)

    private val isScanning = MutableStateFlow(false)
    private val scanMessage = MutableStateFlow<String?>(null)
    private val hasSmsPermission = MutableStateFlow(application.hasMpesaSmsPermission())
    /**
     * False until the first SMS backfill attempt finishes (or SMS is denied).
     * Drives Insights' skeleton only. Home paints the stored ledger without waiting.
     */
    private val ledgerHydrated = MutableStateFlow(false)
    private var hydrateJob: Job? = null
    private val searchQuery = MutableStateFlow("")
    /** Live keystrokes for the search field — not wired into list regrouping. */
    val typedSearchQuery: StateFlow<String> = searchQuery.asStateFlow()
    private val typeFilter = MutableStateFlow<TransactionType?>(null)
    private val sourceFilter = MutableStateFlow<MoneySource?>(null)
    /** Balance-pill MNO pick — does not move the History chips. */
    private val pillWallet = MutableStateFlow<MoneySource?>(null)
    private val walletAccount = MutableStateFlow(WalletAccount.MPESA)
    private val analyticsRange = MutableStateFlow(AnalyticsRange.THIS_MONTH)
    private val analyticsYear = MutableStateFlow<Int?>(null)
    private val customStart = MutableStateFlow<LocalDate?>(null)
    private val customEnd = MutableStateFlow<LocalDate?>(null)
    /** Set when Insights hands Home the rows behind a figure; cleared from Home. */
    private val insightsSlice = MutableStateFlow<InsightsSlice?>(null)

    /** Full ledgers for Insights / challenge — only while those screens subscribe. */
    /** Payments a stored reversal undid; list rows have no SMS text to tell. */
    private val reversedCodes = repo.observeReversedCodes()

    private val mpesaLedger = combine(repo.observeWallet(fuliza = false), reversedCodes) { rows, undone ->
        reconcileCrossRail(withoutReversedOriginals(rows, undone))
    }.flowOn(Dispatchers.Default)
    private val fulizaLedger = repo.observeWallet(fuliza = true)


    private val scan = combine(isScanning, scanMessage) { a, b -> a to b }
    private val rangeState = combine(
        analyticsRange,
        analyticsYear,
        customStart,
        customEnd
    ) { range, year, start, end ->
        AnalyticsRangeState(range, year, start, end)
    }

    private val insightMarks = combine(
        app.essentialPayees,
        app.watchedPayees,
        app.earnedBadges,
        app.recurringPatternChoices
    ) { essential, watched, badges, recurring ->
        InsightMarks(essential, watched, badges, recurring)
    }

    private val rails = combine(
        app.appRegion,
        app.enabledSources,
        app.simLines,
        app.activeDialWallet
    ) { region, enabled, lines, active ->
        val sources = enabled.ifEmpty { region.sources }
        Rails(region, sources, balanceWalletChoices(region, sources, lines), active?.ledgerSource, lines)
    }

    /**
     * Newest balance per source. [BalanceRead.loaded] stays false on the initial empty map
     * so Home does not treat "not read yet" as "no balance in your messages".
     */
    private val balanceRead: StateFlow<BalanceRead> = repo.observeLatestBalances()
        .map { BalanceRead(it, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BalanceRead())

    /** Newest balance per source, read outside the Home row cap. */
    val walletBalances: StateFlow<Map<MoneySource, Double>> = balanceRead
        .map { it.balances }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val railsAndBalances = combine(rails, balanceRead, repo.observeSourceCounts()) { r, read, counts ->
        RailState(r, read.balances, counts, read.loaded)
    }

    @OptIn(FlowPreview::class)
    private val debouncedSearch: StateFlow<String> = searchQuery
        .debounce(SEARCH_DEBOUNCE_MS)
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Home rows load a page at a time; scrolling near the end asks for the next page. */
    private val homePage = MutableStateFlow(HOME_PAGE_SIZE)

    /**
     * Home window for the History chip in focus (or every enabled rail on All). Twins are
     * dropped only on All — a bank chip must still show that bank's statements. Search uses
     * [homeSearch].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val mpesaHome = combine(
        app.appRegion,
        app.enabledSources,
        sourceFilter,
        homePage
    ) { region, enabled, filter, page ->
        val catalog = enabled.ifEmpty { region.sources }
        HomeWindow(
            sources = if (filter != null) setOf(filter) else catalog,
            limit = page,
            chip = filter
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { window ->
            combine(repo.observeLedgerWindow(window.sources, window.limit), reversedCodes) { rows, undone ->
                homeHistoryLedger(rows, undone, window.chip)
            }
        }
        .flowOn(Dispatchers.Default)
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val fulizaHome = homePage
        .flatMapLatest { repo.observeWalletList(fuliza = true, limit = it) }
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    /**
     * Rows behind an Insights figure, from the full wallet with the same netting Insights used.
     * Reads the full ledger only while a slice is set.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val insightsSliceRows: StateFlow<List<MpesaTransaction>?> = insightsSlice
        .flatMapLatest<InsightsSlice?, List<MpesaTransaction>?> { slice ->
            if (slice == null) {
                flowOf(null)
            } else if (slice.fuliza) {
                fulizaLedger.map { sliceRows(it, slice, emptySet()) }
            } else {
                combine(mpesaLedger, rails) { ledger, r ->
                    val enabled = r.sources.toSet()
                    sliceRows(moneyPictureLedger(ledger.filter { it.source in enabled }), slice, enabled)
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * DB-backed Home search. Uses one-shot queries cancelled on each new term
     * ([mapLatest]) so typing never queues stacked SQLCipher scans.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val homeSearch: StateFlow<List<MpesaTransaction>> = combine(
        debouncedSearch,
        typeFilter,
        sourceFilter,
        walletAccount,
        combine(app.appRegion, app.enabledSources, reversedCodes) { region, enabled, undone ->
            Triple(region, enabled, undone)
        }
    ) { query, type, filter, account, regionEnabledUndone ->
        val (region, enabled, undone) = regionEnabledUndone
        val catalog = enabled.ifEmpty { region.sources }
        SearchWindow(
            query = query.trim(),
            type = type,
            // Chip in focus: search that rail only. All: every enabled rail, then drop twins.
            sources = if (filter != null) setOf(filter) else catalog,
            fuliza = account == WalletAccount.FULIZA,
            undone = undone,
            chip = filter
        )
    }
        .distinctUntilChanged()
        .mapLatest { window ->
            if (window.query.length < SEARCH_MIN_CHARS) {
                emptyList()
            } else {
                val hits = repo.searchHome(
                    query = window.query,
                    sources = window.sources,
                    type = window.type.takeUnless { window.fuliza },
                    fuliza = window.fuliza,
                    limit = SEARCH_RESULT_LIMIT
                )
                homeHistoryLedger(hits, window.undone, window.chip)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** True while the Home list may have older rows to load. */
    val canLoadMoreHistory: StateFlow<Boolean> = combine(
        mpesaHome,
        fulizaHome,
        walletAccount,
        homePage,
        debouncedSearch
    ) { mpesa, fuliza, account, page, query ->
        query.isBlank() && (if (account == WalletAccount.FULIZA) fuliza.size else mpesa.size) >= page
    }
        // A slice is the whole answer already; paging Home's window under it does nothing.
        .combine(insightsSlice) { more, slice -> more && slice == null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Next page of Home history (called as the list nears its end). */
    fun loadMoreHistory() {
        if (canLoadMoreHistory.value) homePage.value += HOME_PAGE_SIZE
    }

    private fun walletBaseOf(
        mpesa: List<MpesaTransaction>,
        fuliza: List<MpesaTransaction>,
        account: WalletAccount,
        requestedSources: Set<MoneySource>,
        railsAndBalances: RailState,
        pillPick: MoneySource?
    ): WalletBase {
        val (rails, balances, counts, balancesLoaded) = railsAndBalances
        val region = rails.region
        val sources = rails.sources
        val regional = mpesa.filter { it.source in sources }
        val regionalFuliza = if (region.hasFuliza) fuliza else emptyList()
        val selected =
            if (account == WalletAccount.FULIZA && region.hasFuliza) {
                WalletAccount.FULIZA
            } else {
                WalletAccount.MPESA
            }
        val ledger = if (selected == WalletAccount.FULIZA) regionalFuliza else regional
        val availableSources = availableMoneySources(
            txs = ledger,
            primary = region.primaryWallet,
            catalog = sources,
            // Whole-ledger counts: chip order stays put when the Home window narrows to one source.
            counts = counts.takeIf { it.isNotEmpty() && selected == WalletAccount.MPESA }
        )
        // Empty set = all rails; otherwise filter to the picked source(s).
        val activeSources = requestedSources.filterTo(LinkedHashSet()) { it in availableSources }
        val activeSource = activeSources.singleOrNull()
        val sourced = if (activeSources.isEmpty()) {
            ledger
        } else {
            ledger.filter { it.source in activeSources }
        }
        val balanceSource = resolveBalanceSource(
            active = rails.activeWallet,
            choices = rails.balanceWallets,
            pillPick = pillPick,
            primary = region.primaryWallet,
            enabled = sources
        )
        val dialWalletOn = PaymentWallet.forRegion(region)
            .any { it.ledgerSource in sources }
        return WalletBase(
            sourced = sourced,
            mpesaBalance = balanceSource?.let { balances[it] },
            balanceWallet = balanceSource,
            dialWallet = rails.activeWallet,
            balanceWallets = rails.balanceWallets,
            walletCards = walletCards(region, rails.balanceWallets, balanceSource, rails.lines, balances),
            walletBalances = balances,
            fulizaStatus = latestFulizaStatus(regionalFuliza),
            account = selected,
            sourceFilter = activeSource,
            sourceFilters = activeSources,
            availableSources = availableSources,
            showSendPay = region.canSendPay && dialWalletOn,
            showScanPay = ScanPayGate.isAvailable(region, sources),
            showFuliza = region.hasFuliza && MoneySource.MPESA in sources,
            balancesLoaded = balancesLoaded,
            fromDatabase = true
        )
    }

    /**
     * Home ledger + balance from the capped window.
     * Search/type stay off Insights so typing does not rebuild analytics.
     */
    private val homeWalletBase: StateFlow<WalletBase> = combine(
        mpesaHome,
        fulizaHome,
        walletAccount,
        sourceFilter,
        combine(railsAndBalances, pillWallet) { rails, pill -> rails to pill }
    ) { mpesa, fuliza, account, requestedSource, railsPill ->
        val (railBalances, pill) = railsPill
        walletBaseOf(mpesa, fuliza, account, setOfNotNull(requestedSource), railBalances, pill)
    }
        .flowOn(Dispatchers.Default)
        // Eager so enabling a rail in Settings updates home chips before you return.
        .stateIn(viewModelScope, SharingStarted.Eagerly, WalletBase())

    /** Full ledger for Insights — only while Insights (or challenge) is subscribed. */
    private val insightsWalletBase: StateFlow<WalletBase> = combine(
        mpesaLedger,
        fulizaLedger,
        walletAccount,
        combine(railsAndBalances, pillWallet) { rails, pill -> rails to pill }
    ) { mpesa, fuliza, account, railsPill ->
        val (railBalances, pill) = railsPill
        // Every enabled wallet and bank, twins reconciled: Insights has no per-provider view.
        walletBaseOf(mpesa, fuliza, account, emptySet(), railBalances, pill)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletBase())

    /** Home list grouping — ignores analytics range / insight marks. */
    private val listBody: StateFlow<TransactionListUiState> = combine(
        homeWalletBase,
        combine(debouncedSearch, homeSearch) { debounced, hits -> debounced to hits },
        combine(typeFilter, insightsSlice, insightsSliceRows) { type, slice, rows -> Triple(type, slice, rows) },
        hasSmsPermission,
        combine(scan, ledgerHydrated) { s, hydrated -> s to hydrated }
    ) { wallet, search, typeAndSlice, smsOk, scanHydrated ->
        val (debouncedQuery, searchHits) = search
        val (requestedType, slice, sliceTxs) = typeAndSlice
        // < MIN chars keeps the paged history on screen while the user is still typing.
        val searching = debouncedQuery.length >= SEARCH_MIN_CHARS
        if (slice != null && !searching) {
            val (s, hydrated) = scanHydrated
            return@combine TransactionListUiState(
                grouped = groupByDay(sliceTxs.orEmpty()),
                isScanning = s.first,
                scanMessage = s.second,
                hasSmsPermission = smsOk,
                latestBalance = wallet.mpesaBalance,
                balanceWallets = wallet.balanceWallets,
                walletCards = wallet.walletCards,
                balanceWallet = wallet.balanceWallet,
                dialWallet = wallet.dialWallet,
                walletBalances = wallet.walletBalances,
                fulizaOutstanding = wallet.fulizaStatus?.outstanding,
                fulizaDue = wallet.fulizaStatus?.dueDate,
                account = wallet.account,
                searchQuery = debouncedQuery,
                availableTypes = wallet.sourced.map { it.type }.inCategoryOrder(),
                availableSources = wallet.availableSources,
                insightsSlice = slice,
                showSendPay = wallet.showSendPay,
                showScanPay = wallet.showScanPay,
                showFuliza = wallet.showFuliza,
                isLoading = !hydrated,
                balancesLoaded = wallet.balancesLoaded,
                // Not ready until the full-wallet read lands: an empty list before it is not "none".
                historyReady = wallet.fromDatabase && sliceTxs != null
            )
        }
        val available = if (!searching) {
            wallet.sourced.map { it.type }.inCategoryOrder()
        } else {
            (wallet.sourced.asSequence().map { it.type } + searchHits.asSequence().map { it.type })
                .distinct()
                .toList()
                .inCategoryOrder()
        }
        val activeType = requestedType?.takeIf { type ->
            searching || type in available
        }
        val visible = if (!searching) {
            wallet.sourced.filter { tx -> activeType == null || tx.type == activeType }
        } else {
            searchHits
        }
        val (s, hydrated) = scanHydrated
        val (scanning, message) = s
        TransactionListUiState(
            grouped = groupByDay(visible),
            isScanning = scanning,
            scanMessage = message,
            hasSmsPermission = smsOk,
            latestBalance = wallet.mpesaBalance,
            balanceWallets = wallet.balanceWallets,
            walletCards = wallet.walletCards,
            balanceWallet = wallet.balanceWallet,
            dialWallet = wallet.dialWallet,
            walletBalances = wallet.walletBalances,
            fulizaOutstanding = wallet.fulizaStatus?.outstanding,
            fulizaDue = wallet.fulizaStatus?.dueDate,
            account = wallet.account,
            searchQuery = debouncedQuery,
            typeFilter = activeType,
            availableTypes = available,
            sourceFilter = wallet.sourceFilter,
            availableSources = wallet.availableSources,
            showSendPay = wallet.showSendPay,
            showScanPay = wallet.showScanPay,
            showFuliza = wallet.showFuliza,
            isLoading = !hydrated,
            balancesLoaded = wallet.balancesLoaded,
            historyReady = wallet.fromDatabase
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, TransactionListUiState())

    /**
     * Insights summary — full ledger, only while Insights is open.
     * Not folded into [uiState] so Home never pins this work.
     */
    val analyticsSummary: StateFlow<AnalyticsSummary> = combine(
        insightsWalletBase,
        rangeState,
        insightMarks,
        app.spendCategoryOverrides
    ) { wallet, range, marks, overrides ->
        buildAnalyticsSummary(wallet.sourced, range, wallet.account, marks, overrides)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsSummary())

    /** Home feed state — list + category overrides applied to row display fields. */
    val uiState: StateFlow<TransactionListUiState> = combine(
        listBody,
        app.spendCategoryOverrides
    ) { list, overrides ->
        list.copy(
            spendCategoryOverrides = overrides,
            grouped = applySpendOverrides(list.grouped, overrides)
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, TransactionListUiState())

    /** Balance-only for money sheets — avoids recomposing on list/search churn. */
    val latestBalance: StateFlow<Double?> = listBody
        .map { it.latestBalance }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    /** Drop the query so Home shows the paged full history again. */
    fun clearSearch() {
        searchQuery.value = ""
    }

    fun setTypeFilter(type: TransactionType?) {
        insightsSlice.value = null
        typeFilter.value = type
    }

    /**
     * Insights hands Home the rows behind a figure, in the Insights period and rail.
     * [wholeHistory] for figures that read every row (Regulars), not the period.
     * Home's own type and source chips are left as they were, for when the slice is cleared.
     */
    fun handOffSliceToHome(
        type: TransactionType? = null,
        payeeKey: String? = null,
        payeeName: String? = null,
        wholeHistory: Boolean = false
    ) {
        if (type == null && payeeKey.isNullOrBlank()) return
        val stats = analyticsSummary.value
        val fuliza = walletAccount.value == WalletAccount.FULIZA
        insightsSlice.value = InsightsSlice(
            type = type,
            payeeKey = payeeKey?.takeIf { it.isNotBlank() },
            payeeName = payeeName,
            from = stats.periodFrom.takeUnless { wholeHistory },
            to = stats.periodTo.takeUnless { wholeHistory },
            // "Last 30 days", not "Last 30 days · 29 Nov – 28 Dec 2026". Custom ranges are only dates.
            periodLabel = stats.rangeLabel.substringBefore(" · ").takeUnless { wholeHistory || it.isBlank() },
            fuliza = fuliza
        )
    }

    /** Home chip ✕ or Back: return to Home's own list. */
    fun clearInsightsSlice() {
        insightsSlice.value = null
    }

    fun setSourceFilter(source: MoneySource?) {
        insightsSlice.value = null
        homePage.value = HOME_PAGE_SIZE
        sourceFilter.value = source
    }

    fun setWalletAccount(account: WalletAccount) {
        insightsSlice.value = null
        homePage.value = HOME_PAGE_SIZE
        walletAccount.value = account
        typeFilter.value = null
        sourceFilter.value = null
        // Fuliza lives on M-Pesa — pin the pill/dial back to Safaricom when opening it.
        if (account == WalletAccount.FULIZA) {
            pillWallet.value = MoneySource.MPESA
            app.setActiveWallet(MoneySource.MPESA)
        }
    }

    /**
     * Balance pill wallet chip: shows that rail’s balance only. History chips stay put.
     * Dial follows when a matching SIM is in the phone.
     */
    fun setBalanceWallet(source: MoneySource) {
        insightsSlice.value = null
        walletAccount.value = WalletAccount.MPESA
        typeFilter.value = null
        pillWallet.value = source
        if (!app.setActiveWallet(source)) {
            scanMessage.value =
                "Showing your ${source.label} balance. To Send and Pay from it, insert that SIM or allow phone access."
        }
    }

    /** Insights wallet switch: the money picture (every wallet and bank) or Fuliza. */
    fun selectInsightsAccount(account: WalletAccount) {
        if (walletAccount.value != account) setWalletAccount(account)
    }

    fun setAnalyticsRange(range: AnalyticsRange) {
        analyticsRange.value = range
        if (range != AnalyticsRange.YEAR) {
            analyticsYear.value = null
        }
        if (range != AnalyticsRange.CUSTOM) {
            customStart.value = null
            customEnd.value = null
        }
    }

    fun setAnalyticsYear(year: Int) {
        analyticsRange.value = AnalyticsRange.YEAR
        analyticsYear.value = year
        customStart.value = null
        customEnd.value = null
    }

    fun setCustomDateRange(start: LocalDate, end: LocalDate) {
        val (from, to) = if (start.isAfter(end)) end to start else start to end
        customStart.value = from
        customEnd.value = to
        analyticsRange.value = AnalyticsRange.CUSTOM
        analyticsYear.value = null
    }

    /**
     * Calendar swipe / Today: bind Insights (and the habit card) to that calendar month.
     * Current month stays [THIS_MONTH] (1st → today); past months use the full month.
     */
    fun setAnalyticsMonth(month: YearMonth) {
        val today = LocalDate.now(ZoneId.systemDefault())
        val todayMonth = YearMonth.from(today)
        if (month.isAfter(todayMonth)) return
        if (month == todayMonth) {
            setAnalyticsRange(AnalyticsRange.THIS_MONTH)
            return
        }
        setCustomDateRange(month.atDay(1), month.atEndOfMonth())
    }

    /**
     * Insights is gone from the back stack: back to This month.
     * Home's type and source chips are Home's own and stay as they were.
     */
    fun resetInsightsFilters() {
        analyticsRange.value = AnalyticsRange.THIS_MONTH
        analyticsYear.value = null
        customStart.value = null
        customEnd.value = null
    }

    fun setSmsPermission(granted: Boolean) {
        hasSmsPermission.value = granted
        if (!granted) {
            // No inbox to import — show empty home, not an endless skeleton.
            ledgerHydrated.value = true
            return
        }
        (getApplication() as LipaBillApp).smsInboxSyncWatcher.ensureStarted()
        if (hydrateJob?.isActive == true) return
        if (ledgerHydrated.value) {
            viewModelScope.launch { repo.backfillIfNeeded() }
            return
        }
        hydrateJob = viewModelScope.launch {
            try {
                repo.backfillIfNeeded()
            } finally {
                ledgerHydrated.value = true
            }
        }
    }

    fun rescanInbox() {
        viewModelScope.launch {
            isScanning.value = true
            scanMessage.value = null
            try {
                if (!hasSmsPermission.value) {
                    AppMetrics.setupBlocked(SetupBlocker.NoSms)
                    AppMetrics.ledgerRefreshFailed()
                    scanMessage.value = "Allow SMS access so LipaBill can check your messages"
                    return@launch
                }
                // Full history: newly enabled rails sit behind the high-water mark.
                val inserted = repo.rescanInbox(forceFullHistory = true)
                AppMetrics.ledgerRefresh(inserted, includeUnchanged = true)
                scanMessage.value = if (inserted == 0) {
                    "Messages checked. Nothing new."
                } else {
                    "Added $inserted new transaction${if (inserted == 1) "" else "s"}"
                }
            } catch (error: SecurityException) {
                AppMetrics.ledgerRefreshFailed(error)
                scanMessage.value = "Allow SMS access so LipaBill can check your messages"
            } catch (e: Exception) {
                AppMetrics.ledgerRefreshFailed(e)
                scanMessage.value = "Couldn't check your messages: ${e.message ?: "unknown error"}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun clearScanMessage() {
        scanMessage.value = null
    }

    /**
     * Safe to spend, budget pace and goals, for Home and Insights. Reads a capped window of
     * the ledger without SMS bodies (months of history, enough for bills and payday).
     */
    /** Capped, body-free ledger the plan reads (one DB subscription). */
    private val planLedger = combine(
        repo.observeWalletList(fuliza = false, limit = PLAN_WINDOW),
        repo.observeWalletList(fuliza = true, limit = 40),
        reversedCodes
    ) { rows, fuliza, undone ->
        reconcileCrossRail(withoutReversedOriginals(rows + fuliza, undone))
    }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val moneyPlan: StateFlow<MoneyPlanUi> = combine(
        planLedger,
        combine(walletBalances, rails) { balances, r -> balances to r },
        combine(app.budgets, app.goals, app.habitCover) { budgets, goals, cover ->
            Triple(budgets, goals, cover)
        },
        app.spendCategoryOverrides,
        insightMarks
    ) { ledger, balancesRails, budgetsGoals, overrides, marks ->
        val (balances, r) = balancesRails
        val (budgets, goals, cover) = budgetsGoals
        val plan = buildMoneyPlan(
            ledger, balances, r.balanceWallets, r.region.primaryWallet,
            budgets, goals, overrides, marks, cover = cover
        )
        plan
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyPlanUi())

    fun setBudget(category: SpendCategory, monthlyLimit: Double?) = app.setBudget(category, monthlyLimit)

    fun saveGoal(goal: SavingsGoal) = app.saveGoal(goal)

    fun setIncomeDay(day: Int?) = app.setIncomeDay(day)

    fun acknowledgeHabitNudge(id: String, moved: Boolean, goalId: String? = null, amount: Double = 0.0) =
        app.acknowledgeHabitNudge(id, moved, goalId, amount)

    fun markOwnNumber(phone: String) = app.markOwnNumber(phone)

    fun hasSpendOverride(tx: MpesaTransaction): Boolean =
        spendOverrideCategory(tx, payeeKey(tx), app.spendCategoryOverrides.value) != null

    fun goalImpactLine(tx: MpesaTransaction): String? {
        if (tx.type == TransactionType.REVERSED || tx.ownTransfer || !tx.type.isOutgoing()) return null
        val amount = tx.amount ?: return null
        val pair = goalDayImpact(amount, moneyPlan.value.goals, emptyList(), java.time.LocalDate.now(), java.time.ZoneId.systemDefault())
        return pair?.let { (name, days) -> "About $days days on $name" }
    }

    fun deleteGoal(id: String) = app.deleteGoal(id)

    fun setPayeeEssential(key: String, essential: Boolean) {
        app.setPayeeEssential(key, essential)
    }

    fun setPayeeWatched(key: String, watched: Boolean) {
        app.setPayeeWatched(key, watched)
    }

    fun setRecurringChoice(key: String, confirmed: Boolean) {
        app.setRecurringChoice(
            key,
            if (confirmed) {
                com.lipabill.app.engage.RecurringChoice.Confirmed
            } else {
                com.lipabill.app.engage.RecurringChoice.Dismissed
            }
        )
    }

    /** Undo for "Not a bill": back to how the payee was marked before. */
    fun undoNotABill(key: String, wasWatched: Boolean) {
        app.setRecurringChoice(
            key,
            if (wasWatched) com.lipabill.app.engage.RecurringChoice.Confirmed else null
        )
    }

    fun spendCategoryFor(tx: MpesaTransaction): SpendCategory =
        resolveSpendCategory(tx, payeeKey(tx), app.spendCategoryOverrides.value)

    suspend fun countLinkedPayees(tx: MpesaTransaction): Int = repo.countLinkedPayees(tx)

    /**
     * Apply name and/or category to every payment sharing [tx]'s payee key.
     */
    suspend fun editPayee(
        tx: MpesaTransaction,
        newName: String?,
        category: SpendCategory?
    ): PayeeEditResult {
        val previousKey = payeeKey(tx)
        val rename: LinkedPayeeRenameResult = repo.renameLinkedPayee(tx, newName)
        val finalKey = rename.payeeKey ?: previousKey
        when {
            category != null && finalKey != null -> {
                if (previousKey != null && previousKey != finalKey) {
                    app.setSpendCategoryOverride(previousKey, null)
                }
                app.setSpendCategoryOverride(finalKey, category)
            }
            previousKey != null && finalKey != null && previousKey != finalKey -> {
                app.moveSpendCategoryOverride(previousKey, finalKey)
            }
        }
        return PayeeEditResult(
            linkedCount = rename.linkedCount,
            renamedCount = rename.renamedCount
        )
    }

    fun recordBadges(ids: Set<String>) {
        app.recordBadges(ids)
    }

    private val acknowledgedCompletedId =
        MutableStateFlow(app.securePreferences.acknowledgedCompletedChallengeId)

    val challenge: StateFlow<InsightChallenge?> = combine(
        mpesaLedger,
        app.engagement.observeLatest(),
        app.engagement.observeActive(),
        acknowledgedCompletedId
    ) { ledger, latest, active, ackId ->
        val now = System.currentTimeMillis()
        val primary = pickPrimaryChallenge(latest, active, ackId, now)
        buildInsightChallenge(ledger, primary, now, ackId)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _challengeMessage = MutableStateFlow<String?>(null)
    val challengeMessage: StateFlow<String?> = _challengeMessage.asStateFlow()

    fun clearChallengeMessage() {
        _challengeMessage.value = null
    }

    /** Re-checks challenge status against new texts; Insights calls this when it opens. */
    fun refreshChallenge() {
        acknowledgedCompletedId.value = app.securePreferences.acknowledgedCompletedChallengeId
        viewModelScope.launch {
            val end = app.engagement.evaluate()
            if (end != null) app.engagementScheduler.scheduleChallengeEnd(end)
        }
    }

    /** Hide a completed challenge card (shared with Habits complete acknowledgment). */
    fun acknowledgeCompletedChallenge() {
        val card = challenge.value ?: return
        if (card.kind != ChallengeCardKind.COMPLETED || card.challengeId == 0L) return
        app.securePreferences.acknowledgedCompletedChallengeId = card.challengeId
        acknowledgedCompletedId.value = card.challengeId
    }

    fun startSkipChallenge(payeeName: String) {
        viewModelScope.launch {
            val templateId = ChallengeTemplates.skipPayee(payeeName).id
            val active = app.engagement.listActive()
            if (active.any { it.templateId == templateId }) {
                _challengeMessage.value = "That challenge is already running."
                return@launch
            }
            if (active.size >= EngagementRepository.MAX_ACTIVE) {
                _challengeMessage.value = "You already have 3 challenges running."
                return@launch
            }
            val started = app.engagement.startSkipPayeeChallenge(payeeName)
            if (started == null) {
                _challengeMessage.value = "Couldn't start that challenge. Try again."
                return@launch
            }
            val end = app.engagement.evaluate()
            if (end != null) app.engagementScheduler.scheduleChallengeEnd(end)
            else app.engagementScheduler.scheduleChallengeSweep()
        }
    }

    private fun groupByDay(txs: List<MpesaTransaction>): List<DayGroup> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)

        return txs
            .groupBy { it.localDate(zone) }
            .toSortedMap(compareByDescending { it })
            .map { (date, items) ->
                val label = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> date.format(DAY_GROUP_FORMAT)
                }
                DayGroup(
                    label = label,
                    date = date,
                    items = items.map { tx ->
                        FeedRow(
                            tx = tx,
                            timeLabel = formatActivityTime(tx.timestampMillis)
                        )
                    }
                )
            }
    }

    private fun applySpendOverrides(
        grouped: List<DayGroup>,
        overrides: Map<String, String>
    ): List<DayGroup> {
        if (grouped.isEmpty()) return grouped
        return grouped.map { day ->
            day.copy(
                items = day.items.map { row ->
                    val spend = resolveSpendCategory(row.tx, payeeKey(row.tx), overrides)
                    if (spend == row.spendCategory) row else row.copy(spendCategory = spend)
                }
            )
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 400L
        /** Ignore single-character queries (too broad on an encrypted ledger). */
        private const val SEARCH_MIN_CHARS = 2
        /** Ledger rows the money plan reads: months of history for bills and payday. */
        internal const val PLAN_WINDOW = 3000
        private const val HOME_PAGE_SIZE = 80
        /** Max Home search hits — enough to scroll, small enough to stay snappy. */
        private const val SEARCH_RESULT_LIMIT = 80
        private val DAY_GROUP_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
    }

    private data class HomeWindow(
        val sources: Set<MoneySource>,
        val limit: Int,
        val chip: MoneySource? = null
    )

    private data class SearchWindow(
        val query: String,
        val type: TransactionType?,
        val sources: Set<MoneySource>,
        val fuliza: Boolean,
        val undone: Set<String> = emptySet(),
        val chip: MoneySource? = null
    )

    private data class BalanceRead(
        val balances: Map<MoneySource, Double> = emptyMap(),
        val loaded: Boolean = false
    )

    private data class RailState(
        val rails: Rails,
        val balances: Map<MoneySource, Double>,
        val counts: Map<MoneySource, Int>,
        val balancesLoaded: Boolean
    )

    private data class Rails(
        val region: AppRegion,
        val sources: Set<MoneySource>,
        val balanceWallets: List<MoneySource>,
        val activeWallet: MoneySource?,
        val lines: List<com.lipabill.app.ussd.SimLine>
    )

    private data class WalletBase(
        val sourced: List<MpesaTransaction> = emptyList(),
        val mpesaBalance: Double? = null,
        val balanceWallet: MoneySource? = null,
        val dialWallet: MoneySource? = null,
        val balanceWallets: List<MoneySource> = emptyList(),
        val walletCards: List<WalletCardUi> = emptyList(),
        val walletBalances: Map<MoneySource, Double> = emptyMap(),
        val fulizaStatus: FulizaStatus? = null,
        val account: WalletAccount = WalletAccount.MPESA,
        val sourceFilter: MoneySource? = null,
        /** Every rail in the filter (Insights can pick several). */
        val sourceFilters: Set<MoneySource> = emptySet(),
        val availableSources: List<MoneySource> = emptyList(),
        val showSendPay: Boolean = true,
        val showScanPay: Boolean = false,
        val showFuliza: Boolean = true,
        val balancesLoaded: Boolean = false,
        /** False only on the placeholder [homeWalletBase] emits before Room answers. */
        val fromDatabase: Boolean = false
    )

}

/**
 * History chips for the Settings-enabled catalog only (primary first, then
 * activity, then label). Rails turned off in Settings stay off even if old
 * SMS for them are still on the ledger; empty history still lists the catalog.
 */
internal fun availableMoneySources(
    txs: List<MpesaTransaction>,
    primary: MoneySource,
    catalog: Collection<MoneySource>,
    counts: Map<MoneySource, Int>? = null
): List<MoneySource> {
    if (catalog.isEmpty()) return emptyList()
    val activity = counts ?: txs.groupingBy { it.source }.eachCount()
    return catalog.distinct().sortedWith(
        compareByDescending<MoneySource> { it == primary }
            .thenByDescending { activity[it] ?: 0 }
            .thenBy { it.label }
    )
}
