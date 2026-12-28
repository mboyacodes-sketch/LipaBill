package com.lipabill.app.ui.analytics

import androidx.compose.ui.unit.isSpecified
import com.lipabill.app.ui.theme.lipaTextButtonColors
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.lipabill.app.data.model.localDate
import kotlinx.coroutines.launch
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.ui.LipaChipHeight
import com.lipabill.app.ui.LipaPillButton
import com.lipabill.app.ui.components.CounterpartyAvatar
import com.lipabill.app.ui.components.txAmountColor
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.ActionMetrics
import com.lipabill.app.ui.theme.ActionPay
import com.lipabill.app.ui.theme.ActionTickets
import com.lipabill.app.ui.theme.BrandNavy
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Income
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.LabelBlue
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.OnPastel
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.theme.asPillLabel
import com.lipabill.app.ui.util.categoryDisc
import com.lipabill.app.ui.util.categoryInk
import com.lipabill.app.ui.util.displayLabel
import com.lipabill.app.ui.util.formatActivityTime
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.viewmodel.AnalyticsSummary
import com.lipabill.app.viewmodel.BudgetStatus
import com.lipabill.app.viewmodel.ChallengeCardKind
import com.lipabill.app.viewmodel.CounterpartySpend
import com.lipabill.app.viewmodel.DayFlow
import com.lipabill.app.viewmodel.FeeSummary
import com.lipabill.app.viewmodel.InsightBadge
import com.lipabill.app.viewmodel.InsightChallenge
import com.lipabill.app.viewmodel.LedgerSignal
import com.lipabill.app.viewmodel.PeriodBar
import com.lipabill.app.viewmodel.PulseCell
import com.lipabill.app.viewmodel.RegularPayee
import com.lipabill.app.viewmodel.RingSlice
import com.lipabill.app.viewmodel.SpendSlice
import com.lipabill.app.viewmodel.SpendingHabit
import com.lipabill.app.viewmodel.TypeBreakdown
import com.lipabill.app.viewmodel.recentSpendMonths
import com.lipabill.app.viewmodel.spendingRing
import com.lipabill.app.viewmodel.WalletAccount
import com.lipabill.app.viewmodel.billLikeComingUp
import com.lipabill.app.viewmodel.busiestDayLabel
import com.lipabill.app.viewmodel.calendarAmountLabel
import com.lipabill.app.viewmodel.dueCopy
import com.lipabill.app.viewmodel.fulizaDueCopy
import com.lipabill.app.viewmodel.monthPulseCalendar
import com.lipabill.app.viewmodel.pulseMonthSpan
import com.lipabill.app.viewmodel.regularCadenceCopy
import com.lipabill.app.viewmodel.spendShareOfIncome
import com.lipabill.app.viewmodel.upcomingDue
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val monthTitleFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

internal val CardShape = RoundedCornerShape(20.dp)

/** Amber for days that ended down despite money coming in; differs from red in hue and lightness. */
internal val NetDown = Color(0xFFD97706)

/** Calendar fill per kind of day. Each differs in hue and lightness so they read apart. */
@Composable
internal fun DayFlow.fill(): Color = when (this) {
    DayFlow.IN_ONLY -> Income.copy(alpha = 0.18f)
    DayFlow.OUT_ONLY -> Expense.copy(alpha = 0.16f)
    DayFlow.NET_UP -> Accent.copy(alpha = 0.22f)
    DayFlow.NET_DOWN -> NetDown.copy(alpha = 0.26f)
    DayFlow.NONE -> Color.Transparent
}

// region Hero

@Composable
internal fun HeroCard(
    stats: AnalyticsSummary,
    account: WalletAccount,
    showFigures: Boolean,
    fulizaOutstanding: Double?,
    fulizaDue: LocalDate?
) {
    val soft = OnAccent.copy(alpha = 0.82f)
    val mpesa = account == WalletAccount.MPESA
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Accent)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = stats.heroLabel.ifEmpty { stats.rangeLabel }.uppercase(currentJavaLocale()),
            style = HomeType.caption,
            color = soft,
            letterSpacing = 0.6.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stats.keptHeadline ?: stats.storyHeadline,
            style = HomeType.greeting,
            color = OnAccent,
            modifier = Modifier.recordingPrivacyCover(stats.keptHeadline == null && stats.storyNamesPayee)
        )
        val detail = if (stats.keptHeadline != null) null else stats.storyDetail
        if (detail != null) {
            Text(detail, style = HomeType.body, color = soft)
        }
        if (fulizaOutstanding != null && fulizaOutstanding > 0.0) {
            val due = fulizaDue?.let { " · ${fulizaDueCopy(it, LocalDate.now())}" }.orEmpty()
            Text(
                text = (if (mpesa) "Fuliza outstanding " else "Outstanding ") + formatKsh(fulizaOutstanding) + due,
                style = HomeType.label,
                color = AccentText,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(OnAccent)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .recordingPrivacyCover()
            )
        }
        if (showFigures) {
            val showBrought = mpesa && stats.broughtForward >= 1.0
            Row(modifier = Modifier.fillMaxWidth()) {
                if (showBrought) {
                    HeroFigure(
                        label = "Brought forward",
                        amount = stats.broughtForward,
                        modifier = Modifier.weight(1f)
                    )
                }
                HeroFigure(
                    label = if (mpesa) "Came in" else account.inflowLabel,
                    amount = stats.incomeTotal,
                    modifier = Modifier.weight(1f)
                )
                HeroFigure(
                    label = if (mpesa) "Went out" else account.outflowLabel,
                    amount = stats.expenseTotal,
                    modifier = Modifier.weight(1f)
                )
            }
            // With an opening balance, “what you had” = brought + receipts.
            val available = if (showBrought) {
                stats.broughtForward + stats.incomeTotal
            } else {
                stats.incomeTotal
            }
            val share = if (mpesa) spendShareOfIncome(stats.expenseTotal, available) else null
            if (share != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(OnAccent.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(share.toFloat().coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(OnAccent)
                        )
                    }
                    Text(
                        text = if (showBrought) {
                            "${(share * 100).roundToInt()}% of what you had has gone out " +
                                "(brought forward + money in, fees included)"
                        } else {
                            "${(share * 100).roundToInt()}% of what came in has gone out " +
                                "(fees included, reversed payments left out)"
                        },
                        style = HomeType.caption,
                        color = soft
                    )
                }
            }
        }
    }
}

@Composable
internal fun HeroFigure(label: String, amount: Double, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = HomeType.caption, color = OnAccent.copy(alpha = 0.82f))
        Text(
            text = formatKsh(amount),
            style = HomeType.rowTitle,
            color = OnAccent,
            maxLines = 1,
            softWrap = false
        )
    }
}

// endregion

// region What keeps costing you

internal enum class CostTab { REGULARS, FEES, HABITS }

internal const val REGULARS_SHOWN = 5

@Composable
internal fun CostingYouCard(
    regulars: List<RegularPayee>,
    fees: FeeSummary,
    expense: Double,
    habit: SpendingHabit?,
    onEssential: (String, Boolean) -> Unit,
    onWatch: (String, Boolean) -> Unit,
    onSeePayments: (RegularPayee) -> Unit = {}
) {
    var tab by remember { mutableStateOf(CostTab.REGULARS) }
    var showEssential by remember { mutableStateOf(false) }
    var showAllRegulars by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now() }
    val shown = regulars.filterNot { it.essential }
    val essential = regulars.filter { it.essential }
    val feeShare = if (expense > 0.0) (fees.total / expense * 100).roundToInt() else null
    InsightCard(title = "What keeps costing you", caption = "Money that leaves again and again") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CostTile(
                title = "Regulars",
                value = when {
                    shown.isNotEmpty() -> formatKsh(shown.sumOf { it.monthlyCost })
                    essential.isNotEmpty() -> formatKsh(essential.sumOf { it.monthlyCost })
                    else -> "—"
                },
                caption = when {
                    shown.isNotEmpty() ->
                        "a month · ${shown.size} payee${if (shown.size == 1) "" else "s"}"
                    essential.isNotEmpty() ->
                        "${essential.size} essential · all-time"
                    else -> "None yet"
                },
                selected = tab == CostTab.REGULARS,
                onClick = { tab = CostTab.REGULARS },
                modifier = Modifier.weight(1f)
            )
            CostTile(
                title = "Fees",
                value = formatKsh(fees.frictionTotal),
                caption = feeShare?.let { "$it% of spend" } ?: "this period",
                selected = tab == CostTab.FEES,
                onClick = { tab = CostTab.FEES },
                modifier = Modifier.weight(1f)
            )
            CostTile(
                title = "Habits",
                value = habit?.let { "${it.visits} visits" } ?: "—",
                caption = habit?.name ?: "None this period",
                privateCaption = habit != null,
                selected = tab == CostTab.HABITS,
                onClick = { tab = CostTab.HABITS },
                modifier = Modifier.weight(1f)
            )
        }
        when (tab) {
            CostTab.REGULARS -> Column {
                if (regulars.isEmpty()) {
                    Text(
                        "Bills and shops you pay on a regular schedule show up here. " +
                            "This looks at your whole history, not just this period.",
                        style = HomeType.body,
                        color = Mute
                    )
                } else if (shown.isEmpty() && essential.isNotEmpty() && !showEssential) {
                    Text(
                        "All regulars are marked essential. Tap below to review them.",
                        style = HomeType.body,
                        color = Mute
                    )
                }
                // Most expensive first; the top five keep the card short.
                val listed = if (showAllRegulars) shown else shown.take(REGULARS_SHOWN)
                listed.forEach { regular ->
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    RegularRow(regular, today, onEssential, onWatch, onSeePayments)
                }
                if (shown.size > REGULARS_SHOWN) {
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    TextButton(colors = lipaTextButtonColors(), onClick = { showAllRegulars = !showAllRegulars }) {
                        Text(
                            if (showAllRegulars) "Show top $REGULARS_SHOWN" else "Show all ${shown.size} regulars",
                            style = HomeType.label,
                            color = AccentText
                        )
                    }
                }
                if (essential.isNotEmpty()) {
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable(role = Role.Button) { showEssential = !showEssential },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${essential.size} essential payee${if (essential.size == 1) "" else "s"} " +
                                "hidden (${essential.joinToString { it.name }}) · ",
                            style = HomeType.caption,
                            color = Mute,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .recordingPrivacyCover()
                        )
                        Text(if (showEssential) "hide" else "show", style = HomeType.caption, color = AccentText)
                    }
                    if (showEssential) {
                        essential.forEach { regular ->
                            HorizontalDivider(color = Hairline, thickness = 1.dp)
                            RegularRow(regular, today, onEssential, onWatch, onSeePayments)
                        }
                    }
                }
            }
            CostTab.FEES -> Column(verticalArrangement = Arrangement.spacedBy(Space.tight)) {
                Text(
                    text = "${formatKsh(fees.frictionTotal)} went on transaction fees this period.",
                    style = HomeType.body,
                    color = Ink
                )
                if (fees.fulizaFees > 0.0) {
                    Text(
                        "Includes ${formatKsh(fees.fulizaFees)} in Fuliza access fees. The draw itself is not spend.",
                        style = HomeType.caption,
                        color = Mute
                    )
                }
                if (fees.unknownCount > 0) {
                    Text(
                        "${fees.unknownCount} payments had no fee on the message, so this is a minimum.",
                        style = HomeType.caption,
                        color = Mute
                    )
                }
                if (feeShare != null) {
                    Text("That’s $feeShare% of everything that went out.", style = HomeType.caption, color = Mute)
                }
                if (fees.withdrawCount > 0) {
                    Text(
                        text = "Cash withdrawals: ${fees.withdrawCount} · ${formatKsh(fees.withdrawFees)} in fees",
                        style = HomeType.caption,
                        color = Mute
                    )
                }
            }
            CostTab.HABITS -> if (habit == null) {
                Text("No one place stands out this period.", style = HomeType.body, color = Mute)
            } else {
                // Name on its own line so recording covers the payee but keeps the figures.
                Column {
                    Text(habit.name, style = HomeType.body, color = Ink, modifier = Modifier.recordingPrivacyCover())
                    Text(
                        "${habit.visits} times this period, ${formatKsh(habit.total)} in all.",
                        style = HomeType.body,
                        color = Ink
                    )
                }
            }
        }
    }
}

@Composable
internal fun CostTile(
    title: String,
    value: String,
    caption: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    privateCaption: Boolean = false
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .heightIn(min = 88.dp)
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Hairline, shape)
            .background(if (selected) SoftBlue else CardWhite)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            title.uppercase(currentJavaLocale()),
            style = HomeType.caption,
            color = if (selected) AccentText else Mute,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
        Text(
            text = value,
            style = HomeType.label,
            color = Ink,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = caption,
            style = HomeType.caption,
            color = Mute,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.recordingPrivacyCover(privateCaption)
        )
    }
}

@Composable
internal fun RegularRow(
    regular: RegularPayee,
    today: LocalDate,
    onEssential: (String, Boolean) -> Unit,
    onWatch: (String, Boolean) -> Unit,
    onSeePayments: (RegularPayee) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Payee options") { menu = true }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialDisc(name = regular.name, fill = SoftBlue, tint = Accent)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    regular.name,
                    style = HomeType.rowTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.recordingPrivacyCover()
                )
                Text(regularCadenceCopy(regular, today), style = HomeType.caption, color = Mute)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    formatKsh(regular.typicalAmount),
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.Bold
                )
                when {
                    regular.essential -> Pill("Essential")
                    regular.watched -> Pill("Watching")
                    else -> Text(
                        "Watch it",
                        style = HomeType.caption,
                        color = AccentText,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onWatch(regular.key, true) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("See payments") },
                onClick = {
                    menu = false
                    onSeePayments(regular)
                }
            )
            DropdownMenuItem(
                text = { Text(if (regular.watched) "Stop watching" else "Watch it") },
                onClick = {
                    menu = false
                    onWatch(regular.key, !regular.watched)
                }
            )
            DropdownMenuItem(
                text = { Text(if (regular.essential) "Not essential" else "Mark essential") },
                onClick = {
                    menu = false
                    onEssential(regular.key, !regular.essential)
                }
            )
        }
    }
}

@Composable
internal fun Pill(text: String) {
    Text(
        text = text,
        style = HomeType.caption,
        color = AccentText,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SoftBlue)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

// endregion

// region Tip and challenge

private val ReadingFills = listOf(ActionPay, ActionMetrics, ActionTickets, Color(0xFFF6F0E6))

/**
 * Readings sit on the canvas as separate notes, not as another white card.
 * An empty note stays up so the section is there even when no rule matched.
 */
@Composable
internal fun ReadingsStrip(signals: List<LedgerSignal>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "READINGS",
            style = HomeType.caption,
            color = Mute,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 16.dp)
        )
        if (signals.isEmpty()) {
            ReadingNote(
                title = "Nothing to flag",
                detail = "Nothing in the messages needs a note.",
                fill = SoftBlue,
                onFill = Ink,
                detailColor = Mute
            )
        } else {
            signals.forEachIndexed { index, signal ->
                ReadingNote(
                    title = signal.title,
                    detail = signal.detail,
                    fill = ReadingFills[index % ReadingFills.size],
                    onFill = BrandNavy,
                    detailColor = BrandNavy.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun ReadingNote(
    title: String,
    detail: String,
    fill: Color,
    onFill: Color,
    detailColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            title,
            style = HomeType.body,
            color = onFill,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.recordingPrivacyCover()
        )
        Text(
            detail,
            style = HomeType.caption,
            color = detailColor,
            modifier = Modifier.recordingPrivacyCover()
        )
    }
}

@Composable
internal fun FeeTipCard(withdrawCount: Int, withdrawFees: Double, onSee: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(ActionMetrics)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White)
        ) {
            Icon(
                Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = OnPastel,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "FEE TIP",
                style = HomeType.caption,
                color = OnPastel,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            Text(
                text = "You withdrew cash $withdrawCount times this period and paid " +
                    "${formatKsh(withdrawFees)} in fees. Fewer, larger withdrawals usually cost less per shilling.",
                style = HomeType.body,
                color = OnPastel
            )
            Box(
                modifier = Modifier
                    .height(LipaChipHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .clickable(role = Role.Button, onClick = onSee)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "See the $withdrawCount withdrawals",
                    style = HomeType.label.asPillLabel(),
                    color = OnPastel,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun ChallengeCard(
    challenge: InsightChallenge?,
    habit: SpendingHabit?,
    quietStreak: Int,
    onStart: (String) -> Unit,
    onCheckIn: () -> Unit,
    checkInDone: Boolean = false,
    onOpenBreakPayment: (Long) -> Unit = {},
    onDismissCompleted: () -> Unit = {}
) {
    InsightCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val label = when (challenge?.kind) {
                ChallengeCardKind.ACTIVE -> "Cost cutter · day ${challenge.day} of ${challenge.totalDays}"
                ChallengeCardKind.COMPLETED -> "Cost cutter · done"
                ChallengeCardKind.BROKEN -> "Cost cutter · ended"
                else -> "Cost cutter · 7 days"
            }
            Text(
                label.uppercase(currentJavaLocale()),
                style = HomeType.caption,
                color = AccentText,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.weight(1f)
            )
            if (quietStreak >= 2) {
                Text(
                    "$quietStreak quiet days",
                    style = HomeType.caption,
                    color = Income,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Income.copy(alpha = 0.12f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }
        if (challenge == null) {
            if (habit == null) return@InsightCard
            Text(
                "Skip ${habit.name} this week",
                style = HomeType.section,
                color = Ink,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.recordingPrivacyCover()
            )
            Text(
                text = "You paid them ${habit.visits} times this period, ${formatKsh(habit.total)} in all. " +
                    "Seven days off keeps that money in your wallet.",
                style = HomeType.body,
                color = Mute
            )
            PrimaryAction(text = "Start", onClick = { onStart(habit.name) })
            return@InsightCard
        }
        Text(challenge.title, style = HomeType.section, color = Ink, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(challenge.totalDays) { index ->
                val date = challenge.startDate.plusDays(index.toLong())
                val done = when (challenge.kind) {
                    ChallengeCardKind.COMPLETED -> true
                    ChallengeCardKind.ACTIVE -> index < challenge.day - 1
                    else -> false
                }
                val today = challenge.kind == ChallengeCardKind.ACTIVE && index == challenge.day - 1
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (done) Accent else if (today) CardWhite else Canvas)
                        .then(if (today) Modifier.border(2.dp, Accent, RoundedCornerShape(10.dp)) else Modifier)
                ) {
                    Text(
                        date.dayOfWeek.getDisplayName(TextStyle.NARROW, currentJavaLocale()),
                        style = HomeType.caption,
                        fontWeight = FontWeight.Bold,
                        color = if (done) OnAccent else if (today) AccentText else Mute
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when {
                        challenge.kind == ChallengeCardKind.BROKEN -> "You made a payment"
                        challenge.kept == null -> "Still clear"
                        else -> "Kept so far"
                    },
                    style = HomeType.caption,
                    color = Mute
                )
                val kept = challenge.kept
                if (challenge.kind != ChallengeCardKind.BROKEN && kept != null) {
                    Text(
                        formatKsh(kept),
                        style = HomeType.rowTitle,
                        color = Income,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            when {
                // Weekly quiz — once per ISO week (same gate as RecapCard).
                challenge.kind == ChallengeCardKind.ACTIVE && !checkInDone ->
                    PrimaryAction(text = "Check in", onClick = onCheckIn)
                challenge.kind == ChallengeCardKind.COMPLETED ->
                    PrimaryAction(text = "Done", onClick = onDismissCompleted)
                challenge.kind == ChallengeCardKind.BROKEN &&
                    challenge.breakingTransactionId != null ->
                    PrimaryAction(
                        text = "See payment",
                        onClick = { onOpenBreakPayment(challenge.breakingTransactionId) }
                    )
                habit != null &&
                    challenge.kind != ChallengeCardKind.ACTIVE ->
                    PrimaryAction(text = "Start again", onClick = { onStart(habit.name) })
            }
        }
    }
}

@Composable
internal fun PrimaryAction(text: String, onClick: () -> Unit) {
    LipaPillButton(
        label = text,
        onClick = onClick,
        maxLines = 1
    )
}

// endregion

// region Rhythm: day grid or month bars

@Composable
internal fun RhythmCard(
    stats: AnalyticsSummary,
    fuliza: Boolean,
    onMonthChange: (YearMonth) -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {}
) {
    val showCalendar = stats.pulse.isNotEmpty()
    val title = when {
        showCalendar -> "Day by day"
        stats.periodBars.firstOrNull()?.label?.length == 4 -> "Year by year"
        else -> "Month by month"
    }
    val caption = when {
        showCalendar -> "Swipe between months to change what Insights shows"
        else -> stats.busiestLabel?.let {
            "Busiest: $it, ${formatKsh(stats.busiestTotal)} ${if (fuliza) "drawn" else "out"}"
        } ?: "${stats.quietDays} days with no money out"
    }
    val today = LocalDate.now()
    val periodFrom = stats.periodFrom ?: today.withDayOfMonth(1)
    val periodTo = stats.periodTo ?: today
    val filterMonth = YearMonth.from(periodTo)
    val months = remember(
        stats.inflowByDate,
        stats.outflowByDate,
        stats.regulars,
        today
    ) {
        pulseMonthSpan(
            today = today,
            inflowByDate = stats.inflowByDate,
            outflowByDate = stats.outflowByDate,
            regulars = stats.regulars
        )
    }
    val initialPage = remember(months, filterMonth) {
        months.indexOf(filterMonth).coerceAtLeast(0)
    }
    val pager = rememberPagerState(initialPage = initialPage, pageCount = { months.size })
    val scope = rememberCoroutineScope()
    // Only a tap opens a day — never pre-select today.
    var selectedDate by remember(filterMonth) { mutableStateOf<LocalDate?>(null) }
    // Period pill / Today: keep the pager on the filter's month.
    LaunchedEffect(filterMonth, months) {
        selectedDate = null
        val page = months.indexOf(filterMonth)
        if (page >= 0 && page != pager.currentPage && !pager.isScrollInProgress) {
            pager.scrollToPage(page)
        }
    }
    val visibleMonth = months.getOrNull(pager.currentPage) ?: filterMonth
    val billRegulars = remember(stats.regulars) { stats.regulars.filter(::billLikeComingUp) }
    fun cellsFor(month: YearMonth): List<PulseCell> {
        val activeFrom: LocalDate
        val activeTo: LocalDate
        if (month == filterMonth) {
            activeFrom = periodFrom
            activeTo = periodTo
        } else {
            // Browsing another month uses the whole month until the swipe commits.
            activeFrom = month.atDay(1)
            activeTo = month.atEndOfMonth().coerceAtMost(today)
        }
        return monthPulseCalendar(
            month = month,
            today = today,
            inflowByDate = stats.inflowByDate,
            outflowByDate = stats.outflowByDate,
            regulars = billRegulars,
            activeFrom = activeFrom,
            activeTo = activeTo
        )
    }
    val cellsByMonth = remember(
        months,
        filterMonth,
        periodFrom,
        periodTo,
        today,
        stats.inflowByDate,
        stats.outflowByDate,
        billRegulars
    ) {
        months.associateWith { cellsFor(it) }
    }
    LaunchedEffect(pager.settledPage, months, filterMonth) {
        val month = months.getOrNull(pager.settledPage) ?: return@LaunchedEffect
        if (month != filterMonth) {
            selectedDate = null
            onMonthChange(month)
            return@LaunchedEffect
        }
        if (selectedDate != null && YearMonth.from(selectedDate) != month) {
            selectedDate = null
        }
    }
    val zone = remember { ZoneId.systemDefault() }
    val txsByDate = remember(stats.periodTransactions, zone) {
        stats.periodTransactions
            .groupBy { it.localDate(zone) }
            .mapValues { (_, rows) -> rows.sortedByDescending { it.timestampMillis } }
    }
    val comingUp = if (fuliza) emptyList() else upcomingDue(stats.regulars, today)
    InsightCard(title = title, caption = caption) {
        if (showCalendar && months.isNotEmpty()) {
            val calendarView = LocalView.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        val bounds = coords.boundsInWindow()
                        val inView = bounds.bottom > 0f &&
                            bounds.top < calendarView.height.toFloat()
                        if (!inView && selectedDate != null) {
                            selectedDate = null
                        }
                    }
            ) {
                MonthPulsePager(
                    months = months,
                    pagerPage = pager.currentPage,
                    onPageChange = { page -> scope.launch { pager.animateScrollToPage(page) } },
                    pager = pager,
                    monthLabel = visibleMonth.format(monthTitleFormat),
                    cellsForPage = { page ->
                        cellsByMonth[months[page]].orEmpty()
                    },
                    fuliza = fuliza,
                    selectedDate = selectedDate,
                    onSelect = { date ->
                        selectedDate = if (selectedDate == date) null else date
                    },
                    txsByDate = txsByDate,
                    onOpenTransaction = onOpenTransaction
                )
            }
            if (fuliza) {
                LegendSwatch(fill = DayFlow.OUT_ONLY.fill(), border = null, label = "Drawn")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendSwatch(fill = DayFlow.IN_ONLY.fill(), border = null, label = "Only in")
                        LegendSwatch(fill = DayFlow.OUT_ONLY.fill(), border = null, label = "Only out")
                        LegendSwatch(fill = CardWhite, border = Accent, label = "Due")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LegendSwatch(fill = DayFlow.NET_UP.fill(), border = null, label = "In and out, more in")
                        LegendSwatch(fill = DayFlow.NET_DOWN.fill(), border = null, label = "In and out, more out")
                    }
                }
            }
        } else if (stats.periodBars.isNotEmpty()) {
            PeriodBars(bars = stats.periodBars, fuliza = fuliza)
        }
        if (comingUp.isNotEmpty()) {
            ComingUp(
                regulars = comingUp,
                today = today,
                onSelect = { date ->
                    val month = YearMonth.from(date)
                    val page = months.indexOf(month)
                    if (page >= 0) {
                        scope.launch { pager.animateScrollToPage(page) }
                        selectedDate = date
                    }
                }
            )
        }
    }
}

@Composable
private fun MonthPulsePager(
    months: List<YearMonth>,
    pagerPage: Int,
    onPageChange: (Int) -> Unit,
    pager: PagerState,
    monthLabel: String,
    cellsForPage: (Int) -> List<PulseCell>,
    fuliza: Boolean,
    selectedDate: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    txsByDate: Map<LocalDate, List<MpesaTransaction>>,
    onOpenTransaction: (Long) -> Unit
) {
    // SoftBlue panel so the month grid reads apart from the white Insight card.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SoftBlue)
            .padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (pagerPage > 0) onPageChange(pagerPage - 1) },
                enabled = pagerPage > 0
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous month"
                )
            }
            Text(
                text = monthLabel,
                style = HomeType.rowTitle,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { if (pagerPage < months.lastIndex) onPageChange(pagerPage + 1) },
                enabled = pagerPage < months.lastIndex
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next month"
                )
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top
        ) { page ->
            PulseGrid(
                cells = cellsForPage(page),
                fuliza = fuliza,
                selectedDate = selectedDate,
                onSelect = onSelect,
                txsByDate = txsByDate,
                onOpenTransaction = onOpenTransaction
            )
        }
    }
}

/** Regular payments due soon or overdue, so the "due" marks on the calendar say what they are. */
@Composable
internal fun ComingUp(
    regulars: List<RegularPayee>,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(com.lipabill.app.ui.locale.AppCopy.phrase("Coming up"), style = HomeType.rowTitle.script(com.lipabill.app.ui.locale.AppCopy.phrase("Coming up")), color = Ink)
        Text(
            "Bills and regular payments due soon, based on when you usually pay them.",
            style = HomeType.caption,
            color = Mute
        )
        regulars.forEach { regular ->
            val overdue = regular.nextDue.isBefore(today)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Show on calendar") { onSelect(regular.nextDue) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InitialDisc(name = regular.name, fill = SoftBlue, tint = Ink)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        regular.name,
                        style = HomeType.rowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.recordingPrivacyCover()
                    )
                    Text(
                        dueCopy(regular.nextDue, today) + (if (regular.essential) " · Essential" else ""),
                        style = HomeType.caption,
                        color = if (overdue) Expense else Mute
                    )
                }
                Text(
                    "~" + formatKsh(regular.typicalAmount),
                    style = HomeType.rowTitle,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun LegendSwatch(fill: Color, border: Color?, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(fill)
                .then(if (border != null) Modifier.border(2.dp, border, CircleShape) else Modifier)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = HomeType.caption, color = Mute)
    }
}

@Composable
internal fun PulseGrid(
    cells: List<PulseCell>,
    fuliza: Boolean,
    selectedDate: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    txsByDate: Map<LocalDate, List<MpesaTransaction>> = emptyMap(),
    onOpenTransaction: (Long) -> Unit = {}
) {
    val selected = cells.firstOrNull { it.date == selectedDate }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                Text(
                    text = day,
                    style = HomeType.caption,
                    color = Mute,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(70.dp)
            ) {
                week.forEach { cell ->
                    PulseDayCell(
                        cell = cell,
                        selected = cell.date == selectedDate,
                        onSelect = { if (cell.isActive || cell.isDue) onSelect(cell.date) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(7 - week.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
            // Panel stays under this week while the selected day is in it; only the
            // cell + txs are refreshed — no expand/collapse mount cycle.
            if (selected != null && week.any { it.date == selected.date }) {
                CalendarDayTxnPanel(
                    cell = selected,
                    txs = txsByDate[selected.date].orEmpty(),
                    fuliza = fuliza,
                    onOpenTransaction = onOpenTransaction
                )
            }
        }
    }
}

@Composable
private fun CalendarDayTxnPanel(
    cell: PulseCell,
    txs: List<MpesaTransaction>,
    fuliza: Boolean,
    onOpenTransaction: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Canvas)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (cell.isToday) "Today" else busiestDayLabel(cell.date),
            style = HomeType.caption,
            color = Mute,
            fontWeight = FontWeight.SemiBold
        )
        if (txs.isEmpty()) {
            when {
                cell.isFuture && !cell.isDue ->
                    Text("Not yet", style = HomeType.body, color = Mute)
                cell.isDue -> { /* dues listed below */ }
                else ->
                    Text("Nothing moved this day", style = HomeType.body, color = Mute)
            }
        } else {
            txs.forEach { tx ->
                CalendarDayTxnRow(tx = tx, fuliza = fuliza, onOpen = { onOpenTransaction(tx.id) })
            }
        }
        cell.due.forEach { regular ->
            Text(
                "Due: ${regular.name} · ~${formatKsh(regular.typicalAmount)} " +
                    regular.cadence.label.lowercase(Locale.UK),
                style = HomeType.body,
                color = AccentText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.recordingPrivacyCover()
            )
        }
    }
}

@Composable
private fun CalendarDayTxnRow(tx: MpesaTransaction, fuliza: Boolean, onOpen: () -> Unit) {
    val typeLabel = com.lipabill.app.ui.locale.AppCopy.phrase(tx.type.displayLabel())
    val title = tx.counterpartyName ?: typeLabel
    val named = !tx.counterpartyName.isNullOrBlank()
    val amountColor = txAmountColor(tx)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = "Open receipt", role = Role.Button, onClick = onOpen)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CounterpartyAvatar(
            name = title,
            fill = tx.type.categoryDisc(),
            contentColor = OnPastel,
            size = 28.dp,
            privacyCover = named
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = HomeType.rowTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.recordingPrivacyCover(named)
            )
            Text(
                text = buildString {
                    append(typeLabel)
                    append(" · ")
                    append(formatActivityTime(tx.timestampMillis))
                    if (fuliza && tx.cost != null) {
                        append(" · fee ")
                        append(formatKes(tx.cost))
                    }
                },
                style = HomeType.caption,
                color = tx.type.categoryInk(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatKes(tx.amount),
            style = HomeType.rowTitle,
            color = amountColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun PulseDayCell(
    cell: PulseCell,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (selected) 14.dp else 10.dp)
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = tween(120),
        label = "dayScale"
    )
    val elevation by animateDpAsState(
        targetValue = if (selected) 4.dp else 0.dp,
        animationSpec = tween(120),
        label = "dayElevation"
    )
    // Inactive days (outside filter / future): number only in Ink, no spend tint.
    val fill = when {
        !cell.isActive -> Color.Transparent
        cell.flow != DayFlow.NONE -> cell.flow.fill()
        cell.isDue || cell.isToday -> CardWhite
        else -> Canvas
    }
    // Today stays quiet until tapped — only the selected day gets the strong outline.
    val outline = when {
        !cell.isActive -> if (cell.isDue) Accent else null
        selected -> Ink
        cell.isDue -> Accent
        else -> null
    }
    val numberColor = Ink
    Box(
        modifier = modifier
            .zIndex(if (selected) 2f else 0f)
            .height(56.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    clip = false,
                    ambientColor = Ink.copy(alpha = 0.18f),
                    spotColor = Ink.copy(alpha = 0.22f)
                )
                .clip(shape)
                .background(if (selected && fill == Color.Transparent) CardWhite else fill)
                .then(
                    if (outline != null) {
                        Modifier.border(if (selected) 2.5.dp else 1.5.dp, outline, shape)
                    } else if (selected) {
                        Modifier.border(2.5.dp, Ink, shape)
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    enabled = cell.isActive || (cell.inRange && cell.isDue),
                    onClick = onSelect
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = if (selected) {
                    HomeType.rowTitle.copy(fontWeight = FontWeight.Bold)
                } else {
                    HomeType.body.copy(fontWeight = FontWeight.SemiBold)
                },
                color = numberColor
            )
            if (cell.isActive) {
                val received = calendarAmountLabel(cell.inflow)
                val spent = calendarAmountLabel(cell.outflow)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (received.isNotEmpty()) {
                        Text(
                            text = "+$received",
                            style = HomeType.caption.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = HomeType.caption.fontSize * if (selected) (10f / 11f) else (9f / 11f)
                            ),
                            color = Income,
                            maxLines = 1
                        )
                    }
                    if (spent.isNotEmpty()) {
                        Text(
                            text = "−$spent",
                            style = HomeType.caption.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = HomeType.caption.fontSize * if (selected) (10f / 11f) else (9f / 11f)
                            ),
                            color = Expense,
                            maxLines = 1
                        )
                    }
                    if (received.isEmpty() && spent.isEmpty() && cell.isDue) {
                        Text(
                            text = "due",
                            style = HomeType.caption.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = HomeType.caption.fontSize * if (selected) (10f / 11f) else (9f / 11f)
                            ),
                            color = AccentText,
                            maxLines = 1
                        )
                    }
                }
            } else if (cell.inRange && cell.isDue) {
                Text(
                    text = "due",
                    style = HomeType.caption.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = HomeType.caption.fontSize * if (selected) (10f / 11f) else (9f / 11f)
                    ),
                    color = AccentText.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun PeriodBars(bars: List<PeriodBar>, fuliza: Boolean) {
    val max = bars.maxOfOrNull { it.outflow }?.takeIf { it > 0.0 } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        bars.forEach { bar ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(bar.label, style = HomeType.caption, color = Mute, modifier = Modifier.width(52.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Canvas)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((bar.outflow / max).toFloat().coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(Expense)
                    )
                }
                Text(
                    text = formatKsh(bar.outflow),
                    style = HomeType.caption,
                    color = Ink,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .width(96.dp)
                )
            }
        }
        Text(
            if (fuliza) "Borrowed in each period" else "Money out in each period, fees included",
            style = HomeType.caption,
            color = Mute
        )
    }
}

// endregion

// region Spending picture

private val RingDay = listOf(
    Color(0xFF1B4332),
    Color(0xFF2D6A4F),
    Color(0xFF52B788),
    Color(0xFF95D5B2),
    Color(0xFFB7E4C7),
    Color(0xFFD8E2DC)
)

private val RingNight = listOf(
    Color(0xFFD8F3DC),
    Color(0xFF95D5B2),
    Color(0xFF52B788),
    Color(0xFF40916C),
    Color(0xFF2D6A4F),
    Color(0xFF1B4332)
)

private val SpendInkDay = Color(0xFF1B4332)
private val SpendInkNight = Color(0xFFD8F3DC)
private val SpendWashDay = Color(0xFFE8F6EF)
private val SpendWashNight = Color(0xFF15241C)
private val BarPastDay = Color(0xFFD4E7DC)
private val BarPastNight = Color(0xFF2C4A3C)

@Composable
internal fun SpendingPictureCard(
    expense: Double,
    slices: List<SpendSlice>,
    outflowByDate: Map<LocalDate, Double>,
    periodEnd: LocalDate,
    periodTitle: String,
    budgets: List<BudgetStatus>
) {
    val ring = spendingRing(slices, expense)
    if (ring.isEmpty()) return
    val ramp = if (isSystemInDarkTheme()) RingNight else RingDay
    val months = recentSpendMonths(outflowByDate, periodEnd)
    // Tapped donut slice; null shows the total (same as iOS).
    var selectedSlice by remember(ring) { mutableStateOf<Int?>(null) }
    // Three surfaces, like the reference layout: spending card, budget banner, trend card.
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    InsightCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                com.lipabill.app.ui.locale.AppCopy.phrase("Your spending"),
                style = HomeType.section,
                color = Ink,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(periodTitle, style = HomeType.caption, color = Mute, maxLines = 1)
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
            SpendDonut(
                parts = ring.mapIndexed { index, slice ->
                    ramp[index.coerceAtMost(ramp.lastIndex)] to (slice.percent / 100f) * 360f
                },
                selected = selectedSlice,
                onSelect = { selectedSlice = it },
                modifier = Modifier.size(184.dp)
            )
            AnimatedContent(
                targetState = selectedSlice,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.9f)) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.9f))
                },
                label = "donutCentre",
                // The hole is 136dp across (184 − 2 × 24); 112dp keeps text clear of the ring.
                modifier = Modifier
                    .widthIn(max = 112.dp)
                    .recordingPrivacyCover()
            ) { index ->
                val slice = index?.let { ring.getOrNull(it) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (slice != null) {
                        Text(
                            com.lipabill.app.ui.locale.AppCopy.phrase(slice.label),
                            style = HomeType.caption,
                            color = Mute,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        FitText(
                            donutAmount(slice.amount),
                            style = HomeType.section.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = HomeType.section.fontSize * 1.2f
                            ),
                            color = Ink
                        )
                        Text("${slice.percent}% of spending", style = HomeType.caption, color = Mute)
                    } else {
                        FitText(
                            donutAmount(expense),
                            style = HomeType.section.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = HomeType.section.fontSize * 1.3f
                            ),
                            color = Ink
                        )
                        Text(
                            com.lipabill.app.ui.locale.AppCopy.phrase("Total spent"),
                            style = HomeType.caption,
                            color = Mute
                        )
                    }
                }
            }
        }
        SpendLegend(ring, ramp)
    }
    budgetLine(budgets)?.let { line ->
        BudgetBanner(line)
    }
    if (months.any { it.outflow > 0.5 }) {
        InsightCard {
            Text(
                com.lipabill.app.ui.locale.AppCopy.phrase("Spending trend"),
                style = HomeType.section,
                color = Ink,
                fontWeight = FontWeight.Bold
            )
            SpendColumns(months)
        }
    }
    }
}

internal fun spendingPeriodTitle(from: LocalDate?, to: LocalDate?, fallback: String): String {
    if (from == null || to == null) return fallback
    return if (YearMonth.from(from) == YearMonth.from(to)) {
        from.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK))
    } else {
        fallback
    }
}

/** Whole amount without the currency symbol: "6,890". Grouped like the rest of the app. */
private fun donutAmount(amount: Double): String =
    String.format(Locale.US, "%,d", Math.round(amount))

/**
 * One line that shrinks to fit the width it is given (down to 30%), so very large totals
 * never spill onto the ring. Same rule as iOS `minimumScaleFactor(0.3)`.
 */
@Composable
private fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val max = constraints.maxWidth
        val natural = remember(text, style) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
        val scale = if (natural > max && natural > 0) (max.toFloat() / natural).coerceAtLeast(0.3f) else 1f
        Text(
            text,
            style = style.copy(
                fontSize = style.fontSize * scale,
                lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

private data class DonutSlice(
    val index: Int,
    /** Degrees, 0 = 3 o'clock, clockwise; the ring starts at -90 (12 o'clock). */
    val start: Float,
    val sweep: Float,
    val drawnStart: Float,
    val drawn: Float
)

/**
 * Slice angles for the ring. Each slice gets a minimum arc so tiny slices' round caps
 * never reach into their neighbours; the extra comes proportionally from larger slices.
 * Same geometry as iOS `SpendDonut`.
 */
private fun donutSlices(parts: List<Pair<Color, Float>>, minDimension: Float, strokePx: Float): List<DonutSlice> {
    val visible = parts.withIndex().filter { it.value.second > 1f }
    if (visible.isEmpty()) return emptyList()
    val radius = (minDimension - strokePx) / 2f
    val capDeg = (strokePx / 2f) / radius * (180f / Math.PI.toFloat())
    val gap = if (visible.size > 1) 4f + capDeg * 2f else 0f
    val floor = gap + 3.5f
    val needed = visible.sumOf { (floor - it.value.second).coerceAtLeast(0f).toDouble() }.toFloat()
    val large = visible.filter { it.value.second > floor }.sumOf { it.value.second.toDouble() }.toFloat()
    val shrink = if (needed > 0f && large - needed > 0f) (large - needed) / large else 1f
    var angle = -90f
    return visible.map { part ->
        val raw = part.value.second
        val sweep = if (shrink == 1f) raw else if (raw <= floor) floor else raw * shrink
        val drawn = (sweep - gap).coerceAtLeast(0.1f)
        DonutSlice(part.index, angle, sweep, angle + (sweep - drawn) / 2f, drawn).also { angle += sweep }
    }
}

/**
 * Tappable donut: the tapped slice grows 8% (spring) and the others fade back; tapping it
 * again, or the middle, returns to the total. Same behaviour as iOS.
 */
@Composable
private fun SpendDonut(
    parts: List<Pair<Color, Float>>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier
) {
    val haptics = LocalHapticFeedback.current
    val strokeDp = 24.dp
    val grow = parts.indices.map { index ->
        animateFloatAsState(
            targetValue = if (selected == index) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
            label = "sliceGrow"
        ).value
    }
    val dim = parts.indices.map { index ->
        animateFloatAsState(
            targetValue = if (selected == null || selected == index) 1f else 0.35f,
            animationSpec = tween(200),
            label = "sliceDim"
        ).value
    }
    ComposeCanvas(
        modifier.pointerInput(parts, selected) {
            detectTapGestures { tap ->
                val strokePx = strokeDp.toPx()
                val minDimension = minOf(size.width, size.height).toFloat()
                val radius = (minDimension - strokePx) / 2f
                val dx = tap.x - size.width / 2f
                val dy = tap.y - size.height / 2f
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                val next = if (distance < radius - strokePx / 2f - 8.dp.toPx()) {
                    null
                } else {
                    var angle = Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat()
                    if (angle < -90f) angle += 360f
                    val hit = donutSlices(parts, minDimension, strokePx)
                        .firstOrNull { angle >= it.start && angle < it.start + it.sweep }
                    if (hit == null || hit.index == selected) null else hit.index
                }
                if (next != selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(next)
            }
        }
    ) {
        val strokePx = strokeDp.toPx()
        val radius = (size.minDimension - strokePx) / 2f
        donutSlices(parts, size.minDimension, strokePx).forEach { slice ->
            val scale = 1f + 0.08f * grow[slice.index]
            val r = radius * scale
            val color = parts[slice.index].first
            // Drawn on the ring's own radius so the stroke stays inside the canvas.
            drawArc(
                color = color.copy(alpha = color.alpha * dim[slice.index]),
                startAngle = slice.drawnStart,
                sweepAngle = slice.drawn,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokePx * scale, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun SpendLegend(ring: List<RingSlice>, ramp: List<Color>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    ring.chunked(2).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            row.forEachIndexed { index, slice ->
                val color = ramp[(ring.indexOf(slice)).coerceAtMost(ramp.lastIndex)]
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Text(
                        com.lipabill.app.ui.locale.AppCopy.phrase(slice.label),
                        style = HomeType.body,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .weight(1f)
                    )
                    Text(
                        "${slice.percent}%",
                        style = HomeType.body,
                        color = Ink,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End
                    )
                }
                if (index == 0) Spacer(modifier = Modifier.width(12.dp))
            }
            if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
        }
    }
    }
}

private data class BudgetLine(val title: String, val detail: String, val under: Boolean)

@Composable
private fun budgetLine(budgets: List<BudgetStatus>): BudgetLine? {
    if (budgets.isEmpty()) return null
    val limit = budgets.sumOf { it.limit }
    if (limit <= 0.0) return null
    val spent = budgets.sumOf { it.spent }
    val gap = ((limit - spent) / limit * 100.0).roundToInt()
    val copy = com.lipabill.app.ui.locale.AppCopy
    return when {
        gap > 0 -> BudgetLine(
            copy.phrase("You're $gap% under budget"),
            copy.phrase("Across the limits you set, so far this month."),
            under = true
        )
        gap < 0 -> BudgetLine(
            copy.phrase("You're ${-gap}% over budget"),
            copy.phrase("Past the limits you set for this month."),
            under = false
        )
        else -> BudgetLine(
            copy.phrase("Right on budget"),
            copy.phrase("Level with the limits you set."),
            under = true
        )
    }
}

@Composable
private fun BudgetBanner(line: BudgetLine) {
    val night = isSystemInDarkTheme()
    val wash = when {
        !line.under -> Expense.copy(alpha = 0.12f)
        night -> SpendWashNight
        else -> SpendWashDay
    }
    val ink = when {
        !line.under -> Expense
        night -> SpendInkNight
        else -> SpendInkDay
    }
    val disc = if (night) Color(0xFF1E3D2F) else Color(0xFFD8F3DC)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(wash)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (line.under) disc else Expense.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Eco, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
        }
        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        ) {
            Text(line.title, style = HomeType.body, color = ink, fontWeight = FontWeight.Bold)
            Text(line.detail, style = HomeType.caption, color = ink.copy(alpha = 0.72f))
        }
    }
}

@Composable
private fun SpendColumns(months: List<PeriodBar>) {
    val ceiling = niceCeiling(months.maxOf { it.outflow }.coerceAtLeast(1.0))
    val night = isSystemInDarkTheme()
    val past = if (night) BarPastNight else BarPastDay
    val current = if (night) Color(0xFF95D5B2) else SpendInkDay
    val plot = 104.dp
    fun barHeight(amount: Double): Dp =
        (plot * (amount / ceiling).toFloat().coerceIn(0f, 1f)).coerceAtLeast(if (amount > 0.5) 6.dp else 3.dp)
    // Tapped month; null means the current month (last). The tag follows it (same as iOS).
    var picked by remember(months) { mutableStateOf<Int?>(null) }
    val active = picked ?: months.lastIndex
    val haptics = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(plot + 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    months.forEachIndexed { index, bar ->
                        val isActive = index == active
                        val pad by animateDpAsState(
                            targetValue = if (isActive) 1.dp else 4.dp,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                            label = "barPad"
                        )
                        val lift by animateFloatAsState(
                            targetValue = if (isActive && picked != null) 1.04f else 1f,
                            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                            label = "barLift"
                        )
                        val fill by animateColorAsState(if (isActive) current else past, tween(180), label = "barFill")
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = bar.label
                                ) {
                                    if (picked != index) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    picked = index
                                },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                Modifier
                                    .padding(horizontal = pad)
                                    .fillMaxWidth()
                                    .height(barHeight(bar.outflow))
                                    .graphicsLayer {
                                        scaleY = lift
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(fill)
                            )
                        }
                    }
                }
                // The selected month's value: pointer centred on its bar, tag box kept inside
                // the chart so it never runs into the axis labels (same as iOS).
                val last = months[active]
                run {
                    val density = LocalDensity.current
                    var tag by remember { mutableStateOf(IntSize.Zero) }
                    val column = maxWidth / months.size
                    val center = column * (active + 0.5f)
                    val barTop = maxHeight - barHeight(last.outflow) * (if (picked != null) 1.04f else 1f)
                    val tagWidth = with(density) { tag.width.toDp() }
                    val tagHeight = with(density) { tag.height.toDp() }
                    val tagX = (center - tagWidth / 2).coerceIn(0.dp, (maxWidth - tagWidth).coerceAtLeast(0.dp))
                    ComposeCanvas(
                        Modifier
                            .offset(x = center - 5.dp, y = barTop - 9.dp)
                            .size(width = 10.dp, height = 5.dp)
                    ) {
                        drawPath(
                            Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            },
                            color = current
                        )
                    }
                    Text(
                        formatKsh(last.outflow),
                        style = HomeType.caption,
                        color = CardWhite,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .offset(x = tagX, y = barTop - 9.dp - tagHeight)
                            .onSizeChanged { tag = it }
                            .recordingPrivacyCover()
                            .clip(RoundedCornerShape(8.dp))
                            .background(current)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .padding(start = 6.dp)
                    .width(36.dp)
                    .height(plot),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                listOf(ceiling, ceiling * 2.0 / 3.0, ceiling / 3.0, 0.0).forEach { tick ->
                    Text(
                        if (tick <= 0.0) "0" else compactAxis(tick),
                        style = HomeType.caption,
                        color = Mute,
                        maxLines = 1
                    )
                }
            }
        }
        Row {
            months.forEachIndexed { index, bar ->
                val selected = index == active
                Text(
                    bar.label,
                    style = HomeType.caption,
                    color = if (selected) Ink else Mute,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.width(42.dp))
        }
    }
}

private fun niceCeiling(max: Double): Double {
    if (max <= 0.0) return 1.0
    val rough = max * 1.2
    val exponent = kotlin.math.floor(kotlin.math.log10(rough))
    val magnitude = Math.pow(10.0, exponent)
    val scaled = rough / magnitude
    val nice = when {
        scaled <= 1.0 -> 1.0
        scaled <= 1.5 -> 1.5
        scaled <= 2.0 -> 2.0
        scaled <= 2.5 -> 2.5
        scaled <= 5.0 -> 5.0
        else -> 10.0
    }
    return nice * magnitude
}

private fun compactAxis(amount: Double): String {
    val abs = kotlin.math.abs(amount)
    val (value, suffix) = when {
        abs >= 1_000_000 -> amount / 1_000_000.0 to "M"
        abs >= 1_000 -> amount / 1_000.0 to "K"
        else -> return amount.roundToInt().toString()
    }
    val text = String.format(Locale.US, "%.1f", value)
    return if (text.endsWith(".0")) text.dropLast(2) + suffix else text + suffix
}

// region Where it went and people

@Composable
internal fun WhereItWentCard(
    rows: List<TypeBreakdown>,
    onOpenType: (TransactionType) -> Unit
) {
    if (rows.isEmpty()) return
    val total = rows.sumOf { it.total }.takeIf { it > 0.0 } ?: 1.0
    InsightCard(title = "Where it went", caption = "Share of what went out. Tap a row to see those transactions") {
        rows.forEach { row ->
            val share = (row.total / total).coerceIn(0.0, 1.0)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onOpenType(row.type) }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        plainTypeLabel(row.type, row.label),
                        style = HomeType.label,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(share * 100).roundToInt()}%",
                        style = HomeType.label,
                        color = Mute,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(40.dp)
                    )
                    Text(
                        formatKsh(row.total),
                        style = HomeType.label,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(108.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Canvas)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(share.toFloat())
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(Accent)
                    )
                }
            }
        }
    }
}

internal fun plainTypeLabel(type: TransactionType, fallback: String): String = when (type) {
    TransactionType.SENT -> "Send Money"
    TransactionType.PAYBILL -> "Bills (Paybill)"
    TransactionType.BUY_GOODS -> "Shops (Buy goods)"
    TransactionType.POCHI -> "Small businesses (Pochi)"
    TransactionType.WITHDRAW -> "Cash withdrawals"
    TransactionType.AIRTIME -> "Airtime and bundles"
    TransactionType.SAVINGS -> "Savings"
    else -> fallback
}

@Composable
internal fun SpendSplitCard(people: Double, businesses: Double) {
    val total = people + businesses
    if (total <= 0.0 || people <= 0.0 || businesses <= 0.0) return
    val peopleShare = people / total
    val biggerPeople = people >= businesses
    val biggerPct = ((if (biggerPeople) peopleShare else 1.0 - peopleShare) * 100).roundToInt()
    InsightCard(title = "People and shops", caption = "Share of what went out") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .recordingPrivacyCover(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val shopColor = Income
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
                ComposeCanvas(Modifier.fillMaxSize().padding(4.dp)) {
                    val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Butt)
                    val peopleSweep = (peopleShare * 360.0).toFloat()
                    val gap = if (peopleSweep in 28f..332f) 4f else 0f
                    drawArc(
                        color = BrandNavy,
                        startAngle = -90f,
                        sweepAngle = (peopleSweep - gap).coerceAtLeast(1f),
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = shopColor,
                        startAngle = -90f + peopleSweep,
                        sweepAngle = (360f - peopleSweep - gap).coerceAtLeast(1f),
                        useCenter = false,
                        style = stroke
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "$biggerPct%",
                        style = HomeType.rowTitle,
                        color = Ink,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (biggerPeople) "people" else "shops",
                        style = HomeType.caption,
                        color = Mute
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SplitLine("People", people, peopleShare, BrandNavy)
                SplitLine("Shops", businesses, 1.0 - peopleShare, Income)
            }
        }
    }
}

@Composable
private fun SplitLine(label: String, amount: Double, share: Double, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            label,
            style = HomeType.label,
            color = Ink,
            maxLines = 1,
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f)
        )
        Text(
            "${(share * 100).roundToInt()}%",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp)
        )
        Text(
            formatKsh(amount),
            style = HomeType.label,
            fontWeight = FontWeight.Bold,
            color = Ink,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(108.dp)
        )
    }
}

@Composable
internal fun WhoGotTheMostCard(
    people: List<CounterpartySpend>,
    businesses: List<CounterpartySpend>,
    peopleTotal: Double,
    businessTotal: Double,
    onOpenPayee: (CounterpartySpend) -> Unit = {}
) {
    val caption = buildString {
        if (peopleTotal > 0.0 && businessTotal > 0.0) {
            append("People ${formatKsh(peopleTotal)} · Businesses ${formatKsh(businessTotal)}")
        } else if (peopleTotal > 0.0) {
            append("People ${formatKsh(peopleTotal)}")
        } else if (businessTotal > 0.0) {
            append("Businesses ${formatKsh(businessTotal)}")
        }
    }.ifBlank { null }
    InsightCard(title = "Who got the most", caption = caption) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (people.isNotEmpty()) {
                CounterpartySection(title = "People", rows = people, onOpen = onOpenPayee)
            }
            if (people.isNotEmpty() && businesses.isNotEmpty()) {
                HorizontalDivider(color = Hairline, thickness = 1.dp)
            }
            if (businesses.isNotEmpty()) {
                CounterpartySection(title = "Businesses", rows = businesses, onOpen = onOpenPayee)
            }
        }
    }
}

@Composable
internal fun CounterpartySection(
    title: String,
    rows: List<CounterpartySpend>,
    onOpen: (CounterpartySpend) -> Unit = {}
) {
    Text(
        title,
        style = HomeType.caption,
        color = Mute,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
    rows.forEachIndexed { index, row ->
        if (index > 0) HorizontalDivider(color = Hairline, thickness = 1.dp)
        CounterpartyRow(row, onOpen = { onOpen(row) }.takeIf { row.key.isNotBlank() })
    }
}

@Composable
internal fun CounterpartyRow(row: CounterpartySpend, onOpen: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onOpen == null) {
                    Modifier
                } else {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "See these payments", role = Role.Button, onClick = onOpen)
                }
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InitialDisc(
            name = row.name,
            fill = if (row.business) SoftBlue else ActionMetrics,
            tint = if (row.business) Ink else OnPastel
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                row.name,
                style = HomeType.rowTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.recordingPrivacyCover()
            )
            Text(
                text = buildString {
                    append("${row.count} time${if (row.count == 1) "" else "s"}")
                    if (row.lastMillis > 0L) {
                        val last = Instant.ofEpochMilli(row.lastMillis)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                        append(" · last on ${busiestDayLabel(last)}")
                    }
                },
                style = HomeType.caption,
                color = Mute
            )
        }
        Text(
            formatKsh(row.total),
            style = HomeType.rowTitle,
            fontWeight = FontWeight.Bold
        )
    }
}

// endregion

// region Recap, badges, export

@Composable
internal fun RecapCard(
    checkInDone: Boolean,
    finding: String,
    findingNamesPayee: Boolean,
    badges: List<InsightBadge>,
    onCheckIn: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(SoftBlue)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "WEEKLY RECAP",
                style = HomeType.caption,
                color = AccentText,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            Text(
                text = if (checkInDone) {
                    "This week's finding: $finding"
                } else {
                    "Check in to see this week's finding."
                },
                style = HomeType.body,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.recordingPrivacyCover(checkInDone && findingNamesPayee)
            )
            if (!checkInDone) {
                TextButton(colors = lipaTextButtonColors(), onClick = onCheckIn) {
                    Text("Check in now", style = HomeType.label, color = AccentText)
                }
            }
        }
        if (badges.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                badges.forEach { badge ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(if (badge.earned) Accent else CardWhite)
                                .then(
                                    if (badge.earned) Modifier else Modifier.border(2.dp, LabelBlue, CircleShape)
                                )
                        ) {
                            Text(
                                badge.mark,
                                style = HomeType.caption,
                                fontWeight = FontWeight.Bold,
                                color = if (badge.earned) OnAccent else Mute
                            )
                        }
                        Text(
                            badge.name,
                            style = HomeType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExportBlock(rangeLabel: String, onExport: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, Accent, RoundedCornerShape(24.dp))
                .clickable(role = Role.Button, onClick = onExport),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.FileDownload,
                contentDescription = null,
                tint = AccentText,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Save ${rangeLabel.replaceFirstChar { it.lowercase() }} as PDF",
                style = HomeType.label.asPillLabel(),
                color = AccentText,
                maxLines = 1
            )
        }
        Text(
            "A statement for this period, saved on this phone. Up to 30 days at a time.",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center
        )
    }
}

// region Shared pieces

@Composable
internal fun InsightCard(
    title: String? = null,
    caption: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(CardWhite)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (title != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = HomeType.section, color = Ink, fontWeight = FontWeight.Bold)
                if (caption != null) {
                    Text(caption, style = HomeType.caption, color = Mute)
                }
            }
        }
        content()
    }
}

@Composable
internal fun InitialDisc(name: String, fill: Color, tint: Color) {
    CounterpartyAvatar(
        name = name,
        fill = fill,
        contentColor = tint,
        size = 40.dp,
        fontWeight = FontWeight.Bold,
        // Only payees use this disc, so the initial is covered like the name beside it.
        privacyCover = true
    )
}
