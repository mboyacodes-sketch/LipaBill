package com.lipabill.app.ui.bank

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipabill.app.bank.KenyanBank
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.safeDrawingBottomPadding
import com.lipabill.app.ui.util.safeDrawingTopPadding
import kotlinx.coroutines.launch

/** The Bank profile's accent, so it never looks like the mobile-money app. Follows the theme. */
val BankAccent: Color
    @Composable @ReadOnlyComposable get() = if (Canvas.luminance() < 0.5f) Color(0xFF8FD6B8) else Color(0xFF1F5C4A)

/** Soft plate behind bank chips and pills. */
val BankAccentSoft: Color
    @Composable @ReadOnlyComposable get() = if (Canvas.luminance() < 0.5f) Color(0xFF1D3A30) else Color(0xFFDCEBE4)

/** Round bank badge: brand colour with the short name's initials. */
@Composable
fun BankTile(bank: KenyanBank, size: Dp = 44.dp) {
    BankTile(bank.shortName, Color(bank.color), size)
}

@Composable
fun BankTile(name: String, color: Color, size: Dp = 44.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials(name),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.34f).sp,
            maxLines = 1
        )
    }
}

internal fun initials(name: String): String {
    val words = name.replace("&", " & ").split(' ', '-').filter { it.isNotBlank() }
    if (words.size == 1) return words[0].take(if (words[0].length <= 4) 4 else 3).uppercase()
    return words.take(3).joinToString("") { it.take(1) }.uppercase()
}

/** Full-screen bank page: back, title, optional step, scrolling body. */
@Composable
fun BankPage(
    title: String,
    onBack: () -> Unit,
    step: String? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Canvas)
            .safeDrawingTopPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Ink)
            }
            Spacer(Modifier.weight(1f))
            if (step != null) {
                Text(
                    step,
                    style = HomeType.caption,
                    color = BankAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(BankAccentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Spacer(Modifier.width(12.dp))
            }
        }
        Text(
            title,
            style = HomeType.greeting,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            modifier = Modifier.padding(horizontal = Space.page)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.page, vertical = Space.gap),
            content = content
        )
        if (bottom != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.page)
                    .padding(bottom = Space.gap + safeDrawingBottomPadding()),
                content = bottom
            )
        }
    }
}

/** White rounded card used across the bank screens. */
@Composable
fun BankCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardWhite)
            .padding(16.dp),
        content = content
    )
}

/** Label on the left, value on the right. */
@Composable
fun BankDetailRow(label: String, value: String, valueColor: Color = Ink) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = HomeType.body, color = Mute, modifier = Modifier.weight(1f))
        Text(value, style = HomeType.body, fontWeight = FontWeight.SemiBold, color = valueColor, textAlign = TextAlign.End)
    }
}

/** The promises under the connect and send screens. */
@Composable
fun BankTrustLines(bankName: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TrustLine(Icons.Outlined.Lock, "Your $bankName PIN is typed on $bankName’s screen. LipaBill never sees it.")
        TrustLine(Icons.Outlined.SignalCellularAlt, "Works offline over USSD. No internet needed.")
        TrustLine(Icons.Outlined.Tune, "Unlink anytime in the Bank profile.")
    }
}

@Composable
private fun TrustLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Mute, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = HomeType.caption, color = Mute)
    }
}

/**
 * Press and hold to send. Filling the bar takes [holdMillis]; letting go early cancels.
 * Accessibility: a plain click action sends, as screen-reader users can't hold.
 */
@Composable
fun HoldToSendButton(
    label: String,
    enabled: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 900
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val base = if (enabled) Ink else Mute.copy(alpha = 0.4f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(base)
            .semantics {
                role = Role.Button
                contentDescription = label
                if (enabled) onClick(label) { onSend(); true }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        val fill = scope.launch {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        }
                        val released = tryAwaitRelease()
                        if (progress.value >= 1f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSend()
                        }
                        fill.cancel()
                        if (released || progress.value < 1f) scope.launch { progress.animateTo(0f, tween(180)) }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(progress.value)
                .background(BankAccent)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AccountBalance, contentDescription = null, tint = Canvas, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Canvas, fontWeight = FontWeight.SemiBold, style = HomeType.rowTitle)
        }
    }
}
