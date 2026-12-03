package com.lipabill.app.ui.detail

import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.Role
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.sheet.SheetHeroAmountStyle
import com.lipabill.app.ui.sheet.ReceiptCodeChip
import com.lipabill.app.ui.sheet.MoneyDetailRow
import com.lipabill.app.ui.sheet.MoneyDashedDivider
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.AccentWideButton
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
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

/** What a receipt says, shortest first: amount, who, when, code, then only the rows that add something. */
@Composable
fun TransactionReceiptPopup(
    tx: MpesaTransaction,
    onDismiss: () -> Unit,
    onRepeat: ((Long) -> Unit)? = null,
    spendCategory: SpendCategory = SpendCategory.OTHER,
    onCountLinked: (suspend (MpesaTransaction) -> Int)? = null,
    onSavePayee: (suspend (String?, SpendCategory) -> PayeeEditResult)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fuliza = tx.type == TransactionType.FULIZA
    val canPay = UssdMenuBuilder.canRepeat(tx) && onRepeat != null
    val canReverse = canRequestMpesaReverse(tx)
    val needsReview = needsCategoryReview(tx.type, tx.counterpartyName)
    val symbol = ActiveRegion.current.currencySymbol
    var editing by remember(tx.id) { mutableStateOf(false) }
    var draftName by remember(tx.id) { mutableStateOf(tx.counterpartyName.orEmpty()) }
    var draftCategory by remember(tx.id) { mutableStateOf(spendCategory) }
    var linkedCount by remember(tx.id) { mutableIntStateOf(1) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(tx.id, editing, spendCategory) {
        draftCategory = spendCategory
        if (editing && onCountLinked != null) {
            linkedCount = onCountLinked(tx).coerceAtLeast(1)
        }
    }

    BottomUpSheet(onDismiss = onDismiss) { close ->
        BackHandler(enabled = editing) { editing = false }
        Text(
            text = "$symbol ${formatKes(tx.amount)}",
            style = SheetHeroAmountStyle,
            fontWeight = FontWeight.Bold,
            color = txAmountColor(tx),
            maxLines = 1
        )
        Spacer(Modifier.height(Space.tight))
        Text(
            text = tx.counterpartyName?.takeIf { it.isNotBlank() } ?: tx.source.label,
            style = HomeType.section,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.recordingPrivacyCover(!tx.counterpartyName.isNullOrBlank())
        )
        Spacer(Modifier.height(Space.tight))
        Text(
            text = "${tx.type.displayLabel()} · ${formatTimestamp(tx.timestampMillis)}",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center
        )
        if (tx.code.isNotBlank()) {
            Spacer(Modifier.height(Space.block))
            ReceiptCodeChip(tx.code)
        }
        Spacer(Modifier.height(Space.section))
        MoneyDashedDivider()
        Spacer(Modifier.height(Space.gap))

        MoneyDetailRow(if (tx.source.isWallet) "Wallet" else "Bank", tx.source.label) {
            WalletMark(tx.source, size = 20.dp)
        }
        tx.counterpartyPhone?.takeIf { it.isNotBlank() }?.let { phone ->
            val callable = phoneKey(phone) != null
            MoneyDetailRow(
                label = tx.source.partyIdLabel,
                value = phone,
                valueColor = if (callable) Accent else Ink,
                private = true,
                modifier = if (callable) {
                    Modifier.clickable(onClickLabel = "Call", role = Role.Button) {
                        if (!context.dialPhoneNumber(phone)) {
                            Toast.makeText(context, "No dialer on this phone", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Modifier
                }
            )
        }
        val cost = tx.cost?.takeIf { it > 0.0 }
        if (cost != null) {
            MoneyDetailRow(if (fuliza) "Access fee" else "Fee", "$symbol ${formatKes(cost)}")
        }
        if (fuliza) {
            MoneyDetailRow("Outstanding", "$symbol ${formatKes(tx.balance)}", strong = true, private = true)
        } else if (cost != null && tx.type.isOutgoing()) {
            // Without a fee the total is the amount already shown on top.
            MoneyDetailRow("Total", "$symbol ${formatKes(receiptTotal(tx))}", strong = true)
        }
        if (onSavePayee != null && !editing) {
            MoneyDetailRow(
                label = if (needsReview) "Check category" else "Category",
                value = spendCategory.label,
                modifier = Modifier.clickable(
                    onClickLabel = "Edit name and category",
                    role = Role.Button
                ) {
                    draftName = tx.counterpartyName.orEmpty()
                    draftCategory = spendCategory
                    editing = true
                }
            ) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (onSavePayee != null && editing) {
            Spacer(Modifier.height(Space.gap))
            PayeeEditPanel(
                draftName = draftName,
                onNameChange = { draftName = it },
                draftCategory = draftCategory,
                onCategoryChange = { draftCategory = it },
                linkedCount = linkedCount,
                saving = saving,
                onCancel = { editing = false },
                onSave = {
                    if (saving) return@PayeeEditPanel
                    saving = true
                    scope.launch {
                        val result = onSavePayee(draftName.trim().ifEmpty { null }, draftCategory)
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
            Spacer(Modifier.height(Space.section))
            if (canPay) {
                AccentWideButton(
                    onClick = { close { onRepeat?.invoke(tx.id) } },
                    height = 52.dp
                ) {
                    Text("Pay again", style = HomeType.rowTitle)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
                TextButton(onClick = { shareTransaction(context, tx) }) {
                    Text("Share", style = HomeType.label, color = Accent)
                }
                if (canReverse) {
                    TextButton(onClick = { openMpesaReverseSms(context, tx) }) {
                        Text("Reverse", style = HomeType.label, color = Accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun PayeeEditPanel(
    draftName: String,
    onNameChange: (String) -> Unit,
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
            value = draftName,
            onValueChange = onNameChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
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
