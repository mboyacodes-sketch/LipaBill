package com.lipabill.app.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lipabill.app.engage.SpendCategory
import com.lipabill.app.engage.payCategoryChoices
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.asPillLabel

/** Spend-category chips. [suggested] is the auto label until the user taps one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpendCategoryChips(
    selected: SpendCategory?,
    suggested: SpendCategory,
    onSelect: (SpendCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        payCategoryChoices.forEach { cat ->
            val picked = cat == selected
            val hint = selected == null && cat == suggested
            Text(
                text = cat.label,
                style = HomeType.label.asPillLabel(),
                color = if (picked) OnAccent else Ink,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        when {
                            picked -> Accent
                            hint -> SoftBlue
                            else -> CardWhite
                        }
                    )
                    .border(
                        width = if (picked) 0.dp else 1.dp,
                        color = if (picked) Color.Transparent else Hairline,
                        shape = RoundedCornerShape(percent = 50)
                    )
                    .clickable { onSelect(cat) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
