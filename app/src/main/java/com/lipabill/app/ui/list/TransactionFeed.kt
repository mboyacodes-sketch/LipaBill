package com.lipabill.app.ui.list

import androidx.compose.runtime.remember
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.components.WalletMark
import com.lipabill.app.data.model.ActiveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.RectangleShape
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
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Canvas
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
import com.lipabill.app.viewmodel.InsightsSlice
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
                // The header sits on the white ledger card; a white chip would vanish.
                unselectedContainer = Canvas,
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
                Text(text = AppCopy.phrase("See all"), style = HomeType.caption.script(AppCopy.phrase("See all")), color = Mute)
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
    timeLabel: String? = null,
    enabled: Boolean = true
) {
    val fuliza = tx.type == TransactionType.FULIZA
    val amountColor = txAmountColor(tx)
    val named = !tx.counterpartyName.isNullOrBlank()
    val typeLabel = AppCopy.phrase(tx.type.displayLabel())
    val title = tx.counterpartyName ?: typeLabel
    val categoryInk = tx.type.categoryInk()
    val spendLabel = spendCategory?.label

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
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
            val details = remember(tx, spendLabel, categoryInk, mute, soft, typeLabel) {
                buildAnnotatedString {
                    withStyle(SpanStyle(color = mute)) { append(tx.source.label) }
                    withStyle(SpanStyle(color = categoryInk)) { append(" · $typeLabel") }
                    if (!spendLabel.isNullOrBlank()) {
                        withStyle(SpanStyle(color = mute)) { append(" · ${AppCopy.lookup(spendLabel)}") }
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

/** Inner padding of the Home ledger card. */
internal val SHEET_INSET = 16.dp

internal fun LazyListScope.transactionFeed(
    account: WalletAccount,
    grouped: List<DayGroup>,
    hasSmsPermission: Boolean,
    /** False until the first Home page arrives. An empty list before that is not "no payments". */
    historyReady: Boolean = true,
    searchQuery: String,
    typeFilter: TransactionType?,
    availableTypes: List<TransactionType>,
    onTypeFilter: (TransactionType?) -> Unit,
    /** Rows handed over from Insights; shown in place of Home's own chips. */
    insightsSlice: InsightsSlice? = null,
    onClearSlice: () -> Unit = {},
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
    onOpenFilter: () -> Unit = {},
    isScanning: Boolean = false,
    onRescan: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    sectionTitle: String = account.ledgerTitle
) {
    // Home: one inset card (same margins as the balance card above it), so the title,
    // day labels and rows sit on a surface instead of floating on the page.
    fun Modifier.sheet(shape: Shape? = null): Modifier {
        if (sheetColor == null) return padding(horizontal = pageMargin)
        return padding(horizontal = pageMargin)
            .background(sheetColor, shape ?: RectangleShape)
            .padding(horizontal = SHEET_INSET)
    }

    item(key = "tx-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sheet(headerShape)
                .padding(top = 10.dp)
        ) {
            val activeCount = if (insightsSlice != null) 1 else listOfNotNull(sourceFilter, typeFilter).size
            val canFilter = availableTypes.size > 1 || availableSources.size > 1 || activeCount > 0
            SectionHeader(
                title = sectionTitle,
                filterLabel = when {
                    !canFilter -> null
                    activeCount > 0 -> "Filter $activeCount"
                    else -> "Filter"
                },
                onFilter = onOpenFilter,
                onOpen = onSeeAll
            )
            if (insightsSlice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                InsightsSliceChip(slice = insightsSlice, onClear = onClearSlice)
            } else if (activeCount > 0) {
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
    colors = lipaTextButtonColors(),
                        onClick = onClearSearch,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(AppCopy.phrase("Show all history"))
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
    val filtering = insightsSlice != null || typeFilter != null || sourceFilter != null
    val searching = searchQuery.isNotBlank() || filtering
    // An empty list before the first page arrives is not "no payments".
    if (grouped.isEmpty() && (historyReady || searching)) {
        if (searching || account != WalletAccount.MPESA) {
            item(key = "empty") {
                EmptyState(
                    hasPermission = hasSmsPermission,
                    searching = searching,
                    filterLabel = when {
                        insightsSlice != null -> insightsSlice.chipLabel { it.chipLabel() }
                        typeFilter != null && sourceFilter != null ->
                            "${sourceFilter.label} · ${typeFilter.chipLabel()}"
                        typeFilter != null -> typeFilter.chipLabel()
                        sourceFilter != null -> sourceFilter.label
                        else -> null
                    },
                    filterHint = when {
                        insightsSlice != null -> "Clear the Insights list to show all history."
                        typeFilter != null ->
                            "Remove the ${typeFilter.chipLabel()} filter to show more."
                        sourceFilter != null ->
                            "Remove the ${sourceFilter.label} filter to show more."
                        else -> null
                    },
                    account = account,
                    onAllowSms = onRequestSms,
                    onClearSearch = onClearSearch.takeIf { searchQuery.isNotBlank() },
                    onClearFilter = if (insightsSlice != null) {
                        onClearSlice
                    } else if (filtering) {
                        {
                            onTypeFilter(null)
                            onSourceFilter(null)
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().sheet()
                )
            }
        } else {
            item(key = "empty-start", contentType = "empty-start") {
                NoPaymentsYetCard(
                    hasPermission = hasSmsPermission,
                    isScanning = isScanning,
                    sources = availableSources,
                    onAllowSms = onRequestSms,
                    onRescan = onRescan,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .sheet()
                        .padding(top = Space.gap)
                )
            }
            item(key = "example-label", contentType = "day") {
                Text(
                    text = "Example: your payments will look like this",
                    style = HomeType.label,
                    color = Mute,
                    modifier = Modifier
                        .fillMaxWidth()
                        .sheet()
                        .padding(top = Space.block, bottom = 2.dp)
                )
            }
            items(items = exampleRows(), key = { "example-${it.code}" }, contentType = { "example" }) { tx ->
                TransactionRow(
                    tx = tx,
                    onClick = {},
                    enabled = false,
                    timeLabel = "Example",
                    modifier = Modifier
                        .fillMaxWidth()
                        .sheet()
                        .alpha(0.45f)
                        .clearAndSetSemantics {}
                )
            }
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
    onClearFilter: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Space.section + Space.block),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val emptyTitle = when {
            filterLabel != null && searching -> "Nothing in $filterLabel"
            searching -> "No matches"
            hasPermission -> AppCopy.phrase(account.emptyHistoryTitle)
            else -> AppCopy.phrase("Your transactions will show up here")
        }
        val emptyDetail = when {
            filterHint != null -> filterHint
            searching -> "Try a different name or number."
            hasPermission -> AppCopy.phrase(account.emptyHistoryDetail)
            else -> AppCopy.phrase(
                "Allow SMS so LipaBill can read confirmation texts and show " +
                    "where your money went. Encrypted on this phone. " +
                    "It does not send SMS or read OTPs."
            )
        }
        Text(
            text = emptyTitle,
            style = HomeType.rowTitle.script(emptyTitle)
        )
        Spacer(modifier = Modifier.height(Space.gap))
        Text(
            text = emptyDetail,
            style = HomeType.body.script(emptyDetail),
            color = Mute,
            textAlign = TextAlign.Center
        )
        if (onClearSearch != null) {
            Spacer(modifier = Modifier.height(Space.block))
            TextButton(colors = lipaTextButtonColors(), onClick = onClearSearch) {
                Text(AppCopy.phrase("Show all history"))
            }
        } else if (onClearFilter != null) {
            Spacer(modifier = Modifier.height(Space.block))
            TextButton(colors = lipaTextButtonColors(), onClick = onClearFilter) {
                Text(AppCopy.phrase("Clear filter"))
            }
        } else if (!hasPermission && !searching) {
            Spacer(modifier = Modifier.height(Space.block))
            AccentWideButton(onClick = onAllowSms) {
                Text(AppCopy.phrase("Allow SMS to see your transactions"))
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
        TextButton(colors = lipaTextButtonColors(), onClick = onAllow) {
            Text(AppCopy.phrase("Allow SMS to see your transactions"))
        }
    }
}

/**
 * Home with no payments yet: says why, and gives one clear next step. Three cases:
 * SMS not allowed, messages being read, or nothing found from the chosen wallets and banks.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoPaymentsYetCard(
    hasPermission: Boolean,
    isScanning: Boolean,
    sources: List<MoneySource>,
    onAllowSms: () -> Unit,
    onRescan: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            !hasPermission -> {
                Text(AppCopy.phrase("Your payments will show here"), style = HomeType.rowTitle.script(AppCopy.phrase("Your payments will show here")), textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.gap))
                Text(
                    text = "Allow SMS so LipaBill can read your payment texts. " +
                        "They stay encrypted on this phone. One-time codes are never read.",
                    style = HomeType.body,
                    color = Mute,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(Space.block))
                AccentWideButton(onClick = onAllowSms, height = 48.dp) {
                    Text(AppCopy.phrase("Allow SMS"))
                }
            }
            isScanning -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp,
                    color = AccentText
                )
                Spacer(Modifier.height(Space.gap))
                Text(AppCopy.phrase("Reading your messages…"), style = HomeType.rowTitle.script(AppCopy.phrase("Reading your messages…")), textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "The first time can take a minute.",
                    style = HomeType.body,
                    color = Mute,
                    textAlign = TextAlign.Center
                )
            }
            else -> {
                Text(AppCopy.phrase("No payments found yet"), style = HomeType.rowTitle.script(AppCopy.phrase("No payments found yet")), textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.gap))
                Text(
                    text = if (sources.isEmpty()) {
                        "Choose your wallets and banks so LipaBill knows which texts to read."
                    } else {
                        "LipaBill reads payment texts from:"
                    },
                    style = HomeType.body,
                    color = Mute,
                    textAlign = TextAlign.Center
                )
                if (sources.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sources.forEach { source -> WatchedSourceChip(source) }
                    }
                }
                Spacer(Modifier.height(Space.block))
                AccentWideButton(onClick = onRescan, height = 48.dp) {
                    Text(AppCopy.phrase("Check my messages now"))
                }
                TextButton(colors = lipaTextButtonColors(), onClick = onOpenSettings) {
                    Text(if (sources.isEmpty()) "Choose wallets and banks" else "Add a wallet or bank")
                }
            }
        }
    }
}

@Composable
private fun WatchedSourceChip(source: MoneySource) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, Hairline, RoundedCornerShape(50))
            .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WalletMark(source = source, size = 20.dp)
        Spacer(Modifier.width(6.dp))
        Text(source.label, style = HomeType.caption, color = Ink, maxLines = 1)
    }
}

/** Faded sample rows under the empty card, in the chosen country's money. */
private fun exampleRows(): List<MpesaTransaction> {
    val units = ActiveRegion.current.unitsPerKes
    // Round to a tidy figure in the local money (nearest 50 or 1,000).
    fun tidy(kes: Double): Double {
        val v = kes * units
        val step = if (v >= 20_000) 1_000.0 else 50.0
        return (kotlin.math.round(v / step) * step).coerceAtLeast(step)
    }
    val now = System.currentTimeMillis()
    fun row(code: String, type: TransactionType, kes: Double, name: String) = MpesaTransaction(
        code = code,
        type = type,
        amount = tidy(kes),
        counterpartyName = name,
        counterpartyPhone = null,
        timestampMillis = now,
        balance = null,
        cost = null,
        rawBody = "",
        source = ActiveRegion.current.primaryWallet
    )
    return listOf(
        row("shop", TransactionType.BUY_GOODS, 1_250.0, "Supermarket"),
        row("pay", TransactionType.RECEIVED, 45_000.0, "Salary"),
        row("power", TransactionType.PAYBILL, 1_000.0, "Electricity")
    )
}
