package com.lipabill.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.LipaFilterChip
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.viewmodel.WalletAccount

/**
 * Insights wallet switch: the money picture (every wallet and bank, twins reconciled) or Fuliza.
 * Hidden where Fuliza is not offered, since there is nothing to switch to.
 */
@Composable
fun InsightsAccountSwitch(
    account: WalletAccount,
    showFuliza: Boolean,
    onSelect: (WalletAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!showFuliza) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PaymentRailChip(
            label = "All money",
            selected = account == WalletAccount.MPESA,
            onClick = { onSelect(WalletAccount.MPESA) }
        )
        PaymentRailChip(
            label = WalletAccount.FULIZA.chipLabel,
            selected = account == WalletAccount.FULIZA,
            onClick = { onSelect(WalletAccount.FULIZA) }
        )
    }
}

@Composable
fun PaymentRailChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LipaFilterChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        unselectedContainer = SoftBlue,
        unselectedBorder = Color.Transparent
    )
}
