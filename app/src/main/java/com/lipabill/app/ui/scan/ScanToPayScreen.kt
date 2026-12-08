package com.lipabill.app.ui.scan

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
import androidx.compose.material.icons.outlined.History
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
import com.lipabill.app.ui.sheet.InAppKeyboard
import com.lipabill.app.ui.sheet.AmountKeypad
import com.lipabill.app.ui.payment.MoneySheetWalletBlock
import com.lipabill.app.ui.sheet.MoneyDetailRow
import com.lipabill.app.ui.sheet.SheetGroup
import com.lipabill.app.ui.sheet.SheetTitleBar
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.Canvas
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
    onPay: () -> Unit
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
    BackHandler(onBack = onBack)

    val askCamera = rememberCameraAccessOffer { cameraGranted = true }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        picking = true
        scope.launch {
            val values = QrImageDecoder.decodeUri(context, uri)
            picking = false
            if (values.isEmpty()) {
                Toast.makeText(context, "No QR code found in that screenshot.", Toast.LENGTH_LONG).show()
            } else {
                // First one that's an M-Pesa code wins; otherwise the last reason shows.
                values.firstOrNull { viewModel.offer(it) }
            }
        }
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
                        message = ui.scanMessage ?: if (picking) "Reading the screenshot…" else null,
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
            onAmountChar = viewModel::typeAmountChar,
            onAmountDelete = viewModel::deleteAmountChar,
            onAccountChar = viewModel::typeAccountChar,
            onAccountDelete = viewModel::deleteAccountChar,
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
                ?.let { link -> { openSafLinkExperiment(context, link) } }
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
            Text("Scan to pay", style = HomeType.section, fontWeight = FontWeight.SemiBold, color = Ink)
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
                Text("Allow camera", style = HomeType.rowTitle)
            }
            Spacer(Modifier.height(Space.gap))
            TextButton(onClick = onPickImage) {
                Text("Pick a screenshot instead", style = HomeType.rowTitle, color = Ink)
            }
        }
    }
}

@Composable
private fun ScanPaySheet(
    state: ScanPayViewModel.UiState,
    onChooseType: (PayType) -> Unit,
    onAmountChar: (String) -> Unit,
    onAmountDelete: () -> Unit,
    onAccountChar: (String) -> Unit,
    onAccountDelete: () -> Unit,
    onSelectLine: (Int) -> Unit,
    canPay: Boolean,
    onDismiss: () -> Unit,
    onPay: () -> Unit,
    onCopy: (label: String, text: String) -> Unit,
    onDebugOpenInMpesa: (() -> Unit)?
) {
    val qr = state.qr ?: return
    val type = state.type
    val isPhone = type == PayType.SEND_MONEY
    val phone = if (isPhone) PayLink.canonicalPhone(qr.creditParty) else null
    val partyLabel = when (type) {
        PayType.TILL -> "Till number"
        PayType.PAYBILL -> "Paybill number"
        PayType.SEND_MONEY -> "Phone"
        else -> "Number"
    }
    val partyShown = if (isPhone) maskPhone(qr.creditParty) else qr.creditParty
    val headline = qr.merchantName ?: when (type) {
        PayType.TILL -> "Till ${qr.creditParty}"
        PayType.PAYBILL -> "Paybill ${qr.creditParty}"
        PayType.SEND_MONEY -> partyShown
        else -> qr.creditParty
    }
    val copyOnly = !state.payable && !state.typeEditable
    // Which field the pad types into. Paybill codes without an account start there.
    var editingAccount by remember(qr, type) { mutableStateOf(state.needsAccount) }

    BottomUpSheet(onDismiss = onDismiss) { close ->
        SheetTitleBar(title = "Scan to pay", onClose = { close(onDismiss) })
        Spacer(Modifier.height(Space.section))

        SheetGroup(label = if (isPhone) "Sending to" else "Paying to") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    headline,
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp).recordingPrivacyCover()
                )
                TypeBadge(type)
            }
            PartyRow(partyLabel, partyShown, copy = { onCopy(partyLabel, phone ?: qr.creditParty) }.takeIf { copyOnly || state.typeEditable })
            qr.accountRef?.let { account ->
                PartyRow("Account", account, copy = { onCopy("Account", account) }.takeIf { copyOnly || state.typeEditable })
            }
        }

        if (state.typeEditable) {
            Spacer(Modifier.height(Space.gap))
            TypePicker(
                selected = type.takeIf { state.chosenType != null || it != PayType.UNKNOWN },
                guessed = state.chosenType == null && type != PayType.UNKNOWN,
                onChoose = onChooseType
            )
        }

        state.history?.let { line ->
            Spacer(Modifier.height(Space.gap))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Accent.copy(alpha = 0.12f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.History, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(10.dp))
                Text(line, style = HomeType.body, color = Ink, modifier = Modifier.recordingPrivacyCover())
            }
        }

        if (copyOnly) {
            Spacer(Modifier.height(Space.section))
            Text(
                "LipaBill can’t pay this kind of code yet. Copy the details into M-Pesa instead.",
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            return@BottomUpSheet
        }

        Spacer(Modifier.height(Space.gap))
        MoneySheetWalletBlock(
            title = "Pay from",
            region = state.region,
            eligibleLines = state.eligiblePayLines,
            selectedSubscriptionId = state.selectedSubscriptionId,
            activeWallet = state.activeWallet,
            missingMessage = state.missingPaySimMessage,
            onSelect = onSelectLine,
            requiresExplicitPick = state.requiresExplicitLinePick,
            explicitPickMessage = state.explicitLinePickMessage,
            sessionPickedSubscriptionId = state.sessionPickedSubscriptionId,
            showPicker = !state.needsPhoneStatePermission
        )

        if (state.needsAccount) {
            Spacer(Modifier.height(Space.gap))
            SheetGroup(label = "Account number") {
                Text(
                    state.accountInput.ifEmpty { "Tap to type the account" },
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.accountInput.isEmpty()) Mute else Ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingAccount = true }
                        .padding(vertical = 6.dp)
                        .recordingPrivacyCover()
                )
            }
        }

        Spacer(Modifier.height(Space.gap))
        SheetGroup(label = "Amount") {
            if (state.presetAmount) {
                MoneyDetailRow("Amount", formatMoneyInputLabel(state.amountText), strong = true)
                Text("Set by the merchant", style = HomeType.caption, color = Mute)
            } else {
                Text(
                    if (state.amountInput.isEmpty()) "KES 0" else formatMoneyInputLabel(state.amountInput),
                    style = HomeType.section,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.amountInput.isEmpty()) Mute else Ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingAccount = false }
                        .padding(vertical = 6.dp)
                )
            }
            amountProblem(state)?.let { Text(it, style = HomeType.caption, color = Mute) }
        }

        val blocked = when {
            !state.payable -> "Pick what kind of payment this is first."
            isPhone && phone == null -> "This isn’t a Kenyan mobile number, so it can’t be sent to."
            state.needsAccount && state.accountInput.isBlank() -> "Type the account number first."
            state.linePickMessage != null -> state.linePickMessage
            else -> null
        }
        Spacer(Modifier.height(Space.section))
        AccentWideButton(
            // Not close(): if a check stops the payment (access, SIM), the sheet stays put.
            onClick = onPay,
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
        Spacer(Modifier.height(Space.gap))
        Text(
            blocked ?: "The M-Pesa menu opens next. Type your PIN yourself; LipaBill never does.",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        onDebugOpenInMpesa?.let { open ->
            TextButton(onClick = open, modifier = Modifier.fillMaxWidth()) {
                Text("Debug: open this link in the M-Pesa app", style = HomeType.caption, color = Mute)
            }
        }
        if (state.needsAccount && editingAccount) {
            Spacer(Modifier.height(Space.gap))
            InAppKeyboard(
                onChar = onAccountChar,
                onBackspace = onAccountDelete,
                onDone = { editingAccount = false },
                startOnDigits = true
            )
        } else if (!state.presetAmount) {
            Spacer(Modifier.height(Space.gap))
            AmountKeypad(
                onKey = onAmountChar,
                onBackspace = onAmountDelete,
                phoneLayout = true
            )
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

@Composable
private fun TypeBadge(type: PayType) {
    Text(
        ScanPayViewModel.label(type),
        style = HomeType.caption,
        fontWeight = FontWeight.SemiBold,
        color = OnAccent,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Accent)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun PartyRow(label: String, value: String, copy: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MoneyDetailRow(label, value, modifier = Modifier.weight(1f), private = true)
        if (copy != null) {
            IconButton(onClick = copy, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy $label", tint = Ink, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Shown whenever the code's type isn't certain; never pay on a silent guess. */
@Composable
private fun TypePicker(selected: PayType?, guessed: Boolean, onChoose: (PayType) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (guessed) "This looks like a ${ScanPayViewModel.label(selected!!).lowercase()} payment. Change it if that’s wrong."
            else "What kind of payment is this?",
            style = HomeType.caption,
            color = Mute
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in listOf(PayType.TILL, PayType.PAYBILL, PayType.SEND_MONEY)) {
                val on = option == selected
                Text(
                    ScanPayViewModel.label(option),
                    style = HomeType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = if (on) OnAccent else Ink,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) Accent else Canvas)
                        .border(1.dp, if (on) Accent else Mute.copy(alpha = 0.4f), RoundedCornerShape(50))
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
