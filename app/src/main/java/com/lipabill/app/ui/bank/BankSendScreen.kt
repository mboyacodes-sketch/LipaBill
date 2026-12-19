package com.lipabill.app.ui.bank

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.bank.BankDirectory
import com.lipabill.app.bank.BankPayee
import com.lipabill.app.bank.BankTransferDraft
import com.lipabill.app.bank.KenyanBank
import com.lipabill.app.bank.LinkedBank
import com.lipabill.app.bank.RecipientBank
import com.lipabill.app.bank.maskedTail
import com.lipabill.app.bank.normalizeAccountNumber
import com.lipabill.app.bank.problem
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.viewmodel.BankViewModel
import com.lipabill.app.viewmodel.SendProgress
import com.lipabill.app.viewmodel.TimelineStep
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** Pesalink send: details → review (hold to send) → live timeline → receipt. */
@Composable
fun BankSendScreen(viewModel: BankViewModel, onBack: () -> Unit, onLinkBank: () -> Unit) {
    val linked by viewModel.linked.collectAsStateWithLifecycle()
    val payees by viewModel.payees.collectAsStateWithLifecycle()
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val send by viewModel.send.collectAsStateWithLifecycle()

    var senderId by remember(linked) { mutableStateOf(linked.lastOrNull()?.bankId) }
    var recipient by remember { mutableStateOf<RecipientBank?>(null) }
    var account by remember { mutableStateOf("") }
    var payeeName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var reviewing by remember { mutableStateOf(false) }
    var pickingBank by remember { mutableStateOf(false) }

    val sender: KenyanBank? = senderId?.let { BankDirectory.byId(it) }
    val senderLink: LinkedBank? = linked.firstOrNull { it.bankId == senderId }
    val amount = amountText.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0
    val draft = if (sender != null && recipient != null) {
        BankTransferDraft(
            sender = sender,
            recipient = recipient!!,
            account = account,
            amount = amount,
            reference = reference.ifBlank { null },
            payeeLabel = payeeName.ifBlank { normalizeAccountNumber(account) }
        )
    } else {
        null
    }
    val savedPayee = draft?.let { d -> payees.firstOrNull { it.recipientBankId == d.recipient.id && it.account == normalizeAccountNumber(d.account) } }

    val back: () -> Unit = {
        when {
            send is SendProgress.Running && !(send as SendProgress.Running).finished -> Unit
            send is SendProgress.CheckingAirtime -> Unit
            send !is SendProgress.Idle -> { viewModel.resetSend(); onBack() }
            reviewing -> reviewing = false
            else -> onBack()
        }
    }
    BackHandler(onBack = back)

    if (linked.isEmpty()) {
        BankPage(title = "Send with Pesalink", onBack = onBack) {
            Text("Link a bank first. LipaBill sends from your bank over its own USSD.", style = HomeType.body, color = Mute)
            Spacer(Modifier.height(Space.gap))
            SheetButton("Link a bank", filled = true, onClick = onLinkBank, modifier = Modifier.fillMaxWidth())
        }
        return
    }

    when (val s = send) {
        is SendProgress.Running -> {
            SendTimeline(s, onDone = { viewModel.resetSend(); onBack() })
            return
        }
        is SendProgress.Failed -> {
            BankPage(title = "Send money", onBack = back) {
                ProblemCard(s.message, sender, onDone = { viewModel.resetSend() })
            }
            return
        }
        is SendProgress.CheckingAirtime -> {
            BankPage(title = "Send money", onBack = {}) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Space.gap)) {
                    androidx.compose.material3.CircularProgressIndicator(strokeWidth = 2.dp, color = BankAccent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Checking airtime on ${s.lineLabel}…", style = HomeType.body, color = Ink)
                }
                Text("${s.draft.sender.shortName}’s USSD is charged to this SIM.", style = HomeType.caption, color = Mute)
            }
            return
        }
        is SendProgress.NeedsAirtime -> {
            BankPage(title = "Send money", onBack = { viewModel.resetSend() }) {
                BankCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFE0A030))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "Only ${formatKsh(s.amount)} airtime on ${s.lineLabel}",
                                style = HomeType.rowTitle,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink
                            )
                            Text(
                                "${s.draft.sender.shortName}’s USSD is charged to this SIM and may not open without airtime. " +
                                    "Top up, then check again.",
                                style = HomeType.caption,
                                color = Mute
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.gap))
                SheetButton("Check again", filled = true, onClick = { viewModel.send(s.draft) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                SheetButton("Send anyway", filled = false, onClick = { viewModel.send(s.draft, skipAirtimeCheck = true) }, modifier = Modifier.fillMaxWidth())
            }
            return
        }
        SendProgress.Idle -> Unit
    }

    if (reviewing && draft != null) {
        BankPage(
            title = "Send money",
            onBack = back,
            step = "Review",
            bottom = {
                HoldToSendButton(
                    label = "Hold to send",
                    enabled = draft.isValid,
                    onSend = { viewModel.send(draft) }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${draft.sender.shortName} will show the account name before you confirm.",
                    style = HomeType.caption,
                    color = Mute,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        ) {
            ReviewHero(draft, senderLink, balances[draft.sender.source], savedPayee)
            Spacer(Modifier.height(Space.gap))
            BankCard {
                BankDetailRow("Pay from", "${draft.sender.shortName} ${maskedTail(senderLink?.accountTail)}".trim())
                BankDetailRow("Reference", draft.reference ?: "Payment")
                savedPayee?.let {
                    BankDetailRow("Sent before", "${it.timesSent} ${if (it.timesSent == 1) "time" else "times"}")
                }
                draft.sender.source?.let { src ->
                    balances[src]?.let { bal ->
                        val after = bal - draft.amount
                        if (after >= 0) {
                            BankDetailRow("Balance after", "about ${formatKsh(after)}")
                        } else {
                            // SMS balances can be out of date, so warn rather than block.
                            BankDetailRow(
                                "Balance",
                                "More than your last ${draft.sender.shortName} balance",
                                valueColor = com.lipabill.app.ui.theme.Expense
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.gap))
            BankTrustLines(draft.sender.shortName)
        }
        return
    }

    BankPage(
        title = "Send money",
        onBack = back,
        step = "Pesalink",
        bottom = {
            val problem = draft?.problem() ?: if (recipient == null) "Pick the recipient’s bank" else null
            SheetButton(
                label = problem ?: "Review",
                filled = true,
                enabled = problem == null,
                onClick = { reviewing = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        Column(modifier = Modifier.imePadding()) {
            FieldLabel("From")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                linked.forEach { l ->
                    val b = l.bank ?: return@forEach
                    val selected = l.bankId == senderId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) BankAccentSoft else CardWhite)
                            .clickable(role = Role.RadioButton) { senderId = l.bankId }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BankTile(b, size = 24.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("${b.shortName} ${maskedTail(l.accountTail)}".trim(), style = HomeType.caption, color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (payees.isNotEmpty()) {
                FieldLabel("Saved")
                payees.take(4).forEach { p ->
                    PayeeRow(p) {
                        recipient = p.recipientBank
                        account = p.account
                        payeeName = p.label
                    }
                }
            }
            FieldLabel("To")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardWhite)
                    .clickable(role = Role.Button, onClickLabel = "Pick bank") { pickingBank = true }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val r = recipient
                if (r != null) {
                    BankTile(r.name, recipientColor(r), size = 28.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(r?.name ?: "Recipient’s bank", style = HomeType.body, color = if (r == null) Mute else Ink, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = Mute)
            }
            Spacer(Modifier.height(10.dp))
            BankField(account, { account = it.take(24) }, "Account number", KeyboardType.Number)
            Spacer(Modifier.height(10.dp))
            BankField(payeeName, { payeeName = it.take(40) }, "Name (e.g. St. Mary’s School)", KeyboardType.Text, KeyboardCapitalization.Words)
            FieldLabel("Amount")
            BankField(amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "KSh", KeyboardType.Number)
            Spacer(Modifier.height(10.dp))
            BankField(reference, { reference = it.take(20) }, "Reference (e.g. Term 1 fees)", KeyboardType.Text, KeyboardCapitalization.Sentences)
            Spacer(Modifier.height(Space.section))
        }
    }

    if (pickingBank) {
        RecipientBankSheet(onPick = { recipient = it; pickingBank = false }, onDismiss = { pickingBank = false })
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = HomeType.label, color = Mute, modifier = Modifier.padding(top = Space.gap, bottom = 6.dp))
}

@Composable
private fun BankField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    type: KeyboardType,
    caps: KeyboardCapitalization = KeyboardCapitalization.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .recordingPrivacyCover(value.isNotBlank()),
        placeholder = { Text(placeholder, style = HomeType.body, color = Mute) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = type, capitalization = caps, autoCorrectEnabled = false),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = CardWhite,
            focusedContainerColor = CardWhite,
            unfocusedBorderColor = Hairline,
            focusedBorderColor = BankAccent
        )
    )
}

@Composable
private fun PayeeRow(payee: BankPayee, onClick: () -> Unit) {
    val bank = payee.recipientBank ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BankTile(bank.name, recipientColor(bank), size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(payee.label, style = HomeType.rowTitle, color = Ink, maxLines = 1)
            Text(
                "${bank.name} · ${maskedTail(payee.account.takeLast(4))} · ${payee.timesSent}×",
                style = HomeType.caption,
                color = Mute,
                maxLines = 1
            )
        }
    }
}

private fun recipientColor(r: RecipientBank): Color =
    BankDirectory.byId(r.id)?.let { Color(it.color) } ?: Color(0xFF5A6B7B)

@Composable
private fun RecipientBankSheet(onPick: (RecipientBank) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    BottomUpSheet(onDismiss = onDismiss) { close ->
        Column(modifier = Modifier.padding(horizontal = Space.page, vertical = Space.gap)) {
            Text("Recipient’s bank", style = HomeType.section, color = Ink)
            Text("Pesalink members", style = HomeType.caption, color = Mute)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Mute) },
                placeholder = { Text("Search banks", style = HomeType.body, color = Mute) }
            )
            Spacer(Modifier.height(8.dp))
            val list = BankDirectory.pesalinkRecipients.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
            LazyColumn(modifier = Modifier.height(360.dp)) {
                items(list, key = { it.id }) { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { close { onPick(r) } }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BankTile(r.name, recipientColor(r), size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(r.name, style = HomeType.body, color = Ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewHero(draft: BankTransferDraft, senderLink: LinkedBank?, senderBalance: Double?, payee: BankPayee?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            "You’re sending",
            style = HomeType.caption,
            color = Mute,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(CardWhite)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(formatKsh(draft.amount), style = HomeType.balance, color = Ink, modifier = Modifier.recordingPrivacyCover())
        Spacer(Modifier.height(Space.gap))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PartyCard(
                coverTitle = false,
                title = "You",
                line1 = "${draft.sender.shortName} ${maskedTail(senderLink?.accountTail)}".trim(),
                line2 = senderBalance?.let { formatKsh(it) },
                tile = { BankTile(draft.sender, 36.dp) },
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .padding(horizontal = 6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(CardWhite),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = Mute, modifier = Modifier.size(16.dp))
            }
            PartyCard(
                title = draft.payeeLabel,
                line1 = "${draft.recipient.name.substringBefore(" Bank")} ${maskedTail(normalizeAccountNumber(draft.account).takeLast(4))}",
                line2 = payee?.confirmedName?.let { "Name on file" },
                tile = { BankTile(draft.recipient.name, recipientColor(draft.recipient), 36.dp) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PartyCard(
    title: String,
    line1: String,
    line2: String?,
    tile: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    coverTitle: Boolean = true
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (highlight) BankAccentSoft else CardWhite)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        tile()
        Spacer(Modifier.height(6.dp))
        Text(title, style = HomeType.rowTitle, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, modifier = Modifier.recordingPrivacyCover(coverTitle))
        Text(line1, style = HomeType.caption, color = Mute, maxLines = 1)
        if (line2 != null) Text(line2, style = HomeType.caption, color = if (highlight) BankAccent else Mute, maxLines = 1, modifier = Modifier.recordingPrivacyCover())
    }
}

@Composable
private fun SendTimeline(s: SendProgress.Running, onDone: () -> Unit) {
    val draft = s.draft
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    val status = when {
        s.problem != null -> "Not sent"
        s.debit != null -> "Sent to ${draft.payeeLabel}"
        else -> "Sending to ${draft.payeeLabel}"
    }
    BankPage(
        title = "Send money",
        onBack = { if (s.finished) onDone() },
        bottom = if (s.finished) {
            {
                SheetButton(if (s.problem != null) "Close" else "Done", filled = true, onClick = onDone, modifier = Modifier.fillMaxWidth())
            }
        } else {
            null
        }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (s.problem != null) Color(0xFFFBE4E4) else BankAccentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (s.problem != null) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (s.problem != null) Color(0xFFB42318) else BankAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(status, style = HomeType.caption, color = Ink, modifier = Modifier.recordingPrivacyCover())
            }
            Spacer(Modifier.height(6.dp))
            Text(formatKsh(draft.amount), style = HomeType.balance, color = if (s.debit != null) BankAccent else Ink)
        }
        Spacer(Modifier.height(Space.gap))
        if (s.problem != null) {
            ProblemCard(s.problem, draft.sender, onDone = onDone)
            return@BankPage
        }
        BankCard {
            Text(
                if (s.debit != null) "Sent" else "Starting transfer",
                style = HomeType.rowTitle,
                fontWeight = FontWeight.SemiBold,
                color = BankAccent
            )
            Spacer(Modifier.height(8.dp))
            s.steps.forEach { StepRow(it) }
        }
        val debit = s.debit
        if (debit != null) {
            Spacer(Modifier.height(Space.gap))
            BankCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Money sent", style = HomeType.label, color = BankAccent, modifier = Modifier.weight(1f))
                }
                BankDetailRow("To", "${draft.payeeLabel} · ${draft.recipient.name}")
                BankDetailRow("From", draft.sender.name)
                BankDetailRow("Reference", draft.reference ?: "Payment")
                // Charges only as the bank's own SMS states them.
                debit.cost?.takeIf { it > 0 }?.let { BankDetailRow("Bank charges", formatKsh(it)) }
                BankDetailRow("Sent", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(debit.timestampMillis)))
                BankDetailRow("Bank ref", debit.code)
            }
            Spacer(Modifier.height(Space.gap))
            val details = receiptText(draft, debit.code, debit.timestampMillis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReceiptAction(Icons.Outlined.ContentCopy, if (copied) "Copied" else "Copy details", Modifier.weight(1f)) {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Pesalink receipt", details)))
                        copied = true
                    }
                }
                ReceiptAction(Icons.Outlined.Share, "Share", Modifier.weight(1f)) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, details)
                    }
                    context.startActivity(Intent.createChooser(send, "Share receipt"))
                }
            }
        }
    }
}

/** Shared receipt text: no balance, ever. */
internal fun receiptText(draft: BankTransferDraft, ref: String, at: Long): String =
    "Sent ${formatKsh(draft.amount)} to ${draft.payeeLabel} (${draft.recipient.name}) by Pesalink " +
        "from ${draft.sender.shortName} on " +
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at)) +
        ". Ref $ref" + (draft.reference?.let { ". $it" } ?: "")

@Composable
private fun StepRow(step: TimelineStep) {
    Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (step.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (step.done) "Done" else "Waiting",
            tint = if (step.done) BankAccent else Hairline,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(step.title, style = HomeType.body, fontWeight = FontWeight.SemiBold, color = if (step.done) Ink else Mute)
            Text(step.detail, style = HomeType.caption, color = Mute)
        }
        step.atMillis?.takeIf { step.done }?.let {
            Text(DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(it)), style = HomeType.caption, color = Mute)
        }
    }
}

@Composable
private fun ReceiptAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CardWhite)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Ink)
        Spacer(Modifier.height(4.dp))
        Text(label, style = HomeType.caption, color = Ink)
    }
}

@Composable
private fun ProblemCard(message: String, sender: KenyanBank?, onDone: () -> Unit) {
    val context = LocalContext.current
    BankCard {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFB42318))
            Spacer(Modifier.width(10.dp))
            Text(message, style = HomeType.body, color = Ink)
        }
    }
    Spacer(Modifier.height(Space.gap))
    if (sender != null) {
        SheetButton(
            label = "Open ${sender.ussdCode} myself",
            filled = false,
            onClick = {
                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(sender.ussdCode)))
                runCatching { context.startActivity(dial) }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
    SheetButton("Back", filled = true, onClick = onDone, modifier = Modifier.fillMaxWidth())
}
