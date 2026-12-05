package com.lipabill.app.ui.paylink

import com.lipabill.app.ui.AccentWideButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lipabill.app.social.ContactCard
import com.lipabill.app.social.SocialDialCountry
import com.lipabill.app.ui.sheet.EditableSheetField
import com.lipabill.app.ui.sheet.SheetTextEditor
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Debit
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.sanitizeDigits

@Composable
internal fun ContactNetworkSheet(
    card: ContactCard?,
    mark: ImageBitmap?,
    editing: Boolean,
    editingExisting: Boolean,
    nameEditor: SheetTextEditor,
    phoneEditor: SheetTextEditor,
    emailEditor: SheetTextEditor,
    websiteEditor: SheetTextEditor,
    dialCountry: SocialDialCountry,
    fieldError: String?,
    nameFocus: FocusRequester,
    onOpenDialPicker: () -> Unit,
    onName: (String) -> Unit,
    onPhone: (String) -> Unit,
    onEmail: (String) -> Unit,
    onWebsite: (String) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    // System IME on purpose — Contact needs letters/@/. ; do not wrap in InterceptSystemIme.
    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ContactBrandMark(size = 40.dp)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = when {
                editing && editingExisting -> "Edit Contact"
                editing -> "Add Contact"
                else -> "Contact"
            },
            style = HomeType.section.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = Ink,
            textAlign = TextAlign.Center
        )
        if (editing) {
            Text(
                text = "Name plus a phone, email, or website. Friends scan the code to save you.",
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(Space.block))
            ContactField(
                label = "Name",
                editor = nameEditor,
                placeholder = "Your name",
                sanitize = ::sanitizeContactName,
                onText = onName,
                focusRequester = nameFocus,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    autoCorrectEnabled = false
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Phone",
                style = HomeType.caption,
                color = Mute,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 6.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardWhite)
                        .border(1.dp, SoftBlue, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenDialPicker)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = dialCountry.chipLabel,
                        style = HomeType.rowTitle,
                        color = Ink,
                        maxLines = 1
                    )
                    Icon(
                        Icons.Outlined.ArrowDropDown,
                        contentDescription = "Country code",
                        tint = Mute,
                        modifier = Modifier.size(20.dp)
                    )
                }
                EditableSheetField(
                    editor = phoneEditor,
                    onText = onPhone,
                    placeholder = "7XX XXX XXX",
                    sanitize = { sanitizeDigits(it, max = 12) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        autoCorrectEnabled = false
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            ContactField(
                label = "Email",
                editor = emailEditor,
                placeholder = "you@email.com",
                sanitize = ::sanitizeContactEmailDraft,
                onText = onEmail,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    autoCorrectEnabled = false
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            ContactField(
                label = "Website",
                editor = websiteEditor,
                placeholder = "yoursite.com",
                sanitize = ::sanitizeContactWebsiteDraft,
                onText = onWebsite,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false
                )
            )
            Text(
                text = fieldError ?: "Saved on this phone only. The QR is a contact card.",
                style = HomeType.caption,
                color = if (fieldError != null) Debit else Mute,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 8.dp)
            )
            Spacer(modifier = Modifier.height(Space.block))
            AccentWideButton(onClick = onSave) {
                Text(
                    text = if (editingExisting) "Save changes" else "Save contact",
                    style = HomeType.rowTitle
                )
            }
            Text(
                text = "Cancel",
                style = HomeType.rowTitle,
                color = Mute,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clickable(onClick = onCancelEdit)
                    .padding(vertical = 10.dp)
            )
        } else if (card != null) {
            Text(
                text = card.name,
                style = HomeType.body.copy(fontWeight = FontWeight.SemiBold),
                color = Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (card.summaryLine.isNotBlank()) {
                Text(
                    text = card.summaryLine,
                    style = HomeType.caption,
                    color = Mute,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            RequestQrSlideCard(
                slide = RequestQrSlide.Contact(card),
                mark = mark,
                onCopy = onCopy
            )
            Text(
                text = "Friends scan with their camera to Add contact. Tap the code to copy the card.",
                style = HomeType.caption,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
            AccentWideButton(onClick = onShare) {
                Text("Share", style = HomeType.rowTitle)
                Spacer(modifier = Modifier.size(8.dp))
                Icon(
                    Icons.Outlined.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ContactField(
    label: String,
    editor: SheetTextEditor,
    placeholder: String,
    sanitize: (String) -> String,
    onText: (String) -> Unit,
    keyboardOptions: KeyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
    focusRequester: FocusRequester? = null
) {
    Text(
        text = label,
        style = HomeType.caption,
        color = Mute,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, bottom = 6.dp)
    )
    EditableSheetField(
        editor = editor,
        onText = onText,
        placeholder = placeholder,
        sanitize = sanitize,
        keyboardOptions = keyboardOptions,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                else Modifier
            )
    )
}

internal fun sanitizeContactName(raw: String): String =
    raw.filter { it.isLetterOrDigit() || it.isWhitespace() || it in "'-." }.take(80)

internal fun sanitizeContactEmailDraft(raw: String): String =
    raw.filter {
        it.isLetterOrDigit() || it in "@._+-'"
    }.take(120)

internal fun sanitizeContactWebsiteDraft(raw: String): String =
    raw.filter {
        it.isLetterOrDigit() || it in ".:/_-#?&=%"
    }.take(200)
