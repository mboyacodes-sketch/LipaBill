package com.lipabill.app.ui.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lipabill.app.bank.LinkedBank
import com.lipabill.app.bank.maskedTail
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.util.formatKsh

/**
 * Bank profile's top of Home: linked accounts with the balance from their latest SMS,
 * Send with Pesalink and Link a bank.
 */
@Composable
fun BankHomeBoard(
    linked: List<LinkedBank>,
    balances: Map<MoneySource, Double>,
    onSend: () -> Unit,
    onLink: () -> Unit,
    onInsights: () -> Unit,
    onManage: (LinkedBank) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Hidden until tapped, like the mobile-money balance.
    var showAmounts by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(CardWhite)
                .padding(16.dp)
        ) {
            Text("BANK", style = HomeType.label, color = BankAccent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            if (linked.isEmpty()) {
                Text("Link your bank to send with Pesalink", style = HomeType.rowTitle, fontWeight = FontWeight.SemiBold, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Bank to bank, instant, over your bank’s USSD. No internet needed.",
                    style = HomeType.caption,
                    color = Mute
                )
            } else {
                linked.forEachIndexed { i, link ->
                    val bank = link.bank ?: return@forEachIndexed
                    if (i > 0) HorizontalDivider(color = Hairline, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Manage ${bank.shortName}") { onManage(link) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BankTile(bank, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(bank.shortName, style = HomeType.rowTitle, fontWeight = FontWeight.SemiBold, color = Ink)
                            Text(
                                listOf(maskedTail(link.accountTail), bank.ussdCode).filter { it.isNotBlank() }.joinToString(" · "),
                                style = HomeType.caption,
                                color = Mute
                            )
                        }
                        val balance = bank.source?.let { balances[it] }
                        Text(
                            when {
                                balance == null -> "—"
                                !showAmounts -> "KSh ••••"
                                else -> formatKsh(balance)
                            },
                            style = HomeType.amount,
                            color = Ink,
                            modifier = Modifier
                                .clickable(
                                    enabled = balance != null,
                                    role = Role.Button,
                                    onClickLabel = if (showAmounts) "Hide balance" else "Show balance"
                                ) { showAmounts = !showAmounts }
                                .recordingPrivacyCover(balance != null && showAmounts)
                        )
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Mute,
                            modifier = Modifier.padding(start = 4.dp).size(20.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoardAction(
                    icon = Icons.Outlined.SwapHoriz,
                    label = "Send",
                    filled = true,
                    enabled = linked.isNotEmpty(),
                    onClick = onSend,
                    modifier = Modifier.weight(1f)
                )
                BoardAction(Icons.Outlined.Add, "Link bank", filled = false, enabled = true, onClick = onLink, modifier = Modifier.weight(1f))
                BoardAction(Icons.Outlined.Insights, "Insights", filled = false, enabled = true, onClick = onInsights, modifier = Modifier.weight(1f))
            }
        }

    }
}

@Composable
private fun BoardAction(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        !enabled -> Hairline
        filled -> BankAccent
        else -> BankAccentSoft
    }
    val fg = when {
        !enabled -> Mute
        filled -> com.lipabill.app.ui.theme.Canvas
        else -> BankAccent
    }
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = HomeType.caption, fontWeight = FontWeight.SemiBold, color = fg)
    }
}
