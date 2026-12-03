package com.lipabill.app.ui.list

import androidx.compose.runtime.remember
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.ui.AccentWideButton
import com.lipabill.app.ui.LipaFilterChip
import com.lipabill.app.ui.components.CounterpartyAvatar
import com.lipabill.app.ui.components.txAmountColor
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.sheet.EditableSheetField
import com.lipabill.app.ui.sheet.SheetTextEditor
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnPastel
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.InterceptSystemIme
import com.lipabill.app.ui.util.categoryDisc
import com.lipabill.app.ui.util.categoryInk
import com.lipabill.app.ui.util.chipLabel
import com.lipabill.app.ui.util.displayLabel
import com.lipabill.app.ui.util.formatActivityTime
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.viewmodel.DayGroup
import com.lipabill.app.viewmodel.WalletAccount

@Composable
internal fun SectionHeader(
    title: String,
    filterLabel: String? = null,
    onFilter: () -> Unit = {},
    onOpen: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = HomeType.section,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (filterLabel != null) {
            LipaFilterChip(
                label = filterLabel,
                selected = filterLabel != "Filter",
                onClick = onFilter,
                selectedContainer = SoftBlue,
                selectedContent = Accent,
                unselectedContainer = CardWhite,
                unselectedContent = Mute
            )
        }
        if (onOpen != null) {
            Row(
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onOpen)
                    .heightIn(min = 40.dp)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "See all", style = HomeType.caption, color = Mute)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Mute,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun TransactionSearchField(
    editor: SheetTextEditor,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    InterceptSystemIme {
        EditableSheetField(
            editor = editor,
            onText = onQueryChange,
            placeholder = "Name or number",
            modifier = modifier.heightIn(min = HomeMock.SearchMinHeight),
            onFocused = onFocusChange,
            shape = RoundedCornerShape(HomeMock.SearchRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = CardWhite,
                unfocusedContainerColor = CardWhite,
                cursorColor = Ink,
                focusedTextColor = Ink,
                unfocusedTextColor = Ink
            ),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = Mute,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = if (editor.text.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = {
                        editor.overwrite("")
                        onQueryChange("")
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = Mute,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        )
    }
}

@Composable
internal fun TransactionRow(
    tx: MpesaTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spendCategory: SpendCategory? = null,
    timeLabel: String? = null
) {
    val fuliza = tx.type == TransactionType.FULIZA
    val amountColor = txAmountColor(tx)
    val named = !tx.counterpartyName.isNullOrBlank()
    val title = tx.counterpartyName ?: tx.type.displayLabel()
    val categoryInk = tx.type.categoryInk()
    val spendLabel = spendCategory?.label

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = HomeMock.TxRowV),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CounterpartyAvatar(
            name = title,
            fill = tx.type.categoryDisc(),
            contentColor = OnPastel,
            size = HomeMock.TxAvatar,
            privacyCover = named
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = HomeType.rowTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.recordingPrivacyCover(named)
            )
            val mute = Mute
            val soft = Ink.copy(alpha = 0.62f)
            val phone = tx.counterpartyPhone?.trim().orEmpty()
            // One text instead of up to five: each extra Text is measured while scrolling.
            val details = remember(tx, spendLabel, categoryInk, mute, soft) {
                buildAnnotatedString {
                    withStyle(SpanStyle(color = mute)) { append(tx.source.label) }
                    withStyle(SpanStyle(color = categoryInk)) { append(" · ${tx.type.displayLabel()}") }
                    if (!spendLabel.isNullOrBlank()) {
                        withStyle(SpanStyle(color = mute)) { append(" · $spendLabel") }
                    }
                    withStyle(SpanStyle(color = soft)) {
                        if (fuliza && tx.cost != null) append(" · fee ${formatKes(tx.cost)}")
                        if (phone.isNotEmpty()) append(" · $phone")
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = details,
                    style = HomeType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .recordingPrivacyCover(phone.isNotEmpty())
                )
                Text(
                    text = " · ${timeLabel ?: formatActivityTime(tx.timestampMillis)}",
                    style = HomeType.caption,
                    color = soft,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatKes(tx.amount),
            style = HomeType.amount,
            color = amountColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

internal fun LazyListScope.transactionFeed(
    account: WalletAccount,
    grouped: List<DayGroup>,
    hasSmsPermission: Boolean,
    searchQuery: String,
    typeFilter: TransactionType?,
    availableTypes: List<TransactionType>,
    onTypeFilter: (TransactionType?) -> Unit,
    sourceFilter: MoneySource?,
    searchEditor: SheetTextEditor,
    onQueryChange: (String) -> Unit,
    searchOpen: Boolean,
    onSearchFocus: (Boolean) -> Unit,
    onClearSearch: (() -> Unit)? = null,
    onRequestSms: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    pageMargin: Dp,
    sheetColor: Color?,
    headerShape: Shape? = null,
    onSeeAll: (() -> Unit)? = null,
    availableSources: List<MoneySource> = emptyList(),
    onSourceFilter: (MoneySource?) -> Unit = {},
    onOpenFilter: () -> Unit = {}
) {
    fun Modifier.sheet(shape: Shape? = null): Modifier {
        val painted = when {
            sheetColor == null -> this
            shape != null -> background(sheetColor, shape)
            else -> background(sheetColor)
        }
        return painted.padding(horizontal = pageMargin)
    }

    item(key = "tx-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sheet(headerShape)
                .padding(top = 10.dp)
        ) {
            val activeCount = listOfNotNull(sourceFilter, typeFilter).size
            val canFilter = availableTypes.size > 1 || availableSources.size > 1 || activeCount > 0
            SectionHeader(
                title = account.ledgerTitle,
                filterLabel = when {
                    !canFilter -> null
                    activeCount > 0 -> "Filter $activeCount"
                    else -> "Filter"
                },
                onFilter = onOpenFilter,
                onOpen = onSeeAll
            )
            if (activeCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                ActiveFilters(
                    source = sourceFilter,
                    onClearSource = { onSourceFilter(null) },
                    type = typeFilter,
                    onClearType = { onTypeFilter(null) }
                )
            }
            if (searchOpen) {
                Spacer(modifier = Modifier.height(8.dp))
                TransactionSearchField(
                    editor = searchEditor,
                    onQueryChange = onQueryChange,
                    onFocusChange = onSearchFocus
                )
                if (searchQuery.isNotBlank() && onClearSearch != null) {
                    TextButton(
                        onClick = onClearSearch,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text("Show all history")
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
    if (!hasSmsPermission && searchQuery.isBlank() && grouped.isNotEmpty()) {
        item(key = "sms-prompt") {
            SmsAccessPrompt(
                compact = true,
                onAllow = onRequestSms,
                modifier = Modifier.fillMaxWidth().sheet()
            )
        }
    }
    if (grouped.isEmpty()) {
        item(key = "empty") {
            EmptyState(
                hasPermission = hasSmsPermission,
                searching = searchQuery.isNotBlank() ||
                    typeFilter != null ||
                    sourceFilter != null,
                filterLabel = when {
                    typeFilter != null && sourceFilter != null ->
                        "${sourceFilter.label} · ${typeFilter.chipLabel()}"
                    typeFilter != null -> typeFilter.chipLabel()
                    sourceFilter != null -> sourceFilter.label
                    else -> null
                },
                filterHint = when {
                    typeFilter != null ->
                        "Remove the ${typeFilter.chipLabel()} filter to show more."
                    sourceFilter != null ->
                        "Remove the ${sourceFilter.label} filter to show more."
                    else -> null
                },
                account = account,
                onAllowSms = onRequestSms,
                onClearSearch = onClearSearch.takeIf { searchQuery.isNotBlank() },
                modifier = Modifier.fillMaxWidth().sheet()
            )
        }
    } else {
        grouped.forEach { day ->
            item(key = "day-${day.date}", contentType = "day") {
                Text(
                    text = day.label,
                    style = HomeType.label,
                    color = Mute,
                    modifier = Modifier
                        .fillMaxWidth()
                        .sheet()
                        .padding(top = 14.dp, bottom = 2.dp)
                )
            }
            items(items = day.items, key = { it.id }, contentType = { "tx" }) { row ->
                TransactionRow(
                    tx = row.tx,
                    onClick = { onOpenTransaction(row.id) },
                    modifier = Modifier.fillMaxWidth().sheet(),
                    spendCategory = row.spendCategory,
                    timeLabel = row.timeLabel
                )
            }
        }
    }
}

@Composable
internal fun EmptyState(
    hasPermission: Boolean,
    searching: Boolean,
    filterLabel: String?,
    filterHint: String?,
    account: WalletAccount,
    onAllowSms: () -> Unit,
    onClearSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Space.section + Space.block),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when {
                filterLabel != null && searching -> "Nothing in $filterLabel"
                searching -> "No matches"
                hasPermission -> account.emptyHistoryTitle
                else -> "Your transactions will show up here"
            },
            style = HomeType.rowTitle
        )
        Spacer(modifier = Modifier.height(Space.gap))
        Text(
            text = when {
                filterHint != null -> filterHint
                searching -> "Try a different name or number."
                hasPermission -> account.emptyHistoryDetail
                else ->
                    "Allow SMS so LipaBill can read confirmation texts and show " +
                        "where your money went. Encrypted on this phone. " +
                        "It does not send SMS or read OTPs."
            },
            style = HomeType.body,
            color = Mute,
            textAlign = TextAlign.Center
        )
        if (onClearSearch != null) {
            Spacer(modifier = Modifier.height(Space.block))
            TextButton(onClick = onClearSearch) {
                Text("Show all history")
            }
        } else if (!hasPermission && !searching) {
            Spacer(modifier = Modifier.height(Space.block))
            AccentWideButton(onClick = onAllowSms) {
                Text("Allow SMS to see your transactions")
            }
        }
    }
}

@Composable
internal fun SmsAccessPrompt(
    compact: Boolean,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(vertical = if (compact) Space.gap else Space.block),
        horizontalAlignment = Alignment.Start
    ) {
            Text(
                text = "Your transactions stay hidden until you allow SMS. " +
                    "Messages are read only on this phone, kept encrypted, and never sent anywhere. One-time codes (OTPs) are never read.",
                style = HomeType.body,
                color = Mute
            )
        TextButton(onClick = onAllow) {
            Text("Allow SMS to see your transactions")
        }
    }
}
