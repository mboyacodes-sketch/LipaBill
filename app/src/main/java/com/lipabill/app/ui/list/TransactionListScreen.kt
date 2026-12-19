package com.lipabill.app.ui.list

import com.lipabill.app.viewmodel.HabitNudge
import com.lipabill.app.viewmodel.homeFocus
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.mutableLongStateOf
import com.lipabill.app.viewmodel.WalletCardUi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.BuildConfig
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.sms.ReceiptOpenRequest
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.adapt.LocalWindowForm
import com.lipabill.app.ui.adapt.WindowWidth
import com.lipabill.app.ui.components.ConsumeSnackbarMessage
import com.lipabill.app.ui.detail.TransactionReceiptPopup
import com.lipabill.app.ui.sheet.InAppKeyboard
import com.lipabill.app.ui.sheet.SheetTextEditor
import com.lipabill.app.ui.sheet.rememberSheetEditor
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.Canvas as CreamCanvas
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.hideKeyboardOnOutsideTap
import com.lipabill.app.ui.util.opensOnDigitKeys
import com.lipabill.app.ui.util.rememberHideKeyboard
import com.lipabill.app.ui.util.safeDrawingBottomPadding
import com.lipabill.app.ui.util.safeDrawingTopPadding
import com.lipabill.app.ussd.PendingPaymentReceipt
import com.lipabill.app.viewmodel.DayGroup
import com.lipabill.app.viewmodel.activityEngagementViewModel
import com.lipabill.app.viewmodel.TransactionListViewModel
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.viewmodel.WalletAccount
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Off-white home: welcome line, balance card, actions, recent activity.
 * Layout tokens measured from the home mock (≈390dp frame).
 */
internal object HomeMock {
    /** Aligns with Space.page * ~1.6 at default font; kept fixed for mock parity. */
    val Margin = 20.dp
    val HeaderIcon = 40.dp
    /** Corner of the Home ledger card; matches the balance card. */
    val LedgerCorner = 28.dp
    val HeaderIconGap = 10.dp
    /** Breathing room under status bar (inset applied on the list container). */
    val HeaderTop = 8.dp
    /** Gap under search/gear before the wallet card. */
    val HeaderBottom = 12.dp


    val SearchRadius = 24.dp
    val SearchMinHeight = 44.dp

    val TxAvatar = 40.dp
    val TxRowV = 8.dp
}

/**
 * Off-white home: welcome line, balance card, actions, recent activity.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun TransactionListScreen(
    viewModel: TransactionListViewModel,
    modifier: Modifier = Modifier,
    openReceipt: ReceiptOpenRequest? = null,
    onReceiptOpened: () -> Unit = {},
    onRepeatTransaction: (Long) -> Unit = {},
    onSend: () -> Unit = {},
    onReceive: () -> Unit = {},
    onScanPay: () -> Unit = {},
    onExchange: () -> Unit = {},
    onTickets: () -> Unit = {},
    onOpenTicket: (Long) -> Unit = {},
    onRequestSms: () -> Unit = {},
    onRescan: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenHabits: () -> Unit = {},
    onOpenCheckIn: () -> Unit = {},
    bankViewModel: com.lipabill.app.viewmodel.BankViewModel? = null,
    onLinkBank: () -> Unit = {},
    onBankSend: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val typedQuery by viewModel.typedSearchQuery.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val app = context.applicationContext as LipaBillApp
    val lifecycleOwner = LocalLifecycleOwner.current
    var homeResumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                homeResumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val engageVm = activityEngagementViewModel()
    val engage by engageVm.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { engageVm.refresh() }
    var receiptTxId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(openReceipt?.id, openReceipt?.code) {
        val request = openReceipt ?: return@LaunchedEffect
        val resolved = viewModel.resolveReceiptId(request.id, request.code)
        if (resolved == null) {
            onReceiptOpened()
            return@LaunchedEffect
        }
        receiptTxId = resolved
        // Wait until the row is on screen before forgetting the notification request.
        // Clearing earlier lets a home navigation recreate this screen with nothing to open.
        viewModel.observeTransaction(resolved).filterNotNull().first()
        onReceiptOpened()
    }
    ConsumeSnackbarMessage(state.scanMessage, snackbar) {
        viewModel.clearScanMessage()
    }

    val shownBalance = state.shownBalance()
    val canSendPay = state.canFundPayment()
    val sendPayDisabledReason = if (!canSendPay && state.showSendPay) {
        state.unfundedPaymentMessage()
    } else {
        null
    }
    val plan by viewModel.moneyPlan.collectAsStateWithLifecycle()
    val profile by app.activeProfile.collectAsStateWithLifecycle()
    // "Me" (your codes) belongs to the phone's mobile-money line, not the profile on screen,
    // so it stays in the Bank profile too.
    val dialWallet by app.activeDialWallet.collectAsStateWithLifecycle()
    val showMe = state.showSendPay || dialWallet != null
    val bankProfile = bankViewModel != null && profile == com.lipabill.app.bank.AppProfile.BANK
    var showProfileSheet by remember { mutableStateOf(false) }
    var managingBank by remember { mutableStateOf<com.lipabill.app.bank.LinkedBank?>(null) }
    val region by app.appRegion.collectAsStateWithLifecycle()
    // Pesalink is Kenyan; other countries keep the single mobile-money app.
    val onProfilePill: (() -> Unit)? = if (bankViewModel != null && region == com.lipabill.app.data.model.AppRegion.KENYA) {
        { showProfileSheet = true }
    } else {
        null
    }
    // Bank profile's Home card: linked banks and balances from SMS.
    val bankBoard: @Composable (Modifier) -> Unit = { mod ->
        val vm = bankViewModel
        if (vm != null) {
            val linked by vm.linked.collectAsStateWithLifecycle()
            val balances by vm.balances.collectAsStateWithLifecycle()
            com.lipabill.app.ui.bank.BankHomeBoard(
                linked = linked,
                balances = balances,
                onSend = onBankSend,
                onLink = onLinkBank,
                onInsights = onExchange,
                onManage = { managingBank = it },
                modifier = mod
            )
        }
    }
    val walletPick = BalanceWalletPick(
        cards = state.walletCards,
        selected = state.balanceWallet,
        dialWallet = state.dialWallet,
        onSelect = viewModel::setBalanceWallet
    )
    val ticketFlow = remember { app.ticketRepository.observeAll() }
    val tickets by ticketFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    // Keeps "in 25 min" and due days right while Home stays open.
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(homeResumeTick) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(60_000)
        }
    }
    val focus = remember(
        state.fulizaOutstanding, state.fulizaDue, state.showFuliza, plan, tickets,
        engage.checkInDone, engage.card != null, nowMillis
    ) {
        homeFocus(
            fulizaOutstanding = state.fulizaOutstanding.takeIf { state.showFuliza },
            fulizaDue = state.fulizaDue,
            bills = plan.bills,
            tickets = tickets,
            budgets = plan.budgets,
            checkInReady = !engage.checkInDone && engage.card != null,
            nowMillis = nowMillis,
            habitNudge = plan.nudge
        )
    }
    val middle = HomeMiddleState(
        plan = plan,
        focus = focus,
        showSendPay = state.showSendPay,
        sendPayEnabled = canSendPay,
        disabledReason = sendPayDisabledReason
    )
    val snackScope = rememberCoroutineScope()
    var showFulizaPlan by remember { mutableStateOf(false) }
    val middleActions = HomeMiddleActions(
        onSend = onSend,
        onPay = onReceive,
        onInsights = onExchange,
        onPasses = onTickets,
        onOpenPass = onOpenTicket,
        onHabits = onOpenHabits,
        onCheckIn = onOpenCheckIn,
        onHabitNudge = { nudge, moved ->
            val goalId = when (nudge) {
                is HabitNudge.PayYourself -> plan.goals.firstOrNull { it.goal.name == nudge.goalName }?.goal?.id
                is HabitNudge.Windfall -> plan.goals.firstOrNull { it.goal.name == nudge.goalName }?.goal?.id
                is HabitNudge.Surplus -> plan.goals.firstOrNull { it.goal.name == nudge.goalName }?.goal?.id
                else -> null
            }
            val amount = when (nudge) {
                is HabitNudge.PayYourself -> nudge.suggested
                is HabitNudge.Windfall -> nudge.suggested
                is HabitNudge.Surplus -> nudge.gap
                else -> 0.0
            }
            viewModel.acknowledgeHabitNudge(nudge.id, moved && goalId != null, goalId, amount)
            if (nudge is HabitNudge.Pace || nudge is HabitNudge.Fees) onExchange()
        },
        onNotABill = { bill ->
            viewModel.setRecurringChoice(bill.key, confirmed = false)
            snackScope.launch {
                val result = snackbar.showSnackbar(
                    message = "${bill.name} won’t be counted as a bill",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoNotABill(bill.key, bill.watched)
                }
            }
        },
        onOpenFuliza = { showFulizaPlan = true }
    )
    // Full row (incl. rawBody) so share can send truncated original SMS.
    val receiptTx by remember(receiptTxId) {
        receiptTxId?.let { viewModel.observeTransaction(it) } ?: flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    val showingReceipt = receiptTxId != null
    val hideKeyboard = rememberHideKeyboard()
    val focusManager = LocalFocusManager.current
    var searchOpen by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var searchFieldFocused by remember { mutableStateOf(false) }
    val searchEditor = rememberSheetEditor(typedQuery)
    val listState = rememberLazyListState()
    // Load the next page of history as the list nears its end, so every row of the
    // picked wallets and banks is reachable from Home.
    val canLoadMoreHistory by viewModel.canLoadMoreHistory.collectAsStateWithLifecycle()
    LaunchedEffect(listState, canLoadMoreHistory) {
        if (!canLoadMoreHistory) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - HISTORY_PREFETCH_ROWS
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { viewModel.loadMoreHistory() }
    }
    val scope = rememberCoroutineScope()
    val suppressSearchDismiss = remember { intArrayOf(0) }
    var homeEpoch by remember { mutableIntStateOf(0) }
    // Header search icon reveals the transactions search field (index after hero+actions).
    val txHeaderIndex = 2

    /** Hide the keyboard but keep the query so results stay scrollable. */
    fun dismissSearchKeyboard() {
        searchFocused = false
        searchFieldFocused = false
        focusManager.clearFocus(force = true)
        if (searchEditor.text.isEmpty() && typedQuery.isEmpty()) {
            searchOpen = false
        }
    }

    /** Clear the query and collapse search so Home shows full paged history. */
    fun closeSearch() {
        searchOpen = false
        searchFocused = false
        searchFieldFocused = false
        focusManager.clearFocus(force = true)
        if (searchEditor.text.isNotEmpty() || typedQuery.isNotEmpty()) {
            searchEditor.overwrite("")
            viewModel.clearSearch()
        }
    }

    /** Same landing as See all: the transaction list fills the screen, header at the top. */
    fun showAllTransactions() {
        scope.launch { listState.animateScrollToItem(txHeaderIndex) }
    }

    val density = LocalDensity.current
    // Debug/Maestro: scroll history into frame, then drop in the completed demo row.
    // Peek until insert succeeds — taking first lost the queue when this effect was
    // cancelled mid-scroll (lifecycle pause, search dismiss, recomposition).
    suspend fun revealDemoHomeRowIfQueued() {
        if (!BuildConfig.DEBUG) return
        val snap = PendingPaymentReceipt.peekDemoHomeReveal() ?: return
        suppressSearchDismiss[0]++
        try {
            listState.animateScrollToItem(txHeaderIndex)
            delay(180)
            listState.animateScrollBy(with(density) { 64.dp.toPx() })
            delay(140)
            app.repository.insertDemoPaymentResult(snap)
            PendingPaymentReceipt.takeDemoHomeReveal()
        } finally {
            suppressSearchDismiss[0]--
        }
    }
    LaunchedEffect(Unit) { revealDemoHomeRowIfQueued() }
    LaunchedEffect(homeResumeTick) {
        if (homeResumeTick == 0) return@LaunchedEffect
        revealDemoHomeRowIfQueued()
    }

    fun openSearch(index: Int) {
        val epoch = homeEpoch
        scope.launch {
            suppressSearchDismiss[0]++
            try {
                listState.animateScrollToItem(index)
                if (epoch != homeEpoch) return@launch
                searchOpen = true
                searchFocused = true
                withFrameNanos { }
                if (epoch != homeEpoch) return@launch
                listState.scrollToItem(index)
            } finally {
                suppressSearchDismiss[0]--
            }
        }
    }

    // Fuliza has one source, so there is nothing to pick between.
    val filterSources = if (state.account == WalletAccount.FULIZA) emptyList() else state.availableSources
    var showFilter by remember { mutableStateOf(false) }
    fun openFilter() {
        dismissSearchKeyboard()
        showFilter = true
    }

    fun resetHome() {
        homeEpoch++
        closeSearch()
        scope.launch { listState.scrollToItem(0) }
    }

    fun onSearchFieldFocus(focused: Boolean) {
        val wasFocused = searchFieldFocused
        searchFieldFocused = focused
        if (focused) {
            searchOpen = true
            searchFocused = true
        } else if (wasFocused) {
            // Keep the query — user clears via X, Done, or system back.
            dismissSearchKeyboard()
        }
    }
    // Index-only: scrollOffset thrashing was toggling blur every frame.
    val listCoversSwoosh by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val window = LocalWindowForm.current.width
    val pageMargin = if (window == WindowWidth.Compact) HomeMock.Margin else 28.dp
    // Index-only on Expanded too — scrollOffset invalidated every pixel and thrashed BackHandler.
    val homeMoved by remember(window, txHeaderIndex) {
        derivedStateOf {
            val listFull = if (window == WindowWidth.Expanded) {
                listState.firstVisibleItemIndex > 0
            } else {
                listState.firstVisibleItemIndex >= txHeaderIndex
            }
            listFull || searchOpen || searchFocused || typedQuery.isNotBlank()
        }
    }
    BackHandler(enabled = homeMoved && !showingReceipt, onBack = ::resetHome)

    LaunchedEffect(showingReceipt) {
        if (showingReceipt && (searchOpen || searchFocused)) closeSearch()
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (suppressSearchDismiss[0] > 0) return@LaunchedEffect
        // Scrolling results should not wipe the query — only tuck the keyboard away.
        if (listState.isScrollInProgress && searchFocused) {
            dismissSearchKeyboard()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CreamCanvas)
            .hideKeyboardOnOutsideTap(onOutsideTap = {
                if (searchFocused) dismissSearchKeyboard()
            })
    ) {
        // Left page swoosh — draws under the status bar; header content is inset separately.
        val swoosh = Accent
        Canvas(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(if (window == WindowWidth.Expanded) 0.38f else 0.62f)
                .height(260.dp)
                .graphicsLayer { alpha = if (listCoversSwoosh) 0.35f else 1f }
        ) {
            val w = size.width
            val h = size.height
            val leaf = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.55f, 0f)
                cubicTo(w * 0.42f, h * 0.18f, w * 0.38f, h * 0.45f, w * 0.22f, h * 0.68f)
                cubicTo(w * 0.12f, h * 0.82f, w * 0.05f, h * 0.72f, 0f, h * 0.55f)
                close()
            }
            drawPath(leaf, color = swoosh.copy(alpha = 0.28f))
            val soft = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.38f, 0f)
                cubicTo(w * 0.30f, h * 0.22f, w * 0.22f, h * 0.38f, 0f, h * 0.32f)
                close()
            }
            drawPath(soft, color = swoosh.copy(alpha = 0.16f))
        }

        if (window == WindowWidth.Expanded) {
            HomeExpandedPane(
                pageMargin = pageMargin,
                isScanning = state.isScanning,
                onRescan = onRescan,
                showingReceipt = showingReceipt,
                listState = listState,
                account = state.account,
                onScanPay = onScanPay.takeIf { state.showScanPay },
                onRequest = if (showMe) onOpenProfile else null,
                grouped = state.grouped,
                hasSmsPermission = state.hasSmsPermission,
                historyReady = state.historyReady,
                searchQuery = typedQuery,
                typeFilter = state.typeFilter,
                availableTypes = state.availableTypes,
                onTypeFilter = viewModel::setTypeFilter,
                sourceFilter = state.sourceFilter,
                availableSources = filterSources,
                onSourceFilter = viewModel::setSourceFilter,
                onOpenFilter = ::openFilter,
                searchEditor = searchEditor,
                onQueryChange = viewModel::setSearchQuery,
                searchOpen = searchOpen || typedQuery.isNotBlank(),
                searchFocused = searchFocused,
                onSearchFocus = ::onSearchFieldFocus,
                onClearSearch = ::closeSearch,
                onSearch = { openSearch(0) },
                onOpenSettings = onOpenSettings,
                onRequestSms = onRequestSms,
                onOpenTransaction = { id ->
                    hideKeyboard()
                    closeSearch()
                    receiptTxId = id
                },
                onKey = { ch -> viewModel.setSearchQuery(searchEditor.insert(ch)) },
                onBackspace = { viewModel.setSearchQuery(searchEditor.backspace()) },
                onKeyboardDone = { closeSearch() },
                middle = {
                    if (bankProfile) {
                        bankBoard(Modifier.padding(horizontal = pageMargin))
                    } else {
                        HomeBoard(
                            state = middle,
                            actions = middleActions,
                            balance = shownBalance,
                            account = state.account,
                            showFuliza = state.showFuliza,
                            fulizaDue = state.fulizaDue,
                            walletPick = walletPick,
                            onAccountSelected = viewModel::setWalletAccount,
                            modifier = Modifier.padding(horizontal = pageMargin)
                        )
                    }
                }
            )
        } else Column(modifier = Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = state.isScanning,
                onRefresh = onRescan,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .safeDrawingTopPadding()
            ) {
                // Ledger card: white (card) on the cream page, rounded top here and bottom in the tail.
                val homeSheet = CardWhite
                val homeLedgerShape = RoundedCornerShape(topStart = HomeMock.LedgerCorner, topEnd = HomeMock.LedgerCorner)
                val listBottom = if (searchFocused) {
                    Space.gap
                } else {
                    Space.section + safeDrawingBottomPadding()
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = listBottom)
                ) {
                item(key = "hero") {
                    HomeBrandHeader(
                        horizontalPadding = pageMargin,
                        onSearch = { openSearch(txHeaderIndex) },
                        onOpenSettings = onOpenSettings,
                        onScanPay = onScanPay.takeIf { state.showScanPay },
                        onRequest = if (showMe) onOpenProfile else null,
                        profile = profile.takeIf { onProfilePill != null },
                        onProfile = onProfilePill
                    )
                }
                item(key = "balance-actions") {
                    if (bankProfile) {
                        bankBoard(Modifier.padding(horizontal = pageMargin))
                    } else {
                        HomeBoard(
                            state = middle,
                            actions = middleActions,
                            balance = shownBalance,
                            account = state.account,
                            showFuliza = state.showFuliza,
                            fulizaDue = state.fulizaDue,
                            walletPick = walletPick,
                            onAccountSelected = viewModel::setWalletAccount,
                            modifier = Modifier.padding(horizontal = pageMargin)
                        )
                    }
                    Spacer(modifier = Modifier.height(Space.gap))
                }

                transactionFeed(
                    account = state.account,
                    sectionTitle = if (state.account == WalletAccount.FULIZA) "Fuliza" else "Recent Activity",
                    grouped = state.grouped,
                    hasSmsPermission = state.hasSmsPermission,
                    historyReady = state.historyReady,
                    searchQuery = typedQuery,
                    typeFilter = state.typeFilter,
                    availableTypes = state.availableTypes,
                    onTypeFilter = viewModel::setTypeFilter,
                    sourceFilter = state.sourceFilter,
                    searchEditor = searchEditor,
                    onQueryChange = viewModel::setSearchQuery,
                    searchOpen = searchOpen || typedQuery.isNotBlank(),
                    onSearchFocus = ::onSearchFieldFocus,
                    onClearSearch = ::closeSearch,
                    onRequestSms = onRequestSms,
                    onOpenTransaction = { id ->
                        hideKeyboard()
                        closeSearch()
                        receiptTxId = id
                    },
                    pageMargin = pageMargin,
                    sheetColor = homeSheet,
                    headerShape = homeLedgerShape,
                    onSeeAll = { showAllTransactions() },
                    availableSources = filterSources,
                    onSourceFilter = viewModel::setSourceFilter,
                    onOpenFilter = ::openFilter,
                    isScanning = state.isScanning,
                    onRescan = onRescan,
                    onOpenSettings = onOpenSettings
                )
                item(key = "tx-sheet-tail") {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = pageMargin)
                            .height(16.dp)
                            .background(
                                homeSheet,
                                RoundedCornerShape(bottomStart = HomeMock.LedgerCorner, bottomEnd = HomeMock.LedgerCorner)
                            )
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                }
                }
            }

            if (searchFocused && !showingReceipt) {
                InAppKeyboard(
                    startOnDigits = typedQuery.opensOnDigitKeys(),
                    onChar = { ch ->
                        viewModel.setSearchQuery(searchEditor.insert(ch))
                    },
                    onBackspace = {
                        viewModel.setSearchQuery(searchEditor.backspace())
                    },
                    onDone = { closeSearch() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CreamCanvas)
                        .navigationBarsPadding()
                        .padding(horizontal = Space.page, vertical = Space.gap)
                )
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
        val manage = managingBank
        if (manage != null && bankViewModel != null) {
            val lines by app.simLines.collectAsStateWithLifecycle()
            com.lipabill.app.ui.bank.ManageBankSheet(
                link = manage,
                lines = lines,
                onUnlink = {
                    managingBank = null
                    bankViewModel.unlink(manage.bankId)
                },
                onDismiss = { managingBank = null }
            )
        }
        if (showProfileSheet && bankViewModel != null) {
            val linked by bankViewModel.linked.collectAsStateWithLifecycle()
            com.lipabill.app.ui.bank.ProfileSheet(
                current = profile,
                mobileDetail = state.dialWallet?.let { "${it.label} and mobile wallets" } ?: "M-Pesa and mobile wallets",
                linked = linked,
                onPick = { picked ->
                    showProfileSheet = false
                    bankViewModel.setProfile(picked)
                },
                onLinkBank = {
                    showProfileSheet = false
                    onLinkBank()
                },
                onDismiss = { showProfileSheet = false }
            )
        }
        if (showFulizaPlan) {
            val owed = state.fulizaOutstanding
            BottomUpSheet(onDismiss = { showFulizaPlan = false }) { close ->
                if (owed != null) {
                    FulizaPlanSheet(
                        outstanding = owed,
                        due = state.fulizaDue,
                        onShowMessages = {
                            close {
                                showFulizaPlan = false
                                viewModel.setWalletAccount(WalletAccount.FULIZA)
                            }
                        }
                    )
                }
            }
        }
        if (showFilter) {
            TransactionFilterSheet(
                sources = filterSources,
                source = state.sourceFilter,
                onSource = viewModel::setSourceFilter,
                types = state.availableTypes,
                type = state.typeFilter,
                onType = viewModel::setTypeFilter,
                onDismiss = { showFilter = false }
            )
        }
        receiptTx?.let { tx ->
            TransactionReceiptPopup(
                tx = tx,
                spendCategory = viewModel.spendCategoryFor(tx),
                categoryConfirmed = viewModel.hasSpendOverride(tx),
                goalImpact = viewModel.goalImpactLine(tx),
                onMarkOwnNumber = { phone -> viewModel.markOwnNumber(phone) },
                onDismiss = { receiptTxId = null },
                onRepeat = { id ->
                    receiptTxId = null
                    onRepeatTransaction(id)
                },
                onCountLinked = { viewModel.countLinkedPayees(it) },
                onSavePayee = { name, category ->
                    viewModel.editPayee(tx, name, category)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeExpandedPane(
    pageMargin: Dp,
    isScanning: Boolean,
    onRescan: () -> Unit,
    showingReceipt: Boolean,
    listState: LazyListState,
    account: WalletAccount,
    onScanPay: (() -> Unit)?,
    onRequest: (() -> Unit)?,
    grouped: List<DayGroup>,
    hasSmsPermission: Boolean,
    historyReady: Boolean,
    searchQuery: String,
    typeFilter: TransactionType?,
    availableTypes: List<TransactionType>,
    onTypeFilter: (TransactionType?) -> Unit,
    sourceFilter: MoneySource?,
    availableSources: List<MoneySource>,
    onSourceFilter: (MoneySource?) -> Unit,
    onOpenFilter: () -> Unit,
    searchEditor: SheetTextEditor,
    onQueryChange: (String) -> Unit,
    searchOpen: Boolean,
    searchFocused: Boolean,
    onSearchFocus: (Boolean) -> Unit,
    onClearSearch: () -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestSms: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onKeyboardDone: () -> Unit,
    middle: @Composable () -> Unit
) {
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(400.dp)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .safeDrawingTopPadding()
                .navigationBarsPadding()
                .padding(bottom = Space.section)
        ) {
            HomeBrandHeader(
                onSearch = onSearch,
                onOpenSettings = onOpenSettings,
                onScanPay = onScanPay,
                onRequest = onRequest,
                horizontalPadding = pageMargin,
                bottomPadding = 16.dp
            )
            middle()
        }
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = onRescan,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .safeDrawingTopPadding()
            ) {
                val listBottom = if (searchFocused) {
                    Space.gap
                } else {
                    Space.section + safeDrawingBottomPadding()
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = listBottom)
                ) {
                    transactionFeed(
                        account = account,
                        sectionTitle = if (account == WalletAccount.FULIZA) "Fuliza" else "Recent Activity",
                        grouped = grouped,
                        hasSmsPermission = hasSmsPermission,
                        historyReady = historyReady,
                        searchQuery = searchQuery,
                        typeFilter = typeFilter,
                        availableTypes = availableTypes,
                        onTypeFilter = onTypeFilter,
                        sourceFilter = sourceFilter,
                        searchEditor = searchEditor,
                        onQueryChange = onQueryChange,
                        searchOpen = searchOpen,
                        onSearchFocus = onSearchFocus,
                        onClearSearch = onClearSearch,
                        onRequestSms = onRequestSms,
                        onOpenTransaction = onOpenTransaction,
                        pageMargin = pageMargin,
                        sheetColor = null,
                        availableSources = availableSources,
                        onSourceFilter = onSourceFilter,
                        onOpenFilter = onOpenFilter,
                        isScanning = isScanning,
                        onRescan = onRescan,
                        onOpenSettings = onOpenSettings
                    )
                }
            }
            if (searchFocused && !showingReceipt) {
                InAppKeyboard(
                    startOnDigits = searchQuery.opensOnDigitKeys(),
                    onChar = onKey,
                    onBackspace = onBackspace,
                    onDone = onKeyboardDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CreamCanvas)
                        .navigationBarsPadding()
                        .padding(horizontal = pageMargin, vertical = Space.gap)
                )
            }
        }
    }
}

/** Rows from the end of Home history at which the next page is requested. */
private const val HISTORY_PREFETCH_ROWS = 12

@Composable
private fun HomeBrandHeader(
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Null hides Scan (outside Kenya M-Pesa). */
    onScanPay: (() -> Unit)? = null,
    /** Your code: payments and socials someone can scan. Null hides it. */
    onRequest: (() -> Unit)? = null,
    /** Active profile for the switcher pill; null hides it. */
    profile: com.lipabill.app.bank.AppProfile? = null,
    onProfile: (() -> Unit)? = null,
    horizontalPadding: Dp = HomeMock.Margin,
    bottomPadding: Dp = HomeMock.HeaderBottom
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = HomeMock.HeaderTop,
                bottom = bottomPadding
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onRequest != null) {
            Row(
                modifier = Modifier
                    .height(HomeMock.HeaderIcon)
                    .clip(RoundedCornerShape(20.dp))
                    .background(SoftBlue)
                    .clickable(role = Role.Button, onClickLabel = AppCopy.phrase("Me"), onClick = onRequest)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Outlined.Person,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    AppCopy.phrase("Me"),
                    style = HomeType.rowTitle.script(AppCopy.phrase("Me")),
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
            }
        }
        if (profile != null && onProfile != null) {
            if (onRequest != null) Spacer(Modifier.width(HomeMock.HeaderIconGap))
            com.lipabill.app.ui.bank.ProfilePill(profile, HomeMock.HeaderIcon, onProfile)
        }
        Spacer(Modifier.weight(1f))
        if (onScanPay != null) {
            HeaderIconButton(
                icon = Icons.Outlined.QrCodeScanner,
                contentDescription = "Scan to pay",
                onClick = onScanPay
            )
            Spacer(modifier = Modifier.width(HomeMock.HeaderIconGap))
        }
        HeaderIconButton(
            icon = Icons.Outlined.Search,
            contentDescription = "Search transactions",
            onClick = onSearch
        )
        Spacer(modifier = Modifier.width(HomeMock.HeaderIconGap))
        HeaderIconButton(
            icon = Icons.Outlined.Settings,
            contentDescription = "Settings",
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(HomeMock.HeaderIcon)
            .clip(CircleShape)
            // Same soft pill as "Me", so the header reads as one row of buttons.
            .background(SoftBlue)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Ink,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Wallet the balance card is showing, and the one Send and Pay will dial. */
internal data class BalanceWalletPick(
    val cards: List<WalletCardUi> = emptyList(),
    val selected: MoneySource? = null,
    /** Source Send & Pay dial when a SIM is linked. */
    val dialWallet: MoneySource? = null,
    val onSelect: (MoneySource) -> Unit = {}
)
