package com.lipabill.app.ui.list

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.ui.components.BalanceAmountRow
import com.lipabill.app.ui.components.WalletMark
import com.lipabill.app.ui.theme.LipaPalette
import com.lipabill.app.ui.theme.LocalLipaColors
import com.lipabill.app.ui.theme.asPillLabel
import com.lipabill.app.viewmodel.MonthFlow
import com.lipabill.app.viewmodel.WalletAccount
import com.lipabill.app.viewmodel.walletBoardStatus
import java.time.LocalDate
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.analytics.safeToSpendDetail
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.ActionMetrics
import com.lipabill.app.ui.theme.ActionPay
import com.lipabill.app.ui.theme.ActionTickets
import com.lipabill.app.ui.theme.BrandNavy
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.GeometricSansFamily
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.ui.util.formatWholeMoney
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

/**
 * Phone home in the balance-card layout.
 *
 * Every mobile-money wallet shows its available balance from SMS. Send and Pay sit on that
 * card only where dialing is active. Me is the header pill.
 * Habits sits on the safe-to-spend band. Scan, Search, and Settings stay in the header.
 * The nudge under the card is the safe-to-spend line, or whatever needs attention today.
 */
@Composable
internal fun HomeBoard(
    state: HomeMiddleState,
    actions: HomeMiddleActions,
    balance: Double?,
    account: WalletAccount,
    showFuliza: Boolean,
    fulizaDue: LocalDate?,
    walletPick: BalanceWalletPick,
    onAccountSelected: (WalletAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BalanceCard(
            state = state,
            actions = actions,
            balance = balance,
            account = account,
            showFuliza = showFuliza,
            fulizaDue = fulizaDue,
            walletPick = walletPick,
            onAccountSelected = onAccountSelected
        )
        state.focus?.let { HomeFocusCard(it, actions) }
        SafeToSpendLine(
            safe = state.plan.safe,
            monthFlow = state.plan.monthFlow,
            showSpend = state.plan.safe != null || state.showSendPay,
            onInsights = actions.onInsights,
            onHabits = actions.onHabits
        )
    }
}

@Composable
private fun BalanceCard(
    state: HomeMiddleState,
    actions: HomeMiddleActions,
    balance: Double?,
    account: WalletAccount,
    showFuliza: Boolean,
    fulizaDue: LocalDate?,
    walletPick: BalanceWalletPick,
    onAccountSelected: (WalletAccount) -> Unit
) {
    val front = walletPick.cards.firstOrNull { it.source == walletPick.selected }
        ?: walletPick.cards.firstOrNull()
    // The SIM line (Safaricom · SIM 1 · number ending) sat on the actions. Fuliza still
    // says when it is due, because that is the only place that date appears.
    val status = if (account == WalletAccount.FULIZA) {
        walletBoardStatus(
            account = account,
            card = front,
            selected = walletPick.selected,
            dialWallet = walletPick.dialWallet,
            fulizaDue = fulizaDue,
            offersSendPay = state.showSendPay
        )
    } else {
        ""
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(CardWhite)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val chipLabel = when {
            account == WalletAccount.FULIZA -> "Fuliza"
            front != null -> front.source.label
            else -> walletPick.selected?.label
        }
        if (chipLabel != null) {
            WalletChip(
                label = chipLabel,
                account = account,
                showFuliza = showFuliza,
                walletPick = walletPick,
                onAccountSelected = onAccountSelected
            )
        }
        Spacer(Modifier.height(2.dp))
        val balanceStyle = HomeType.balance
        val heroSize = balanceStyle.fontSize * 1.5f
        BalanceAmountRow(
            balance = balance,
            amountStyle = balanceStyle.copy(
                fontFamily = GeometricSansFamily,
                fontWeight = FontWeight.Bold,
                fontSize = heroSize,
                lineHeight = heroSize
            ),
            centerHero = true,
            caption = account.balanceCaption,
            modifier = Modifier.fillMaxWidth()
        )
        if (status.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                status,
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.recordingPrivacyCover(front?.lineLabel != null || front?.lastDigits != null)
            )
        }
        Spacer(Modifier.height(4.dp))
        QuickActions(state, actions, includeMoney = state.showSendPay)
    }
}

private val WalletTrayShape = RoundedCornerShape(26.dp)
private val FulizaGreen = Color(0xFF15803D)

@Composable
private fun WalletChip(
    label: String,
    account: WalletAccount,
    showFuliza: Boolean,
    walletPick: BalanceWalletPick,
    onAccountSelected: (WalletAccount) -> Unit
) {
    val choices = walletMenu(account, showFuliza, walletPick, onAccountSelected)
    val markSource = if (account == WalletAccount.FULIZA) {
        null
    } else {
        walletPick.cards.firstOrNull { it.source == walletPick.selected }?.source
            ?: walletPick.cards.firstOrNull()?.source
            ?: walletPick.selected
            ?: MoneySource.MPESA
    }
    var open by remember { mutableStateOf(false) }
    var anchorHeight by remember { mutableStateOf(0) }
    val canSwitch = choices.size > 1
    val chevron by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(180),
        label = "walletChevron"
    )
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    Box {
        Row(
            modifier = Modifier
                .onSizeChanged { anchorHeight = it.height }
                .clip(RoundedCornerShape(20.dp))
                .background(SoftBlue)
                .then(
                    if (canSwitch) {
                        Modifier.clickable(role = Role.DropdownList, onClickLabel = "Choose wallet") {
                            open = !open
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (markSource != null) {
                WalletMark(markSource, size = 18.dp)
            } else {
                FulizaMark(18.dp)
            }
            Text(label, style = HomeType.label, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (canSwitch) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Mute,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevron }
                )
            }
        }
        if (open && canSwitch) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, anchorHeight + gapPx),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true)
            ) {
                WalletTray(choices) { choice ->
                    open = false
                    choice.onPick()
                }
            }
        }
    }
}

@Composable
private fun WalletTray(
    choices: List<WalletMenuChoice>,
    onPick: (WalletMenuChoice) -> Unit
) {
    Column(
        modifier = Modifier
            .width(292.dp)
            .heightIn(max = 380.dp)
            .shadow(12.dp, WalletTrayShape)
            .clip(WalletTrayShape)
            .background(CardWhite)
            .border(1.dp, Hairline, WalletTrayShape)
            .selectableGroup()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        choices.forEach { choice ->
            WalletTrayRow(choice, onClick = { onPick(choice) })
        }
    }
}

@Composable
private fun WalletTrayRow(choice: WalletMenuChoice, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (choice.selected) SoftBlue else Color.Transparent)
            .selectable(selected = choice.selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (choice.source != null) {
            WalletMark(choice.source, size = 36.dp)
        } else {
            FulizaMark(36.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                choice.label,
                style = HomeType.rowTitle,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (choice.detail.isNotBlank()) {
                Text(
                    choice.detail,
                    style = HomeType.caption,
                    color = Mute,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.recordingPrivacyCover(choice.coverDetail)
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val figure = choice.balance
            Text(
                figure ?: "--.--",
                style = HomeType.label,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    figure == null -> Mute
                    choice.selected -> Accent
                    else -> Ink
                },
                maxLines = 1,
                modifier = if (figure != null) Modifier.recordingPrivacyCover() else Modifier
            )
            if (choice.selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun FulizaMark(size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(FulizaGreen),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "F",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.46f).sp
        )
    }
}

private data class WalletMenuChoice(
    val label: String,
    val detail: String,
    val balance: String?,
    val source: MoneySource?,
    val selected: Boolean,
    val coverDetail: Boolean,
    val onPick: () -> Unit
)

/** Whole-unit balance for the wallet tray, in the region's own symbol. */
private fun trayBalance(amount: Double): String = formatWholeMoney(amount)

private fun walletMenu(
    account: WalletAccount,
    showFuliza: Boolean,
    walletPick: BalanceWalletPick,
    onAccountSelected: (WalletAccount) -> Unit
): List<WalletMenuChoice> = buildList {
    val showingFuliza = account == WalletAccount.FULIZA
    if (walletPick.cards.isEmpty()) {
        val source = walletPick.selected ?: MoneySource.MPESA
        add(
            WalletMenuChoice(
                label = source.label,
                detail = "",
                balance = null,
                source = source,
                selected = !showingFuliza,
                coverDetail = false
            ) {
                onAccountSelected(WalletAccount.MPESA)
                walletPick.onSelect(source)
            }
        )
    } else {
        val active = walletPick.selected ?: walletPick.cards.first().source
        walletPick.cards.forEach { card ->
            val digits = card.lastDigits?.let { "··$it" }
            add(
                WalletMenuChoice(
                    label = card.source.label,
                    detail = listOfNotNull(card.lineLabel, digits).joinToString(" · "),
                    balance = card.balance?.let(::trayBalance),
                    source = card.source,
                    selected = !showingFuliza && card.source == active,
                    coverDetail = card.lineLabel != null || card.lastDigits != null
                ) {
                    if (showingFuliza) onAccountSelected(WalletAccount.MPESA)
                    walletPick.onSelect(card.source)
                }
            )
        }
    }
    val mpesaOnPhone = walletPick.cards.any { it.source == MoneySource.MPESA } ||
        walletPick.selected == MoneySource.MPESA ||
        walletPick.cards.isEmpty()
    if (showFuliza && mpesaOnPhone) {
        add(
            WalletMenuChoice(
                label = "Fuliza",
                detail = "Overdraft on M-Pesa",
                balance = null,
                source = null,
                selected = showingFuliza,
                coverDetail = false
            ) {
                walletPick.onSelect(MoneySource.MPESA)
                onAccountSelected(WalletAccount.FULIZA)
            }
        )
    }
}

@Composable
private fun QuickActions(
    state: HomeMiddleState,
    actions: HomeMiddleActions,
    includeMoney: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (includeMoney) {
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
        }
        if (includeMoney && !state.sendPayEnabled && !state.disabledReason.isNullOrBlank()) {
            Text(state.disabledReason, style = HomeType.caption, color = Mute)
        }
    }
}

/** Round icon with its name under it. Equal shares keep the row on one line. */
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
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.55f)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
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
                modifier = Modifier.size(22.dp)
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

/** Quiet warm paper in the day, the cool attention blue at night. Not the focus card. */
@Composable
private fun spendBand(): Color =
    if (LocalLipaColors.current.ink == LipaPalette.Dark.ink) SoftBlue else Color(0xFFF6F0E6)

/**
 * The reflective band under the card. The spend copy opens Insights.
 * Habits is its own control on the right: a weekly practice, not a money verb.
 * With nothing to spend yet, the band is just Habits.
 */
@Composable
private fun SafeToSpendLine(
    safe: SafeToSpend?,
    onInsights: () -> Unit,
    onHabits: () -> Unit,
    showSpend: Boolean,
    modifier: Modifier = Modifier,
    monthFlow: MonthFlow? = null
) {
    if (!showSpend) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(spendBand())
                .clickable(role = Role.Button, onClickLabel = "Habits", onClick = onHabits)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.TaskAlt, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Habits", style = HomeType.label, fontWeight = FontWeight.SemiBold, color = Ink)
                Text("Weekly check-in", style = HomeType.caption, color = Mute)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Mute)
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(spendBand())
            .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Open your plan", onClick = onInsights)
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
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
                    tint = Mute,
                    modifier = Modifier.size(18.dp)
                )
            }
        HabitsEntry(onHabits)
    }
}

@Composable
private fun HabitsEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CardWhite)
            .clickable(role = Role.Button, onClickLabel = "Habits", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            Icons.Outlined.TaskAlt,
            contentDescription = null,
            tint = Accent,
            modifier = Modifier.size(18.dp)
        )
        Text("Habits", style = HomeType.caption, fontWeight = FontWeight.SemiBold, color = Ink)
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
    val actionLabel = when (focus) {
        is HomeFocus.PassToday -> "Open pass"
        HomeFocus.CheckIn -> "Start"
        else -> "See plan"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SoftBlue)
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
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Accent)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(actionLabel, style = HomeType.label.asPillLabel(), color = OnAccent, maxLines = 1)
            }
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

