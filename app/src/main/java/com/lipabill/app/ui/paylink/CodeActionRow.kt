package com.lipabill.app.ui.paylink

import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.lipaTextButtonColors
import com.lipabill.app.ui.theme.CardWhite
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lipabill.app.ui.detail.ReceiptIconButton
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.OnAccent

/**
 * The receipt action row for a code: "Share code" first, then Copy and ⋯ as square tools.
 * Edit / Remove sit behind ⋯ and Remove asks first, so it is never one stray tap away.
 */
@Composable
internal fun CodeActionRow(
    name: String,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onShare,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Icon(Icons.Outlined.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Share code", style = HomeType.rowTitle, maxLines = 1)
        }
        ReceiptIconButton(label = "Copy link", icon = Icons.Outlined.ContentCopy, onClick = onCopy)
        if (onEdit != null || onRemove != null) {
            Box {
                ReceiptIconButton(label = "More options", icon = Icons.Outlined.MoreHoriz, onClick = { menuOpen = true })
                CodeMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    if (onEdit != null) {
                        CodeMenuItem("Edit", Icons.Outlined.Edit) {
                            menuOpen = false
                            onEdit()
                        }
                    }
                    if (onRemove != null) {
                        CodeMenuItem("Remove", Icons.Outlined.Delete, destructive = true) {
                            menuOpen = false
                            confirmRemove = true
                        }
                    }
                }
            }
        }
    }
    if (confirmRemove && onRemove != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove $name?") },
            text = { Text("People with the old code can no longer use it.") },
            confirmButton = {
                TextButton(colors = lipaTextButtonColors(), onClick = {
                    confirmRemove = false
                    onRemove()
                }) { Text("Remove", color = Expense) }
            },
            dismissButton = {
                TextButton(colors = lipaTextButtonColors(), onClick = { confirmRemove = false }) { Text("Cancel") }
            }
        )
    }
}

/** The ⋯ menu on a code: a white rounded card like the rest of the sheet, plain labels. */
@Composable
internal fun CodeMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = CardWhite,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, Hairline),
        modifier = Modifier.widthIn(min = 200.dp),
        content = content
    )
}

@Composable
internal fun CodeMenuItem(
    label: String,
    icon: ImageVector,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val tint = if (destructive) Expense else Ink
    DropdownMenuItem(
        text = { Text(label, style = HomeType.rowTitle, color = tint) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = if (destructive) Expense else Accent, modifier = Modifier.size(20.dp)) },
        trailingIcon = trailing,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp)
    )
}
