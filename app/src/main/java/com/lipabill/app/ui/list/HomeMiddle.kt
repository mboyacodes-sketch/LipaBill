package com.lipabill.app.ui.list

import com.lipabill.app.ui.theme.ActionTickets
import com.lipabill.app.ui.theme.ActionMetrics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import com.lipabill.app.viewmodel.MonthFlow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.analytics.safeToSpendDetail
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.ActionPay
import com.lipabill.app.ui.theme.BrandNavy
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.viewmodel.BudgetPace
import com.lipabill.app.viewmodel.HomeFocus
import com.lipabill.app.viewmodel.MoneyPlanUi
import com.lipabill.app.viewmodel.RegularPayee
import com.lipabill.app.viewmodel.SafeToSpend
import com.lipabill.app.viewmodel.dueTiming

/** What sits between the cards and the transactions. */
internal data class HomeMiddleState(
    val plan: MoneyPlanUi,
    val focus: HomeFocus?,
    val showSendPay: Boolean,
    val sendPayEnabled: Boolean,
    val disabledReason: String?
)

internal class HomeMiddleActions(
    val onSend: () -> Unit,
    val onPay: () -> Unit,
    val onInsights: () -> Unit,
    val onPasses: () -> Unit,
    val onHabits: () -> Unit,
    val onNotABill: (RegularPayee) -> Unit
)

/** Answers first (what can I spend, what needs me), then one line of actions. */
@Composable
internal fun HomeMiddle(
    state: HomeMiddleState,
    actions: HomeMiddleActions,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Without a wallet there may never be a balance, so only show a real figure there.
        if (state.plan.safe != null || state.showSendPay) {
            SafeToSpendLine(
                safe = state.plan.safe,
                monthFlow = state.plan.monthFlow,
                onClick = actions.onInsights
            )
        }
        state.focus?.let { HomeFocusCard(it, actions) }
        // Equal shares keep all five on one line on narrow phones.
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (state.showSendPay) {
                QuickAction(
                    Icons.Outlined.NorthEast, "Send", actions.onSend, Accent, OnAccent,
                    Modifier.weight(1f), state.sendPayEnabled
                )
                QuickAction(
                    Icons.Outlined.Payments, "Pay", actions.onPay, ActionPay, BrandNavy,
                    Modifier.weight(1f), state.sendPayEnabled
                )
            }
            QuickAction(
                Icons.Outlined.BarChart, "Insights", actions.onInsights, ActionMetrics, BrandNavy,
                Modifier.weight(1f)
            )
            QuickAction(
                Icons.Outlined.ConfirmationNumber, "Passes", actions.onPasses, ActionTickets, BrandNavy,
                Modifier.weight(1f)
            )
            QuickAction(
                Icons.Outlined.TaskAlt, "Habits", actions.onHabits, ActionMetrics, BrandNavy,
                Modifier.weight(1f)
            )
        }
        if (state.showSendPay && !state.sendPayEnabled && !state.disabledReason.isNullOrBlank()) {
            Text(state.disabledReason, style = HomeType.caption, color = Mute)
        }
    }
}

/**
 * Always visible under the wallet cards. Amount is shown outright (not eye-masked);
 * tap opens the plan in Insights. Placeholder when no wallet balance SMS yet.
 */
@Composable
private fun SafeToSpendLine(
    safe: SafeToSpend?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    monthFlow: MonthFlow? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SoftBlue)
            .clickable(role = Role.Button, onClickLabel = "Open your plan", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Safe to spend", style = HomeType.caption, color = Mute)
            if (safe == null) {
                Text(
                    "Shows once a message with your balance arrives.",
                    style = HomeType.label,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            } else {
                Text(
                    text = "${formatKsh(safe.perDay)} a day",
                    style = HomeType.label,
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    modifier = Modifier.recordingPrivacyCover()
                )
                Text(
                    safeToSpendDetail(safe),
                    style = HomeType.caption,
                    color = Mute,
                    maxLines = 2,
                    modifier = Modifier.recordingPrivacyCover()
                )
            }
            monthFlow?.let { flow ->
                Text(
                    buildString {
                        append("This month · ")
                        if (flow.broughtForward >= 1.0) {
                            append("brought ${formatKsh(flow.broughtForward)} · ")
                        }
                        append("in ${formatKsh(flow.moneyIn)} · out ${formatKsh(flow.moneyOut)}")
                    },
                    style = HomeType.caption,
                    color = Ink,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp).recordingPrivacyCover()
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Mute
        )
    }
}

@Composable
private fun HomeFocusCard(focus: HomeFocus, actions: HomeMiddleActions) {
    val title: String
    val detail: String
    val open: () -> Unit
    when (focus) {
        is HomeFocus.FulizaDue -> {
            title = "Fuliza ${dueTiming(focus.daysAway)}"
            detail = "${formatKsh(focus.outstanding)} in your last Fuliza message"
            open = actions.onInsights
        }
        is HomeFocus.BillDue -> {
            title = "${focus.bill.name} ${dueTiming(focus.daysAway).replace("is due", "may be due")}"
            detail = "Usually ${formatKsh(focus.bill.typicalAmount)}"
            open = actions.onInsights
        }
        is HomeFocus.PassToday -> {
            title = focus.title
            detail = focus.status
            open = actions.onPasses
        }
        is HomeFocus.SpendingFast -> {
            val budget = focus.budget
            title = if (budget.pace == BudgetPace.OVER) {
                "${budget.category.label} is over budget"
            } else {
                "${budget.category.label} is close to its budget"
            }
            detail = "${formatKsh(budget.spent)} of ${formatKsh(budget.limit)} spent this month"
            open = actions.onInsights
        }
        HomeFocus.CheckIn -> {
            title = "Your weekly check-in is ready"
            detail = "3 quick guesses about your week"
            open = actions.onHabits
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(CardWhite)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = open)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = HomeType.rowTitle,
                    color = Ink,
                    modifier = Modifier.recordingPrivacyCover(focus !is HomeFocus.CheckIn)
                )
                Text(
                    detail,
                    style = HomeType.body,
                    color = Mute,
                    modifier = Modifier.recordingPrivacyCover(focus !is HomeFocus.CheckIn)
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Mute)
        }
        if (focus is HomeFocus.BillDue) {
            TextButton(
                onClick = { actions.onNotABill(focus.bill) },
                modifier = Modifier.padding(start = 6.dp)
            ) {
                Text("Not a bill", style = HomeType.label, color = Accent)
            }
        }
    }
}

/** Round icon with its name under it. The whole cell is tappable. */
@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    face: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.55f)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(
                    if (enabled) 4.dp else 0.dp,
                    CircleShape,
                    clip = false,
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .clip(CircleShape)
                .background(if (enabled) face else face.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (enabled) iconTint else Mute,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            label,
            style = HomeType.label,
            color = if (enabled) Ink else Mute,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
