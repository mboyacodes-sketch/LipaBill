package com.lipabill.app.ui.detail

import com.lipabill.app.data.model.PaidVia
import com.lipabill.app.ui.theme.lipaTextButtonColors
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.ui.semantics.Role
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.sheet.SheetHeroAmountStyle
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.sheet.copyTransactionId
import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.ui.components.WalletMark
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.engage.needsCategoryReview
import com.lipabill.app.ui.components.txAmountColor
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.asPillLabel
import com.lipabill.app.ui.util.dialPhoneNumber
import com.lipabill.app.ui.util.displayLabel
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ui.util.formatTimestamp
import com.lipabill.app.ui.util.sharePlainText
import com.lipabill.app.ussd.UssdMenuBuilder
import com.lipabill.app.viewmodel.PayeeEditResult
import com.lipabill.app.viewmodel.phoneKey
import kotlinx.coroutines.launch

private val DetailFill: Color
    @androidx.compose.runtime.Composable
    @androidx.compose.runtime.ReadOnlyComposable
    get() = SoftBlue

/**
 * Compact receipt from history: code is the proof (hero), amount sits under it.
 * Who / meta / fee stay quiet — no tall detail stack.
 */
@Composable
fun TransactionReceiptPopup(
    tx: MpesaTransaction,
    onDismiss: () -> Unit,
    onRepeat: ((Long) -> Unit)? = null,
    spendCategory: SpendCategory = SpendCategory.OTHER,
    onCountLinked: (suspend (MpesaTransaction) -> Int)? = null,
    onSavePayee: (suspend (String?, SpendCategory) -> PayeeEditResult)? = null,
    categoryConfirmed: Boolean = false,
    goalImpact: String? = null,
    onMarkOwnNumber: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fuliza = tx.type == TransactionType.FULIZA
    val canPay = UssdMenuBuilder.canRepeat(tx) && onRepeat != null
    val canReverse = canRequestMpesaReverse(tx)
    val needsReview = !categoryConfirmed && needsCategoryReview(tx.type, tx.counterpartyName)
    val symbol = ActiveRegion.current.currencySymbol
    val hasCode = tx.code.isNotBlank()
    var editing by remember(tx.id) { mutableStateOf(false) }
    val draftName = remember(tx.id) { TextFieldState(tx.counterpartyName.orEmpty()) }
    var draftCategory by remember(tx.id) { mutableStateOf(spendCategory) }
    var linkedCount by remember(tx.id) { mutableIntStateOf(1) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(tx.id, editing, spendCategory) {
        draftCategory = spendCategory
        if (editing && onCountLinked != null) {
            linkedCount = onCountLinked(tx).coerceAtLeast(1)
        }
    }

    androidx.compose.runtime.LaunchedEffect(tx.id) {
        com.lipabill.app.metrics.AppMetrics.screen("receipt")
    }
    BottomUpSheet(onDismiss = onDismiss) { close ->
        BackHandler(enabled = editing) { editing = false }

        if (hasCode) {
            // Code first — what people copy, share, and reverse with.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Transaction ID",
                    style = HomeType.caption,
                    color = Mute,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(SoftBlue)
                        .clickable(onClickLabel = "Copy transaction ID", role = Role.Button) {
                            copyTransactionId(context, tx.code)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = tx.code,
                        style = HomeType.cardBalance.copy(letterSpacing = 1.4.sp),
                        color = Ink,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.recordingPrivacyCover()
                    )
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = AccentText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = "$symbol ${formatKes(tx.amount)}",
                style = HomeType.section,
                fontWeight = FontWeight.SemiBold,
                color = txAmountColor(tx),
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp)
            )
        } else {
            // No code yet — amount remains the glance anchor.
            Text(
                text = "$symbol ${formatKes(tx.amount)}",
                style = SheetHeroAmountStyle,
                fontWeight = FontWeight.Bold,
                color = txAmountColor(tx),
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }

        val party = tx.counterpartyName?.takeIf { it.isNotBlank() }
        Text(
            text = party ?: tx.source.label,
            style = HomeType.rowTitle,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 6.dp)
                .recordingPrivacyCover(party != null)
        )

        tx.counterpartyPhone?.takeIf { it.isNotBlank() }?.let { phone ->
            val callable = phoneKey(phone) != null
            Text(
                text = phone,
                style = HomeType.caption,
                color = if (callable) AccentText else Mute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .recordingPrivacyCover(true)
                    .then(
                        if (callable) {
                            Modifier.clickable(onClickLabel = "Call", role = Role.Button) {
                                if (!context.dialPhoneNumber(phone)) {
                                    Toast.makeText(
                                        context,
                                        "No dialer on this phone",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            )
        }

        // Wallet + type + time on one quiet meta line.
        Row(
            modifier = Modifier.padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WalletMark(tx.source, size = 16.dp)
            Text(
                text = buildString {
                    append(tx.type.displayLabel())
                    if (tx.paidVia == PaidVia.SCAN_TO_PAY) append(" · Scan to Pay")
                    append(" · ").append(formatTimestamp(tx.timestampMillis))
                },
                style = HomeType.caption,
                color = Mute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Fee / total / Fuliza balance — one caption under the glance block.
        val cost = tx.cost?.takeIf { it > 0.0 }
        val moneyNote = when {
            fuliza && tx.balance != null ->
                "Outstanding $symbol ${formatKes(tx.balance)}"
            cost != null && tx.type.isOutgoing() ->
                "Fee $symbol ${formatKes(cost)} · Total $symbol ${formatKes(receiptTotal(tx))}"
            cost != null ->
                "Fee $symbol ${formatKes(cost)}"
            else -> null
        }
        if (moneyNote != null) {
            Text(
                text = moneyNote,
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .recordingPrivacyCover(fuliza)
            )
        }

        if (onSavePayee != null && !editing) {
            Row(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(SoftBlue)
                    .clickable(
                        onClickLabel = "Edit name and category",
                        role = Role.Button
                    ) {
                        draftName.setTextAndPlaceCursorAtEnd(tx.counterpartyName.orEmpty())
                        draftCategory = spendCategory
                        editing = true
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (needsReview) "What was this?" else spendCategory.label,
                    style = HomeType.label,
                    color = if (needsReview) AccentText else Ink,
                    maxLines = 1
                )
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = AccentText,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        if (!goalImpact.isNullOrBlank() && tx.type != TransactionType.REVERSED) {
            Text(
                text = goalImpact,
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        val ownPhone = tx.counterpartyPhone?.takeIf { it.isNotBlank() }
        if (onMarkOwnNumber != null && ownPhone != null &&
            (tx.type == TransactionType.SENT || tx.type == TransactionType.RECEIVED || tx.type == TransactionType.POCHI)
        ) {
            TextButton(colors = lipaTextButtonColors(), onClick = { onMarkOwnNumber(ownPhone) }) {
                Text("This number is me", style = HomeType.label, color = AccentText)
            }
        }

        if (onSavePayee != null && editing) {
            Spacer(Modifier.height(Space.gap))
            PayeeEditPanel(
                draftName = draftName,
                draftCategory = draftCategory,
                onCategoryChange = { draftCategory = it },
                linkedCount = linkedCount,
                saving = saving,
                onCancel = { editing = false },
                onSave = {
                    if (saving) return@PayeeEditPanel
                    saving = true
                    scope.launch {
                        val result = onSavePayee(draftName.text.toString().trim().ifEmpty { null }, draftCategory)
                        saving = false
                        editing = false
                        val n = result.linkedCount.coerceAtLeast(1)
                        Toast.makeText(
                            context,
                            if (n == 1) "Updated this payment" else "Applies to $n similar payments",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }

        if (!editing) {
            Spacer(Modifier.height(Space.block))
            ReceiptActionRow(
                canPay = canPay,
                canReverse = canReverse,
                onPayAgain = { close { onRepeat?.invoke(tx.id) } },
                onShare = { shareTransaction(context, tx) },
                onReverse = { openMpesaReverseSms(context, tx) }
            )
        }
    }
}

/** One toolbar: primary Pay again + Share / Reverse as equal tools. */
@Composable
private fun ReceiptActionRow(
    canPay: Boolean,
    canReverse: Boolean,
    onPayAgain: () -> Unit,
    onShare: () -> Unit,
    onReverse: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (canPay) {
            Button(
                onClick = onPayAgain,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = OnAccent
                ),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text("Pay again", style = HomeType.rowTitle, maxLines = 1)
            }
            ReceiptIconButton(
                label = "Share",
                icon = Icons.Outlined.IosShare,
                onClick = onShare
            )
            if (canReverse) {
                ReceiptIconButton(
                    label = "Reverse",
                    icon = Icons.AutoMirrored.Outlined.Undo,
                    onClick = onReverse
                )
            }
        } else {
            ReceiptToolButton(
                label = "Share",
                icon = Icons.Outlined.IosShare,
                onClick = onShare,
                modifier = Modifier.weight(1f)
            )
            if (canReverse) {
                ReceiptToolButton(
                    label = "Reverse",
                    icon = Icons.AutoMirrored.Outlined.Undo,
                    onClick = onReverse,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** Square 48dp tool button from the receipt action row; also used by My codes. */
@Composable
internal fun ReceiptIconButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .widthIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SoftBlue),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CardWhite,
            contentColor = Ink
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = AccentText,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ReceiptToolButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SoftBlue),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CardWhite,
            contentColor = Ink
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentText,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(8.dp))
        Text(label, style = HomeType.rowTitle, color = Ink, maxLines = 1)
    }
}

@Composable
private fun PayeeEditPanel(
    draftName: TextFieldState,
    draftCategory: SpendCategory,
    onCategoryChange: (SpendCategory) -> Unit,
    linkedCount: Int,
    saving: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DetailFill)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Name", style = HomeType.label, color = Mute, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(4.dp))
        BasicTextField(
            state = draftName,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = HomeType.rowTitle.copy(color = Ink),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardWhite)
                .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .recordingPrivacyCover(true)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text("Category", style = HomeType.label, color = Mute, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SpendCategory.editable.forEach { cat ->
                val selected = cat == draftCategory
                Text(
                    text = cat.label,
                    style = HomeType.label.asPillLabel(),
                    color = if (selected) OnAccent else Ink,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (selected) Accent else CardWhite)
                        .border(
                            width = if (selected) 0.dp else 1.dp,
                            color = if (selected) Color.Transparent else Hairline,
                            shape = RoundedCornerShape(percent = 50)
                        )
                        .clickable { onCategoryChange(cat) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (linkedCount <= 1) {
                "Applies to this payment only."
            } else {
                "Applies to $linkedCount similar payments."
            },
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Hairline)
            ) {
                Text("Cancel", style = HomeType.label, color = Ink)
            }
            Button(
                onClick = onSave,
                enabled = !saving,
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = OnAccent
                )
            ) {
                Text(if (saving) "Saving…" else "Save", style = HomeType.label)
            }
        }
    }
}

/**
 * "Total paid" / "Total received" on the receipt. Money out costs the amount plus the
 * M-Pesa fee; money in is the amount credited (the sender paid any fee).
 */
internal fun receiptTotal(tx: MpesaTransaction): Double? {
    val amount = tx.amount ?: return null
    return if (tx.type.isOutgoing()) amount + (tx.cost ?: 0.0) else amount
}

private fun shareTransaction(context: Context, tx: MpesaTransaction) {
    if (!context.sharePlainText("Share transaction", shareTextFor(tx))) {
        Toast.makeText(context, "Couldn’t share right now", Toast.LENGTH_SHORT).show()
    }
}
