package com.lipabill.app.ui.scan

import com.lipabill.app.ui.util.sanitizeAmountInput
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.data.parser.sanitizeAccountNumber
import com.lipabill.app.ui.sheet.rememberSheetEditor
import com.lipabill.app.ui.sheet.EditableSheetField
import com.lipabill.app.ui.sheet.MoneyReviewSheet
import com.lipabill.app.ui.util.formatKesMoney
import com.lipabill.app.ui.payment.PayWalletPicker
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import android.net.Uri
import com.lipabill.app.ui.theme.Expense
import androidx.compose.material.icons.outlined.WarningAmber
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.lipabill.app.BuildConfig
import com.lipabill.app.metrics.AppLog
import com.lipabill.app.pay.PayLink
import com.lipabill.app.payments.qr.MpesaLimits
import com.lipabill.app.payments.qr.PayType
import com.lipabill.app.ui.AccentWideButton
import com.lipabill.app.ui.permissions.rememberCameraAccessOffer
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.sheet.SheetTitleBar
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.tickets.QrScannerOptions
import com.lipabill.app.ui.tickets.QrScannerScreen
import com.lipabill.app.ui.util.copyPlainText
import com.lipabill.app.ui.util.formatMoneyInputLabel
import com.lipabill.app.viewmodel.ScanPayViewModel
import com.lipabill.app.viewmodel.maskPhone
import kotlinx.coroutines.launch

private const val TAG = "LipaBill.ScanPay"

/**
 * Scan to Pay: camera (or a screenshot) → this sheet → the M-Pesa menu runs straight away
 * (same checks and dialer as Pay / Send, without those sheets). The user types their own PIN.
 */
@Composable
fun ScanToPayScreen(
    viewModel: ScanPayViewModel,
    onBack: () -> Unit,
    onPay: () -> Unit,
    /** A QR image shared from another app ("Scan to Pay" in the share sheet). */
    sharedImage: Uri? = null,
    onSharedImageRead: () -> Unit = {},
    /**
     * Scan started from the Till / Paybill field. A till, paybill or phone code
     * goes back into that form instead of paying from this screen.
     */
    fillPayForm: Boolean = false,
    onUseInPay: (ScanPayViewModel.UiState) -> Unit = {}
) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var cameraGranted by remember { mutableStateOf(hasCamera(context)) }
    // New key → fresh scanner after the sheet is dismissed.
    var scanKey by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        cameraGranted = hasCamera(context)
        viewModel.refreshGates()
    }
    LaunchedEffect(Unit) { viewModel.clear() }
    // A sealed LipaBill code that didn't open locked the camera; start it again.
    LaunchedEffect(ui.scanEpoch) {
        if (ui.scanEpoch > 0) scanKey = ui.scanEpoch
    }
    var handedToPay by remember { mutableStateOf(false) }
    LaunchedEffect(fillPayForm, ui.qr, ui.type, ui.chosenType) {
        if (handedToPay || !fillPayForm) return@LaunchedEffect
        if (ui.qr == null) return@LaunchedEffect
        if (ui.type != PayType.TILL && ui.type != PayType.PAYBILL && ui.type != PayType.SEND_MONEY) {
            return@LaunchedEffect
        }
        handedToPay = true
        onUseInPay(ui)
    }
    BackHandler(onBack = onBack)

    val askCamera = rememberCameraAccessOffer { cameraGranted = true }
    suspend fun readImage(uri: Uri) {
        picking = true
        val values = QrImageDecoder.decodeUri(context, uri)
        picking = false
        if (values.isEmpty()) {
            Toast.makeText(context, "No QR code found in that image.", Toast.LENGTH_LONG).show()
        } else {
            // First one that's an M-Pesa code wins; otherwise the last reason shows.
            values.firstOrNull { viewModel.offer(it) }
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch { readImage(uri) }
    }
    LaunchedEffect(sharedImage) {
        val uri = sharedImage ?: return@LaunchedEffect
        readImage(uri)
        // Clear only after reading: clearing changes this effect's key and would cancel it.
        onSharedImageRead()
    }
    val openGallery = {
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // Rejected codes say why, then fade so the next try starts clean.
    LaunchedEffect(ui.scanMessage) {
        if (ui.scanMessage != null) {
            kotlinx.coroutines.delay(4_000)
            viewModel.clearScanMessage()
        }
    }

    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        if (cameraGranted) {
            androidx.compose.runtime.key(scanKey) {
                QrScannerScreen(
                    onResult = { _, _ -> },
                    onCancel = onBack,
                    options = QrScannerOptions(
                        formats = listOf(Barcode.FORMAT_QR_CODE),
                        readSpec = false,
                        accept = { viewModel.offer(it) },
                        title = "Scan an M-Pesa QR",
                        hint = "Hold the till or paybill code inside the frame",
                        message = ui.scanMessage ?: if (picking) "Reading the image…" else null,
                        frameColor = Accent,
                        showTorch = true,
                        onPickImage = openGallery,
                        zxingFallback = true,
                        hapticOnLock = true
                    )
                )
            }
        } else {
            NoCameraPanel(
                message = ui.scanMessage,
                onAllowCamera = askCamera,
                onPickImage = openGallery,
                onBack = onBack
            )
        }
    }

    if (ui.qr != null) {
        ScanPaySheet(
            state = ui,
            onChooseType = viewModel::chooseType,
            onAmount = viewModel::setAmountInput,
            onAccount = viewModel::setAccountInput,
            onSelectLine = viewModel::selectLine,
            canPay = viewModel.canPay(),
            onDismiss = {
                viewModel.clear()
                scanKey++
            },
            onPay = onPay,
            onCopy = { label, text ->
                if (context.copyPlainText(label, text)) {
                    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                }
            },
            onDebugOpenInMpesa = ui.debugSafLink
                ?.takeIf { BuildConfig.DEBUG && BuildConfig.SCAN_SAFCX_EXPERIMENT }
                ?.let { link -> { openSafLinkExperiment(context, link) } },
            onDebugSaveSample = if (BuildConfig.DEBUG && ui.debugRaw != null) {
                {
                    val name = viewModel.saveDebugSample()
                    Toast.makeText(context, name?.let { "Saved $it" } ?: "Couldn’t save the code", Toast.LENGTH_SHORT).show()
                }
            } else {
                null
            }
        )
    }
}

private fun hasCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun NoCameraPanel(
    message: String?,
    onAllowCamera: () -> Unit,
    onPickImage: () -> Unit,
    onBack: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Canvas).safeDrawingPadding()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(Space.page)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = Ink)
        }
        Column(
            modifier = Modifier.align(Alignment.Center).padding(Space.page),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(com.lipabill.app.ui.locale.AppCopy.phrase("Scan to pay"), style = HomeType.section.script(com.lipabill.app.ui.locale.AppCopy.phrase("Scan to pay")), fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(Space.gap))
            Text(
                message ?: "LipaBill uses the camera only to read the pay code. " +
                    "No photos are saved. You can also pick a screenshot of the code.",
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Space.section))
            AccentWideButton(onClick = onAllowCamera, modifier = Modifier.fillMaxWidth()) {
                Text(com.lipabill.app.ui.locale.AppCopy.phrase("Allow camera"), style = HomeType.rowTitle.script(com.lipabill.app.ui.locale.AppCopy.phrase("Allow camera")))
            }
            Spacer(Modifier.height(Space.gap))
            TextButton(colors = lipaTextButtonColors(), onClick = onPickImage) {
                Text(com.lipabill.app.ui.locale.AppCopy.phrase("Pick a screenshot instead"), style = HomeType.rowTitle.script(com.lipabill.app.ui.locale.AppCopy.phrase("Pick a screenshot instead")), color = Ink)
            }
        }
    }
}

@Composable
private fun ScanPaySheet(
    state: ScanPayViewModel.UiState,
    onChooseType: (PayType) -> Unit,
    onAmount: (String) -> Unit,
    onAccount: (String) -> Unit,
    onSelectLine: (Int) -> Unit,
    canPay: Boolean,
    onDismiss: () -> Unit,
    onPay: () -> Unit,
    onCopy: (label: String, text: String) -> Unit,
    onDebugOpenInMpesa: (() -> Unit)?,
    onDebugSaveSample: (() -> Unit)? = null
) {
    val qr = state.qr ?: return
    val type = state.type
    val isPhone = type == PayType.SEND_MONEY
    val phone = if (isPhone) PayLink.canonicalPhone(qr.creditParty) else null
    val partyShown = if (isPhone) maskPhone(qr.creditParty) else qr.creditParty
    val numberLine = when (type) {
        PayType.TILL -> "Till $partyShown"
        PayType.PAYBILL -> "Paybill $partyShown"
        PayType.SEND_MONEY -> partyShown
        else -> partyShown
    } + (qr.accountRef?.let { " · Account $it" } ?: "")
    val headline = qr.merchantName ?: numberLine
    val copyOnly = !state.payable && !state.typeEditable
    // One screen, phone keyboard: focus the first empty field so the keyboard is up at once.
    val accountFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val accountEditor = rememberSheetEditor(state.accountInput)
    val amountEditor = rememberSheetEditor(state.amountInput)
    var showConfirm by remember { mutableStateOf(false) }
    BackHandler(enabled = showConfirm) { showConfirm = false }
    LaunchedEffect(qr, state.needsAccount, state.needsTypeConfirm) {
        if (copyOnly || state.needsTypeConfirm) return@LaunchedEffect
        runCatching {
            when {
                state.needsAccount && state.accountInput.isBlank() -> accountFocus.requestFocus()
                !state.presetAmount -> amountFocus.requestFocus()
            }
        }
    }

    BottomUpSheet(onDismiss = onDismiss) { close ->
        SheetTitleBar(title = "Scan to pay", onClose = { close(onDismiss) })
        Spacer(Modifier.height(Space.gap))

        // Who: name, number, type, history. One block, no labels.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    headline,
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.recordingPrivacyCover()
                )
                if (qr.merchantName != null) {
                    Text(
                        numberLine,
                        style = HomeType.caption,
                        color = Mute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.recordingPrivacyCover()
                    )
                }
            }
            if (copyOnly) {
                IconButton(onClick = { onCopy("Number", phone ?: qr.creditParty) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy number", tint = Ink, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.size(8.dp))
            TypeChip(type = type, editable = state.typeEditable && !state.needsTypeConfirm, onChoose = onChooseType)
        }
        state.history?.let { line ->
            Text(
                line,
                style = HomeType.caption,
                color = Mute,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).recordingPrivacyCover()
            )
        }

        // Only when we're guessing: one tap to confirm the type.
        if (state.needsTypeConfirm) {
            Spacer(Modifier.height(Space.gap))
            TypePicker(
                selected = type.takeIf { it != PayType.UNKNOWN },
                guessed = type != PayType.UNKNOWN,
                needsConfirm = true,
                onChoose = onChooseType
            )
        }

        state.nameWarning?.let { warning ->
            Spacer(Modifier.height(Space.gap))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Expense.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Expense, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(warning, style = HomeType.caption, color = Ink, modifier = Modifier.recordingPrivacyCover())
            }
        }

        if (copyOnly) {
            Spacer(Modifier.height(Space.section))
            Text(
                ScanPayViewModel.copyOnlyMessage(qr),
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            return@BottomUpSheet
        }

        // SIM: only when there's a choice to make or something to fix.
        val lineNeedsAttention = !state.needsPhoneStatePermission && (
            state.eligiblePayLines.size > 1 || state.eligiblePayLines.isEmpty() || state.requiresExplicitLinePick
            )
        if (lineNeedsAttention) {
            Spacer(Modifier.height(Space.gap))
            PayWalletPicker(
                region = state.region,
                eligibleLines = state.eligiblePayLines,
                selectedSubscriptionId = state.selectedSubscriptionId,
                activeWallet = state.activeWallet,
                missingMessage = state.missingPaySimMessage,
                onSelect = onSelectLine,
                requiresExplicitPick = state.requiresExplicitLinePick,
                explicitPickMessage = state.explicitLinePickMessage,
                sessionPickedSubscriptionId = state.sessionPickedSubscriptionId
            )
        }

        if (state.needsAccount) {
            Spacer(Modifier.height(Space.gap))
            EditableSheetField(
                editor = accountEditor,
                onText = onAccount,
                placeholder = "Account number",
                sanitize = ::sanitizeAccountNumber,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    imeAction = if (state.presetAmount) ImeAction.Done else ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(accountFocus)
            )
        }

        Spacer(Modifier.height(Space.gap))
        if (state.presetAmount) {
            Text(
                "${formatMoneyInputLabel(state.amountText)} · set by the shop",
                style = HomeType.rowTitle,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
        } else {
            EditableSheetField(
                editor = amountEditor,
                onText = onAmount,
                placeholder = "Amount",
                sanitize = { sanitizeAmountInput(it).take(9) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                ),
                leadingIcon = { Text("KES", style = HomeType.body, color = Mute) },
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus)
            )
        }
        amountProblem(state)?.let {
            Text(it, style = HomeType.caption, color = Expense, modifier = Modifier.padding(top = 4.dp))
        }

        val blocked = when {
            !state.payable -> "Pick what kind of payment this is first."
            state.needsTypeConfirm -> "Tap the kind of payment above to confirm it."
            isPhone && phone == null -> "This isn’t a Kenyan mobile number, so it can’t be sent to."
            state.needsAccount && state.accountInput.isBlank() -> "Type the account number first."
            state.linePickMessage != null -> state.linePickMessage
            else -> null
        }
        Spacer(Modifier.height(Space.section))
        AccentWideButton(
            // Not close(): if a check stops the payment (access, SIM), the sheet stays put.
            onClick = { showConfirm = true },
            enabled = blocked == null && canPay,
            height = 52.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (state.amountCheck == MpesaLimits.Check.Ok) "Pay ${formatMoneyInputLabel(state.amountText)}" else "Pay",
                style = HomeType.rowTitle,
                maxLines = 1
            )
        }
        Text(
            blocked ?: "You’ll type your M-Pesa PIN yourself; LipaBill never does.",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
        if (onDebugOpenInMpesa != null || onDebugSaveSample != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                onDebugSaveSample?.let { save ->
                    TextButton(colors = lipaTextButtonColors(), onClick = save) { Text("Debug: save code", style = HomeType.caption, color = Mute) }
                }
                onDebugOpenInMpesa?.let { open ->
                    TextButton(colors = lipaTextButtonColors(), onClick = open) { Text("Debug: open in M-Pesa", style = HomeType.caption, color = Mute) }
                }
            }
        }
    }
    if (showConfirm) {
        val amount = state.amountText.replace(",", "").toDoubleOrNull()
        MoneyReviewSheet(
            amountLabel = amount?.let { formatKesMoney(it) } ?: state.amountText,
            detail = listOfNotNull(qr.merchantName, numberLine).joinToString(" · "),
            actionVerb = if (isPhone) "Send" else "Pay",
            amount = amount,
            from = state.activeWallet,
            onBack = { showConfirm = false },
            onConfirm = {
                showConfirm = false
                onPay()
            }
        )
    }
}

/** The type, as a chip. Tap to change it when the code didn't say for sure. */
@Composable
private fun TypeChip(type: PayType, editable: Boolean, onChoose: (PayType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Accent)
                .then(if (editable) Modifier.clickable(onClickLabel = "Change payment type") { open = true } else Modifier)
                .padding(start = 10.dp, end = if (editable) 6.dp else 10.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Text(
                ScanPayViewModel.label(type),
                style = HomeType.caption,
                fontWeight = FontWeight.SemiBold,
                color = OnAccent
            )
            if (editable) {
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = OnAccent, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in listOf(PayType.TILL, PayType.PAYBILL, PayType.SEND_MONEY)) {
                DropdownMenuItem(
                    text = { Text(ScanPayViewModel.label(option), style = HomeType.body) },
                    onClick = {
                        open = false
                        onChoose(option)
                    }
                )
            }
        }
    }
}

private fun amountProblem(state: ScanPayViewModel.UiState): String? = when (state.amountCheck) {
    MpesaLimits.Check.Ok, MpesaLimits.Check.Empty -> null
    MpesaLimits.Check.NotANumber ->
        if (state.presetAmount) "This code asks for cents. M-Pesa only takes whole shillings." else "Use whole shillings."
    MpesaLimits.Check.TooSmall -> "The smallest M-Pesa payment is KES ${MpesaLimits.MIN_KES}."
    MpesaLimits.Check.TooLarge -> "M-Pesa allows up to KES ${"%,d".format(MpesaLimits.MAX_KES.toLong())} at a time."
}

/** Shown whenever the code's type isn't certain; never pay on a silent guess. */
@Composable
private fun TypePicker(selected: PayType?, guessed: Boolean, needsConfirm: Boolean, onChoose: (PayType) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            when {
                guessed && needsConfirm ->
                    "This looks like a ${ScanPayViewModel.label(selected!!).lowercase()} payment. Tap it to confirm, or pick another."
                guessed -> "This looks like a ${ScanPayViewModel.label(selected!!).lowercase()} payment. Change it if that’s wrong."
                else -> "What kind of payment is this?"
            },
            style = HomeType.caption,
            color = Mute
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in listOf(PayType.TILL, PayType.PAYBILL, PayType.SEND_MONEY)) {
                // A guess waiting for a tap is outlined, not filled, so it doesn't look chosen.
                val on = option == selected && !needsConfirm
                val hinted = option == selected && needsConfirm
                Text(
                    ScanPayViewModel.label(option),
                    style = HomeType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) OnAccent else Ink,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Accent else Canvas)
                        .border(
                            if (hinted) 2.dp else 1.dp,
                            if (on || hinted) Accent else Mute.copy(alpha = 0.4f),
                            RoundedCornerShape(50)
                        )
                        .clickable { onChoose(option) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/**
 * EXPERIMENT (debug builds, [BuildConfig.SCAN_SAFCX_EXPERIMENT] on): does handing the scanned
 * saf.cx link to Android open the M-Pesa app on its payment screen? Logs what resolves.
 * Not the main path: the link may also open a browser, which goes online.
 */
private fun openSafLinkExperiment(context: Context, link: String) {
    val intent = Intent(Intent.ACTION_VIEW, link.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    val handlers = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName + "/" + it.activityInfo.name }
    val preferred = intent.resolveActivity(context.packageManager)
    AppLog.d(TAG, "safcx_experiment handlers=$handlers preferred=$preferred")
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        AppLog.d(TAG, "safcx_experiment started")
    } catch (e: ActivityNotFoundException) {
        AppLog.w(TAG, "safcx_experiment no_handler", e)
    }
}
