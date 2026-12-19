package com.lipabill.app.ui.bank

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lipabill.app.bank.AppProfile
import com.lipabill.app.bank.LinkedBank
import com.lipabill.app.bank.maskedTail
import com.lipabill.app.ui.sheet.BottomUpSheet
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space

/** Header pill showing the active profile; tap to switch. */
@Composable
fun ProfilePill(profile: AppProfile, height: Dp, onClick: () -> Unit) {
    val bank = profile == AppProfile.BANK
    Row(
        modifier = Modifier
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(if (bank) BankAccentSoft else SoftBlue)
            .clickable(role = Role.Button, onClickLabel = "Switch profile", onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            if (bank) Icons.Outlined.AccountBalance else Icons.Outlined.PhoneAndroid,
            contentDescription = null,
            tint = if (bank) BankAccent else Ink,
            modifier = Modifier.size(18.dp)
        )
        Text(
            if (bank) "Bank" else "Mobile",
            style = HomeType.rowTitle,
            fontWeight = FontWeight.SemiBold,
            color = if (bank) BankAccent else Ink
        )
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = Mute, modifier = Modifier.size(16.dp))
    }
}

/** Mobile money / Bank / Link a bank. */
@Composable
fun ProfileSheet(
    current: AppProfile,
    mobileDetail: String,
    linked: List<LinkedBank>,
    onPick: (AppProfile) -> Unit,
    onLinkBank: () -> Unit,
    onDismiss: () -> Unit
) {
    BottomUpSheet(onDismiss = onDismiss) { close ->
        Column(modifier = Modifier.padding(horizontal = Space.page, vertical = Space.gap)) {
            Text("Switch profile", style = HomeType.section, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Same app and lock. Each profile has its own Home, payments and Insights.",
                style = HomeType.caption,
                color = Mute
            )
            Spacer(Modifier.height(Space.gap))
            ProfileRow(
                icon = Icons.Outlined.PhoneAndroid,
                tint = Ink,
                plate = SoftBlue,
                title = AppProfile.MOBILE_MONEY.label,
                detail = mobileDetail,
                selected = current == AppProfile.MOBILE_MONEY,
                onClick = { close { onPick(AppProfile.MOBILE_MONEY) } }
            )
            ProfileRow(
                icon = Icons.Outlined.AccountBalance,
                tint = BankAccent,
                plate = BankAccentSoft,
                title = AppProfile.BANK.label,
                detail = linkedSummary(linked),
                selected = current == AppProfile.BANK,
                onClick = { close { onPick(AppProfile.BANK) } }
            )
            ProfileRow(
                icon = Icons.Outlined.Add,
                tint = Mute,
                plate = Color.Transparent,
                title = "Link a bank",
                detail = "Send with Pesalink over USSD",
                selected = false,
                onClick = { close(onLinkBank) }
            )
            Spacer(Modifier.height(Space.gap))
        }
    }
}

internal fun linkedSummary(linked: List<LinkedBank>): String =
    if (linked.isEmpty()) {
        "No bank linked yet"
    } else {
        linked.joinToString(" · ") { l ->
            listOfNotNull(l.bank?.shortName, maskedTail(l.accountTail).ifBlank { null }).joinToString(" ")
        }
    }

@Composable
private fun ProfileRow(
    icon: ImageVector,
    tint: Color,
    plate: Color,
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(plate),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = HomeType.rowTitle, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(detail, style = HomeType.caption, color = Mute, maxLines = 1)
        }
        if (selected) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = "Current", tint = BankAccent, modifier = Modifier.size(20.dp))
        }
    }
}
