package com.lipabill.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.asPillLabel

/** Default action pill height — fits one line of [HomeType.rowTitle] without bottom sag. */
val LipaPillHeight = 44.dp

/** Compact filter / choice chip height. */
val LipaChipHeight = 36.dp

/**
 * Primary / outline action pill used across Habits, Challenges, and similar CTAs.
 * Fixed min height + tight label metrics keep the words optically centered.
 */
@Composable
fun LipaPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    accentOutline: Boolean = false,
    minHeight: Dp = LipaPillHeight,
    maxLines: Int = 2
) {
    val shape = RoundedCornerShape(percent = 50)
    val bg = when {
        filled && enabled -> Accent
        filled -> Accent.copy(alpha = 0.35f)
        else -> CardWhite
    }
    val border = when {
        filled -> Color.Transparent
        accentOutline -> Accent
        else -> Hairline
    }
    val fg = when {
        filled -> OnAccent
        accentOutline -> Accent
        else -> Ink
    }
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(shape)
            .background(bg)
            .then(if (!filled) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        val shown = AppCopy.phrase(label)
        Text(
            text = shown,
            style = HomeType.rowTitle.asPillLabel().script(shown),
            color = fg,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Compact selectable chip (filters, DIY options, teach answers). */
@Composable
fun LipaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = LipaChipHeight,
    selectedContainer: Color = Accent,
    selectedContent: Color = OnAccent,
    unselectedContainer: Color = CardWhite,
    unselectedContent: Color = Ink,
    unselectedBorder: Color = Hairline,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(percent = 50)
    val container = when {
        !enabled -> unselectedContainer.copy(alpha = 0.45f)
        selected -> selectedContainer
        else -> unselectedContainer
    }
    val content = when {
        !enabled -> unselectedContent.copy(alpha = 0.45f)
        selected -> selectedContent
        else -> unselectedContent
    }
    Box(
        modifier = modifier
            .height(if (AppCopy.phrase(label).any { it.code in 0x1200..0x137F }) 44.dp else height)
            .clip(shape)
            .background(container)
            .then(
                if (selected && enabled) Modifier
                else Modifier.border(1.dp, unselectedBorder.copy(alpha = if (enabled) 1f else 0.45f), shape)
            )
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        val shown = AppCopy.phrase(label)
        Text(
            text = shown,
            style = HomeType.label.asPillLabel().script(shown),
            color = content,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Soft selectable chip (DIY category / length), same metrics as [LipaFilterChip]. */
@Composable
fun LipaSoftChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LipaFilterChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        unselectedContainer = SoftBlue.copy(alpha = 0.45f),
        unselectedBorder = Color.Transparent
    )
}

/**
 * Full-width Material button in the accent colour: the main call to action on a screen
 * (Save, Continue, Share). Pill corners at half the height; content is the label row.
 */
@Composable
fun AccentWideButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(height / 2),
        elevation = elevation,
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
        content = content
    )
}
