package com.lipabill.app

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.compose.dialog
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.lipabill.app.ui.sheet.BackdropBlurController
import com.lipabill.app.ui.sheet.ProvideSystemBackdrop
import com.lipabill.app.ui.theme.LipaEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.OnAccent
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import android.view.WindowManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lipabill.app.auth.AuthUiState
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.sms.ReceiptOpenRequest
import com.lipabill.app.data.sms.hasMpesaSmsPermission
import com.lipabill.app.data.sms.receiptOpenRequestFrom
import com.lipabill.app.data.repository.SendContact
import com.lipabill.app.data.tickets.PkPassIntents
import com.lipabill.app.ui.analytics.MetricsScreen
import com.lipabill.app.ui.auth.AuthGateScreen
import com.lipabill.app.ui.main.MainShellScreen
import com.lipabill.app.ui.navigation.Route
import com.lipabill.app.update.AppUpdates
import com.lipabill.app.ui.permissions.AccessibilityPreferred
import com.lipabill.app.ui.permissions.FirstRunPage
import com.lipabill.app.ui.permissions.shouldOfferPostNotifications
import com.lipabill.app.ui.permissions.HibernationExemptionPrompt
import com.lipabill.app.ui.permissions.OemSurvivalPrompt
import com.lipabill.app.ui.permissions.OemSurvivalHelper
import com.lipabill.app.ui.permissions.AccessibilityHealthProbe
import com.lipabill.app.ui.permissions.A11yCoachKind
import com.lipabill.app.ui.permissions.FirstRunSetupScreen
import com.lipabill.app.ui.permissions.consentPageFor
import com.lipabill.app.ui.permissions.debugPaymentGatesOpen
import com.lipabill.app.ui.permissions.missingPaymentAccess
import com.lipabill.app.ui.permissions.onNotificationPermission
import com.lipabill.app.ui.permissions.onNotificationsDismissed
import com.lipabill.app.ui.permissions.toBlocker
import com.lipabill.app.ui.permissions.toConsentRoute
import com.lipabill.app.ui.permissions.RouteConsent
import com.lipabill.app.ui.permissions.SmsRestrictedSettings
import com.lipabill.app.ui.pay.PayMoneyBottomSheetFragment
import com.lipabill.app.ui.payment.MoneySheets
import com.lipabill.app.ui.payment.PaymentDialCoordinator
import com.lipabill.app.ui.receipt.ProcessingReceiptScreen
import com.lipabill.app.ui.demo.DemoPaymentWalkthrough
import com.lipabill.app.ui.repeat.ManualRepeatScreen
import com.lipabill.app.ui.repeat.RepeatConfirmScreen
import com.lipabill.app.ui.send.SendMoneyBottomSheetFragment
import com.lipabill.app.ui.settings.SettingsScreen
import com.lipabill.app.ui.settings.StatementImportScreen
import com.lipabill.app.ui.adapt.AdaptiveFrame
import com.lipabill.app.ui.adapt.ProvideWindowWidth
import com.lipabill.app.ui.privacy.RecordingCapture
import com.lipabill.app.ui.theme.LipaBillTheme
import com.lipabill.app.ui.tickets.TicketDetailScreen
import com.lipabill.app.ui.tickets.TicketsScreen
import com.lipabill.app.ui.util.formatKesMoney
import com.lipabill.app.ui.util.hideKeyboardOnOutsideTap
import com.lipabill.app.device.HandheldDeviceGate
import com.lipabill.app.metrics.AppMetrics
import com.lipabill.app.metrics.SetupBlocker
import com.lipabill.app.notify.NavOpenAuth
import com.lipabill.app.ui.device.UnsupportedDeviceScreen
import com.lipabill.app.pay.PayLink
import com.lipabill.app.ui.scan.ScanPayShortcut
import com.lipabill.app.pay.ScanPayGate
import com.lipabill.app.ui.scan.ScanToPayScreen
import com.lipabill.app.viewmodel.ScanPayViewModel
import com.lipabill.app.pay.PayLinkResolver
import com.lipabill.app.ui.paylink.PayProfileScreen
import com.lipabill.app.ussd.AccessibilityHelper
import com.lipabill.app.ussd.PendingPaymentReceipt
import com.lipabill.app.ussd.UssdAccessibilityService
import com.lipabill.app.viewmodel.PayMoneyViewModel
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.viewmodel.PayMethod
import com.lipabill.app.viewmodel.PaymentLineState
import com.lipabill.app.viewmodel.RepeatTransactionViewModel
import com.lipabill.app.viewmodel.SendMoneyViewModel
import com.lipabill.app.viewmodel.SettingsViewModel
import com.lipabill.app.viewmodel.TicketDetailViewModel
import com.lipabill.app.viewmodel.TicketsViewModel
import com.lipabill.app.viewmodel.TransactionListViewModel
import com.lipabill.app.viewmodel.viewModelFactory
import com.lipabill.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(),
    SendMoneyBottomSheetFragment.Host,
    PayMoneyBottomSheetFragment.Host {

    /** Sheets ask this to blur the home. One system blur for the whole window. */
    internal val backdropBlur = BackdropBlurController()

    var sendConfirmHandler: (() -> Unit)? = null
    var payConfirmHandler: (() -> Unit)? = null
    var requestConsent: ((FirstRunPage, (() -> Unit)?) -> Unit)? = null

    fun askConsent(page: FirstRunPage, onComplete: (() -> Unit)? = null) {
        requestConsent?.invoke(page, onComplete)
    }

    override fun onSendSheetConfirm() {
        sendConfirmHandler?.invoke()
    }

    override fun onPaySheetConfirm() {
        payConfirmHandler?.invoke()
    }

    var payScanHandler: (() -> Unit)? = null

    override fun onPayScanRequested() {
        payScanHandler?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super.onCreate so Android 14 and earlier match the edge-to-edge
        // layout Android 15 enforces for targetSdk 35+. Avoids deprecated
        // Window.setStatusBarColor / SHORT_EDGES that Play Console flags.
        val night = (application as LipaBillApp).darkMode.value
        LipaEdgeToEdge.enable(window, lightIcons = !night)
        super.onCreate(savedInstanceState)
        applyCaptureProtection()
        hideOtherAppOverlays()
        // Cold-start App Links must replay like onNewIntent — don't keep a prior
        // "already shown" token that would swallow the URI after unlock.
        if (PayLink.isPayLink(intent?.dataString)) {
            deliveredPayToken = null
        }
        acceptReceiptIntent(intent)
        acceptPayIntent(intent)
        captureIncomingDocument(intent)
        restorePinCancelDraft(savedInstanceState)
        val app = application as LipaBillApp
        setContent {
            val fontSize by app.fontSizeSp.collectAsStateWithLifecycle()
            val darkMode by app.darkMode.collectAsStateWithLifecycle()
            // Read during composition so flipping the Settings toggle recomposes and reapplies the flag.
            val recording = app.recordingPrivacy.collectAsStateWithLifecycle().value
            SideEffect { applyCaptureProtection(recording) }
            LipaBillTheme(fontSizeSp = fontSize, darkTheme = darkMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .hideKeyboardOnOutsideTap()
                ) {
                    ProvideSystemBackdrop(controller = backdropBlur, dark = darkMode) {
                        ProvideWindowWidth {
                            LipaBillRoot(activity = this@MainActivity, app = app)
                        }
                    }
                }
            }
        }
    }

    /**
     * FLAG_SECURE is on by default. Debug / internal builds clear it only when
     * the Settings “Screen recording” developer toggle is on (blur + capturable).
     */
    fun applyCaptureProtection(
        recording: Boolean = (application as LipaBillApp).recordingPrivacy.value
    ) {
        if (RecordingCapture.available && recording) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * Android 12+: other apps' overlays are hidden while LipaBill is on screen, so
     * nothing can draw over amounts, recipients, or confirm buttons. System and
     * accessibility overlays (the USSD mask) are unaffected.
     */
    private fun hideOtherAppOverlays() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setHideOverlayWindows(true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A new tap must open again, even if this payment was already shown.
        deliveredReceiptKey = null
        deliveredPayToken = null
        acceptReceiptIntent(intent)
        acceptPayIntent(intent)
        captureIncomingDocument(intent)
    }

    override fun onResume() {
        super.onResume()
        // A blur whose sheet is no longer on screen must not survive coming back to the app.
        backdropBlur.prune()
        // The task can come forward with the notification intent already on the activity.
        acceptReceiptIntent(intent)
        acceptPayIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val draft = PendingPaymentReceipt.peekRestoreDraft() ?: return
        outState.putString(STATE_RESTORE_FLOW, draft.flow.name)
        outState.putDouble(STATE_RESTORE_AMOUNT, draft.amount)
        outState.putString(STATE_RESTORE_TYPE, draft.type.name)
        outState.putLong(STATE_RESTORE_TX_ID, draft.transactionId)
        outState.putString(STATE_RESTORE_NAME, draft.counterpartyName)
        outState.putString(STATE_RESTORE_PHONE, draft.counterpartyPhone)
        outState.putString(STATE_RESTORE_ACCOUNT, draft.accountHint)
    }

    private fun restorePinCancelDraft(savedInstanceState: Bundle?) {
        if (savedInstanceState == null || PendingPaymentReceipt.hasRestoreDraft()) return
        val flowName = savedInstanceState.getString(STATE_RESTORE_FLOW) ?: return
        val typeName = savedInstanceState.getString(STATE_RESTORE_TYPE) ?: return
        val flow = runCatching { PendingPaymentReceipt.Flow.valueOf(flowName) }.getOrNull() ?: return
        val type = runCatching { TransactionType.valueOf(typeName) }.getOrNull() ?: return
        PendingPaymentReceipt.restoreDraft(
            PendingPaymentReceipt.RestoreDraft(
                flow = flow,
                amount = savedInstanceState.getDouble(STATE_RESTORE_AMOUNT),
                type = type,
                transactionId = savedInstanceState.getLong(STATE_RESTORE_TX_ID),
                counterpartyName = savedInstanceState.getString(STATE_RESTORE_NAME),
                counterpartyPhone = savedInstanceState.getString(STATE_RESTORE_PHONE),
                accountHint = savedInstanceState.getString(STATE_RESTORE_ACCOUNT)
            )
        )
        intent?.putExtra(EXTRA_RETURN_TO_AMOUNT_AFTER_PIN_CANCEL, true)
    }

    fun clearPaymentHandlers() {
        sendConfirmHandler = null
        payConfirmHandler = null
        payScanHandler = null
        requestConsent = null
    }

    fun dismissMoneyUiForLock() {
        MoneySheets.dismiss(supportFragmentManager)
        clearPaymentHandlers()
    }

    /**
     * Receipt a notification asked to open. StateFlow so AuthenticatedApp can
     * collect without recomposing the whole NavHost on every pending change.
     */
    private val _pendingReceipt = MutableStateFlow<ReceiptOpenRequest?>(null)
    val pendingReceipt: StateFlow<ReceiptOpenRequest?> = _pendingReceipt.asStateFlow()

    /** Stops a resume from opening the same receipt again after it has been shown. */
    private var deliveredReceiptKey: String? = null

    /** Pay link that should open Send. Held across the lock screen. */
    private val _pendingPay = MutableStateFlow<PayLink.Target?>(null)
    val pendingPay: StateFlow<PayLink.Target?> = _pendingPay.asStateFlow()

    private var deliveredPayToken: String? = null

    /**
     * Marks the pay link as handed to UI. Keeps [intent] data until [stripPayIntentData]
     * so a cancelled composition can still recover via [onResume] before strip.
     */
    fun clearPendingPay() {
        _pendingPay.value?.let { deliveredPayToken = it.token }
        _pendingPay.value = null
    }

    fun stripPayIntentData() {
        val current = intent ?: return
        if (PayLink.isPayLink(current.dataString)) {
            current.data = null
        }
    }

    /** Sealed (v4) token being opened via lipabill.app, so resumes don't double-fetch. */
    private var resolvingPayToken: String? = null

    private fun acceptPayIntent(intent: Intent?) {
        val data = intent?.dataString
        PayLink.parse(data)?.let { target ->
            if (target.token == deliveredPayToken) return
            _pendingPay.value = target
            return
        }
        // v4 links are encrypted to the server key — only lipabill.app can open them.
        if (!PayLink.isSealed(data)) return
        val token = PayLink.tokenOf(data) ?: return
        if (token == deliveredPayToken || token == resolvingPayToken) return
        resolvingPayToken = token
        lifecycleScope.launch {
            val result = PayLinkResolver.resolve(token)
            resolvingPayToken = null
            when (result) {
                is PayLinkResolver.Result.Resolved ->
                    if (token != deliveredPayToken) _pendingPay.value = result.target
                PayLinkResolver.Result.Invalid -> {
                    deliveredPayToken = token
                    stripPayIntentData()
                    Toast.makeText(
                        this@MainActivity,
                        R.string.pay_link_sealed_invalid,
                        Toast.LENGTH_LONG
                    ).show()
                }
                // Keep the intent: the next resume (back online) tries again.
                PayLinkResolver.Result.Unreachable -> Toast.makeText(
                    this@MainActivity,
                    R.string.pay_link_sealed_offline,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun clearPendingReceipt() {
        _pendingReceipt.value?.let { deliveredReceiptKey = it.deliveryKey() }
        _pendingReceipt.value = null
        val current = intent ?: return
        current.removeExtra(EXTRA_OPEN_RECEIPT_ID)
        current.removeExtra(EXTRA_OPEN_RECEIPT_CODE)
        if (current.dataString?.startsWith("lipabill://receipt/") == true) {
            current.data = null
        }
        if (current.action == ACTION_OPEN_RECEIPT) {
            current.action = null
        }
    }

    /** Opens a ledger receipt on Home (Insights challenge break, notifications). */
    fun openLedgerReceipt(transactionId: Long) {
        if (transactionId <= 0L) return
        deliveredReceiptKey = null
        _pendingReceipt.value = ReceiptOpenRequest(id = transactionId, code = null)
    }

    private fun acceptReceiptIntent(intent: Intent?) {
        if (intent == null) return
        if (!NavOpenAuth.matches(this, intent)) return
        val request = receiptOpenRequestFrom(
            extraId = intent.getLongExtra(EXTRA_OPEN_RECEIPT_ID, 0L),
            extraCode = intent.getStringExtra(EXTRA_OPEN_RECEIPT_CODE),
            dataString = intent.dataString
        ) ?: return
        if (request.deliveryKey() == deliveredReceiptKey) return
        _pendingReceipt.value = request
    }

    /** Local copy of a pass opened from another app. Survives the lock screen. */
    private val _incomingDocumentUri = MutableStateFlow<Uri?>(null)
    val incomingDocumentUri: StateFlow<Uri?> = _incomingDocumentUri.asStateFlow()

    /**
     * Shared `.pkpass` URIs held until biometric unlock so import does not
     * write to the encrypted DB while the session is locked.
     */
    private val _pendingPassImports = MutableStateFlow<List<Uri>>(emptyList())
    val pendingPassImports: StateFlow<List<Uri>> = _pendingPassImports.asStateFlow()

    fun clearIncomingDocument() {
        _incomingDocumentUri.value = null
    }

    fun consumePendingPassImports(): List<Uri> {
        val out = _pendingPassImports.value
        _pendingPassImports.value = emptyList()
        return out
    }

    /** A QR image shared to "Scan to Pay", copied to cache; read once Scan to Pay opens. */
    private val _incomingScanImage = MutableStateFlow<Uri?>(null)
    val incomingScanImage: StateFlow<Uri?> = _incomingScanImage.asStateFlow()

    fun consumeIncomingScanImage(): Uri? = _incomingScanImage.value.also { _incomingScanImage.value = null }

    private fun captureIncomingDocument(intent: Intent?) {
        // Shared to "Scan to Pay": a pay code, not a ticket.
        if (com.lipabill.app.ui.scan.ScanPayShortcut.isScanShare(intent)) {
            PkPassIntents.capture(this, intent)?.let { _incomingScanImage.value = it }
            return
        }
        val passes = PkPassIntents.preparePkPasses(this, intent)
        if (passes.isNotEmpty()) {
            _pendingPassImports.value = passes
            return
        }
        PkPassIntents.capture(this, intent)?.let { _incomingDocumentUri.value = it }
    }

    companion object {
        const val ACTION_OPEN_RECEIPT = "com.lipabill.app.action.OPEN_RECEIPT"
        const val EXTRA_RETURN_TO_AMOUNT_AFTER_PIN_CANCEL =
            "com.lipabill.app.RETURN_TO_AMOUNT_AFTER_PIN_CANCEL"
        const val EXTRA_OPEN_RECEIPT_ID = "com.lipabill.app.OPEN_RECEIPT_ID"
        const val EXTRA_OPEN_RECEIPT_CODE = "com.lipabill.app.OPEN_RECEIPT_CODE"
        const val EXTRA_OPEN_CHECK_IN = "com.lipabill.app.OPEN_CHECK_IN"
        /** Launcher shortcut: open Scan to Pay. */
        const val EXTRA_OPEN_SCAN_PAY = "com.lipabill.app.OPEN_SCAN_PAY"
        /** Money moments open Insights, where the plan and budgets live. */
        const val EXTRA_OPEN_INSIGHTS = "com.lipabill.app.OPEN_INSIGHTS"
        const val EXTRA_OPEN_TICKET_ID = "com.lipabill.app.OPEN_TICKET_ID"
        private const val STATE_RESTORE_FLOW = "restore_flow"
        private const val STATE_RESTORE_AMOUNT = "restore_amount"
        private const val STATE_RESTORE_TYPE = "restore_type"
        private const val STATE_RESTORE_TX_ID = "restore_tx_id"
        private const val STATE_RESTORE_NAME = "restore_name"
        private const val STATE_RESTORE_PHONE = "restore_phone"
        private const val STATE_RESTORE_ACCOUNT = "restore_account"
    }
}

@Composable
private fun LipaBillRoot(
    activity: AppCompatActivity,
    app: LipaBillApp
) {
    val authState by app.authManager.state.collectAsStateWithLifecycle()
    var authError by remember { mutableStateOf<String?>(null) }
    var phoneOrTablet by remember {
        mutableStateOf(HandheldDeviceGate.isPhoneOrTablet(activity))
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                phoneOrTablet = HandheldDeviceGate.isPhoneOrTablet(activity)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!phoneOrTablet) {
        LaunchedEffect(Unit) { AppMetrics.screen("unsupported_device") }
        AdaptiveFrame(expandedMax = 520.dp) { UnsupportedDeviceScreen() }
        return
    }

    when (authState) {
        AuthUiState.Unlocked -> {
            Box(modifier = Modifier.fillMaxSize()) {
                AuthenticatedApp(activity = activity, app = app)
                // Debug-only: preview the AuthGate without waiting for lock timeout.
                if (BuildConfig.DEBUG) {
                    SmallFloatingActionButton(
                        onClick = { app.authManager.lockNow() },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 16.dp, bottom = 24.dp),
                        containerColor = Accent,
                        contentColor = OnAccent
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Lock LipaBill"
                        )
                    }
                }
            }
        }
        else -> {
            val host = activity as MainActivity
            LaunchedEffect(authState) {
                AppMetrics.screen("auth_gate")
                host.dismissMoneyUiForLock()
            }
            AdaptiveFrame(expandedMax = 520.dp) {
                AuthGateScreen(
                    state = authState,
                    errorMessage = authError,
                    autoPrompt = app.authManager.shouldAutoPromptUnlock(),
                    onUnlockClick = {
                        authError = null
                        app.authManager.authenticate(activity) { authError = it }
                    },
                    onOpenLockSettings = {
                        activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                    },
                    onAutoPrompt = {
                        authError = null
                        app.authManager.authenticate(activity) { authError = it }
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    activity: AppCompatActivity,
    app: LipaBillApp
) {
    val context = LocalContext.current
    val payBlockedOtherAccessibility = stringResource(R.string.pay_blocked_other_accessibility)
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val host = activity as MainActivity
    LaunchedEffect(Unit) {
        AppUpdates.check(activity, manual = false)
    }
    LaunchedEffect(Unit) {
        host.pendingPassImports.collect { pending ->
            if (pending.isEmpty()) return@collect
            val uris = host.consumePendingPassImports()
            if (uris.isNotEmpty()) app.importOpenedPasses(uris)
        }
    }
    val pendingPkPassUri by host.incomingDocumentUri.collectAsStateWithLifecycle()
    val openedPass by app.openedPass.collectAsStateWithLifecycle()
    var firstRunSetupDone by remember {
        mutableStateOf(app.securePreferences.firstRunSetupDone)
    }
    val trustedOpen = NavOpenAuth.matches(activity, activity.intent)
    var returnToAmountAfterPinCancel by remember {
        mutableStateOf(
            activity.intent?.getBooleanExtra(
                MainActivity.EXTRA_RETURN_TO_AMOUNT_AFTER_PIN_CANCEL,
                false
            ) == true
        )
    }
    var openCheckIn by remember {
        mutableStateOf(
            trustedOpen &&
                activity.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_CHECK_IN, false) == true
        )
    }
    var openInsights by remember {
        mutableStateOf(
            trustedOpen &&
                activity.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_INSIGHTS, false) == true
        )
    }
    var openScanPay by remember {
        mutableStateOf(
            trustedOpen &&
                activity.intent?.getBooleanExtra(MainActivity.EXTRA_OPEN_SCAN_PAY, false) == true
        )
    }
    /** Scan opened from the Till / Paybill field: put the code back into that form. */
    var scanFillsPay by rememberSaveable { mutableStateOf(false) }
    var openTicketId by remember {
        mutableLongStateOf(
            if (trustedOpen) {
                activity.intent?.getLongExtra(MainActivity.EXTRA_OPEN_TICKET_ID, 0L) ?: 0L
            } else {
                0L
            }
        )
    }
    var instantHomeReturn by remember { mutableStateOf(false) }
    LaunchedEffect(instantHomeReturn) {
        if (instantHomeReturn) instantHomeReturn = false
    }

    DisposableEffect(activity) {
        val listener = androidx.core.util.Consumer<Intent> { intent ->
            if (intent.getBooleanExtra(
                    MainActivity.EXTRA_RETURN_TO_AMOUNT_AFTER_PIN_CANCEL,
                    false
                )
            ) {
                returnToAmountAfterPinCancel = true
            }
            if (!NavOpenAuth.matches(activity, intent)) return@Consumer
            if (intent.getBooleanExtra(MainActivity.EXTRA_OPEN_CHECK_IN, false)) {
                openCheckIn = true
            }
            if (intent.getBooleanExtra(MainActivity.EXTRA_OPEN_INSIGHTS, false)) {
                openInsights = true
            }
            if (intent.getBooleanExtra(MainActivity.EXTRA_OPEN_SCAN_PAY, false)) {
                openScanPay = true
            }
            val ticketId = intent.getLongExtra(MainActivity.EXTRA_OPEN_TICKET_ID, 0L)
            if (ticketId != 0L) openTicketId = ticketId
        }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }

    val openPasses = pendingPkPassUri != null || openedPass !is OpenedPass.Idle
    LaunchedEffect(openPasses, firstRunSetupDone) {
        if (openPasses && firstRunSetupDone) {
            navController.navigate(Route.Tickets.path) {
                launchSingleTop = true
            }
        }
    }

    fun hasSmsPermission(): Boolean = context.hasMpesaSmsPermission()

    fun hasCallPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasPhoneNumbersPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) ==
                PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun hasNotificationsPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    var smsGranted by remember { mutableStateOf(hasSmsPermission()) }
    var a11yEnabled by remember {
        mutableStateOf(AccessibilityHelper.isLipaBillServiceEnabled(context))
    }
    var extraAccessTick by remember { mutableIntStateOf(0) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onNotificationPermission(granted)
        extraAccessTick++
    }
    val hibernationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var pendingDialTxId by remember { mutableStateOf<Long?>(null) }
    var phoneStateRefreshKey by remember { mutableIntStateOf(0) }
    var showAccessibilityReenable by remember { mutableStateOf(false) }
    var showOemSurvival by remember { mutableStateOf(false) }
    var dismissedA11yReenableThisSession by remember { mutableStateOf(false) }
    // Android 15–24 only: sideloaded SMS needs "Allow restricted settings".
    // Android 25+ uses the normal permission / App info route.
    val supportsRestrictedSmsUnlock = SmsRestrictedSettings.appliesToThisDevice()
    val showRestrictedSettingsHelp =
        supportsRestrictedSmsUnlock && permanentlyDenied && !smsGranted

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it }
        smsGranted = granted
        AppMetrics.smsPermission(granted)
        if (!granted) {
            permanentlyDenied =
                supportsRestrictedSmsUnlock ||
                    !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS)
        } else {
            permanentlyDenied = false
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
            val receive = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS)
            val ok = read == PackageManager.PERMISSION_GRANTED &&
                receive == PackageManager.PERMISSION_GRANTED
            smsGranted = ok
            if (ok) permanentlyDenied = false
            a11yEnabled = AccessibilityHelper.isLipaBillServiceEnabled(context)
            extraAccessTick++
            // Some updates leave Accessibility off. Coach only on release/Play builds —
            // debug installs restore via adb (scripts/install-play-debug.sh) so UI work
            // isn't interrupted every push.
            AccessibilityPreferred.syncFromSystem(context, app.securePreferences)
            // OEM health: distinguish grant cleared vs unbound (Samsung sleep).
            scope.launch {
                val health = AccessibilityHealthProbe.checkAndLog(
                    context,
                    app.securePreferences,
                    trigger = "resume",
                    awaitBind = false
                )
                if (BuildConfig.DEBUG || dismissedA11yReenableThisSession) return@launch
                when (health.coachKind) {
                    A11yCoachKind.GrantCleared -> showAccessibilityReenable = true
                    A11yCoachKind.Unbound -> showOemSurvival = true
                    A11yCoachKind.None -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingConsentComplete by remember { mutableStateOf<(() -> Unit)?>(null) }
    var accessibilityNote by remember { mutableStateOf<String?>(null) }

    fun dismissMoneySheets(keepSession: Boolean = false) {
        MoneySheets.dismiss(activity.supportFragmentManager, keepSession)
    }

    fun openConsent(
        page: FirstRunPage,
        note: String? = null,
        onComplete: (() -> Unit)? = null
    ) {
        if (!firstRunSetupDone) return
        val fm = activity.supportFragmentManager
        val reopenSend = MoneySheets.isSendShowing(fm)
        val reopenPay = MoneySheets.isPayShowing(fm)
        dismissMoneySheets(keepSession = true)
        pendingConsentComplete = {
            onComplete?.invoke()
            if (reopenSend) {
                MoneySheets.showSend(fm)
                AppMetrics.screen("send_sheet")
            }
            if (reopenPay) {
                MoneySheets.showPay(fm)
                AppMetrics.screen("pay_sheet")
            }
        }
        accessibilityNote = note
        // Already on this consent page (e.g. user just returned from Settings) —
        // don't push another copy of the Agree screen.
        val entry = navController.currentBackStackEntry
        if (entry?.destination?.route == Route.Consent.pattern &&
            RouteConsent.pageOf(entry.arguments?.getString("page")) == page
        ) {
            return
        }
        navController.navigate(Route.Consent.of(page.toConsentRoute())) {
            launchSingleTop = true
        }
    }

    host.requestConsent = { page, onComplete -> openConsent(page, onComplete = onComplete) }
    DisposableEffect(Unit) {
        onDispose { host.clearPaymentHandlers() }
    }

    LaunchedEffect(showAccessibilityReenable) {
        if (!showAccessibilityReenable) return@LaunchedEffect
        showAccessibilityReenable = false
        dismissedA11yReenableThisSession = true
        openConsent(
            FirstRunPage.Accessibility,
            note = AccessibilityHealthProbe.resumeNoteFor(A11yCoachKind.GrantCleared)
        )
    }

    LaunchedEffect(showOemSurvival) {
        if (!showOemSurvival) return@LaunchedEffect
        showOemSurvival = false
        dismissedA11yReenableThisSession = true
        OemSurvivalHelper.markPromptShown(app.securePreferences)
        openConsent(
            FirstRunPage.OemSurvival,
            note = AccessibilityHealthProbe.resumeNoteFor(A11yCoachKind.Unbound)
        )
    }

    fun openPaymentOrExplain(open: () -> Unit) {
        val missing = context.missingPaymentAccess()
        if (missing.isEmpty()) {
            open()
        } else {
            missing.first().toBlocker()?.let(AppMetrics::setupBlocked)
            openConsent(consentPageFor(missing)) {
                if (context.missingPaymentAccess().isEmpty()) open()
            }
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val askedCall = result.containsKey(Manifest.permission.CALL_PHONE)
        val askedState = result.containsKey(Manifest.permission.READ_PHONE_STATE)
        val callOk = result[Manifest.permission.CALL_PHONE] == true
        val stateOk = result[Manifest.permission.READ_PHONE_STATE] == true ||
            hasPhoneStatePermission()
        if (askedCall || askedState) {
            val granted = (!askedCall || callOk) && (!askedState || result[Manifest.permission.READ_PHONE_STATE] == true)
            AppMetrics.phonePermission(granted)
        }
        // SIM access may have just been granted: wallets with a line become usable now.
        (context.applicationContext as? LipaBillApp)?.refreshSimLines()
        phoneStateRefreshKey++
        val txId = pendingDialTxId
        pendingDialTxId = null
        when {
            callOk && stateOk && txId != null ->
                Toast.makeText(context, "Permissions granted — tap Confirm again", Toast.LENGTH_LONG)
                    .show()
            !callOk ->
                Toast.makeText(context, "Phone permission is required for Send and Pay", Toast.LENGTH_LONG)
                    .show()
            else ->
                Toast.makeText(context, "SIM access updated — pick your line, then Confirm", Toast.LENGTH_LONG)
                    .show()
        }
    }

    /** Opens system Accessibility settings. Call only after prominent disclosure. */
    fun openPaymentAccessibilitySettings() {
        app.securePreferences.accessibilityOnboardingSeen = true
        AccessibilityPreferred.markUserTurningOn(app.securePreferences)
        AccessibilityHelper.openAppAccessibilityDetails(context)
    }

    /** Opens Accessibility toggle or OEM survival based on live health. */
    fun openA11yCoachForPayment() {
        scope.launch {
            val health = AccessibilityHealthProbe.checkAndLog(
                context,
                app.securePreferences,
                trigger = "payment",
                awaitBind = true
            )
            if (health.bound) return@launch
            val kind = if (health.secureOn) A11yCoachKind.Unbound else A11yCoachKind.GrantCleared
            AppMetrics.setupBlocked(SetupBlocker.NoAccessibility)
            openConsent(
                AccessibilityHealthProbe.consentPageFor(kind),
                note = AccessibilityHealthProbe.resumeNoteFor(kind)
            )
        }
    }

    fun requestPhoneStateWithGuide() {
        if (hasPhoneStatePermission()) {
            phoneStateRefreshKey++
            return
        }
        openConsent(FirstRunPage.Phone)
    }

    val listVm: TransactionListViewModel = viewModel(viewModelStoreOwner = activity)
    val sendVm: SendMoneyViewModel = viewModel(viewModelStoreOwner = activity)
    val payVm: PayMoneyViewModel = viewModel(viewModelStoreOwner = activity)
    val settingsVm: SettingsViewModel = viewModel(viewModelStoreOwner = activity)

    LaunchedEffect(smsGranted) {
        listVm.setSmsPermission(smsGranted)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AppMetrics.cameraPermission(granted)
        extraAccessTick++
    }

    fun openHibernationSettings() {
        val intent = runCatching {
            IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName)
        }.getOrNull() ?: return
        hibernationSettingsLauncher.launch(intent)
    }

    fun showSendSheet(preselect: SendContact? = null, preserveState: Boolean = false) {
        openPaymentOrExplain {
            if (!preserveState) {
                sendVm.clearSelection()
                sendVm.setAmountInput("")
                if (preselect != null) {
                    sendVm.select(preselect)
                }
            }
            MoneySheets.showSend(activity.supportFragmentManager)
            AppMetrics.screen("send_sheet")
        }
    }

    fun showPaySheet(preserveState: Boolean = false) {
        openPaymentOrExplain {
            if (!preserveState) {
                payVm.clearMethod()
                payVm.selectMethod(PayMethod.PAYBILL)
            }
            MoneySheets.showPay(activity.supportFragmentManager)
            AppMetrics.screen("pay_sheet")
        }
    }

    fun toastUnfundedPayment() {
        Toast.makeText(
            context,
            listVm.uiState.value.unfundedPaymentMessage(),
            Toast.LENGTH_LONG
        ).show()
    }

    /** Send/Pay from Home. Missing access opens the wizard; a missing balance only explains. */
    fun attemptPayment(open: () -> Unit) {
        val state = listVm.uiState.value
        val funded = state.canFundPayment()
        val missing = context.missingPaymentAccess()
        if (missing.isNotEmpty()) {
            missing.first().toBlocker()?.let(AppMetrics::setupBlocked)
            openConsent(consentPageFor(missing)) {
                val now = listVm.uiState.value
                if (context.missingPaymentAccess().isNotEmpty()) return@openConsent
                if (now.canFundPayment()) open() else toastUnfundedPayment()
            }
            return
        }
        if (!funded) {
            toastUnfundedPayment()
            return
        }
        open()
    }

    fun openIncomingPay(target: PayLink.Target) {
        attemptPayment {
            val amount = target.amountShillings?.toString().orEmpty()
            val fm = activity.supportFragmentManager
            when (target.kind) {
                PayLink.Kind.PHONE -> {
                    MoneySheets.dismiss(fm)
                    sendVm.restoreAmountEntry(
                        phone = target.identifier,
                        name = null,
                        amountInput = amount
                    )
                    MoneySheets.showSend(fm)
                    AppMetrics.screen("send_sheet")
                }
                PayLink.Kind.TILL -> {
                    MoneySheets.dismiss(fm)
                    payVm.restoreAmountEntry(
                        method = PayMethod.TILL,
                        amountInput = amount,
                        tillNumber = target.identifier
                    )
                    showPaySheet(preserveState = true)
                }
                PayLink.Kind.PAYBILL -> {
                    MoneySheets.dismiss(fm)
                    payVm.restoreAmountEntry(
                        method = PayMethod.PAYBILL,
                        amountInput = amount,
                        businessNumber = target.identifier,
                        accountNumber = target.account.orEmpty()
                    )
                    showPaySheet(preserveState = true)
                }
            }
        }
    }

    val startDestination = if (
        !firstRunSetupDone &&
        !app.securePreferences.debugSkipSetupWizard
    ) {
        Route.FirstRunSetup.path
    } else {
        Route.List.path
    }

    fun navigateHome() {
        navController.navigate(Route.List.path) {
            popUpTo(Route.List.path) { inclusive = false }
            launchSingleTop = true
        }
    }

    fun navigateBackOrHome() {
        if (!navController.popBackStack()) navigateHome()
    }

    /**
     * Debug walkthrough: land the ledger row before Home resumes so a cancelled
     * scroll animation cannot drop the queued reveal. Home still scrolls to it.
     */
    fun navigateHomeAfterDemoReceipt() {
        scope.launch {
            if (BuildConfig.DEBUG) {
                PendingPaymentReceipt.peekDemoHomeReveal()?.let { snap ->
                    runCatching { app.repository.insertDemoPaymentResult(snap) }
                }
            }
            navigateHome()
            // After the result sheet is gone: opening this page sooner would close the sheet.
            if (context.shouldOfferPostNotifications()) {
                openConsent(FirstRunPage.Notifications)
            }
        }
    }

    LaunchedEffect(openCheckIn, firstRunSetupDone) {
        if (!openCheckIn || !firstRunSetupDone) return@LaunchedEffect
        navController.navigate(Route.Habits.path) { launchSingleTop = true }
    }

    // Shortcut: only where Scan to Pay is offered; elsewhere Home opens as usual.
    // Read the gate from settings, not Home state: Home's wallet details load a beat later.
    val scanRegion by app.appRegion.collectAsStateWithLifecycle()
    val scanSources by app.enabledSources.collectAsStateWithLifecycle()
    val scanPayAvailable = ScanPayGate.isAvailable(scanRegion, scanSources)
    LaunchedEffect(openScanPay, firstRunSetupDone) {
        if (!openScanPay || !firstRunSetupDone) return@LaunchedEffect
        if (ScanPayGate.isAvailable(app.appRegion.value, app.enabledSources.value)) {
            scanFillsPay = false
            navController.navigate(Route.ScanPay.path) { launchSingleTop = true }
        }
        // Reset the key only after navigating: changing it cancels this effect.
        activity.intent?.removeExtra(MainActivity.EXTRA_OPEN_SCAN_PAY)
        openScanPay = false
    }
    // QR image shared to "Scan to Pay": open the scanner, which reads it.
    val sharedScanImage by host.incomingScanImage.collectAsStateWithLifecycle()
    var scanImageToRead by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(sharedScanImage, firstRunSetupDone) {
        if (sharedScanImage == null || !firstRunSetupDone) return@LaunchedEffect
        val uri = host.consumeIncomingScanImage() ?: return@LaunchedEffect
        if (ScanPayGate.isAvailable(app.appRegion.value, app.enabledSources.value)) {
            scanImageToRead = uri
            scanFillsPay = false
            navController.navigate(Route.ScanPay.path) { launchSingleTop = true }
        }
    }
    LaunchedEffect(scanPayAvailable) {
        ScanPayShortcut.sync(context, scanPayAvailable)
    }

    LaunchedEffect(openInsights, firstRunSetupDone) {
        if (!openInsights || !firstRunSetupDone) return@LaunchedEffect
        navController.navigate(Route.Metrics.path) { launchSingleTop = true }
        openInsights = false
        activity.intent?.removeExtra(MainActivity.EXTRA_OPEN_INSIGHTS)
    }

    LaunchedEffect(openTicketId, firstRunSetupDone) {
        val id = openTicketId
        if (id == 0L || !firstRunSetupDone) return@LaunchedEffect
        navController.navigate(Route.TicketDetail(id).path) { launchSingleTop = true }
        openTicketId = 0L
        activity.intent?.removeExtra(MainActivity.EXTRA_OPEN_TICKET_ID)
    }

    fun navigateRepeat(txId: Long, amount: String = "") {
        if (!app.repeatCoordinator.isFeatureEnabled()) {
            navController.navigate(Route.RepeatManual(txId, amount).path)
            return
        }
        openPaymentOrExplain {
            navController.navigate(Route.RepeatConfirm(txId, amount).path)
        }
    }

    fun restoreAmountAfterPinCancel() {
        val draft = PendingPaymentReceipt.takeRestoreDraft() ?: return
        PendingPaymentReceipt.clear()
        activity.intent?.removeExtra(MainActivity.EXTRA_RETURN_TO_AMOUNT_AFTER_PIN_CANCEL)
        val siblingRetry = com.lipabill.app.ussd.SiblingLineRetry.consumePendingRetry()
        instantHomeReturn = true
        navigateHome()
        when (draft.flow) {
            PendingPaymentReceipt.Flow.SEND -> {
                val phone = draft.counterpartyPhone ?: return
                sendVm.restoreAmountEntry(
                    phone = phone,
                    name = draft.counterpartyName,
                    amountInput = draft.amountInput()
                )
                siblingRetry?.let { sendVm.applySiblingRetry(it) }
                showSendSheet(preserveState = true)
            }
            PendingPaymentReceipt.Flow.PAY -> {
                val method = when (draft.type) {
                    TransactionType.PAYBILL -> PayMethod.PAYBILL
                    TransactionType.BUY_GOODS -> PayMethod.TILL
                    TransactionType.POCHI -> PayMethod.POCHI
                    else -> return
                }
                payVm.restoreAmountEntry(
                    method = method,
                    amountInput = draft.amountInput(),
                    businessNumber = draft.counterpartyPhone.orEmpty()
                        .takeIf { method == PayMethod.PAYBILL }
                        .orEmpty(),
                    accountNumber = draft.accountHint.orEmpty(),
                    tillNumber = draft.counterpartyPhone.orEmpty()
                        .takeIf { method == PayMethod.TILL }
                        .orEmpty(),
                    pochiPhone = draft.counterpartyPhone
                        .takeIf { method == PayMethod.POCHI },
                    pochiName = draft.counterpartyName
                        .takeIf { method == PayMethod.POCHI }
                )
                siblingRetry?.let { payVm.applySiblingRetry(it) }
                showPaySheet(preserveState = true)
            }
            PendingPaymentReceipt.Flow.REPEAT -> {
                if (draft.transactionId <= 0L) return
                navigateRepeat(draft.transactionId, draft.amountInput())
            }
        }
    }

    LaunchedEffect(returnToAmountAfterPinCancel) {
        if (!returnToAmountAfterPinCancel) return@LaunchedEffect
        returnToAmountAfterPinCancel = false
        restoreAmountAfterPinCancel()
    }

    LaunchedEffect(firstRunSetupDone) {
        host.pendingReceipt.collect { openReceipt ->
            if (openReceipt == null || !firstRunSetupDone) return@collect
            dismissMoneySheets()
            // Already on Home: navigating again recreates the list and drops the receipt.
            if (navController.currentDestination?.route == Route.List.path) return@collect
            val popped = navController.popBackStack(Route.List.path, inclusive = false)
            if (!popped) {
                navController.navigate(Route.List.path) { launchSingleTop = true }
            }
        }
    }

    val paymentDial = PaymentDialCoordinator(
        context = context,
        scope = scope,
        navController = navController,
        hasCallPermission = { hasCallPermission() },
        hasPhoneStatePermission = { hasPhoneStatePermission() },
        requestPhoneConsent = { onReady ->
            openConsent(FirstRunPage.Phone) {
                if (hasCallPermission() && hasPhoneStatePermission()) onReady()
            }
        },
        onPendingDialTxId = { pendingDialTxId = it },
        dismissMoneySheets = { dismissMoneySheets() },
        navigateHome = { navigateHome() },
        finishAudit = { auditId, outcome, detail ->
            app.repeatRepository.finish(auditId, outcome, detail)
        }
    )

    fun runStepUpAndDial(repeatVm: RepeatTransactionViewModel) {
        paymentDial.runRepeat(repeatVm)
    }

    fun runStepUpAndDial(sendVm: SendMoneyViewModel) {
        paymentDial.runSend(sendVm)
    }

    fun runStepUpAndDial(payVm: PayMoneyViewModel) {
        paymentDial.runPay(payVm)
    }

    fun runFulizaOptIn() {
        val missing = context.missingPaymentAccess()
        if (missing.isNotEmpty()) {
            missing.first().toBlocker()?.let(AppMetrics::setupBlocked)
            openConsent(consentPageFor(missing)) {
                if (context.missingPaymentAccess().isEmpty()) runFulizaOptIn()
            }
            return
        }
        settingsVm.refresh()
        val state = settingsVm.uiState.value
        when {
            !state.lipaBillA11yEnabled -> openConsent(FirstRunPage.Accessibility) {
                if (context.missingPaymentAccess().isEmpty()) runFulizaOptIn()
            }
            state.simLines.size > 1 && state.preferredSimSubscriptionId == null ->
                Toast.makeText(
                    context,
                    "Choose the payment SIM in Settings first",
                    Toast.LENGTH_LONG
                ).show()
            else -> scope.launch {
                val prepared = settingsVm.prepareFulizaOptIn()
                AppMetrics.paymentStarted("fuliza_opt_in")
                if (!settingsVm.startFulizaOptIn(prepared)) {
                    Toast.makeText(
                        context,
                        "Payment didn’t start. Turn off other accessibility services, then try again.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    PendingPaymentReceipt.capture(prepared, prepared.plan.wallet)
                    navController.navigate(Route.Processing(prepared.auditId).path) {
                        popUpTo(Route.List.path) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    fun gateConfirm(
        refresh: () -> Unit,
        readState: () -> Pair<Boolean, Boolean>,
        needsSimSetup: () -> Boolean,
        /** When set, toast this and stay on the sheet (same-MNO pick) instead of Settings. */
        simSetupStayMessage: () -> String? = { null },
        dial: () -> Unit
    ) {
        refresh()
        if (UssdAccessibilityService.foreignServicesEnabled(context)) {
            Toast.makeText(
                context,
                payBlockedOtherAccessibility,
                Toast.LENGTH_LONG
            ).show()
            return
        }
        // Live check — wait briefly for OEM rebind when Secure still lists us.
        val needsPhoneState = readState().second
        scope.launch {
            val health = AccessibilityHealthProbe.checkAndLog(
                context,
                app.securePreferences,
                trigger = "payment",
                awaitBind = true
            )
            when {
                !health.bound && !AccessibilityHelper.isLipaBillServiceEnabled(context) -> {
                    AppMetrics.setupBlocked(SetupBlocker.NoAccessibility)
                    val kind = if (health.secureOn) A11yCoachKind.Unbound else A11yCoachKind.GrantCleared
                    openConsent(
                        AccessibilityHealthProbe.consentPageFor(kind),
                        note = AccessibilityHealthProbe.resumeNoteFor(kind)
                    )
                }
                !health.bound && health.secureOn -> {
                    // Listed but still unbound after wait — survival coach.
                    AppMetrics.setupBlocked(SetupBlocker.NoAccessibility)
                    openConsent(
                        FirstRunPage.OemSurvival,
                        note = AccessibilityHealthProbe.resumeNoteFor(A11yCoachKind.Unbound)
                    )
                }
                needsPhoneState -> {
                    AppMetrics.setupBlocked(SetupBlocker.NoSim)
                    requestPhoneStateWithGuide()
                }
                needsSimSetup() -> {
                    AppMetrics.setupBlocked(SetupBlocker.NoSim)
                    val stay = simSetupStayMessage()
                    if (stay != null) {
                        Toast.makeText(context, stay, Toast.LENGTH_LONG).show()
                    } else {
                        navController.navigate(Route.Settings.path)
                    }
                }
                else -> dial()
            }
        }
    }
    /** Send and Pay share one gate: access, phone state, then the SIM pick. */
    fun gateSheetConfirm(refresh: () -> Unit, state: () -> PaymentLineState, dial: () -> Unit) =
        gateConfirm(
            refresh = refresh,
            readState = { state().let { it.accessibilityEnabled to it.needsPhoneStatePermission } },
            needsSimSetup = { state().needsSimSetup },
            simSetupStayMessage = { state().linePickMessage },
            dial = dial
        )

    /**
     * Scan to Pay: the scan sheet is the check, so Pay goes straight to the same access and
     * SIM gate and dial coordinator as the Pay / Send sheets, skipping those sheets.
     */
    fun runScanPay(scanVm: ScanPayViewModel) {
        attemptPayment {
            if (context.debugPaymentGatesOpen()) {
                paymentDial.runScan(scanVm)
            } else {
                gateConfirm(
                    refresh = scanVm::refreshGates,
                    readState = { scanVm.lineState().let { it.accessibilityEnabled to it.needsPhoneStatePermission } },
                    needsSimSetup = { scanVm.lineState().needsSimSetup },
                    simSetupStayMessage = { scanVm.lineState().linePickMessage },
                    dial = { paymentDial.runScan(scanVm) }
                )
            }
        }
    }

    /** Till / paybill / phone read from the Pay field's scan, written back into that form. */
    fun useScanInPay(state: ScanPayViewModel.UiState) {
        val qr = state.qr ?: return
        val amount = if (state.presetAmount) state.amountText else ""
        scanFillsPay = false
        navController.popBackStack()
        when (state.type) {
            PayType.TILL -> {
                payVm.restoreAmountEntry(
                    method = PayMethod.TILL,
                    amountInput = amount,
                    tillNumber = qr.creditParty
                )
                showPaySheet(preserveState = true)
            }
            PayType.PAYBILL -> {
                payVm.restoreAmountEntry(
                    method = PayMethod.PAYBILL,
                    amountInput = amount,
                    businessNumber = qr.creditParty,
                    accountNumber = state.account.orEmpty()
                )
                showPaySheet(preserveState = true)
            }
            PayType.SEND_MONEY -> {
                val phone = PayLink.canonicalPhone(qr.creditParty) ?: return
                sendVm.restoreAmountEntry(phone, qr.merchantName, amount)
                showSendSheet(preserveState = true)
            }
            PayType.AGENT_WITHDRAW, PayType.UNKNOWN -> Unit
        }
    }

    SideEffect {
        activity.sendConfirmHandler = {
            if (context.debugPaymentGatesOpen()) {
                runStepUpAndDial(sendVm)
            } else {
                gateSheetConfirm(sendVm::refreshGates, { sendVm.uiState.value }) { runStepUpAndDial(sendVm) }
            }
        }
        activity.payScanHandler = {
            scanFillsPay = true
            navController.navigate(Route.ScanPay.path) { launchSingleTop = true }
        }
        activity.payConfirmHandler = {
            if (context.debugPaymentGatesOpen()) {
                runStepUpAndDial(payVm)
            } else {
                gateSheetConfirm(payVm::refreshGates, { payVm.uiState.value }) { runStepUpAndDial(payVm) }
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()

    // The Insights period lives until Insights leaves the back stack. Covering it with
    // Habits keeps them, so Back from a check-in returns to the same view.
    val insightsOnStack = remember(navBackStackEntry) {
        runCatching { navController.getBackStackEntry(Route.Metrics.path) }.isSuccess
    }
    var insightsWasOnStack by remember { mutableStateOf(false) }
    LaunchedEffect(insightsOnStack) {
        if (insightsWasOnStack && !insightsOnStack) listVm.resetInsightsFilters()
        insightsWasOnStack = insightsOnStack
    }
    // Lock disposes this tree with Insights still open: start clean after unlock.
    DisposableEffect(listVm) {
        onDispose { listVm.resetInsightsFilters() }
    }

    val pendingPayTarget by host.pendingPay.collectAsStateWithLifecycle()
    val payRoute = navBackStackEntry?.destination?.route
    val confirmIncomingPay = pendingPayTarget?.takeIf {
        firstRunSetupDone && payRoute != null && payRoute != Route.FirstRunSetup.path
    }
    LaunchedEffect(confirmIncomingPay, payRoute) {
        if (confirmIncomingPay == null) return@LaunchedEffect
        AppMetrics.screen("pay_link_confirm")
    }
    confirmIncomingPay?.let { target ->
        AlertDialog(
            onDismissRequest = {
                host.clearPendingPay()
                host.stripPayIntentData()
            },
            title = { Text(stringResource(R.string.pay_link_confirm_title)) },
            text = { Text(incomingPayConfirmMessage(target)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val funded = listVm.uiState.value.canFundPayment()
                        val missing = context.missingPaymentAccess()
                        if (missing.isEmpty() && !funded) {
                            toastUnfundedPayment()
                            return@TextButton
                        }
                        host.clearPendingPay()
                        host.stripPayIntentData()
                        openIncomingPay(target)
                    }
                ) {
                    Text(stringResource(R.string.pay_link_confirm_continue))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        host.clearPendingPay()
                        host.stripPayIntentData()
                    }
                ) {
                    Text(stringResource(R.string.pay_link_confirm_cancel))
                }
            }
        )
    }
    LaunchedEffect(firstRunSetupDone) {
        if (!firstRunSetupDone) return@LaunchedEffect
        val open = PendingPaymentReceipt.peekOpen() ?: return@LaunchedEffect
        val route = navController.currentDestination?.route
        if (route?.startsWith("processing/") == true) return@LaunchedEffect
        navController.navigate(Route.Processing(open.auditId).path) {
            popUpTo(Route.List.path) { inclusive = false }
            launchSingleTop = true
        }
    }
    LaunchedEffect(navBackStackEntry?.destination?.route) {
        val route = navBackStackEntry?.destination?.route ?: return@LaunchedEffect
        val screen = when {
            route.startsWith("consent/") ->
                "consent_" + route.substringAfter("consent/").substringBefore('?')
            else -> route.substringBefore('/').substringBefore('?').ifBlank { route }
        }
        AppMetrics.screen(screen)
    }

    @Composable
    fun BoundWizard(
        firstRun: Boolean,
        startPage: FirstRunPage = FirstRunPage.Welcome,
        note: String? = null,
        onFinished: () -> Unit
    ) {
        extraAccessTick
        phoneStateRefreshKey
        val region by app.appRegion.collectAsStateWithLifecycle()
        FirstRunSetupScreen(
            onFinished = onFinished,
            smsGranted = smsGranted,
            permanentlyDenied = permanentlyDenied,
            showRestrictedSettingsHelp = showRestrictedSettingsHelp,
            onRequestSms = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_SMS,
                        Manifest.permission.RECEIVE_SMS
                    )
                )
            },
            onOpenSmsSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            },
            phoneGranted = hasCallPermission(),
            simGranted = hasPhoneStatePermission(),
            onRequestPhone = {
                val need = buildList {
                    if (!hasCallPermission()) add(Manifest.permission.CALL_PHONE)
                    if (!hasPhoneStatePermission()) add(Manifest.permission.READ_PHONE_STATE)
                    if (!hasPhoneNumbersPermission()) add(Manifest.permission.READ_PHONE_NUMBERS)
                }
                if (need.isNotEmpty()) {
                    callPermissionLauncher.launch(need.toTypedArray())
                }
            },
            accessibilityEnabled = a11yEnabled,
            onAgreeAccessibility = { openPaymentAccessibilitySettings() },
            cameraGranted = hasCameraPermission(),
            notificationsGranted = hasNotificationsPermission(),
            onRequestCamera = { cameraLauncher.launch(Manifest.permission.CAMERA) },
            onRequestNotifications = {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onSkipNotifications = { onNotificationsDismissed() },
            onSkipHibernation = {
                app.securePreferences.hibernationPromptShown = true
                app.securePreferences.hibernationLastPromptAt = System.currentTimeMillis()
            },
            onHibernationCleared = {
                app.securePreferences.hibernationExemptionSatisfied = true
                app.securePreferences.hibernationPromptShown = true
                app.securePreferences.hibernationLastPromptAt = System.currentTimeMillis()
            },
            onOpenHibernationSettings = { openHibernationSettings() },
            onSkipOemSurvival = {
                OemSurvivalHelper.markPromptShown(app.securePreferences)
            },
            onOpenOemSurvivalSettings = {
                OemSurvivalHelper.markPromptShown(app.securePreferences)
                OemSurvivalHelper.openSurvivalSettings(context)
            },
            startPage = startPage,
            firstRun = firstRun,
            accessibilityNote = note,
            region = region,
            onRegionSelected = { app.setAppRegion(it, rescan = false) },
            onProvidersSelected = { app.setEnabledSources(it, rescan = false) },
            // Debug / sideload only — Play first-run must not offer "Skip to app".
            onDebugSkipToApp = if (firstRun && RecordingCapture.available) {
                {
                    app.securePreferences.debugSkipSetupWizard = true
                    onFinished()
                }
            } else {
                null
            }
        )
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            if (instantHomeReturn) EnterTransition.None
            else fadeIn(tween(120)) + slideInHorizontally(tween(160)) { it / 12 }
        },
        exitTransition = {
            if (instantHomeReturn) ExitTransition.None else fadeOut(tween(100))
        },
        popEnterTransition = {
            if (instantHomeReturn) EnterTransition.None else fadeIn(tween(120))
        },
        popExitTransition = {
            if (instantHomeReturn) ExitTransition.None
            else fadeOut(tween(100)) + slideOutHorizontally(tween(160)) { it / 12 }
        }
    ) {
        composable(Route.FirstRunSetup.path) {
            AdaptiveFrame {
                BoundWizard(
                    firstRun = true,
                    onFinished = {
                        app.securePreferences.replayFirstRunPending = false
                        app.securePreferences.firstRunSetupDone = true
                        firstRunSetupDone = true
                        AppMetrics.firstRunCompleted()
                        smsGranted = hasSmsPermission()
                        listVm.setSmsPermission(smsGranted)
                        app.ensureDemoLedger()
                        navController.navigate(Route.List.path) {
                            popUpTo(Route.FirstRunSetup.path) { inclusive = true }
                        }
                    }
                )
            }
        }
        composable(
            route = Route.Consent.pattern,
            arguments = listOf(
                navArgument("page") { type = NavType.StringType }
            )
        ) { entry ->
            val startPage = RouteConsent.pageOf(entry.arguments?.getString("page"))
            AdaptiveFrame {
                BoundWizard(
                    firstRun = false,
                    startPage = startPage,
                    note = accessibilityNote,
                    onFinished = {
                        accessibilityNote = null
                        val done = pendingConsentComplete
                        pendingConsentComplete = null
                        navController.popBackStack()
                        done?.invoke()
                    }
                )
            }
        }
        composable(Route.List.path) {
            val openReceipt by host.pendingReceipt.collectAsStateWithLifecycle()
            MainShellScreen(
                listVm = listVm,
                openReceipt = openReceipt,
                onReceiptOpened = { host.clearPendingReceipt() },
                onOpenHabits = {
                    navController.navigate(Route.Habits.path) { launchSingleTop = true }
                },
                onOpenCheckIn = { openCheckIn = true },
                onOpenTicket = { id ->
                    if (id == 0L) {
                        navController.navigate(Route.Tickets.path)
                    } else {
                        navController.navigate(Route.TicketDetail(id).path)
                    }
                },
                onRepeatTransaction = { id -> navigateRepeat(id) },
                onOpenSend = { attemptPayment { showSendSheet() } },
                onOpenPay = { attemptPayment { showPaySheet() } },
                onOpenScanPay = {
                    scanFillsPay = false
                    navController.navigate(Route.ScanPay.path) { launchSingleTop = true }
                },
                onOpenMetrics = {
                    // Two quick taps must not stack two Insights screens.
                    navController.navigate(Route.Metrics.path) { launchSingleTop = true }
                },
                onOpenTickets = {
                    navController.navigate(Route.Tickets.path)
                },
                onRequestSms = {
                    if (hasSmsPermission()) {
                        smsGranted = true
                        listVm.setSmsPermission(true)
                    } else {
                        openConsent(FirstRunPage.Sms)
                    }
                },
                onOpenSettings = {
                    navController.navigate(Route.Settings.path)
                },
                onOpenProfile = {
                    navController.navigate(Route.Profile.path)
                }
            )
        }
        composable(Route.Profile.path) {
            val canOpenProfile = listVm.uiState.collectAsStateWithLifecycle().value.showSendPay
            LaunchedEffect(canOpenProfile) {
                if (!canOpenProfile) navigateHome()
            }
            if (!canOpenProfile) return@composable
            BackHandler { navController.popBackStack() }
            AdaptiveFrame {
                PayProfileScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
        composable(Route.ScanPay.path) {
            val scanAllowed = ScanPayGate.isAvailable(scanRegion, scanSources)
            LaunchedEffect(scanAllowed) {
                if (!scanAllowed) navigateHome()
            }
            if (!scanAllowed) return@composable
            val scanVm: ScanPayViewModel = viewModel(
                factory = viewModelFactory { ScanPayViewModel(app) }
            )
            ScanToPayScreen(
                viewModel = scanVm,
                onBack = {
                    val returnToPay = scanFillsPay
                    scanFillsPay = false
                    if (returnToPay) {
                        navController.popBackStack()
                        showPaySheet(preserveState = true)
                    } else {
                        navigateHome()
                    }
                },
                onPay = { runScanPay(scanVm) },
                sharedImage = scanImageToRead,
                onSharedImageRead = { scanImageToRead = null },
                fillPayForm = scanFillsPay,
                onUseInPay = { useScanInPay(it) }
            )
        }
        composable(Route.Habits.path) {
            BackHandler { navigateBackOrHome() }
            AdaptiveFrame {
                com.lipabill.app.ui.engage.HabitsScreen(
                    startQuiz = openCheckIn,
                    onQuizOpened = {
                        openCheckIn = false
                        activity.intent?.removeExtra(MainActivity.EXTRA_OPEN_CHECK_IN)
                    },
                    onBack = { navigateBackOrHome() }
                )
            }
        }
        composable(Route.Metrics.path) {
            BackHandler { navigateBackOrHome() }
            AdaptiveFrame {
                MetricsScreen(
                    viewModel = listVm,
                    onBack = { navigateBackOrHome() },
                    onOpenCheckIn = { openCheckIn = true },
                    onOpenTransactions = { navigateHome() },
                    onOpenBreakPayment = { id -> host.openLedgerReceipt(id) },
                    onOpenTransaction = { id -> host.openLedgerReceipt(id) }
                )
            }
        }
        composable(Route.Tickets.path) {
            BackHandler { navigateBackOrHome() }
            val ticketsVm: TicketsViewModel = viewModel(
                factory = viewModelFactory { TicketsViewModel(app) }
            )
            TicketsScreen(
                viewModel = ticketsVm,
                onBack = { navigateBackOrHome() },
                onOpenTicket = { id ->
                    navController.navigate(Route.TicketDetail(id).path)
                },
                pendingPkPassUri = pendingPkPassUri,
                onPendingPkPassConsumed = { host.clearIncomingDocument() },
                openedPass = openedPass,
                onOpenedPassHandled = { app.clearOpenedPass() }
            )
        }
        composable(
            route = Route.TicketDetail.pattern,
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            BackHandler { navController.popBackStack() }
            val detailVm: TicketDetailViewModel = viewModel(
                key = "ticket-$id",
                factory = viewModelFactory { TicketDetailViewModel(app, id) }
            )
            AdaptiveFrame(expandedMax = 840.dp) {
                TicketDetailScreen(
                    viewModel = detailVm,
                    onBack = { navController.popBackStack() }
                )
            }
        }
        composable(
            route = Route.RepeatConfirm.pattern,
            arguments = repeatRouteArguments
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            val amountArg = entry.arguments?.getString("amount").orEmpty()
            BackHandler { navigateBackOrHome() }
            val repeatVm: RepeatTransactionViewModel = viewModel(
                key = "repeat-$id-$amountArg",
                factory = viewModelFactory {
                    RepeatTransactionViewModel(app, id, amountArg.ifBlank { null })
                }
            )
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, phoneStateRefreshKey) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) repeatVm.refreshAccessibility()
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                repeatVm.refreshAccessibility()
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            AdaptiveFrame { RepeatConfirmScreen(
                viewModel = repeatVm,
                onBack = { navigateBackOrHome() },
                onNeedAccessibility = { openA11yCoachForPayment() },
                onManualFallback = {
                    navController.navigate(Route.RepeatManual(id).path)
                },
                onOpenSimSettings = {
                    navController.navigate(Route.Settings.path)
                },
                onRequestPhoneStatePermission = { requestPhoneStateWithGuide() },
                onConfirm = {
                    if (context.debugPaymentGatesOpen()) {
                        runStepUpAndDial(repeatVm)
                    } else {
                        gateConfirm(
                            refresh = repeatVm::refreshAccessibility,
                            readState = {
                                repeatVm.uiState.value.let {
                                    it.accessibilityEnabled to it.needsPhoneStatePermission
                                }
                            },
                            needsSimSetup = { repeatVm.uiState.value.needsSimSetup },
                            simSetupStayMessage = { repeatVm.uiState.value.linePickMessage },
                            dial = { runStepUpAndDial(repeatVm) }
                        )
                    }
                }
            ) }
        }
        composable(
            route = Route.RepeatManual.pattern,
            arguments = repeatRouteArguments
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            val amountArg = entry.arguments?.getString("amount").orEmpty()
            BackHandler { navigateBackOrHome() }
            val repeatVm: RepeatTransactionViewModel = viewModel(
                key = "repeat-manual-$id-$amountArg",
                factory = viewModelFactory {
                    RepeatTransactionViewModel(app, id, amountArg.ifBlank { null })
                }
            )
            AdaptiveFrame { ManualRepeatScreen(
                viewModel = repeatVm,
                onBack = { navigateBackOrHome() },
                onCopied = {
                    scope.launch { repeatVm.logManualCopy() }
                }
            ) }
        }
        composable(Route.StatementImport.path) {
            val kenya = app.appRegion.collectAsStateWithLifecycle().value ==
                com.lipabill.app.data.model.AppRegion.KENYA
            LaunchedEffect(kenya) {
                if (!kenya) navController.popBackStack()
            }
            if (!kenya) return@composable
            BackHandler { navController.popBackStack() }
            AdaptiveFrame {
                StatementImportScreen(onBack = { navController.popBackStack() })
            }
        }
        composable(Route.Settings.path) {
            BackHandler { navigateBackOrHome() }
            AdaptiveFrame {
                SettingsScreen(
                    viewModel = settingsVm,
                    onBack = { navigateBackOrHome() },
                    onRequestPhoneStatePermission = { requestPhoneStateWithGuide() },
                    onRequestAccessibilityConsent = { openConsent(FirstRunPage.Accessibility) },
                onRequestOemSurvival = {
                    OemSurvivalHelper.markPromptShown(app.securePreferences)
                    openConsent(FirstRunPage.OemSurvival)
                },
                    onOptInFuliza = { runFulizaOptIn() },
                    onCheckForUpdate = { AppUpdates.check(activity, manual = true) },
                    onRequestSms = { openConsent(FirstRunPage.Sms) },
                    onImportStatement = { navController.navigate(Route.StatementImport.path) },
                    onReplayFirstRun = {
                        app.securePreferences.debugSkipSetupWizard = false
                        app.securePreferences.replayFirstRunPending = true
                        app.securePreferences.firstRunSetupDone = false
                        firstRunSetupDone = false
                        navController.navigate(Route.FirstRunSetup.path) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onSkipSetupWizard = {
                        firstRunSetupDone = true
                        navController.navigate(Route.List.path) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
        // A dialog destination keeps Home drawn behind the result sheet.
        dialog(
            route = Route.Processing.pattern,
            arguments = listOf(navArgument("auditId") { type = NavType.LongType }),
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false)
        ) { entry ->
            val auditId = entry.arguments?.getLong("auditId") ?: return@dialog
            // The sheet draws its own scrim; this empty host must not dim twice.
            val hostWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect { hostWindow?.setDimAmount(0f) }
            ProcessingReceiptScreen(
                auditId = auditId,
                onDone = { navigateHomeAfterDemoReceipt() },
                onBack = { navigateHomeAfterDemoReceipt() },
                // Pops this sheet back to Home, which opens the stored row.
                onOpenReceipt = { id -> host.openLedgerReceipt(id) },
                onRetry = { restoreAmountAfterPinCancel() }
            )
        }
        if (BuildConfig.DEBUG) {
            composable(
                route = Route.DemoPayment.pattern,
                arguments = listOf(
                    navArgument("auditId") { type = NavType.LongType },
                    navArgument("amount") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("detail") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val auditId = entry.arguments?.getLong("auditId") ?: return@composable
                val amountLabel = entry.arguments?.getString("amount").orEmpty()
                    .ifBlank { "KES" }
                val detail = entry.arguments?.getString("detail").orEmpty()
                    .ifBlank { "Demo payment" }
                BackHandler {
                    scope.launch { paymentDial.finishDemoWalkthrough(auditId, cancelled = true) }
                }
                val walletBadge = PendingPaymentReceipt.peek(auditId)?.wallet?.badge
                    ?: "M-PESA"
                DemoPaymentWalkthrough(
                    amountLabel = amountLabel,
                    detail = detail,
                    walletBadge = walletBadge,
                    onCancel = {
                        scope.launch { paymentDial.finishDemoWalkthrough(auditId, cancelled = true) }
                    },
                    onComplete = {
                        scope.launch { paymentDial.finishDemoWalkthrough(auditId, cancelled = false) }
                    }
                )
            }
        }
    }

    val onHome = navBackStackEntry?.destination?.route == Route.List.path
    HibernationExemptionPrompt(
        enabled = onHome &&
            !showAccessibilityReenable &&
            !showOemSurvival &&
            navBackStackEntry?.destination?.route != Route.Consent.pattern,
        onNeedConsent = { openConsent(FirstRunPage.Hibernation) }
    )
    OemSurvivalPrompt(
        enabled = onHome &&
            !showAccessibilityReenable &&
            !showOemSurvival &&
            !BuildConfig.DEBUG &&
            navBackStackEntry?.destination?.route != Route.Consent.pattern,
        onNeedConsent = {
            showOemSurvival = true
        }
    )
}

@Composable
private fun incomingPayConfirmMessage(target: PayLink.Target): String {
    val destination = when (target.kind) {
        PayLink.Kind.PHONE -> target.identifier
        PayLink.Kind.TILL -> "till ${target.identifier}"
        PayLink.Kind.PAYBILL -> buildString {
            append("paybill ${target.identifier}")
            val account = target.account
            if (!account.isNullOrBlank()) append(" / $account")
        }
    }
    val amount = target.amountShillings
    return if (amount != null) {
        stringResource(
            R.string.pay_link_confirm_body_amount,
            formatKesMoney(amount.toDouble()),
            destination
        )
    } else {
        stringResource(R.string.pay_link_confirm_body, destination)
    }
}

/** Repeat Confirm and Repeat Manual both take a transaction id and an optional amount. */
private val repeatRouteArguments = listOf(
    navArgument("id") { type = NavType.LongType },
    navArgument("amount") {
        type = NavType.StringType
        defaultValue = ""
    }
)
