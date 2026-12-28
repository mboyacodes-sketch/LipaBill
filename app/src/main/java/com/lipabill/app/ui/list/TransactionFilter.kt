package com.lipabill.app.ui.list

import androidx.compose.foundation.background
import com.lipabill.app.ui.theme.lipaTextButtonColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.ui.LipaChoiceChip
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.chipLabel
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.viewmodel.InsightsSlice

/** One pick applies straight away and closes the card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionFilterSheet(
    sources: List<MoneySource>,
    source: MoneySource?,
    onSource: (MoneySource?) -> Unit,
    types: List<TransactionType>,
    type: TransactionType?,
    onType: (TransactionType?) -> Unit,
    onDismiss: () -> Unit
) {
    BottomUpSheet(onDismiss = onDismiss) { close ->
        fun pick(apply: () -> Unit) {
            apply()
            close(onDismiss)
        }
        Text(AppCopy.phrase("Filter payments"), style = HomeType.greeting.script(AppCopy.phrase("Filter payments")), color = Ink)
        if (sources.size > 1) {
            FilterTitle("Wallet or bank")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LipaChoiceChip("All", selected = source == null, onClick = { pick { onSource(null) } })
                sources.forEach {
                    LipaChoiceChip(it.label, selected = it == source, onClick = { pick { onSource(it) } })
                }
            }
        }
        if (types.size > 1 || type != null) {
            FilterTitle("Payment type")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LipaChoiceChip("All", selected = type == null, onClick = { pick { onType(null) } })
                types.forEach {
                    LipaChoiceChip(it.chipLabel(), selected = it == type, onClick = { pick { onType(it) } })
                }
            }
        }
        if (source != null || type != null) {
            Spacer(Modifier.height(Space.block))
            TextButton(colors = lipaTextButtonColors(), onClick = {
                pick {
                    onSource(null)
                    onType(null)
                }
            }) {
                Text(AppCopy.phrase("Clear all"), style = HomeType.label.script(AppCopy.phrase("Clear all")), color = AccentText)
            }
        }
    }
}

@Composable
private fun FilterTitle(text: String) {
    Spacer(Modifier.height(Space.section))
    Text(text, style = HomeType.body, color = Mute, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(Space.gap))
}

/** Shown only while a filter is on, so nobody thinks payments went missing. */
@Composable
internal fun ActiveFilters(
    source: MoneySource?,
    onClearSource: () -> Unit,
    type: TransactionType?,
    onClearType: () -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        source?.let { RemoveFilterChip(it.label, onClearSource) }
        type?.let { RemoveFilterChip(it.chipLabel(), onClearType) }
    }
}

/** Home list handed over from an Insights figure: what it shows, and ✕ to go back to Home's list. */
@Composable
internal fun InsightsSliceChip(slice: InsightsSlice, onClear: () -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        RemoveFilterChip(slice.chipLabel { it.chipLabel() }, onClear, privateLabel = slice.payeeName != null)
    }
}

@Composable
private fun RemoveFilterChip(label: String, onRemove: () -> Unit, privateLabel: Boolean = false) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(SoftBlue)
            .clickable(onClickLabel = "Remove filter", role = Role.Button, onClick = onRemove)
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label,
            style = HomeType.label,
            color = AccentText,
            modifier = Modifier.recordingPrivacyCover(privateLabel)
        )
        Icon(
            Icons.Outlined.Close,
            contentDescription = null,
            tint = AccentText,
            modifier = Modifier.size(16.dp)
        )
    }
}
