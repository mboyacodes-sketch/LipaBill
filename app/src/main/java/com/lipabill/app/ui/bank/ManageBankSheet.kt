package com.lipabill.app.ui.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.lipabill.app.ui.theme.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lipabill.app.bank.LinkedBank
import com.lipabill.app.bank.maskedTail
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ussd.SimLine
import java.text.DateFormat
import java.util.Date

/**
 * A linked bank's details with Unlink. Unlinking only forgets the link (SIM and account digits):
 * the bank's statements stay in the Bank profile, and it can be linked again anytime.
 */
@Composable
fun ManageBankSheet(
    link: LinkedBank,
    lines: List<SimLine>,
    onUnlink: () -> Unit,
    onDismiss: () -> Unit,
    /** Run linking again (new SIM, re-registered). Null hides it. */
    onRelink: (() -> Unit)? = null
) {
    val bank = link.bank ?: return
    var confirming by remember { mutableStateOf(false) }
    val sim = lines.firstOrNull { it.subscriptionId == link.subscriptionId }?.label
        ?: if (link.subscriptionId >= 0) "SIM not in this phone" else "Not chosen"
    BottomUpSheet(onDismiss = onDismiss) { close ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.page, vertical = Space.gap),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BankTile(bank, size = 56.dp)
            Spacer(Modifier.height(10.dp))
            Text(bank.name, style = HomeType.section, color = Ink)
            Spacer(Modifier.height(Space.gap))
            if (!confirming) {
                BankCard {
                    maskedTail(link.accountTail).ifBlank { null }?.let { BankDetailRow("Account", it) }
                    BankDetailRow("Dials", bank.ussdCode)
                    BankDetailRow("SIM", sim)
                    BankDetailRow("Linked", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(link.linkedAt)))
                }
                Spacer(Modifier.height(Space.gap))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onRelink != null) {
                        SheetButton("Link again", filled = false, onClick = { close(onRelink) }, modifier = Modifier.weight(1f))
                    } else {
                        SheetButton("Close", filled = false, onClick = { close {} }, modifier = Modifier.weight(1f))
                    }
                    SheetButton("Unlink", filled = true, onClick = { confirming = true }, modifier = Modifier.weight(1f))
                }
            } else {
                Text(
                    "Unlink ${bank.shortName}?",
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
                Text(
                    "LipaBill forgets the SIM and account digits for ${bank.shortName} and stops sending from it. " +
                        "Your ${bank.shortName} statements stay, and you can link again anytime.",
                    style = HomeType.caption,
                    color = Mute,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(Space.gap))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SheetButton("Keep", filled = false, onClick = { confirming = false }, modifier = Modifier.weight(1f))
                    UnlinkButton("Unlink ${bank.shortName}", Modifier.weight(1f)) { close(onUnlink) }
                }
            }
            Spacer(Modifier.height(Space.gap))
        }
    }
}

/** Destructive action: red fill, page-coloured text so it reads in light and dark. */
@Composable
private fun UnlinkButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(Expense)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = HomeType.rowTitle, fontWeight = FontWeight.SemiBold, color = Canvas, maxLines = 1)
    }
}
