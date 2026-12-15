package com.lipabill.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ui.util.splitKesCents
import kotlinx.coroutines.delay

private const val AUTO_HIDE_MS = 3_000L
private const val MASKED_BALANCE = "******"
/** Only shrink home hero balance type (e.g. HomeType.balance ~44sp). */
private const val HERO_FIT_MIN_SP = 28f

private val EyeChipFill: Color
    @Composable
    @ReadOnlyComposable
    get() = SoftBlue
private val AmountRowHeight = 64.dp
private val EyeChipSize = 36.dp

/**
 * Available balance stays masked until the user taps (asterisks or eye), then
 * auto-hides after a short TTL. When [pendingDeduction] is set and visible,
 * shows balance minus that amount (projected remaining).
 *
 * With [showEyeToggle], amount stays left and the eye is vertically centered on the right.
 */
@Composable
fun BalanceAmountRow(
    balance: Double?,
    amountStyle: TextStyle,
    modifier: Modifier = Modifier,
    pendingDeduction: Double? = null,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    showEyeToggle: Boolean = false,
    eyeInCircle: Boolean = false,
    /** Centres a large amount, with [caption] and the eye on the line above it. */
    centerHero: Boolean = false,
    caption: String? = null,
    /** Text colour on a coloured surface (wallet card); null keeps Ink / Expense. */
    contentColor: Color? = null,
    /** Told when the amount shows or hides (the balance card waves its flag on reveal). */
    onRevealChange: ((Boolean) -> Unit)? = null
) {
    var revealed by remember { mutableStateOf(false) }

    LaunchedEffect(revealed) {
        onRevealChange?.invoke(revealed)
    }

    LaunchedEffect(revealed) {
        if (revealed) {
            delay(AUTO_HIDE_MS)
            revealed = false
        }
    }

    val displayAmount = when {
        !revealed -> null
        balance == null -> null
        pendingDeduction != null && pendingDeduction > 0.0 -> balance - pendingDeduction
        else -> balance
    }
    val amountColor = when {
        contentColor != null -> contentColor
        !revealed -> Ink
        displayAmount != null && displayAmount < 0 -> Expense
        else -> Ink
    }
    val label = if (revealed) formatKes(displayAmount) else MASKED_BALANCE
    val (major, cents) = splitKesCents(label)
    val fittedStyle = remember(amountStyle, major, revealed) {
        if (!revealed) amountStyle
        else fitBalanceStyle(amountStyle, major)
    }
    val interaction = remember { MutableInteractionSource() }
    val toggle: () -> Unit = { revealed = !revealed }
    /** Tap the amount itself to show / hide it (blurred while screen recording). */
    val tapToToggle = Modifier
        .recordingPrivacyCover()
        .clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClickLabel = if (revealed) "Hide balance" else "Show balance",
            onClick = toggle
        )

    if (centerHero) {
        val noData = balance == null
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (caption != null) {
                    Text(caption, style = HomeType.caption, color = Mute)
                }
                if (!noData) EyeToggle(revealed = revealed, onClick = toggle)
            }
            val heroStyle = remember(amountStyle, major, revealed) {
                if (!revealed) amountStyle else fitBalanceStyle(amountStyle, major)
            }
            if (noData) {
                HeroAmount(
                    major = "--",
                    cents = ".--",
                    style = heroStyle,
                    color = Mute
                )
            } else {
                HeroAmount(
                    major = major,
                    cents = cents,
                    style = heroStyle,
                    color = amountColor,
                    modifier = tapToToggle
                )
            }
        }
        return
    }

    // Sheets / metrics: tap amount to reveal, no eye — original wrap-content row.
    if (!showEyeToggle) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = horizontalArrangement
        ) {
            Text(
                text = label,
                style = fittedStyle,
                color = amountColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = tapToToggle
            )
        }
        return
    }

    // Home hero: amount left, eye chip right, tight text metrics for optical centering.
    val eyeAmountStyle = fittedStyle.copy(
        lineHeight = fittedStyle.fontSize,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(AmountRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Text(
            text = label,
            style = eyeAmountStyle,
            color = amountColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .then(tapToToggle)
        )
        Spacer(modifier = Modifier.width(12.dp))
        EyeToggle(revealed = revealed, onClick = toggle, inCircle = eyeInCircle)
    }
}

@Composable
private fun HeroAmount(
    major: String,
    cents: String?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val tight = style.copy(
        lineHeight = style.fontSize,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    )
    val tailSize = style.fontSize * 0.42f
    val tail = tight.copy(fontSize = tailSize, lineHeight = tailSize)
    if (cents == null) {
        Text(
            text = major,
            style = tight.copy(textAlign = TextAlign.Center),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier.fillMaxWidth()
        )
        return
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = major,
            style = tight,
            color = color,
            maxLines = 1,
            softWrap = false
        )
        if (cents != null) {
            Text(
                text = cents,
                style = tail,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 1.dp, top = 4.dp)
            )
        }
    }
}

@Composable
private fun EyeToggle(revealed: Boolean, onClick: () -> Unit, inCircle: Boolean = false) {
    Box(
        modifier = Modifier
            .size(if (inCircle) EyeChipSize else 28.dp)
            .then(if (inCircle) Modifier.clip(CircleShape).background(EyeChipFill) else Modifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (revealed) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
            contentDescription = if (revealed) "Hide balance" else "Show balance",
            tint = Mute,
            modifier = Modifier.size(if (inCircle) 18.dp else 16.dp)
        )
    }
}

/**
 * Shrink hero balance type from the formatted string length so multi-million values
 * stay on one line. Smaller caption/greeting styles are left alone.
 */
internal fun fitBalanceStyle(base: TextStyle, formatted: String): TextStyle {
    if (base.fontSize.value < HERO_FIT_MIN_SP) return base
    val factor = when {
        formatted.length >= 14 -> 0.52f // e.g. 12,345,678.90
        formatted.length >= 12 -> 0.58f // e.g. 1,250,333.28
        formatted.length >= 10 -> 0.68f // e.g. 250,333.28
        formatted.length >= 9 -> 0.78f  // e.g. 50,333.28
        else -> 1f
    }
    if (factor == 1f) return base
    return base.copy(
        fontSize = (base.fontSize.value * factor).sp,
        lineHeight = (base.lineHeight.value * factor).sp
    )
}
