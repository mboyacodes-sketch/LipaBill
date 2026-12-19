package com.lipabill.app.ui.bank

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.bank.CodeConfidence
import com.lipabill.app.bank.KenyanBank
import com.lipabill.app.bank.maskedTail
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.viewmodel.BankChoice
import com.lipabill.app.viewmodel.BankViewModel
import com.lipabill.app.viewmodel.CheckState
import com.lipabill.app.viewmodel.LinkCheck
import com.lipabill.app.viewmodel.LinkProgress
import java.text.DateFormat
import java.util.Date

/** "Link your bank": grid of banks with USSD, then the connecting checklist. */
@Composable
fun LinkBankScreen(
    viewModel: BankViewModel,
    onBack: () -> Unit,
    onSend: () -> Unit
) {
    val choices by viewModel.choices.collectAsStateWithLifecycle()
    val link by viewModel.link.collectAsStateWithLifecycle()
    val linkedBanks by viewModel.linked.collectAsStateWithLifecycle()
    var managing by remember { mutableStateOf<String?>(null) }
    val pick: (KenyanBank) -> Unit = { bank ->
        // A linked bank opens its details (unlink, link again); others start linking.
        if (linkedBanks.any { it.bankId == bank.id }) managing = bank.id else viewModel.startLink(bank)
    }
    var query by remember { mutableStateOf("") }
    val filtered = choices.filter {
        query.isBlank() ||
            it.bank.name.contains(query, ignoreCase = true) ||
            it.bank.shortName.contains(query, ignoreCase = true)
    }
    val found = filtered.filter { it.foundInMessages }
    val rest = filtered.filterNot { it.foundInMessages }

    BankPage(title = "Link your bank", onBack = onBack, step = "Bank · step 1 of 2") {
        Text(
            "Send bank to bank with Pesalink, over your bank’s own USSD. No internet needed, " +
                "and LipaBill never sees your bank PIN.",
            style = HomeType.body,
            color = Mute
        )
        Spacer(Modifier.height(Space.gap))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search ${choices.size} banks with USSD", style = HomeType.body, color = Mute) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Mute) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = CardWhite,
                focusedContainerColor = CardWhite,
                unfocusedBorderColor = Hairline,
                focusedBorderColor = BankAccent
            )
        )
        if (found.isNotEmpty()) {
            SectionHeader("Found in your messages", "Instant setup")
            BankGrid(found, pick)
        }
        SectionHeader(if (found.isEmpty()) "Banks with USSD" else "Other banks with USSD", null)
        BankGrid(rest, pick)
        Spacer(Modifier.height(Space.gap))
        Text(
            "Codes marked “Check code” come from one public list only. Dial-test before relying on them. " +
                "Equity isn’t on Pesalink’s member list, so it can’t send from here.",
            style = HomeType.caption,
            color = Mute
        )
        Spacer(Modifier.height(Space.section))
    }

    val managed = linkedBanks.firstOrNull { it.bankId == managing }
    if (managed != null) {
        ManageBankSheet(
            link = managed,
            lines = viewModel.simLines.collectAsStateWithLifecycle().value,
            onUnlink = {
                managing = null
                viewModel.unlink(managed.bankId)
            },
            onDismiss = { managing = null },
            onRelink = {
                managing = null
                managed.bank?.let(viewModel::startLink)
            }
        )
    }

    if (link !is LinkProgress.Idle) {
        BottomUpSheet(onDismiss = { viewModel.resetLink() }) { close ->
            ConnectSheet(
                state = link,
                onPickLine = viewModel::pickLine,
                onRecheck = viewModel::recheckAirtime,
                onLinkAnyway = viewModel::linkAnyway,
                onRegister = viewModel::openRegistration,
                onRegistered = viewModel::confirmRegistered,
                onDone = { close { viewModel.resetLink(); onBack() } },
                onSend = { close { viewModel.resetLink(); onSend() } }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Space.section, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = HomeType.label, color = Mute, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(BankAccent))
            Spacer(Modifier.width(6.dp))
            Text(trailing, style = HomeType.caption, color = BankAccent)
        }
    }
}

@Composable
private fun BankGrid(choices: List<BankChoice>, onPick: (KenyanBank) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { choice ->
                    BankGridTile(choice, modifier = Modifier.weight(1f)) { onPick(choice.bank) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BankGridTile(choice: BankChoice, modifier: Modifier, onClick: () -> Unit) {
    val bank = choice.bank
    val canSend = bank.pesalink
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CardWhite)
            .border(1.dp, if (choice.linked) BankAccent else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(enabled = canSend, role = Role.Button, onClickLabel = "Link ${bank.name}", onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            BankTile(bank, size = 40.dp)
            if (choice.linked) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Linked",
                    tint = BankAccent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(CardWhite)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(bank.shortName, style = HomeType.caption, fontWeight = FontWeight.SemiBold, color = if (canSend) Ink else Mute, maxLines = 1)
        Text(
            when {
                !canSend -> "No Pesalink"
                bank.confidence == CodeConfidence.UNVERIFIED -> "${bank.ussdCode} · Check code"
                else -> bank.ussdCode
            },
            style = HomeType.caption,
            color = Mute,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ConnectSheet(
    state: LinkProgress,
    onPickLine: (com.lipabill.app.ussd.SimLine) -> Unit,
    onRecheck: () -> Unit,
    onLinkAnyway: () -> Unit,
    onRegister: () -> Unit,
    onRegistered: () -> Unit,
    onDone: () -> Unit,
    onSend: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.page, vertical = Space.gap),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedContent(targetState = state, label = "connect") { s ->
            when (s) {
                is LinkProgress.Connecting -> Connecting(s.bank, s.checks)
                is LinkProgress.PickLine -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Connecting(s.bank, s.checks, showTrust = false)
                    Spacer(Modifier.height(Space.gap))
                    if (s.lines.isEmpty()) {
                        Text(
                            "No SIM found. Insert the SIM registered with ${s.bank.shortName}, then try again.",
                            style = HomeType.body,
                            color = Ink,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(Space.gap))
                        SheetButton("Close", filled = true, onClick = onDone, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(
                            if (s.lines.size == 1) {
                                "Is this the SIM registered with ${s.bank.shortName}?"
                            } else {
                                "Which SIM is registered with ${s.bank.shortName}?"
                            },
                            style = HomeType.rowTitle,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "${s.bank.shortName} USSD only works from that number, and its airtime pays for the session.",
                            style = HomeType.caption,
                            color = Mute,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        s.lines.forEach { line ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(BankAccentSoft)
                                    .clickable(role = Role.Button, onClickLabel = "Use ${line.label}") { onPickLine(line) }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.SimCard, contentDescription = null, tint = BankAccent)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(line.label, style = HomeType.body, fontWeight = FontWeight.SemiBold, color = Ink)
                                    Text(
                                        listOfNotNull(line.carrierName.ifBlank { null }, line.numberHint).joinToString(" · ").ifBlank { "SIM ${line.simSlotIndex + 1}" },
                                        style = HomeType.caption,
                                        color = Mute
                                    )
                                }
                                Text(if (s.lines.size == 1) "Use this SIM" else "Use", style = HomeType.caption, fontWeight = FontWeight.SemiBold, color = BankAccent)
                            }
                        }
                    }
                }
                is LinkProgress.LowAirtime -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Connecting(s.bank, s.checks, showTrust = false)
                    Spacer(Modifier.height(Space.gap))
                    Text(
                        when {
                            s.amount != null -> "Only ${formatKsh(s.amount)} airtime on ${s.line.label}"
                            else -> "We couldn’t read the airtime on ${s.line.label}"
                        },
                        style = HomeType.rowTitle,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        if (s.reply != null) {
                            "The network said: “${s.reply}”"
                        } else {
                            "${s.bank.shortName}’s USSD is charged to this SIM. Top up airtime, then check again."
                        },
                        style = HomeType.caption,
                        color = Mute,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(Space.gap))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SheetButton("Link anyway", filled = false, onClick = onLinkAnyway, modifier = Modifier.weight(1f))
                        SheetButton("Check again", filled = true, onClick = onRecheck, modifier = Modifier.weight(1f))
                    }
                }
                is LinkProgress.AskRegistered -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Connecting(s.bank, s.checks, showTrust = false)
                    Spacer(Modifier.height(Space.gap))
                    Text(
                        if (s.opened) {
                            "Finish registering on ${s.bank.shortName}’s screen"
                        } else {
                            "Is ${s.bank.shortName} ${s.bank.ussdCode} set up on ${s.line.label}?"
                        },
                        style = HomeType.rowTitle,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        when {
                            s.dialFailed -> "Couldn’t open ${s.bank.ussdCode}. Dial it yourself from ${s.line.label}, then come back."
                            s.opened -> "${s.bank.shortName} will ask for your ID number and a new PIN. You type those yourself, then come back here."
                            else -> "Banks ask you to register once on their USSD before you can send. If you’ve used ${s.bank.ussdCode} on this SIM before, you’re set."
                        },
                        style = HomeType.caption,
                        color = Mute,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(Space.gap))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SheetButton(
                            if (s.opened) "Open ${s.bank.ussdCode} again" else "Register on ${s.bank.ussdCode}",
                            filled = false,
                            onClick = onRegister,
                            modifier = Modifier.weight(1f)
                        )
                        SheetButton(
                            if (s.opened) "I’ve registered" else "Yes, it’s set up",
                            filled = true,
                            onClick = onRegistered,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is LinkProgress.Connected -> Connected(s.bank, s.link.accountTail, s.link.linkedAt, s.lineLabel, s.airtime, onDone, onSend)
                LinkProgress.Idle -> Spacer(Modifier.height(1.dp))
            }
        }
    }
}

@Composable
private fun Connecting(bank: KenyanBank, checks: List<LinkCheck>, showTrust: Boolean = true) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BankTile(bank, size = 56.dp)
        Spacer(Modifier.height(12.dp))
        Text("Connecting to ${bank.shortName}", style = HomeType.section, color = Ink)
        Text("Offline checks on this phone. Takes a few seconds.", style = HomeType.caption, color = Mute)
        Spacer(Modifier.height(Space.gap))
        BankCard {
            checks.forEach { CheckRow(it) }
        }
        if (showTrust) {
            Spacer(Modifier.height(Space.gap))
            BankTrustLines(bank.shortName)
        }
    }
}

@Composable
private fun CheckRow(check: LinkCheck) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            when (check.state) {
                CheckState.RUNNING -> CircularProgressIndicator(strokeWidth = 2.dp, color = BankAccent, modifier = Modifier.size(18.dp))
                CheckState.DONE -> Icon(Icons.Outlined.CheckCircle, contentDescription = "Done", tint = BankAccent)
                CheckState.SKIPPED -> Icon(Icons.Outlined.Remove, contentDescription = "Later", tint = Mute)
                CheckState.WARNING -> Icon(Icons.Outlined.ErrorOutline, contentDescription = "Needs attention", tint = Color(0xFFE0A030))
                CheckState.WAITING -> Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = "Waiting", tint = Hairline)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                check.title,
                style = HomeType.body,
                fontWeight = FontWeight.SemiBold,
                color = if (check.state == CheckState.WAITING) Mute else Ink
            )
            Text(check.detail, style = HomeType.caption, color = Mute)
        }
    }
}

@Composable
private fun Connected(
    bank: KenyanBank,
    tail: String?,
    linkedAt: Long,
    lineLabel: String,
    airtime: String,
    onDone: () -> Unit,
    onSend: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            BankTile(bank, size = 56.dp)
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = BankAccent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(CardWhite)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("${bank.shortName} is connected", style = HomeType.section, color = Ink)
        Text("You can now send with Pesalink from the Bank profile.", style = HomeType.caption, color = Mute)
        Spacer(Modifier.height(Space.gap))
        BankCard {
            BankDetailRow("Account", listOfNotNull(bank.name, maskedTail(tail).ifBlank { null }).joinToString(" "))
            BankDetailRow("Transfers", "Instant (Pesalink)")
            BankDetailRow("Dials", "${bank.ussdCode} from $lineLabel")
            BankDetailRow("Airtime", airtime)
            BankDetailRow("Linked", DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(linkedAt)) + " today")
        }
        Spacer(Modifier.height(Space.gap))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetButton("Done", filled = false, onClick = onDone, modifier = Modifier.weight(1f))
            SheetButton("Send money", filled = true, onClick = onSend, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
internal fun SheetButton(label: String, filled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(
                when {
                    !enabled -> Hairline
                    filled -> Ink
                    else -> BankAccentSoft
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = HomeType.rowTitle,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> Mute
                filled -> com.lipabill.app.ui.theme.Canvas
                else -> BankAccent
            }
        )
    }
}
