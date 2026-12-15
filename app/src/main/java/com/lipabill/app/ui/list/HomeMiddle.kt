package com.lipabill.app.ui.list

import androidx.compose.ui.text.style.TextOverflow
import com.lipabill.app.ui.theme.lipaTextButtonColors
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.ui.LipaPillButton
import com.lipabill.app.ui.components.BalanceAmountRow
import com.lipabill.app.ui.components.WalletMark
import com.lipabill.app.ui.theme.LipaPalette
import com.lipabill.app.ui.components.FlagSash
import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.ui.theme.LocalLipaColors
import com.lipabill.app.ui.theme.asPillLabel
import com.lipabill.app.viewmodel.WalletAccount
import com.lipabill.app.viewmodel.walletBoardStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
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
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.ActionMetrics
import com.lipabill.app.ui.theme.ActionPay
import com.lipabill.app.ui.theme.ActionTickets
import com.lipabill.app.ui.theme.BrandNavy
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.ui.util.formatWholeMoney
import com.lipabill.app.viewmodel.BudgetPace
import com.lipabill.app.viewmodel.HabitNudge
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
    val onOpenPass: (Long) -> Unit,
    val onHabits: () -> Unit,
    val onCheckIn: () -> Unit,
    val onNotABill: (RegularPayee) -> Unit,
    val onHabitNudge: (HabitNudge, Boolean) -> Unit = { _, _ -> },
    val onOpenFuliza: () -> Unit = {}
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
    var revealTick by remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(CardWhite)
    ) {
    // The region's flag as a sash in the top-right corner; decorative, behind everything.
    FlagSash(
        region = ActiveRegion.current,
        rippleKey = revealTick,
        modifier = Modifier.matchParentSize()
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
        BalanceAmountRow(
            balance = balance,
            amountStyle = HomeType.balance.copy(fontWeight = FontWeight.Bold),
            centerHero = true,
            caption = account.balanceCaption,
            modifier = Modifier.fillMaxWidth(),
            onRevealChange = { shown -> if (shown) revealTick++ }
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
        // Room under the revealed balance so its digits never crowd the actions.
        Spacer(Modifier.height(12.dp))
        QuickActions(state, actions, includeMoney = state.showSendPay)
    }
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
                    tint = AccentText,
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
                detail = AppCopy.lookup("Overdraft on M-Pesa"),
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
        val shown = AppCopy.phrase(label)
        Text(
            shown,
            style = HomeType.label.script(shown),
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
 * The reflective band under the card. Safe to spend opens Insights.
 * Habits is its own control on the right. The band shows only the daily amount.
 * With nothing to spend yet, the band is just Habits.
 */
@Composable
private fun SafeToSpendLine(
    safe: SafeToSpend?,
    onInsights: () -> Unit,
    onHabits: () -> Unit,
    showSpend: Boolean,
    modifier: Modifier = Modifier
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
            Icon(Icons.Outlined.TaskAlt, contentDescription = null, tint = AccentText, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(AppCopy.phrase("Habits"), style = HomeType.label.script(AppCopy.phrase("Habits")), fontWeight = FontWeight.SemiBold, color = Ink)
                Text(AppCopy.phrase("Weekly check-in"), style = HomeType.caption.script(AppCopy.phrase("Weekly check-in")), color = Mute)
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
                val title = AppCopy.phrase("Safe to spend")
                Text(title, style = HomeType.caption.script(title), color = Mute)
                if (safe == null) {
                    val waiting = AppCopy.phrase("Shows once a message with your balance arrives.")
                    Text(waiting, style = HomeType.label.script(waiting), fontWeight = FontWeight.Bold, color = Ink)
                } else {
                    val perDay = AppCopy.perDay(formatKsh(safe.perDay))
                    Text(
                        perDay,
                        style = HomeType.label.script(perDay),
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        modifier = Modifier.recordingPrivacyCover()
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
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(1.dp)
                .height(40.dp)
                .background(Ink.copy(alpha = 0.1f))
        )
        HabitsEntry(onHabits)
    }
}

@Composable
private fun HabitsEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = AppCopy.phrase("Habits")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Habits", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(Icons.Outlined.TaskAlt, contentDescription = null, tint = AccentText, modifier = Modifier.size(18.dp))
        Text(label, style = HomeType.label.script(label), fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

@Composable
private fun HomeFocusCard(focus: HomeFocus, actions: HomeMiddleActions) {
    val title: String
    val detail: String
    val open: () -> Unit
    when (focus) {
        is HomeFocus.FulizaDue -> {
            title = "${AppCopy.phrase("Fuliza")} ${AppCopy.duePhrase(focus.daysAway)}"
            detail = "${formatKsh(focus.outstanding)} in your last Fuliza message"
            open = actions.onOpenFuliza
        }
        is HomeFocus.BillDue -> {
            title = "${focus.bill.name} ${AppCopy.duePhrase(focus.daysAway, mayBe = true)}"
            detail = "Usually ${formatKsh(focus.bill.typicalAmount)}"
            open = actions.onInsights
        }
        is HomeFocus.PassToday -> {
            title = focus.title
            detail = focus.status
            open = { actions.onOpenPass(focus.ticketId) }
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
            title = AppCopy.phrase("Your weekly check-in is ready")
            detail = AppCopy.phrase("3 quick guesses about your week")
            open = actions.onCheckIn
        }
        is HomeFocus.Nudge -> {
            title = focus.nudge.title
            detail = focus.nudge.detail
            open = { actions.onHabitNudge(focus.nudge, true) }
        }
    }
    val actionLabel = when (focus) {
        is HomeFocus.FulizaDue -> AppCopy.phrase("See Fuliza")
        is HomeFocus.PassToday -> AppCopy.phrase("Open pass")
        HomeFocus.CheckIn -> AppCopy.phrase("Start")
        is HomeFocus.Nudge -> when (focus.nudge) {
            is HabitNudge.PayYourself, is HabitNudge.Windfall, is HabitNudge.Surplus -> "I'll move it"
            is HabitNudge.Pulse -> "Done"
            else -> AppCopy.phrase("See plan")
        }
        else -> AppCopy.phrase("See plan")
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
        if (focus is HomeFocus.Nudge) {
            TextButton(
    colors = lipaTextButtonColors(),
                onClick = { actions.onHabitNudge(focus.nudge, false) },
                modifier = Modifier.padding(start = 6.dp)
            ) {
                Text("Not now", style = HomeType.label, color = AccentText)
            }
        }
        if (focus is HomeFocus.BillDue) {
            TextButton(
    colors = lipaTextButtonColors(),
                onClick = { actions.onNotABill(focus.bill) },
                modifier = Modifier.padding(start = 6.dp)
            ) {
                Text(AppCopy.phrase("Not a bill"), style = HomeType.label.script(AppCopy.phrase("Not a bill")), color = AccentText)
            }
        }
    }
}

private val FulizaDueDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

/** What the home Fuliza card promised: the amount, the day, and the messages it came from. */
@Composable
internal fun FulizaPlanSheet(
    outstanding: Double,
    due: LocalDate?,
    onShowMessages: () -> Unit
) {
    val owed = "${formatKsh(outstanding)} still owed"
    val charges = AppCopy.phrase("Daily charges since your last Fuliza message are not in this amount.")
    val show = AppCopy.phrase("Show Fuliza messages")
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(AppCopy.phrase("Fuliza"), style = HomeType.section.script(AppCopy.phrase("Fuliza")), fontWeight = FontWeight.Bold, color = Ink)
        Text(owed, style = HomeType.section.script(owed), fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.recordingPrivacyCover())
        due?.let {
            Text("Due ${it.format(FulizaDueDate)}", style = HomeType.body, color = Ink)
        }
        Text(charges, style = HomeType.body.script(charges), color = Mute)
        LipaPillButton(label = show, onClick = onShowMessages)
    }
}

