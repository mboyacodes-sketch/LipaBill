package com.lipabill.app.ui.pay

import androidx.compose.ui.semantics.clearAndSetSemantics
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.ussd.PaymentWallet
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.outlined.QrCodeScanner
import com.lipabill.app.ui.send.SendSearchResultsOverlay
import com.lipabill.app.ui.send.SendSearchMatch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.lipabill.app.R
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.parser.sanitizeAccountNumber
import com.lipabill.app.data.repository.MerchantHit
import com.lipabill.app.ui.LipaFilterChip
import com.lipabill.app.ui.payment.MoneySheetWalletBlock
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.permissions.paymentAccessDirective
import com.lipabill.app.ui.sheet.EditableSheetField
import com.lipabill.app.ui.sheet.InAppKeyboard
import com.lipabill.app.ui.sheet.MoneyReviewSheet
import com.lipabill.app.ui.sheet.rememberPayCategorySession
import com.lipabill.app.ui.sheet.MoneySheetScaffold
import com.lipabill.app.ui.sheet.SheetTextEditor
import com.lipabill.app.ui.sheet.expandedSheetDialog
import com.lipabill.app.ui.sheet.rememberMoneyFlowChrome
import com.lipabill.app.ui.sheet.rememberMoneySheetAccess
import com.lipabill.app.ui.sheet.rememberPhoneContactPicker
import com.lipabill.app.ui.sheet.rememberSheetEditor
import com.lipabill.app.ui.sheet.runMoneySheetPrimaryCta
import com.lipabill.app.ui.sheet.sheetName
import com.lipabill.app.ui.sheet.themedComposeView
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Income
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.InterceptSystemIme
import com.lipabill.app.ui.util.formatMoneyInputLabel
import com.lipabill.app.ui.util.hideKeyboard
import com.lipabill.app.ui.util.opensOnDigitKeys
import com.lipabill.app.ui.util.sanitizeSheetLine
import com.lipabill.app.viewmodel.PayMethod
import com.lipabill.app.viewmodel.payMethodsFor
import com.lipabill.app.viewmodel.PayMoneyViewModel
import com.lipabill.app.viewmodel.TransactionListViewModel
import com.lipabill.app.viewmodel.sheetBalance
import com.lipabill.app.viewmodel.WalletAccount

private enum class PayFocusedField {
    Merchant,
    Account,
    Pochi
}

class PayMoneyBottomSheetFragment : BottomSheetDialogFragment() {

    interface Host {
        fun onPaySheetConfirm()
        /** "Scan a QR instead" from the destination step (Kenya M-Pesa only). */
        fun onPayScanRequested() {}
    }

    private val payVm: PayMoneyViewModel by activityViewModels()
    private val listVm: TransactionListViewModel by activityViewModels()

    private val host: Host?
        get() = activity as? Host

    /** Scan and consent dismiss the sheet without wiping the typed payment. */
    var keepSessionOnDismiss: Boolean = false

    override fun getTheme(): Int = R.style.Theme_LipaBill_BottomSheetDialog

    override fun onCreateDialog(savedInstanceState: Bundle?) = expandedSheetDialog()

    override fun onDismiss(dialog: android.content.DialogInterface) {
        if (!keepSessionOnDismiss) payVm.resetSession()
        keepSessionOnDismiss = false
        super.onDismiss(dialog)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = themedComposeView {
        PayMoneySheetContent(
            payVm = payVm,
            listVm = listVm,
            onConfirm = {
                // Keep sheet state until dial starts — dismiss resets the VM.
                host?.onPaySheetConfirm()
            },
            onScanQr = {
                keepSessionOnDismiss = true
                dismissAllowingStateLoss()
                host?.onPayScanRequested()
            }
        )
    }

    companion object {
        const val TAG = "pay_money_sheet"
        fun newInstance() = PayMoneyBottomSheetFragment()
    }
}

@Composable
fun PayMoneySheetContent(
    payVm: PayMoneyViewModel,
    listVm: TransactionListViewModel,
    onConfirm: () -> Unit,
    onScanQr: () -> Unit = {}
) {
    val state by payVm.uiState.collectAsStateWithLifecycle()
    val scanAvailable = listVm.uiState.collectAsStateWithLifecycle().value.showScanPay
    val homeBalance by listVm.latestBalance.collectAsStateWithLifecycle()
    val walletBalances by listVm.walletBalances.collectAsStateWithLifecycle()
    // The balance of the wallet this sheet will dial (e.g. Airtel on a dual-SIM phone).
    val shownBalance = sheetBalance(state.activeWallet, walletBalances, homeBalance)
    var showConfirm by remember { mutableStateOf(false) }
    // Scan sits inside the number field, where people look when they have a code in front of them.
    val showScan = scanAvailable && state.activeWallet == PaymentWallet.SAFARICOM_MPESA
    var focusedField by remember { mutableStateOf<PayFocusedField?>(null) }
    var amountFocused by remember { mutableStateOf(false) }
    var editingDestination by remember {
        mutableStateOf(!payVm.consumeResumeOnAmountStep())
    }
    // Saved businesses and people show only while typing, never after one is picked.
    var suggesting by remember { mutableStateOf(false) }
    var fillNote by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val sheetAccess = rememberMoneySheetAccess { payVm.refreshGates() }
    val paymentBlock = sheetAccess.block
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val merchantEditor = rememberSheetEditor(state.merchantQuery)
    val accountEditor = rememberSheetEditor(state.accountNumber)
    val pochiEditor = rememberSheetEditor(state.pochiQuery)
    val onAmountStep = !editingDestination && state.detailsValid

    LaunchedEffect(Unit) {
        payVm.refreshGates()
        if (payVm.currentState().method == null) {
            payVm.selectMethod(PayMethod.PAYBILL)
        }
        if (!editingDestination && payVm.currentState().detailsValid) {
            amountFocused = true
        }
    }

    fun dismissTextKeyboard() {
        focusedField = null
        suggesting = false
        focusManager.clearFocus(force = true)
        hideKeyboard(focusManager, keyboard)
    }

    fun focusAmount() {
        dismissTextKeyboard()
        editingDestination = false
        amountFocused = true
    }

    fun editDestination() {
        amountFocused = false
        editingDestination = true
        payVm.setAmountInput("")
    }

    val pickPhoneContact = rememberPhoneContactPicker(
        onPicked = { contact ->
            payVm.selectPochiContact(contact)
            focusAmount()
        },
        onRejected = { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    )

    /**
     * A copied payment message fills Paybill, account, and amount.
     * A normal paste stays in the field and can be edited.
     */
    fun claimPaybillPaste(raw: String): Boolean {
        if (!payVm.applyPaybillPaste(raw)) return false
        suggesting = false
        fillNote = "Paybill details filled from your paste"
        if (payVm.consumeResumeOnAmountStep()) {
            focusAmount()
        } else {
            dismissTextKeyboard()
        }
        return true
    }

    fun noteFromMerchant(hit: MerchantHit): String {
        val name = hit.paybillChipName()
        return when (hit.type) {
            TransactionType.PAYBILL ->
                "Paybill $name filled. Enter the account for this payment."
            else ->
                "Till details filled from your last $name payment"
        }
    }

    fun pushField(field: PayFocusedField, text: String) {
        suggesting = field != PayFocusedField.Account
        when (field) {
            PayFocusedField.Merchant -> payVm.setMerchantQuery(text)
            PayFocusedField.Account -> payVm.setAccountNumber(text)
            PayFocusedField.Pochi -> payVm.setPochiQuery(text)
        }
    }

    fun editorFor(field: PayFocusedField?): SheetTextEditor? = when (field) {
        PayFocusedField.Merchant -> merchantEditor
        PayFocusedField.Account -> accountEditor
        PayFocusedField.Pochi -> pochiEditor
        null -> null
    }

    fun sanitizeFor(field: PayFocusedField?): (String) -> String =
        if (field == PayFocusedField.Account) ::sanitizeAccountNumber else ::sanitizeSheetLine

    fun onFieldFocus(field: PayFocusedField): (Boolean) -> Unit = { focused ->
        if (focused) {
            amountFocused = false
            focusedField = field
            if (field == PayFocusedField.Account) suggesting = false
        } else if (focusedField == field) {
            focusedField = null
        }
    }

    val paybillNumber = state.businessNumber.takeIf { it.isNotBlank() }
    val paybillAccount = state.accountNumber.takeIf { it.isNotBlank() }
    val paybillName = paybillNumber?.let { number ->
        state.merchantHits.firstOrNull { it.identifier == number }
            ?.displayName
            ?.takeUnless { it.isPaybillPlaceholder(number) }
    }
    val selectedName = when (state.method) {
        PayMethod.PAYBILL -> paybillName ?: paybillNumber ?: state.merchantQuery.ifBlank { null }
        PayMethod.TILL -> state.merchantQuery.ifBlank { state.tillNumber }.ifBlank { null }
        PayMethod.POCHI -> state.selectedPochi?.let { it.name ?: it.normalizedPhone }
            ?: state.pochiQuery.ifBlank { null }
        null -> null
    }
    val selectedSubtitle = when (state.method) {
        PayMethod.PAYBILL -> when {
            paybillNumber == null -> null
            paybillName != null && paybillAccount != null -> "$paybillNumber · $paybillAccount"
            paybillAccount != null -> paybillAccount
            else -> ""
        }
        PayMethod.TILL -> state.tillNumber.takeIf { it.isNotBlank() }?.let { "Till $it" }
        PayMethod.POCHI -> state.selectedPochi?.normalizedPhone
            ?: state.pochiQuery.takeIf { it.any { c -> c.isDigit() } }
        null -> null
    }

    val chrome = rememberMoneyFlowChrome(
        amountInput = state.amountInput,
        amountValid = state.amountValid,
        detailsValid = state.detailsValid,
        canConfirm = state.canPay,
        dialStarted = state.dialStarted,
        statusMessage = state.statusMessage,
        detailsGuidance = state.guidanceMessage,
        balance = shownBalance,
        paymentBlock = paymentBlock,
        blockedDirective = paymentBlock?.let { paymentAccessDirective(sheetAccess.missing) },
        confirmLabel = "Pay now",
        fulizaCoversShortfall = true,
        onAmountStep = onAmountStep
    )
    val pendingAmount = chrome.pendingAmount
    val showDestinationEditor = editingDestination || !state.detailsValid

    val matches = if (!showDestinationEditor || !suggesting) {
        emptyList()
    } else {
        when (state.method) {
            PayMethod.PAYBILL, PayMethod.TILL ->
                if (state.merchantQuery.isBlank() ||
                    (state.method == PayMethod.PAYBILL && state.businessNumber.length >= 5)
                ) {
                    emptyList()
                } else {
                    state.merchantHits.take(5).mapIndexed { i, hit ->
                        SendSearchMatch(
                            id = i.toLong(),
                            name = if (state.method == PayMethod.PAYBILL) {
                                hit.paybillChipName()
                            } else {
                                hit.displayName
                            },
                            phone = "",
                            sentThisMonth = 0,
                            detail = if (state.method == PayMethod.PAYBILL) {
                                "Paybill ${hit.identifier}"
                            } else {
                                "Till ${hit.identifier}"
                            }
                        )
                    }
                }
            PayMethod.POCHI ->
                if (state.pochiQuery.isBlank()) {
                    emptyList()
                } else {
                    state.pochiContacts.take(5).mapIndexed { i, contact ->
                        SendSearchMatch(i.toLong(), contact.sheetName(), contact.normalizedPhone, 0)
                    }
                }
            null -> emptyList()
        }
    }
    val pickMatch: (SendSearchMatch) -> Unit = { match ->
        val index = match.id.toInt()
        when (state.method) {
            PayMethod.PAYBILL, PayMethod.TILL -> state.merchantHits.getOrNull(index)?.let { hit ->
                payVm.selectMerchant(hit)
                fillNote = noteFromMerchant(hit)
                if (state.method == PayMethod.TILL) focusAmount() else dismissTextKeyboard()
            }
            PayMethod.POCHI -> state.pochiContacts.getOrNull(index)?.let { contact ->
                payVm.selectPochiContact(contact)
                fillNote = null
                focusAmount()
            }
            null -> Unit
        }
    }
    val density = LocalDensity.current
    var searchFieldHeightPx by remember { mutableIntStateOf(0) }

    MoneySheetScaffold(
        balance = shownBalance,
        balanceCaption = state.activeWallet?.let { "${it.badge} available" }
            ?: WalletAccount.MPESA.balanceCaption,
        balancePrefix = state.activeWallet?.badge ?: WalletAccount.MPESA.balancePrefix,
        pendingDeduction = pendingAmount.takeIf { onAmountStep },
        selectedName = selectedName ?: "Choose merchant",
        selectedSubtitle = selectedSubtitle ?: state.method.labelOrPick(),
        amountDisplay = formatMoneyInputLabel(state.amountInput),
        amountInput = state.amountInput,
        selectedSelected = state.detailsValid && !showDestinationEditor,
        recipientsHeader = "Payment",
        showKeypad = false,
        showRecipients = showDestinationEditor,
        showRecipientsHeader = false,
        showAmountKeypad = amountFocused && onAmountStep,
        detailsHeader = {
            MoneySheetWalletBlock(
                title = "Pay",
                region = state.region,
                eligibleLines = state.eligiblePayLines,
                selectedSubscriptionId = state.selectedSubscriptionId,
                activeWallet = state.activeWallet,
                missingMessage = state.missingPaySimMessage,
                onSelect = payVm::selectPayLine,
                requiresExplicitPick = state.requiresExplicitLinePick,
                explicitPickMessage = state.explicitLinePickMessage,
                sessionPickedSubscriptionId = state.sessionPickedSubscriptionId,
                showPicker = !state.needsPhoneStatePermission,
                balances = walletBalances
            )
        },
        recipientsContent = {
            if (showDestinationEditor) {
                MethodSegmentedRow(
                    methods = payMethodsFor(state.activeWallet),
                    selected = state.method,
                    onSelect = {
                        dismissTextKeyboard()
                        amountFocused = false
                        editingDestination = true
                        fillNote = null
                        payVm.selectMethod(it)
                    }
                )
            }
        },
        extraAboveKeypad = {
            InterceptSystemIme {
                Box(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.section)) {
                    if (showDestinationEditor) {
                        when (state.method) {
                            PayMethod.PAYBILL -> {
                                PayLabeledField(
                                    label = "Business name or number",
                                    modifier = Modifier.onSizeChanged { searchFieldHeightPx = it.height }
                                ) {
                                    EditableSheetField(
                                        editor = merchantEditor,
                                        onText = {
                                            suggesting = true
                                            fillNote = null
                                            payVm.setMerchantQuery(it)
                                        },
                                        placeholder = "Business name or number",
                                        trailingIcon = if (showScan) {
                                            { PayScanButton(onClick = onScanQr) }
                                        } else null,
                                        onBulkText = ::claimPaybillPaste,
                                        onFocused = onFieldFocus(PayFocusedField.Merchant)
                                    )
                                }
                                PayLabeledField(label = "Account number") {
                                    EditableSheetField(
                                        editor = accountEditor,
                                        onText = {
                                            fillNote = null
                                            payVm.setAccountNumber(it)
                                        },
                                        placeholder = "Account number",
                                        enabled = state.businessNumber.length >= 5,
                                        sanitize = ::sanitizeAccountNumber,
                                        onBulkText = ::claimPaybillPaste,
                                        onFocused = onFieldFocus(PayFocusedField.Account)
                                    )
                                }
                                if (state.businessNumber.length >= 5 && state.priorAccounts.isNotEmpty()) {
                                    PayPriorAccounts(
                                        accounts = state.priorAccounts,
                                        selected = state.accountNumber,
                                        onSelect = { account ->
                                            fillNote = null
                                            payVm.setAccountNumber(account)
                                            accountEditor.overwrite(account)
                                        }
                                    )
                                }
                            }
                            PayMethod.TILL -> {
                                PayLabeledField(
                                    label = "Business name or till number",
                                    modifier = Modifier.onSizeChanged { searchFieldHeightPx = it.height }
                                ) {
                                    EditableSheetField(
                                        editor = merchantEditor,
                                        onText = {
                                            suggesting = true
                                            fillNote = null
                                            payVm.setMerchantQuery(it)
                                        },
                                        placeholder = "Business name or till number",
                                        trailingIcon = if (showScan) {
                                            { PayScanButton(onClick = onScanQr) }
                                        } else null,
                                        onFocused = onFieldFocus(PayFocusedField.Merchant)
                                    )
                                }
                            }
                            PayMethod.POCHI -> {
                                PayLabeledField(
                                    label = "Name or phone number",
                                    modifier = Modifier.onSizeChanged { searchFieldHeightPx = it.height }
                                ) {
                                    EditableSheetField(
                                        editor = pochiEditor,
                                        onText = {
                                            suggesting = true
                                            fillNote = null
                                            payVm.setPochiQuery(it)
                                        },
                                        placeholder = "Name or phone number",
                                        trailingIcon = {
                                            TextButton(
    colors = lipaTextButtonColors(),
                                                onClick = {
                                                    dismissTextKeyboard()
                                                    fillNote = null
                                                    pickPhoneContact()
                                                }
                                            ) {
                                                Text("Contacts", style = HomeType.label, color = AccentText)
                                            }
                                        },
                                        onFocused = onFieldFocus(PayFocusedField.Pochi)
                                    )
                                }
                            }
                            null -> Unit
                        }
                        fillNote?.let { note ->
                            PayFillNote(text = note)
                        }
                    } else {
                        com.lipabill.app.ui.send.SendPartyCard(
                            name = selectedName,
                            phone = null,
                            emptyLabel = "Choose merchant",
                            detail = selectedSubtitle?.takeIf { it.isNotBlank() }
                                ?: state.method.labelOrPick(),
                            onChange = { editDestination() }
                        )
                        PayAmountEntry(
                            amountInput = state.amountInput,
                            amount = pendingAmount,
                            balance = shownBalance,
                            onFocus = { focusAmount() }
                        )
                    }
                }
                SendSearchResultsOverlay(
                    matches = matches,
                    onSelect = pickMatch,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = with(density) { searchFieldHeightPx.toDp() })
                )
                }
            }
        },
        inAppTextKeyboard = if (showDestinationEditor && !amountFocused && focusedField != null) {
            {
                val field = focusedField
                val editor = editorFor(field)
                val sanitize = sanitizeFor(field)
                InAppKeyboard(
                    startOnDigits = (editor?.text ?: "").opensOnDigitKeys(),
                    onChar = { ch ->
                        if (editor != null && field != null) {
                            fillNote = null
                            pushField(field, editor.insert(ch, sanitize))
                        }
                    },
                    onBackspace = {
                        if (editor != null && field != null) {
                            fillNote = null
                            pushField(field, editor.backspace(sanitize))
                        }
                    },
                    onDone = {
                        dismissTextKeyboard()
                        if (state.detailsValid) focusAmount()
                    }
                )
            }
        } else {
            null
        },
        ctaLabel = chrome.primaryCta.label,
        ctaEnabled = chrome.primaryCta.enabled,
        onCta = {
            runMoneySheetPrimaryCta(
                onAmountStep = onAmountStep,
                canConfirm = state.canPay,
                paymentBlock = paymentBlock,
                onConfirm = { showConfirm = true },
                onAllow = sheetAccess.allow,
                onContinue = { focusAmount() }
            )
        },
        onKey = payVm::appendAmountKey,
        onBackspace = payVm::deleteAmountKey,
        onApplyAddUpAmount = payVm::setAmountInput,
        onClearAmount = { payVm.setAmountInput("") },
        feedbackMessage = chrome.feedbackMessage,
        feedbackTone = chrome.feedbackTone,
        fulizaCoversShortfall = true,
        footnote = "You’ll enter your PIN on LipaBill’s secure keypad.",
        modifier = Modifier.fillMaxWidth()
    )

    sheetAccess.Dialog()

    val review = if (showConfirm && state.canPay) payVm.confirmSummary() else null
    val category = rememberPayCategorySession(
        draft = if (review != null) payVm.buildSyntheticTransaction() else null
    )
    if (review != null) {
        MoneyReviewSheet(
            amountLabel = review.third,
            detail = review.second,
            actionVerb = "Pay",
            from = state.activeWallet,
            amount = pendingAmount,
            showCategory = category.show,
            suggestedCategory = category.suggested,
            pickedCategory = category.picked,
            onCategoryPicked = category.onPick,
            onBack = { showConfirm = false },
            onConfirm = {
                category.persistIfPicked()
                showConfirm = false
                onConfirm()
            }
        )
    }
}

private val FillNoteFill = Color(0xFFE7F6EC)
private val FillNoteInk = Color(0xFF14532D)

@Composable
private fun MethodSegmentedRow(
    methods: List<PayMethod>,
    selected: PayMethod?,
    onSelect: (PayMethod) -> Unit
) {
    if (methods.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SoftBlue)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        methods.forEach { method ->
            val on = method == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Accent else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(method) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = method.shortLabel(),
                    style = HomeType.label,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) OnAccent else AccentText
                )
            }
        }
    }
}

/** "Scan" inside the Till / Business number field. The code comes back into this form. */
@Composable
private fun PayScanButton(onClick: () -> Unit) {
    TextButton(colors = lipaTextButtonColors(), onClick = onClick) {
        // Screen readers hear "Scan a QR code, button" rather than just "Scan".
        Icon(
            Icons.Outlined.QrCodeScanner,
            contentDescription = "Scan a QR code",
            tint = AccentText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "Scan",
            style = HomeType.label,
            color = AccentText,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayPriorAccounts(
    accounts: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Previous accounts",
            style = HomeType.caption,
            fontWeight = FontWeight.SemiBold,
            color = Mute
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .recordingPrivacyCover(accounts.isNotEmpty()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            accounts.forEach { account ->
                LipaFilterChip(
                    label = account,
                    selected = selected == account,
                    onClick = { onSelect(account) }
                )
            }
        }
    }
}

@Composable
private fun PayLabeledField(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = HomeType.caption,
            fontWeight = FontWeight.SemiBold,
            color = Mute
        )
        content()
    }
}

@Composable
private fun PayFillNote(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(FillNoteFill)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = null,
            tint = Income,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = HomeType.caption,
            color = FillNoteInk,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun PayMethod.shortLabel(): String = when (this) {
    PayMethod.PAYBILL -> "Paybill"
    PayMethod.TILL -> "Till"
    PayMethod.POCHI -> "Pochi"
}

private fun MerchantHit.paybillChipName(): String =
    if (displayName.isPaybillPlaceholder(identifier)) identifier else displayName

/** Saved rows named only “Paybill 123456” should show the number, not the word twice. */
private fun String.isPaybillPlaceholder(identifier: String): Boolean {
    val normalized = trim().lowercase()
    val number = identifier.trim()
    return normalized == number ||
        normalized == "paybill" ||
        normalized == "paybill $number" ||
        (normalized.startsWith("paybill ") && filter { it.isDigit() } == number)
}

private fun PayMethod?.labelOrPick(): String = when (this) {
    PayMethod.PAYBILL -> "Paybill"
    PayMethod.TILL -> "Buy Goods"
    PayMethod.POCHI -> "Pochi La Biashara"
    null -> "Pick a payment type"
}
