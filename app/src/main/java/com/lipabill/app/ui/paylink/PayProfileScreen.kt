package com.lipabill.app.ui.paylink

import androidx.compose.ui.draw.scale
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.detail.ReceiptIconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import com.lipabill.app.social.ContactCard
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import com.lipabill.app.ui.theme.Hairline
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import java.util.Locale
import java.time.temporal.ChronoUnit
import java.time.ZoneId
import java.time.LocalDate
import java.math.BigDecimal
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.payments.qr.MpesaQrEncoder
import com.lipabill.app.payments.qr.MpesaQr
import com.lipabill.app.ui.AccentWideButton
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lipabill.app.LipaBillApp
import com.lipabill.app.R
import com.lipabill.app.data.DemoLedger
import com.lipabill.app.pay.PayLink
import com.lipabill.app.social.SocialLink
import com.lipabill.app.ussd.PaymentWallet
import com.lipabill.app.ussd.SimLineHelper
import com.lipabill.app.ui.privacy.LocalRecordingPrivacy
import com.lipabill.app.ui.components.ConsumeSnackbarMessage
import com.lipabill.app.ui.components.SpeedDialColumn
import com.lipabill.app.ui.components.SpeedDialItem
import com.lipabill.app.ui.sheet.EditableSheetField
import com.lipabill.app.ui.sheet.rememberSheetEditor
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Debit
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.copyPlainText
import com.lipabill.app.ui.util.hideKeyboardOnOutsideTap
import com.lipabill.app.ui.util.sanitizeDigits
import com.lipabill.app.ui.util.sanitizePayAccount
import com.lipabill.app.ui.util.sanitizePayPhone
import com.lipabill.app.ui.util.sanitizeWholeShillings
import com.lipabill.app.ui.util.sharePlainText
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private enum class RequestQrMode {
    Payments,
    Socials
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayProfileScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as LipaBillApp
    val prefs = app.securePreferences
    val snackbar = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val activeWallet by app.activeDialWallet.collectAsStateWithLifecycle()
    val requestSource = activeWallet?.ledgerSource ?: prefs.appRegion.primaryWallet
    val walletLabel = activeWallet?.badge ?: requestSource.label
    LaunchedEffect(Unit) {
        prefs.ensureRequestPayDestPerWallet(prefs.appRegion)
    }
    var requestMode by remember {
        mutableStateOf(
            if (prefs.requestQrMode.equals("socials", ignoreCase = true)) {
                RequestQrMode.Socials
            } else {
                RequestQrMode.Payments
            }
        )
    }
    var socialPlatformKey by remember { mutableStateOf(prefs.socialPlatformKey) }
    var collectKind by remember(requestSource) {
        mutableStateOf(prefs.payCollectKind(requestSource).toPayKind())
    }
    var simPhone by remember(requestSource) {
        mutableStateOf(context.walletSimPhone(activeWallet, prefs.preferredSimSubscriptionId))
    }
    var savedPhone by remember(requestSource) {
        mutableStateOf(prefs.payPhone(requestSource).orEmpty())
    }
    var payPhoneHidden by remember(requestSource) {
        mutableStateOf(prefs.payPhoneHidden(requestSource))
    }
    var savedTill by remember(requestSource) {
        mutableStateOf(prefs.payTill(requestSource).orEmpty())
    }
    var savedBill by remember(requestSource) {
        mutableStateOf(prefs.payBillBusiness(requestSource).orEmpty())
    }
    var savedAccount by remember(requestSource) {
        mutableStateOf(prefs.payBillAccount(requestSource).orEmpty())
    }
    // Empty state first; Add / missing kind opens the form.
    var editing by remember { mutableStateOf(false) }
    var collectKindBeforeEdit by remember { mutableStateOf<PayLink.Kind?>(null) }
    var addDialExpanded by remember { mutableStateOf(false) }
    var pendingSocialAdd by remember { mutableStateOf<SocialLink.Platform?>(null) }
    var pendingContactAdd by remember { mutableStateOf(false) }
    var socialEditing by remember { mutableStateOf(false) }
    var socialRevision by remember { mutableIntStateOf(0) }
    var draftPrimary by remember {
        mutableStateOf(
            when (collectKind) {
                PayLink.Kind.PHONE -> savedPhone
                PayLink.Kind.TILL -> savedTill
                PayLink.Kind.PAYBILL -> savedBill
            }
        )
    }
    var draftAccount by remember { mutableStateOf(savedAccount) }
    val primaryEditor = rememberSheetEditor(draftPrimary)
    val accountEditor = rememberSheetEditor(draftAccount)
    var amountFocused by remember { mutableStateOf(false) }
    var primaryFocused by remember { mutableStateOf(false) }
    var accountFocused by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val focusManager = LocalFocusManager.current

    DisposableEffect(lifecycleOwner, activeWallet) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                simPhone = context.walletSimPhone(activeWallet, prefs.preferredSimSubscriptionId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Prefer a number the user saved; otherwise the payment SIM.
    val phone = when {
        payPhoneHidden -> ""
        savedPhone.isNotBlank() -> savedPhone
        else -> simPhone.orEmpty()
    }
    // Screen recording: sharp dummy destinations instead of blurring real ones.
    val recordingPrivacy = LocalRecordingPrivacy.current
    val viewPhone = if (recordingPrivacy) DemoLedger.REQUEST_PHONE else phone
    val viewTill = if (recordingPrivacy) DemoLedger.REQUEST_TILL else savedTill
    val viewBill = if (recordingPrivacy) DemoLedger.REQUEST_PAYBILL else savedBill
    val viewAccount = if (recordingPrivacy) DemoLedger.REQUEST_ACCOUNT else savedAccount
    var amountText by remember { mutableStateOf("") }
    // Get paid redesign (same as iOS): masked number with an eye, amount on demand,
    // Edit / same-code / Delete in the ⋯ menu, Delete behind a confirmation.
    var revealDetails by remember { mutableStateOf(false) }
    var askingAmount by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var addKindOpen by remember { mutableStateOf(false) }
    var confirmDeleteKind by remember { mutableStateOf<PayLink.Kind?>(null) }
    /** Null = the "My codes" list; otherwise the code that is open (same as iOS). */
    var openCode by remember { mutableStateOf<OpenCode?>(null) }
    var addSocialOpen by remember { mutableStateOf(false) }
    var fieldError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    /** Keep Compose text editors in lockstep with draft state (avoids till leaking into paybill). */
    fun setPaymentDrafts(primary: String, account: String = "") {
        draftPrimary = primary
        draftAccount = account
        primaryEditor.overwrite(primary)
        accountEditor.overwrite(account)
        fieldError = null
    }

    fun draftsForKind(kind: PayLink.Kind, blankIfUnset: Boolean): Pair<String, String> {
        val has = hasDestination(
            kind, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
        )
        if (blankIfUnset && !has) return "" to ""
        return when (kind) {
            PayLink.Kind.PHONE -> (savedPhone.ifBlank { simPhone.orEmpty() }) to ""
            PayLink.Kind.TILL -> savedTill to ""
            PayLink.Kind.PAYBILL -> savedBill to savedAccount
        }
    }

    LaunchedEffect(requestSource) {
        // Switching the home wallet must not leak another MNO's Request QR.
        collectKind = prefs.payCollectKind(requestSource).toPayKind()
        simPhone = context.walletSimPhone(activeWallet, prefs.preferredSimSubscriptionId)
        savedPhone = prefs.payPhone(requestSource).orEmpty()
        payPhoneHidden = prefs.payPhoneHidden(requestSource)
        savedTill = prefs.payTill(requestSource).orEmpty()
        savedBill = prefs.payBillBusiness(requestSource).orEmpty()
        savedAccount = prefs.payBillAccount(requestSource).orEmpty()
        editing = false
        collectKindBeforeEdit = null
        fieldError = null
        val (primary, account) = draftsForKind(collectKind, blankIfUnset = false)
        setPaymentDrafts(primary, account)
    }

    ConsumeSnackbarMessage(notice, snackbar) { notice = null }
    LaunchedEffect(amountFocused, primaryFocused, accountFocused) {
        if (amountFocused || primaryFocused || accountFocused) {
            delay(64)
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    var payQrFixed by remember { mutableStateOf(prefs.payQrFixed) }
    // Testing only (Developer switch): the Till as a standard QR other apps can scan.
    val anyAppTill = remember { prefs.interopTillQr && prefs.appRegion == AppRegion.KENYA }
    var anyAppDays by remember { mutableIntStateOf(prefs.interopQrValidDays) }
    var dayTick by remember { mutableIntStateOf(PayLink.dayIndex()) }
    LaunchedEffect(payQrFixed) {
        if (payQrFixed) return@LaunchedEffect
        while (true) {
            dayTick = PayLink.dayIndex()
            delay(60_000)
        }
    }
    val amount = amountText.toLongOrNull()?.takeIf { it > 0L }
    // Demo recording swaps destination digits in the QR only — it must not invent
    // slides for kinds the user never saved (Edit would open on empty fields).
    val ready = !editing &&
        hasDestination(
            collectKind, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
        )
    /** Pay link for one destination kind, with today's amount and rotation setting. */
    fun encodePayLink(kind: PayLink.Kind) = PayLink.encode(
        kind = kind,
        identifier = when (kind) {
            PayLink.Kind.PHONE -> viewPhone
            PayLink.Kind.TILL -> viewTill
            PayLink.Kind.PAYBILL -> viewBill
        },
        account = viewAccount.takeIf { kind == PayLink.Kind.PAYBILL },
        amountShillings = amount,
        rotateDaily = !payQrFixed
    )
    /** Any-app Till payload, or null when the testing switch is off or this isn't the Till. */
    fun anyAppPayload(kind: PayLink.Kind): String? {
        if (!anyAppTill || kind != PayLink.Kind.TILL) return null
        val till = PayLink.canonicalMerchantId(viewTill) ?: return null
        val name = (
            if (recordingPrivacy) DemoLedger.requestContactCard.name
            else prefs.socialContactCard()?.name
            )?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "TILL $till"
        val from = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val qr = MpesaQr(
            type = PayType.TILL,
            creditParty = till,
            accountRef = null,
            merchantName = name.take(25),
            amount = amount?.let { BigDecimal.valueOf(it) },
            currency = "KES",
            isDynamic = amount != null,
            createdAt = null,
            rawTags = emptyMap(),
            validFrom = from.takeIf { anyAppDays > 0 },
            validUntil = from.plus(anyAppDays.toLong(), ChronoUnit.DAYS).takeIf { anyAppDays > 0 }
        )
        return (MpesaQrEncoder.encode(qr) as? MpesaQrEncoder.Result.Ok)?.payload
    }
    val link = remember(
        collectKind, viewPhone, viewTill, viewBill, viewAccount, amount, payQrFixed, dayTick, ready
    ) {
        if (!ready) return@remember null
        encodePayLink(collectKind)
    }
    val mark = remember {
        ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
            ?.toBitmap(width = 192, height = 192)
            ?.asImageBitmap()
    }

    /** Social request panel; the same wiring in the wide and narrow layouts. */
    @Composable
    fun Socials(modifier: Modifier = Modifier, direct: Boolean = false) {
        SocialRequestPanel(
            directOpen = direct,
            onDirectClose = { openCode = null },
            prefs = prefs,
            mark = mark,
            onNotice = { notice = it },
            modifier = modifier,
            selectedPlatformKey = socialPlatformKey,
            onPlatformKeyChange = { key ->
                socialPlatformKey = key
                prefs.socialPlatformKey = key
            },
            pendingAddPlatform = pendingSocialAdd,
            onPendingAddConsumed = { pendingSocialAdd = null },
            pendingAddContact = pendingContactAdd,
            onPendingAddContactConsumed = { pendingContactAdd = false },
            onEditingChange = { socialEditing = it },
            onHandlesChanged = { socialRevision += 1 }
        )
    }
    val paymentSlides = remember(
        viewPhone, viewTill, viewBill, viewAccount,
        simPhone, savedPhone, payPhoneHidden, savedTill, savedBill, savedAccount,
        amount, payQrFixed, dayTick, anyAppDays
    ) {
        PayLink.Kind.entries.mapNotNull { kind ->
            if (!hasDestination(
                    kind, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
                )
            ) {
                return@mapNotNull null
            }
            val encoded = encodePayLink(kind) ?: return@mapNotNull null
            RequestQrSlide.Payment(kind, encoded, anyAppPayload(kind))
        }
    }

    fun applyPaymentSlide(slide: RequestQrSlide.Payment) {
        collectKind = slide.kind
        prefs.setPayCollectKind(requestSource, slide.kind.storageKey())
        editing = false
        collectKindBeforeEdit = null
        val (primary, account) = draftsForKind(slide.kind, blankIfUnset = false)
        setPaymentDrafts(primary, account)
    }

    fun cancelPaymentEdit() {
        editing = false
        primaryFocused = false
        accountFocused = false
        amountFocused = false
        fieldError = null
        focusManager.clearFocus(force = true)
        val restore = collectKindBeforeEdit
        collectKindBeforeEdit = null
        val slides = paymentSlides
        when {
            restore != null && slides.any { it.kind == restore } -> {
                applyPaymentSlide(slides.first { it.kind == restore })
            }
            slides.isNotEmpty() -> applyPaymentSlide(slides.first())
            else -> {
                // Stay on empty state with a sensible default kind.
                collectKind = PayLink.Kind.PHONE
                prefs.setPayCollectKind(requestSource, "phone")
                setPaymentDrafts("", "")
            }
        }
    }

    fun startAddPayment(kind: PayLink.Kind? = null) {
        val missing = kind ?: PayLink.Kind.entries.firstOrNull { candidate ->
            !hasDestination(
                candidate, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
            )
        } ?: PayLink.Kind.PHONE
        if (!editing) collectKindBeforeEdit = collectKind
        collectKind = missing
        // Don't write prefs until save — avoids a blank screen if the user backs out.
        // Always blank for a kind that isn't saved yet so till digits don't stick on paybill.
        val (primary, account) = draftsForKind(missing, blankIfUnset = true)
        setPaymentDrafts(primary, account)
        amountFocused = false
        primaryFocused = false
        accountFocused = false
        addDialExpanded = false
        editing = true
    }

    fun deletePaymentDestination(kind: PayLink.Kind) {
        prefs.clearPayDestination(requestSource, kind)
        when (kind) {
            PayLink.Kind.PHONE -> {
                savedPhone = ""
                payPhoneHidden = true
            }
            PayLink.Kind.TILL -> savedTill = ""
            PayLink.Kind.PAYBILL -> {
                savedBill = ""
                savedAccount = ""
            }
        }
        amountFocused = false
        primaryFocused = false
        accountFocused = false
        editing = false
        focusManager.clearFocus(force = true)
        val remaining = PayLink.Kind.entries.filter { candidate ->
            candidate != kind && hasDestination(
                candidate, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
            )
        }
        if (remaining.isNotEmpty()) {
            val next = remaining.first()
            collectKind = next
            prefs.setPayCollectKind(requestSource, next.storageKey())
            val (primary, account) = draftsForKind(next, blankIfUnset = false)
            setPaymentDrafts(primary, account)
        } else {
            collectKind = PayLink.Kind.PHONE
            prefs.setPayCollectKind(requestSource, "phone")
            setPaymentDrafts("", "")
        }
    }

    val unsetPaymentKinds = remember(
        simPhone, savedPhone, payPhoneHidden, savedTill, savedBill, savedAccount
    ) {
        PayLink.Kind.entries.filter { kind ->
            !hasDestination(
                kind, simPhone, savedPhone, savedTill, savedBill, savedAccount, payPhoneHidden
            )
        }
    }
    val unsetSocialPlatforms = remember(socialRevision, socialPlatformKey) {
        SocialLink.Platform.entries.filter { platform ->
            prefs.socialHandle(platform.storageKey).isNullOrBlank()
        }
    }
    val contactUnset = remember(socialRevision) {
        prefs.socialContactCard() == null
    }

    // Recover if we left add mid-flow with a kind that has no destination saved.
    LaunchedEffect(editing, paymentSlides, collectKind) {
        if (editing) return@LaunchedEffect
        if (paymentSlides.isEmpty()) return@LaunchedEffect
        if (paymentSlides.none { it.kind == collectKind }) {
            applyPaymentSlide(paymentSlides.first())
        }
    }

    BackHandler(enabled = editing) {
        cancelPaymentEdit()
    }

    fun saveDestination() {
        when (collectKind) {
            PayLink.Kind.PHONE -> {
                val saved = PayLink.canonicalPhone(draftPrimary.ifBlank { primaryEditor.text })
                if (saved == null) {
                    fieldError = "Enter a Safaricom or Airtel number."
                    return
                }
                prefs.setPayPhone(requestSource, saved)
                prefs.setPayPhoneHidden(requestSource, false)
                savedPhone = saved
                payPhoneHidden = false
                setPaymentDrafts(saved, "")
            }
            PayLink.Kind.TILL -> {
                val till = PayLink.canonicalMerchantId(draftPrimary.ifBlank { primaryEditor.text })
                if (till == null) {
                    fieldError = "Enter a till number (5+ digits)."
                    return
                }
                prefs.setPayTill(requestSource, till)
                savedTill = till
                setPaymentDrafts(till, "")
            }
            PayLink.Kind.PAYBILL -> {
                val business = PayLink.canonicalMerchantId(
                    draftPrimary.ifBlank { primaryEditor.text }
                )
                val account = PayLink.canonicalAccount(
                    draftAccount.ifBlank { accountEditor.text }
                )
                if (business == null) {
                    fieldError = "Enter a paybill number (5+ digits)."
                    return
                }
                if (account == null) {
                    fieldError = "Enter the account number."
                    return
                }
                prefs.setPayBillBusiness(requestSource, business)
                prefs.setPayBillAccount(requestSource, account)
                savedBill = business
                savedAccount = account
                setPaymentDrafts(business, account)
            }
        }
        prefs.setPayCollectKind(requestSource, collectKind.storageKey())
        openCode = OpenCode.Payment(collectKind)
        collectKindBeforeEdit = null
        editing = false
        primaryFocused = false
        accountFocused = false
        focusManager.clearFocus(force = true)
    }

    // Back: an edit or an open code returns to the list first, then the page closes.
    fun goBack() {
        when {
            editing -> cancelPaymentEdit()
            openCode != null -> {
                openCode = null
                revealDetails = false
                askingAmount = false
                amountText = ""
            }
            else -> onBack()
        }
    }
    BackHandler(enabled = editing || openCode != null) { goBack() }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Canvas)
        ) {
        Column(
            // The phone's keyboard pushes the form up instead of covering it.
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 70.dp, y = (-30).dp)
                        .clip(CircleShape)
                        .background(SoftBlue)
                )
                val socialsEmpty = requestMode == RequestQrMode.Socials &&
                    unsetSocialPlatforms.size == SocialLink.Platform.entries.size &&
                    contactUnset
                val paymentsQrReady = requestMode == RequestQrMode.Payments &&
                    !editing &&
                    link != null
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .hideKeyboardOnOutsideTap {
                            amountFocused = false
                            primaryFocused = false
                            accountFocused = false
                        }
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(CardWhite)
                                .clickable(onClick = ::goBack),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = Ink
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val headerTitle = com.lipabill.app.ui.locale.AppCopy.phrase("My codes")
                            Text(
                                text = headerTitle,
                                style = HomeType.greeting.script(headerTitle),
                                color = Ink,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = com.lipabill.app.ui.locale.AppCopy.phrase("People scan to pay you or find you"),
                                style = HomeType.caption,
                                color = Mute,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.size(44.dp))
                    }
                    confirmDeleteKind?.let { kind ->
                        AlertDialog(
                            onDismissRequest = { confirmDeleteKind = null },
                            title = { Text("Delete this ${kindTitle(kind).lowercase()} code?") },
                            text = { Text("People with the old code can no longer use it.") },
                            confirmButton = {
                                TextButton(colors = lipaTextButtonColors(), onClick = {
                                    confirmDeleteKind = null
                                    openCode = null
                                    deletePaymentDestination(kind)
                                }) { Text("Delete", color = Expense) }
                            },
                            dismissButton = {
                                TextButton(colors = lipaTextButtonColors(), onClick = { confirmDeleteKind = null }) { Text("Cancel") }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(Space.block))
                    Spacer(modifier = Modifier.height(Space.section))
                    if (!editing) {
                        // ---- My codes: one list, Payments then Socials (same as iOS) ----
                        val socialSaved = remember(socialRevision) {
                            SocialLink.Platform.entries.mapNotNull { platform ->
                                prefs.socialHandle(platform.storageKey)?.let { platform to it }
                            }
                        }
                        val contactSaved = remember(socialRevision) { prefs.socialContactCard() != null }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scroll),
                            verticalArrangement = Arrangement.spacedBy(22.dp)
                        ) {
                            if (paymentSlides.isEmpty()) {
                                // First visit: say what a code is, then offer the three kinds as choices.
                                GetPaidIntro(walletLabel)
                            }
                            CodeSection(if (paymentSlides.isEmpty()) "Where money goes" else "Payments") {
                                paymentSlides.forEachIndexed { index, slide ->
                                    CodeRow(
                                        icon = { RowIcon(kindIcon(slide.kind)) },
                                        title = kindTitle(slide.kind),
                                        detail = "Ends in " + slide.link.identifier.takeLast(2)
                                    ) {
                                        applyPaymentSlide(slide)
                                        requestMode = RequestQrMode.Payments
                                        openCode = OpenCode.Payment(slide.kind)
                                    }
                                    if (index < paymentSlides.lastIndex || unsetPaymentKinds.isNotEmpty()) RowDivider()
                                }
                                unsetPaymentKinds.forEachIndexed { index, kind ->
                                    AddRow(
                                        icon = kindIcon(kind),
                                        title = kindTitle(kind),
                                        detail = kindHint(kind, walletLabel)
                                    ) {
                                        requestMode = RequestQrMode.Payments
                                        startAddPayment(kind)
                                    }
                                    if (index < unsetPaymentKinds.lastIndex) RowDivider()
                                }
                            }
                            CodeSection("Socials") {
                                fun openSocial(key: String) {
                                    requestMode = RequestQrMode.Socials
                                    socialPlatformKey = key
                                    prefs.socialPlatformKey = key
                                    prefs.requestQrMode = "socials"
                                    openCode = OpenCode.Social(key)
                                }
                                val canAddSocial = unsetSocialPlatforms.isNotEmpty() || contactUnset
                                if (contactSaved) {
                                    CodeRow(
                                        icon = { ContactBrandMark(size = RowIconSize) },
                                        title = "Contact",
                                        detail = "Your contact card"
                                    ) { openSocial(ContactCard.STORAGE_KEY) }
                                    if (socialSaved.isNotEmpty() || canAddSocial) RowDivider()
                                }
                                socialSaved.forEachIndexed { index, (platform, handle) ->
                                    CodeRow(
                                        icon = { SocialBrandMark(platform = platform, size = RowIconSize) },
                                        title = platform.label,
                                        detail = when {
                                            // WhatsApp is a phone number: last two digits, like payments.
                                            platform == SocialLink.Platform.entries.first() ->
                                                "Ends in " + handle.takeLast(2)
                                            recordingPrivacy -> "@••••"
                                            // First two letters: enough to tell accounts apart.
                                            else -> "@" + handle.removePrefix("@").take(2) + "•••"
                                        }
                                    ) { openSocial(platform.storageKey) }
                                    if (index < socialSaved.lastIndex || canAddSocial) RowDivider()
                                }
                                if (canAddSocial) {
                                    AddRow(
                                        icon = Icons.Outlined.PersonAdd,
                                        title = "Add a social",
                                        detail = "WhatsApp, Instagram and more"
                                    ) { addSocialOpen = true }
                                }
                                if (addSocialOpen) {
                                    // A sheet of logos, not a text menu: easier to find your app at a glance.
                                    BottomUpSheet(onDismiss = { addSocialOpen = false }) { close ->
                                        val choices = buildList {
                                            if (contactUnset) add(null)
                                            addAll(unsetSocialPlatforms)
                                        }
                                        Text(
                                            "Add a social",
                                            style = HomeType.section,
                                            color = Ink,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            "People scan it to find you there.",
                                            style = HomeType.caption,
                                            color = Mute,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 16.dp)
                                        )
                                        choices.chunked(3).forEach { row ->
                                            Row(modifier = Modifier.fillMaxWidth()) {
                                                row.forEach { platform ->
                                                    SocialChoice(
                                                        platform = platform,
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        close {
                                                            addSocialOpen = false
                                                            if (platform == null) {
                                                                pendingContactAdd = true
                                                                openSocial(ContactCard.STORAGE_KEY)
                                                            } else {
                                                                pendingSocialAdd = platform
                                                                openSocial(platform.storageKey)
                                                            }
                                                        }
                                                    }
                                                }
                                                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        // A tapped social opens its code sheet right here, over the list.
                        if (openCode is OpenCode.Social) {
                            Socials(direct = true)
                        }
                        // A tapped payment opens the same way: a sheet over the list.
                        if (openCode is OpenCode.Payment && paymentsQrReady) {
                            // Same shape as a receipt: floating card, sized to what it shows, one action row.
                            BottomUpSheet(onDismiss = { goBack() }) { close ->
                                val payLink = link
                                val title = kindTitle(collectKind)
                                fun copyLink() {
                                    notice = if (context.copyPlainText("LipaBill pay link", payLink.shareUrl)) {
                                        "Link copied"
                                    } else {
                                        "Couldn’t copy right now"
                                    }
                                }
                                    RequestQrSlideCard(
                                        slide = RequestQrSlide.Payment(collectKind, payLink, anyAppPayload(collectKind)),
                                        mark = mark,
                                        onCopy = { copyLink() }
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = destinationCaption(
                                                collectKind,
                                                payQrFixed || anyAppPayload(collectKind) != null,
                                                payLink,
                                                revealed = revealDetails,
                                                amount = amount
                                            ),
                                            style = HomeType.body,
                                            color = Mute,
                                            textAlign = TextAlign.Center
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .clickable(onClickLabel = if (revealDetails) "Hide details" else "Show details") {
                                                    revealDetails = !revealDetails
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                if (revealDetails) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (revealDetails) "Hide details" else "Show details",
                                                tint = AccentText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    // "Ask for an amount" until tapped; then a field with ✕ back to any amount.
                                    if (askingAmount || amountText.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(28.dp))
                                                .background(CardWhite)
                                                .border(1.dp, if (amountFocused) Accent else Hairline, RoundedCornerShape(28.dp))
                                                .padding(start = 18.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("KES", style = HomeType.label, color = Mute, fontWeight = FontWeight.SemiBold)
                                            BasicTextField(
                                                    value = amountText,
                                                    onValueChange = { next -> amountText = sanitizeWholeShillings(next) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(start = 10.dp)
                                                        .onFocusChanged { amountFocused = it.isFocused },
                                                    textStyle = HomeType.sheetInput.copy(color = Ink),
                                                    singleLine = true,
                                                    // The phone's own number pad (My codes doesn't use the in-app one).
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                                    cursorBrush = SolidColor(Accent),
                                                    decorationBox = { inner ->
                                                        Box(contentAlignment = Alignment.CenterStart) {
                                                            if (amountText.isEmpty()) {
                                                                Text("Amount", style = HomeType.sheetInput, color = Mute)
                                                            }
                                                            inner()
                                                        }
                                                    }
                                                )
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clickable(onClickLabel = "Any amount") {
                                                        amountText = ""
                                                        askingAmount = false
                                                        amountFocused = false
                                                        focusManager.clearFocus(force = true)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Filled.Cancel, contentDescription = "Any amount", tint = Mute, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(28.dp))
                                                .background(CardWhite)
                                                .border(1.dp, Hairline, RoundedCornerShape(28.dp))
                                                .clickable(onClickLabel = "Ask for an amount") {
                                                    askingAmount = true
                                                    amountFocused = true
                                                },
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Ask for an amount", style = HomeType.label, color = Ink, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    if (anyAppTill && collectKind == PayLink.Kind.TILL) {
                                        AnyAppTillRow(
                                            days = anyAppDays,
                                            onDays = { next ->
                                                anyAppDays = next
                                                prefs.interopQrValidDays = next
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(Space.block))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Button(
                                            onClick = {
                                                if (!context.sharePlainText("Share link", payLink.shareMessage)) {
                                                    notice = "Couldn’t share right now"
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                                            contentPadding = PaddingValues(horizontal = 10.dp)
                                        ) {
                                            Icon(Icons.Outlined.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Share code", style = HomeType.rowTitle, maxLines = 1)
                                        }
                                        ReceiptIconButton(label = "Copy link", icon = Icons.Outlined.ContentCopy, onClick = { copyLink() })
                                        // Edit / same code / delete: kept off the main row so Delete is never a stray tap.
                                        Box {
                                            ReceiptIconButton(label = "More options", icon = Icons.Outlined.MoreHoriz, onClick = { moreOpen = true })
                                                CodeMenu(expanded = moreOpen, onDismiss = { moreOpen = false }) {
                                                CodeMenuItem("Edit", Icons.Outlined.Edit) {
                                                    moreOpen = false
                                                    close {}
                                                    collectKindBeforeEdit = collectKind
                                                    val (primary, account) = draftsForKind(collectKind, blankIfUnset = false)
                                                    setPaymentDrafts(primary, account)
                                                    editing = true
                                                    amountFocused = false
                                                }
                                                if (!(anyAppTill && collectKind == PayLink.Kind.TILL)) {
                                                    CodeMenuItem(
                                                        "Same code every day",
                                                        Icons.Outlined.Autorenew,
                                                        trailing = {
                                                            Switch(
                                                                checked = payQrFixed,
                                                                onCheckedChange = null,
                                                                colors = SwitchDefaults.colors(checkedTrackColor = Accent),
                                                                modifier = Modifier.scale(0.8f)
                                                            )
                                                        }
                                                    ) {
                                                        val next = !payQrFixed
                                                        payQrFixed = next
                                                        prefs.payQrFixed = next
                                                    }
                                                }
                                                CodeMenuItem("Delete", Icons.Outlined.Delete, destructive = true) {
                                                    moreOpen = false
                                                    confirmDeleteKind = collectKind
                                                }
                                            }
                                        }
                                    }
                            }
                        }
                    } else if (socialsEmpty) {
                        Socials(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scroll),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    if (requestMode == RequestQrMode.Socials) {
                        Socials()
                    } else {
                        when {
                            editing -> {
                                val kindTitle = when (collectKind) {
                                    PayLink.Kind.PHONE -> "Phone"
                                    PayLink.Kind.TILL -> "Till"
                                    PayLink.Kind.PAYBILL -> "Paybill"
                                }
                                Text(
                                    text = when {
                                        paymentSlides.any { it.kind == collectKind } ->
                                            "Edit $kindTitle"
                                        else -> "Add $kindTitle"
                                    },
                                    style = HomeType.greeting,
                                    color = Ink,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = when (collectKind) {
                                        PayLink.Kind.PHONE ->
                                            "Enter the mobile money number that should receive payments."
                                        PayLink.Kind.TILL ->
                                            "Enter the Buy Goods till that should receive payments."
                                        PayLink.Kind.PAYBILL ->
                                            "Enter the paybill and account that should receive payments."
                                    },
                                    style = HomeType.body,
                                    color = Mute,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                                Spacer(modifier = Modifier.height(Space.block))
                                EditableSheetField(
                                        editor = primaryEditor,
                                        onText = { next ->
                                            draftPrimary = next
                                            fieldError = null
                                        },
                                        placeholder = when (collectKind) {
                                            PayLink.Kind.PHONE -> "Mobile money number"
                                            PayLink.Kind.TILL -> "Till number"
                                            PayLink.Kind.PAYBILL -> "Paybill number"
                                        },
                                        sanitize = when (collectKind) {
                                            PayLink.Kind.PHONE -> ::sanitizePayPhone
                                            else -> ::sanitizeDigits
                                        },
                                        onFocused = { primaryFocused = it },
                                        // The phone's own keyboard: dial pad for a number, digits for a till or paybill.
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = if (collectKind == PayLink.Kind.PHONE) KeyboardType.Phone else KeyboardType.Number,
                                            imeAction = if (collectKind == PayLink.Kind.PAYBILL) ImeAction.Next else ImeAction.Done,
                                            autoCorrectEnabled = false
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                            onDone = { focusManager.clearFocus() }
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                if (collectKind == PayLink.Kind.PAYBILL) {
                                    Spacer(modifier = Modifier.height(Space.gap))
                                    EditableSheetField(
                                            editor = accountEditor,
                                            onText = { next ->
                                                draftAccount = next
                                                fieldError = null
                                            },
                                            placeholder = "Account number",
                                            sanitize = ::sanitizePayAccount,
                                            onFocused = { accountFocused = it },
                                            // Account codes are often letters and digits.
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Ascii,
                                                capitalization = KeyboardCapitalization.Characters,
                                                imeAction = ImeAction.Done,
                                                autoCorrectEnabled = false
                                            ),
                                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                }
                                Text(
                                    text = fieldError ?: when (collectKind) {
                                        PayLink.Kind.PHONE -> "From your payment SIM, or type it in. Stays on this phone."
                                        PayLink.Kind.TILL -> "Buy Goods till that should receive the money."
                                        PayLink.Kind.PAYBILL -> "Paybill and account that should receive the money."
                                    },
                                    style = HomeType.caption,
                                    color = if (fieldError != null) Debit else Mute,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, top = 8.dp)
                                )
                                Spacer(modifier = Modifier.height(Space.block))
                                AccentWideButton(onClick = ::saveDestination) {
                                    Text("Save", style = HomeType.rowTitle)
                                }
                                if (paymentSlides.isNotEmpty()) {
                                    Text(
                                        text = "Cancel",
                                        style = HomeType.rowTitle,
                                        color = Mute,
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .clickable(onClick = ::cancelPaymentEdit)
                                            .padding(vertical = 10.dp)
                                    )
                                }
                            }
                            paymentSlides.isEmpty() -> {
                                RequestEmptyState(
                                    icon = {
                                        Icon(
                                            Icons.Outlined.Payments,
                                            contentDescription = null,
                                            tint = AccentText,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    },
                                    title = "Get paid with a QR",
                                    body = "Add a $walletLabel phone, till, or paybill. Each wallet has its own code.",
                                    cta = "Add payment details",
                                    onCta = ::startAddPayment
                                )
                            }
                            else -> {
                                // Safety net: recover instead of rendering a blank page.
                                LaunchedEffect(Unit) {
                                    if (paymentSlides.isNotEmpty()) {
                                        applyPaymentSlide(paymentSlides.first())
                                    } else {
                                        cancelPaymentEdit()
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(Space.section))
                    }
                    }
                }
            }
            // My codes uses the phone's own keyboard; the screen lifts above it (imePadding).
        }
        if (addDialExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { addDialExpanded = false }
            )
        }
        }
    }

}

private fun hasDestination(
    kind: PayLink.Kind,
    simPhone: String?,
    phone: String,
    till: String,
    bill: String,
    account: String,
    phoneHidden: Boolean = false
): Boolean = when (kind) {
    PayLink.Kind.PHONE ->
        !phoneHidden && (!simPhone.isNullOrBlank() || phone.isNotBlank())
    PayLink.Kind.TILL -> till.isNotBlank()
    PayLink.Kind.PAYBILL -> bill.isNotBlank() && account.isNotBlank()
}

private fun destinationCaption(
    kind: PayLink.Kind,
    fixed: Boolean,
    link: PayLink.Target,
    revealed: Boolean = true,
    amount: Long? = null
): String {
    val where = if (revealed) {
        when (kind) {
            PayLink.Kind.PHONE, PayLink.Kind.TILL -> link.identifier
            PayLink.Kind.PAYBILL -> "${link.identifier} · Acc ${link.account}"
        }
    } else {
        // Last two digits only: you know which number it is without showing it.
        "${kindTitle(kind)} •••• ${link.identifier.takeLast(2)}"
    }
    val parts = buildList {
        add(where)
        if (amount != null && amount > 0L) add("KES " + String.format(java.util.Locale.US, "%,d", amount))
        add(if (fixed) "same code every day" else "new code daily")
    }
    return parts.joinToString(" · ")
}

private fun kindTitle(kind: PayLink.Kind): String = when (kind) {
    PayLink.Kind.PHONE -> "Phone"
    PayLink.Kind.TILL -> "Till"
    PayLink.Kind.PAYBILL -> "Paybill"
}

/** Same pictures as iOS (`iphone`, `cart`, `doc.text`) so both apps read alike. */
private fun kindIcon(kind: PayLink.Kind): ImageVector = when (kind) {
    PayLink.Kind.PHONE -> Icons.Outlined.PhoneIphone
    PayLink.Kind.TILL -> Icons.Outlined.ShoppingCart
    PayLink.Kind.PAYBILL -> Icons.Outlined.Description
}

/** Which code is open on its own screen; null shows the list. */
private sealed interface OpenCode {
    data class Payment(val kind: PayLink.Kind) : OpenCode
    data class Social(val key: String) : OpenCode
}

/** A titled group card ("Payments", "Socials"), same as iOS `CodeSection`. */
@Composable
private fun CodeSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title.uppercase(),
            style = HomeType.caption,
            color = Mute,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 16.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(CardWhite),
            content = content
        )
    }
}

/*
 * Every row in My codes has the same shape: a 40dp rounded-square tile, a title, a muted
 * second line, then one trailing hint. The tile matches the social brand marks (28% corners),
 * so payment, social and add rows line up in one column.
 */
private val RowIconSize = 40.dp
private val RowTileShape = RoundedCornerShape(RowIconSize * 0.28f)
private val RowStartInset = 16.dp + RowIconSize + 14.dp

@Composable
private fun CodeListRow(
    onClick: () -> Unit,
    onClickLabel: String,
    tile: @Composable () -> Unit,
    title: String,
    titleColor: Color,
    detail: String?,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClickLabel = onClickLabel, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(RowIconSize), contentAlignment = Alignment.Center) { tile() }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = HomeType.rowTitle, color = titleColor, fontWeight = FontWeight.SemiBold)
            if (detail != null) {
                Text(detail, style = HomeType.caption, color = Mute, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

/** One saved code: tile, name, masked detail, QR hint. Opens the code. */
@Composable
private fun CodeRow(icon: @Composable () -> Unit, title: String, detail: String, onClick: () -> Unit) {
    CodeListRow(
        onClick = onClick,
        onClickLabel = "Show the code",
        tile = icon,
        title = title,
        titleColor = Ink,
        detail = detail
    ) {
        Icon(
            Icons.Outlined.QrCode2,
            contentDescription = null,
            tint = Mute,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(RowIconSize)
            .clip(RowTileShape)
            .background(SoftBlue),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = AccentText, modifier = Modifier.size(20.dp))
    }
}

/** One line under "Add …" so a first-time user knows which kind fits them. */
private fun kindHint(kind: PayLink.Kind, walletLabel: String): String = when (kind) {
    PayLink.Kind.PHONE -> "Your own $walletLabel number"
    PayLink.Kind.TILL -> "Buy Goods, for a shop or stall"
    PayLink.Kind.PAYBILL -> "Business number and account"
}

/** Shown above the choices until the first payment code is saved. */
@Composable
private fun GetPaidIntro(walletLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardWhite)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SoftBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.QrCode2,
                contentDescription = null,
                tint = AccentText,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Get paid by QR",
                style = HomeType.rowTitle,
                color = Ink,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "People scan your code to send you money on $walletLabel. Nobody has to type your number.",
                style = HomeType.caption,
                color = Mute,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** One logo in the Add a social sheet; null is the contact card. */
@Composable
private fun SocialChoice(platform: SocialLink.Platform?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = platform?.label ?: "Contact"
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Add $label", onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (platform == null) {
            ContactBrandMark(size = 48.dp)
        } else {
            SocialBrandMark(platform = platform, size = 48.dp)
        }
        Text(
            label,
            style = HomeType.caption,
            color = Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/** Something not set up yet: outlined tile with what it is, a hint, and an "Add" pill. */
@Composable
private fun AddRow(icon: ImageVector, title: String, detail: String? = null, onClick: () -> Unit) {
    CodeListRow(
        onClick = onClick,
        onClickLabel = "Add ${title.lowercase()}",
        tile = {
            Box(
                modifier = Modifier
                    .size(RowIconSize)
                    .clip(RowTileShape)
                    .border(1.dp, Hairline, RowTileShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Mute, modifier = Modifier.size(20.dp))
            }
        },
        title = title,
        titleColor = Ink,
        detail = detail
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(SoftBlue)
                .padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = AccentText, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add", style = HomeType.caption, color = AccentText, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = Hairline, modifier = Modifier.padding(start = RowStartInset))
}

private fun String.toPayKind(): PayLink.Kind = when (lowercase()) {
    "till" -> PayLink.Kind.TILL
    "paybill" -> PayLink.Kind.PAYBILL
    else -> PayLink.Kind.PHONE
}

private fun PayLink.Kind.storageKey(): String = when (this) {
    PayLink.Kind.PHONE -> "phone"
    PayLink.Kind.TILL -> "till"
    PayLink.Kind.PAYBILL -> "paybill"
}

/** SIM number for the Request wallet in focus (not every active MNO). */
private fun Context.walletSimPhone(
    wallet: PaymentWallet?,
    preferredSubscriptionId: Int
): String? {
    val region = wallet?.region
        ?: (applicationContext as? LipaBillApp)?.securePreferences?.appRegion
        ?: com.lipabill.app.data.model.ActiveRegion.current
    val lines = SimLineHelper.listActiveLines(this, region)
    val line = when {
        wallet != null -> lines.firstOrNull { it.payWalletFor(region) == wallet }
        else -> SimLineHelper.payLine(region, lines, preferredSubscriptionId)
    } ?: return null
    return PayLink.canonicalPhone(line.numberHint)
}

/** Testing only: says the Till QR is the any-app kind, and sets how long it stays valid. */
@Composable
private fun AnyAppTillRow(days: Int, onDays: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = { d: Int -> if (d == 0) "No end date" else if (d == 1) "Valid today only" else "Valid for $d days" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardWhite)
            .clickable(onClickLabel = "Change how long the code works") { open = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Any app can scan this code (testing)",
                style = HomeType.caption.copy(fontWeight = FontWeight.SemiBold),
                color = Ink
            )
            Text(
                text = label(days) + ". Only LipaBill checks the end date.",
                style = HomeType.caption,
                color = Mute
            )
        }
        Box {
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = Ink)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (option in listOf(0, 1, 7, 30)) {
                    DropdownMenuItem(
                        text = { Text(label(option), style = HomeType.body) },
                        onClick = {
                            open = false
                            onDays(option)
                        }
                    )
                }
            }
        }
    }
}
