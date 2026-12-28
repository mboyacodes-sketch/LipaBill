package com.lipabill.app.ui.receipt

import androidx.compose.foundation.layout.fillMaxWidth
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.ui.sheet.copyTransactionId
import com.lipabill.app.ui.sheet.receiptCodeStyle
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CheckCircle
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import com.lipabill.app.ui.sheet.BottomUpSheet
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.BuildConfig
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.parser.extractAccount
import com.lipabill.app.data.parser.isPhoneLikeName
import com.lipabill.app.ui.AccentWideButton
import com.lipabill.app.ui.sheet.MoneyDashedDivider
import com.lipabill.app.ui.sheet.MoneyDetailRow
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Income
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ussd.PendingPaymentMatcher
import com.lipabill.app.ussd.PendingPaymentReceipt
import com.lipabill.app.ussd.RepeatOutcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** After the PIN is sent, say the confirmation message is slow. */
private const val SMS_SLOW_MS = 10_000L

private val TimeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val DateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val Amber = Color(0xFFB45309)

/** Payment result in a sheet over Home. It stays up until the user closes it. */
@Composable
fun ProcessingReceiptScreen(
    auditId: Long,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    /** Opens the stored ledger row's receipt on Home. */
    onOpenReceipt: (Long) -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as LipaBillApp
    val context = LocalContext.current
    val snapshot = remember(auditId) { PendingPaymentReceipt.peek(auditId) }
    // Remembered: a new Room flow per recomposition would re-subscribe and re-query.
    val attemptFlow = remember(auditId) { app.repeatRepository.observeById(auditId) }
    val attempt by attemptFlow.collectAsStateWithLifecycle(initialValue = null)
    var matchedTx by remember { mutableStateOf<MpesaTransaction?>(null) }
    val failedAuditId by PendingPaymentReceipt.failedAuditId
        .collectAsStateWithLifecycle()
    val paymentFailed = failedAuditId == auditId
    val lifecycleOwner = LocalLifecycleOwner.current

    val recentFlow = remember { app.repository.observeTransactions(limit = 40) }
    val recent by recentFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    DisposableEffect(lifecycleOwner, auditId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                app.smsInboxSyncWatcher.syncQuietNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val amount = matchedTx?.amount ?: snapshot?.amount ?: attempt?.amount
    val smsName = matchedTx?.counterpartyName?.trim()?.takeIf { it.isNotBlank() }
    val dialName = snapshot?.counterpartyName ?: attempt?.counterpartyName
    // Prefer the confirmation SMS name when the dial was a bare number / unknown contact.
    val name = when {
        smsName != null && !isPhoneLikeName(smsName) -> smsName
        smsName != null && (dialName == null || isPhoneLikeName(dialName)) -> smsName
        else -> dialName ?: smsName
    }
    val phone = matchedTx?.counterpartyPhone?.takeIf { it.isNotBlank() }
        ?: snapshot?.counterpartyPhone
        ?: attempt?.counterpartyPhone
    val account = snapshot?.accountHint
        ?: matchedTx?.rawBody?.let { extractAccount(it) }
    LaunchedEffect(snapshot, recent, matchedTx, paymentFailed) {
        if (paymentFailed || matchedTx != null || snapshot == null) return@LaunchedEffect
        matchedTx = PendingPaymentMatcher.findMatch(snapshot, recent)
    }

    LaunchedEffect(matchedTx, attempt?.outcome, paymentFailed) {
        if (matchedTx != null || paymentFailed) return@LaunchedEffect
        val aborted = when (attempt?.outcome) {
            RepeatOutcome.ABORTED_MISMATCH,
            RepeatOutcome.ABORTED_ERROR,
            RepeatOutcome.USER_CANCELLED ->
                attempt?.detail != "pending"
            else -> false
        }
        if (aborted) return@LaunchedEffect
        while (isActive) {
            app.smsInboxSyncWatcher.syncQuietNow()
            delay(2_500L)
        }
    }

    // Debug walkthrough: Confirmed without a DB row so Home can scroll first.
    val demoWalkthroughDone = BuildConfig.DEBUG &&
        attempt?.outcome == RepeatOutcome.COMPLETED_TO_PIN &&
        attempt?.detail == "demo_walkthrough"

    var waitedLong by remember(auditId) { mutableStateOf(false) }
    LaunchedEffect(attempt?.outcome) {
        if (attempt?.outcome == RepeatOutcome.COMPLETED_TO_PIN) {
            delay(SMS_SLOW_MS)
            waitedLong = true
        }
    }

    val walletName = snapshot?.wallet?.badge ?: matchedTx?.source?.label ?: "your wallet"
    val result = paymentResult(
        confirmed = matchedTx != null || demoWalkthroughDone,
        failedBySms = paymentFailed,
        outcome = attempt?.outcome,
        detail = attempt?.detail,
        walletName = walletName,
        waitedLong = waitedLong
    )
    val canRetry = result.canRetry && PendingPaymentReceipt.hasRestoreDraft()

    fun close(then: () -> Unit) {
        if (demoWalkthroughDone) {
            PendingPaymentReceipt.clearLeavingDemoHomeReveal()
        } else {
            PendingPaymentReceipt.clear()
        }
        then()
    }
    val confirmCode = matchedTx?.code?.takeIf { !it.startsWith("MANUAL") }
    val toValue = name?.takeIf { it.isNotBlank() } ?: phone?.takeIf { it.isNotBlank() } ?: "—"
    val cost = matchedTx?.cost
    val whenPaid = Instant.ofEpochMilli(
        matchedTx?.timestampMillis ?: snapshot?.startedAtMillis ?: attempt?.createdAtMillis
            ?: System.currentTimeMillis()
    ).atZone(ZoneId.systemDefault())
    val symbol = ActiveRegion.current.currencySymbol
    val success = result.tag == PaymentResultTag.SUCCESS

    BottomUpSheet(onDismiss = { close(onBack) }) { slideDown ->
        ResultBadge(result.tag)
        Spacer(Modifier.height(Space.gap))
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                result.title,
                style = HomeType.section,
                fontWeight = FontWeight.Bold,
                color = Ink,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Space.tight))
            Text(
                result.message,
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(Space.block))
        MoneyDashedDivider()
        Spacer(Modifier.height(Space.gap))
        Text(
            "Transaction details",
            style = HomeType.rowTitle,
            fontWeight = FontWeight.Bold,
            color = Ink,
            modifier = Modifier.fillMaxWidth()
        )
        MoneyDetailRow(
            "Status",
            result.statusLabel,
            valueColor = result.tag.color(),
            trailing = if (success) {
                {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = Income,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                null
            }
        )
        MoneyDetailRow("To", toValue, private = true)
        if (!account.isNullOrBlank()) MoneyDetailRow("Account", account, private = true)
        MoneyDetailRow("Time", whenPaid.format(TimeFormat))
        MoneyDetailRow("Date", whenPaid.format(DateFormat))
        if (!confirmCode.isNullOrBlank()) {
            MoneyDetailRow(
                "Transaction ID",
                confirmCode,
                private = true,
                valueStyle = receiptCodeStyle(),
                modifier = Modifier.clickable(
                    onClickLabel = "Copy transaction ID",
                    role = Role.Button
                ) { copyTransactionId(context, confirmCode) }
            ) {
                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = AccentText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(Space.gap))
        MoneyDashedDivider()
        Spacer(Modifier.height(Space.gap))
        MoneyDetailRow("Amount", "$symbol ${formatKes(amount)}", strong = !success)
        if (success) {
            if (cost != null) {
                MoneyDetailRow("Fee", if (cost == 0.0) "Free" else "$symbol ${formatKes(cost)}")
            }
            Spacer(Modifier.height(Space.gap))
            MoneyDashedDivider()
            Spacer(Modifier.height(Space.gap))
            MoneyDetailRow(
                "Total",
                "$symbol ${formatKes(amount?.plus(cost ?: 0.0))}",
                strong = true
            )
        }
        Spacer(Modifier.height(Space.section))
        AccentWideButton(
            onClick = { slideDown { if (canRetry) onRetry() else close(onDone) } },
            height = 52.dp
        ) {
            Text(
                when {
                    canRetry -> "Try again"
                    success -> "Done"
                    else -> "Close"
                },
                style = HomeType.rowTitle
            )
        }
        // The confirmation is in the ledger now: open it there to edit, share or reverse.
        val storedId = matchedTx?.id?.takeIf { success && it > 0L }
        if (storedId != null && !canRetry) {
            TextButton(
                colors = lipaTextButtonColors(),
                onClick = { slideDown { close { onOpenReceipt(storedId) } } }
            ) {
                Text("See receipt", style = HomeType.label, color = AccentText)
            }
        }
        if (canRetry) {
            TextButton(colors = lipaTextButtonColors(), onClick = { slideDown { close(onBack) } }) {
                Text("Close", style = HomeType.label, color = Mute)
            }
        }
    }
}

@Composable
private fun PaymentResultTag.color(): Color = when (this) {
    PaymentResultTag.SUCCESS -> Income
    PaymentResultTag.FAILED -> Expense
    PaymentResultTag.UNSURE -> Amber
    PaymentResultTag.CANCELLED -> Mute
    PaymentResultTag.WAITING -> Accent
}

/** Fixed spots as fractions of the badge box, so confetti never jumps between frames. */
private val Confetti = listOf(
    Offset(0.10f, 0.30f) to Color(0xFF3B82F6),
    Offset(0.22f, 0.10f) to Color(0xFFF59E0B),
    Offset(0.50f, 0.04f) to Color(0xFF8B5CF6),
    Offset(0.78f, 0.12f) to Color(0xFFEF4444),
    Offset(0.92f, 0.36f) to Color(0xFF22C55E),
    Offset(0.06f, 0.62f) to Color(0xFFEF4444),
    Offset(0.18f, 0.88f) to Color(0xFF22C55E),
    Offset(0.82f, 0.88f) to Color(0xFF3B82F6),
    Offset(0.95f, 0.66f) to Color(0xFFF59E0B)
)

@Composable
private fun ResultBadge(tag: PaymentResultTag) {
    val color = tag.color()
    val pop = remember(tag) { Animatable(0.6f) }
    LaunchedEffect(tag) {
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    Box(Modifier.size(112.dp).scale(pop.value), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(color.copy(alpha = 0.12f), radius = 42.dp.toPx())
            drawCircle(color.copy(alpha = 0.25f), radius = 35.dp.toPx())
            if (tag != PaymentResultTag.WAITING) drawCircle(color, radius = 28.dp.toPx())
            if (tag == PaymentResultTag.SUCCESS) {
                Confetti.forEachIndexed { i, (spot, ink) ->
                    val at = Offset(spot.x * size.width, spot.y * size.height)
                    if (i % 2 == 0) {
                        drawCircle(ink, radius = 3.dp.toPx(), center = at)
                    } else {
                        drawLine(
                            ink,
                            start = at,
                            end = at + Offset(7.dp.toPx(), 5.dp.toPx()),
                            strokeWidth = 3.dp.toPx()
                        )
                    }
                }
            }
        }
        val icon = when (tag) {
            PaymentResultTag.WAITING -> null
            PaymentResultTag.SUCCESS -> Icons.Outlined.Check
            PaymentResultTag.FAILED, PaymentResultTag.CANCELLED -> Icons.Outlined.Close
            PaymentResultTag.UNSURE -> Icons.Outlined.PriorityHigh
        }
        if (icon == null) {
            CircularProgressIndicator(Modifier.size(36.dp), color = color)
        } else {
            Icon(
                icon,
                contentDescription = null,
                // Card colour keeps contrast in dark mode, where the greens are light.
                tint = CardWhite,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
