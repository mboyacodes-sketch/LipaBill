package com.lipabill.app.ui.paylink

import com.lipabill.app.ui.sheet.BottomUpSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import com.lipabill.app.ui.AccentWideButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lipabill.app.data.DemoLedger
import com.lipabill.app.data.prefs.SecurePreferences
import com.lipabill.app.social.ContactCard
import com.lipabill.app.social.SocialDialCountries
import com.lipabill.app.social.SocialDialCountry
import com.lipabill.app.social.SocialLink
import com.lipabill.app.ui.privacy.LocalRecordingPrivacy
import com.lipabill.app.ui.sheet.EditableSheetField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.lipabill.app.ui.sheet.SheetTextEditor
import com.lipabill.app.ui.sheet.rememberSheetEditor
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Debit
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.LipaFilterChip
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.copyPlainText
import com.lipabill.app.ui.util.sanitizeDigits
import com.lipabill.app.ui.util.sharePlainText
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Kept for PayProfileScreen call sites; keyboard now lives inside the social sheet. */
data class SocialKeyboardBinding(
    val startOnDigits: Boolean,
    val onChar: (String) -> Unit,
    val onBackspace: () -> Unit,
    val onDone: () -> Unit
)

/**
 * Social Request codes — Linktree-style hub. FAB / empty CTA open a bottom sheet
 * for that exact network (add → QR). Linked rows open the same sheet on the QR.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialRequestPanel(
    prefs: SecurePreferences,
    mark: ImageBitmap?,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedPlatformKey: String = prefs.socialPlatformKey,
    onPlatformKeyChange: (String) -> Unit = { prefs.socialPlatformKey = it },
    onHandlesChanged: () -> Unit = {},
    pendingAddPlatform: SocialLink.Platform? = null,
    onPendingAddConsumed: () -> Unit = {},
    pendingAddContact: Boolean = false,
    onPendingAddContactConsumed: () -> Unit = {},
    forceAdd: Boolean = false,
    onForceAddConsumed: () -> Unit = {},
    onEditingChange: (Boolean) -> Unit = {},
    onKeyboardChange: (SocialKeyboardBinding?) -> Unit = {},
    /** Opened from a My codes row: show that code's sheet straight away, no hub list. */
    directOpen: Boolean = false,
    /** Called when the sheet closes in [directOpen] mode (back to My codes). */
    onDirectClose: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val fieldFocusRequester = remember { FocusRequester() }
    val contactNameFocus = remember { FocusRequester() }
    var focusContact by remember {
        mutableStateOf(selectedPlatformKey == ContactCard.STORAGE_KEY)
    }
    var platform by remember {
        mutableStateOf(
            if (selectedPlatformKey == ContactCard.STORAGE_KEY) {
                SocialLink.Platform.entries.first()
            } else {
                SocialLink.fromStorageKey(selectedPlatformKey)
            }
        )
    }
    var savedHandle by remember {
        mutableStateOf(prefs.socialHandle(platform.storageKey).orEmpty())
    }
    var savedContact by remember { mutableStateOf(prefs.socialContactCard()) }
    var draft by remember { mutableStateOf(savedHandle) }
    val editor = rememberSheetEditor(draft)
    val contactNameEditor = rememberSheetEditor(savedContact?.name.orEmpty())
    val contactPhoneEditor = rememberSheetEditor("")
    val contactEmailEditor = rememberSheetEditor(savedContact?.email.orEmpty())
    val contactWebsiteEditor = rememberSheetEditor(
        savedContact?.website.orEmpty()
            .removePrefix("https://")
            .removePrefix("http://")
    )
    var contactNameDraft by remember { mutableStateOf(savedContact?.name.orEmpty()) }
    var contactPhoneDraft by remember { mutableStateOf("") }
    var contactEmailDraft by remember { mutableStateOf(savedContact?.email.orEmpty()) }
    var contactWebsiteDraft by remember {
        mutableStateOf(
            savedContact?.website.orEmpty()
                .removePrefix("https://")
                .removePrefix("http://")
        )
    }
    var fieldFocused by remember { mutableStateOf(false) }
    var fieldError by remember { mutableStateOf<String?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetEditing by remember { mutableStateOf(false) }
    var listEpoch by remember { mutableIntStateOf(0) }
    var dialCountry by remember {
        mutableStateOf(SocialDialCountries.defaultFor(prefs.appRegion))
    }
    var dialPickerOpen by remember { mutableStateOf(false) }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val dialPickerState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    fun loadPhoneDraftFromSaved(handle: String) {
        val (country, national) = SocialDialCountries.splitInternational(handle, dialCountry)
        dialCountry = country
        draft = national
        editor.overwrite(national)
    }

    fun loadContactDrafts(card: ContactCard?) {
        contactNameDraft = card?.name.orEmpty()
        contactNameEditor.overwrite(contactNameDraft)
        contactEmailDraft = card?.email.orEmpty()
        contactEmailEditor.overwrite(contactEmailDraft)
        contactWebsiteDraft = card?.website.orEmpty()
            .removePrefix("https://")
            .removePrefix("http://")
        contactWebsiteEditor.overwrite(contactWebsiteDraft)
        if (card?.phone != null) {
            val (country, national) = SocialDialCountries.splitInternational(card.phone, dialCountry)
            dialCountry = country
            contactPhoneDraft = national
            contactPhoneEditor.overwrite(national)
        } else {
            dialCountry = SocialDialCountries.defaultFor(prefs.appRegion)
            contactPhoneDraft = ""
            contactPhoneEditor.overwrite("")
        }
    }

    fun syncFromPrefs(next: SocialLink.Platform) {
        focusContact = false
        platform = next
        onPlatformKeyChange(next.storageKey)
        val handle = prefs.socialHandle(next.storageKey).orEmpty()
        savedHandle = handle
        if (next.usesPhone && handle.isNotBlank()) {
            loadPhoneDraftFromSaved(handle)
        } else {
            draft = handle
            editor.overwrite(handle)
        }
        fieldError = null
    }

    // Screen recording: sharp dummy handles/QRs instead of blurring real ones.
    val recordingPrivacy = LocalRecordingPrivacy.current

    fun linkedSlides(): List<RequestQrSlide.Social> {
        // Demo recording swaps handles in the QR only — never invent unlinked networks.
        return SocialLink.Platform.entries.mapNotNull { entry ->
            val handle = if (entry == platform && !focusContact) {
                savedHandle
            } else {
                prefs.socialHandle(entry.storageKey).orEmpty()
            }
            val clean = SocialLink.canonicalHandle(entry, handle) ?: return@mapNotNull null
            val shown = if (recordingPrivacy) {
                DemoLedger.requestSocialHandle(entry)
            } else {
                clean
            }
            RequestQrSlide.Social(SocialLink.Target(entry, shown))
        }
    }

    val socialSlides = remember(platform, savedHandle, listEpoch, recordingPrivacy, focusContact) {
        linkedSlides()
    }
    val displayContact = remember(savedContact, listEpoch, recordingPrivacy) {
        val card = savedContact ?: return@remember null
        if (recordingPrivacy) DemoLedger.requestContactCard else card
    }
    val hubEmpty = socialSlides.isEmpty() && displayContact == null
    val target = remember(platform, savedHandle, recordingPrivacy, focusContact) {
        if (focusContact) return@remember null
        val handle = SocialLink.canonicalHandle(platform, savedHandle) ?: return@remember null
        val shown = if (recordingPrivacy) {
            DemoLedger.requestSocialHandle(platform)
        } else {
            handle
        }
        SocialLink.Target(platform, shown)
    }

    fun dismissSheet() {
        sheetOpen = false
        if (directOpen) onDirectClose()
        sheetEditing = false
        fieldFocused = false
        fieldError = null
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        if (focusContact) {
            val card = prefs.socialContactCard()
            savedContact = card
            if (card == null) {
                val fallback = SocialLink.Platform.entries.firstOrNull { entry ->
                    !prefs.socialHandle(entry.storageKey).isNullOrBlank()
                }
                if (fallback != null) syncFromPrefs(fallback)
                else {
                    focusContact = false
                    loadContactDrafts(null)
                }
            } else {
                loadContactDrafts(card)
            }
            return
        }
        // Drop unsaved add — restore selection to a linked network if needed.
        if (SocialLink.canonicalHandle(platform, savedHandle) == null) {
            val contact = prefs.socialContactCard()
            val fallback = SocialLink.Platform.entries.firstOrNull { entry ->
                !prefs.socialHandle(entry.storageKey).isNullOrBlank()
            }
            when {
                fallback != null -> syncFromPrefs(fallback)
                contact != null -> {
                    focusContact = true
                    savedContact = contact
                    onPlatformKeyChange(ContactCard.STORAGE_KEY)
                    loadContactDrafts(contact)
                }
                else -> {
                    savedHandle = ""
                    draft = ""
                    editor.overwrite("")
                }
            }
        } else if (platform.usesPhone) {
            loadPhoneDraftFromSaved(savedHandle)
        } else {
            draft = savedHandle
            editor.overwrite(savedHandle)
        }
    }

    fun openView(next: SocialLink.Platform) {
        syncFromPrefs(next)
        sheetEditing = false
        dialPickerOpen = false
        fieldFocused = false
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetOpen = true
    }

    fun openViewContact() {
        focusContact = true
        onPlatformKeyChange(ContactCard.STORAGE_KEY)
        savedContact = prefs.socialContactCard()
        loadContactDrafts(savedContact)
        fieldError = null
        sheetEditing = false
        dialPickerOpen = false
        fieldFocused = false
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetOpen = true
    }

    fun openAdd(next: SocialLink.Platform) {
        focusContact = false
        platform = next
        onPlatformKeyChange(next.storageKey)
        savedHandle = ""
        dialCountry = SocialDialCountries.defaultFor(prefs.appRegion)
        draft = ""
        editor.overwrite("")
        fieldError = null
        fieldFocused = false
        dialPickerOpen = false
        focusManager.clearFocus(force = true)
        sheetEditing = true
        sheetOpen = true
    }

    fun openAddContact() {
        focusContact = true
        onPlatformKeyChange(ContactCard.STORAGE_KEY)
        savedContact = null
        loadContactDrafts(null)
        fieldError = null
        fieldFocused = false
        dialPickerOpen = false
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetEditing = true
        sheetOpen = true
    }

    fun openEdit() {
        if (focusContact) {
            loadContactDrafts(savedContact ?: prefs.socialContactCard())
            fieldError = null
            dialPickerOpen = false
            sheetEditing = true
            sheetOpen = true
            return
        }
        if (platform.usesPhone) {
            loadPhoneDraftFromSaved(savedHandle)
        } else {
            draft = savedHandle
            editor.overwrite(savedHandle)
        }
        fieldError = null
        dialPickerOpen = false
        sheetEditing = true
        sheetOpen = true
    }

    fun openEditFor(next: SocialLink.Platform) {
        syncFromPrefs(next)
        openEdit()
    }

    fun openEditContact() {
        focusContact = true
        onPlatformKeyChange(ContactCard.STORAGE_KEY)
        savedContact = prefs.socialContactCard()
        openEdit()
    }

    fun saveHandle() {
        val raw = if (platform.usesPhone) {
            SocialDialCountries.composeInternational(dialCountry.dial, draft)
        } else {
            draft
        }
        val clean = SocialLink.canonicalHandle(platform, raw)
        if (clean == null) {
            fieldError = if (platform.usesPhone) {
                "Enter a valid mobile number for +${dialCountry.dial}."
            } else {
                "Enter a ${platform.label} ${platform.placeholder}."
            }
            return
        }
        prefs.setSocialHandle(platform.storageKey, clean)
        savedHandle = clean
        if (platform.usesPhone) {
            loadPhoneDraftFromSaved(clean)
        } else {
            draft = clean
            editor.overwrite(clean)
        }
        fieldFocused = false
        fieldError = null
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetEditing = false
        sheetOpen = true
        onHandlesChanged()
    }

    fun saveContact() {
        val phoneRaw = if (contactPhoneDraft.isBlank()) {
            null
        } else {
            SocialDialCountries.composeInternational(dialCountry.dial, contactPhoneDraft)
        }
        val card = ContactCard.canonicalize(
            nameRaw = contactNameDraft,
            phoneRaw = phoneRaw,
            emailRaw = contactEmailDraft,
            websiteRaw = contactWebsiteDraft
        )
        if (card == null) {
            fieldError = when {
                contactNameDraft.isBlank() -> "Enter a name."
                else -> "Add a phone, email, or website."
            }
            return
        }
        prefs.setSocialContactCard(card)
        savedContact = card
        loadContactDrafts(card)
        fieldFocused = false
        fieldError = null
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetEditing = false
        sheetOpen = true
        listEpoch += 1
        onHandlesChanged()
    }

    fun startAddFirstUnset() {
        if (prefs.socialContactCard() == null) {
            openAddContact()
            return
        }
        val next = SocialLink.Platform.entries.firstOrNull { entry ->
            prefs.socialHandle(entry.storageKey).isNullOrBlank()
        } ?: return
        openAdd(next)
    }

    fun deletePlatform(toRemove: SocialLink.Platform) {
        val label = toRemove.label
        prefs.setSocialHandle(toRemove.storageKey, null)
        if (!focusContact && toRemove == platform) {
            savedHandle = ""
            draft = ""
            editor.overwrite("")
            fieldError = null
            fieldFocused = false
            focusManager.clearFocus(force = true)
            onKeyboardChange(null)
            sheetEditing = false
            sheetOpen = false
            val fallback = SocialLink.Platform.entries.firstOrNull { entry ->
                entry != toRemove && !prefs.socialHandle(entry.storageKey).isNullOrBlank()
            }
            val contact = prefs.socialContactCard()
            when {
                fallback != null -> syncFromPrefs(fallback)
                contact != null -> {
                    focusContact = true
                    savedContact = contact
                    onPlatformKeyChange(ContactCard.STORAGE_KEY)
                }
            }
        }
        listEpoch += 1
        onHandlesChanged()
        onNotice("$label removed")
    }

    fun deleteContact() {
        prefs.setSocialContactCard(null)
        savedContact = null
        loadContactDrafts(null)
        fieldError = null
        fieldFocused = false
        focusManager.clearFocus(force = true)
        onKeyboardChange(null)
        sheetEditing = false
        sheetOpen = false
        val fallback = SocialLink.Platform.entries.firstOrNull { entry ->
            !prefs.socialHandle(entry.storageKey).isNullOrBlank()
        }
        if (fallback != null) syncFromPrefs(fallback)
        else focusContact = false
        listEpoch += 1
        onHandlesChanged()
        onNotice("Contact removed")
    }

    LaunchedEffect(sheetOpen, sheetEditing) {
        onEditingChange(sheetOpen && sheetEditing)
        if (!sheetOpen || !sheetEditing) onKeyboardChange(null)
    }

    LaunchedEffect(sheetOpen, sheetEditing, platform.storageKey, focusContact) {
        if (!sheetOpen || !sheetEditing) return@LaunchedEffect
        delay(80)
        if (focusContact) {
            runCatching { contactNameFocus.requestFocus() }
        } else {
            runCatching { fieldFocusRequester.requestFocus() }
        }
        fieldFocused = true
    }

    LaunchedEffect(selectedPlatformKey) {
        if (sheetOpen) return@LaunchedEffect
        if (selectedPlatformKey == ContactCard.STORAGE_KEY) {
            if (!focusContact) {
                focusContact = true
                savedContact = prefs.socialContactCard()
                loadContactDrafts(savedContact)
            }
            return@LaunchedEffect
        }
        val next = SocialLink.fromStorageKey(selectedPlatformKey)
        if (focusContact || next != platform) syncFromPrefs(next)
    }

    LaunchedEffect(pendingAddPlatform) {
        val next = pendingAddPlatform ?: return@LaunchedEffect
        openAdd(next)
        onPendingAddConsumed()
    }

    LaunchedEffect(pendingAddContact) {
        if (!pendingAddContact) return@LaunchedEffect
        openAddContact()
        onPendingAddContactConsumed()
    }

    LaunchedEffect(forceAdd) {
        if (!forceAdd) return@LaunchedEffect
        startAddFirstUnset()
        onForceAddConsumed()
    }

    // If selection has no handle, land on the first linked hub item.
    LaunchedEffect(sheetOpen, target, socialSlides, displayContact, focusContact) {
        if (sheetOpen) return@LaunchedEffect
        if (focusContact && displayContact != null) return@LaunchedEffect
        if (target != null) return@LaunchedEffect
        when {
            displayContact != null -> {
                focusContact = true
                onPlatformKeyChange(ContactCard.STORAGE_KEY)
            }
            socialSlides.isNotEmpty() -> syncFromPrefs(socialSlides.first().platform)
        }
    }

    BackHandler(enabled = sheetOpen) {
        if (sheetEditing) {
            if (focusContact) {
                val stored = prefs.socialContactCard()
                if (stored != null) {
                    savedContact = stored
                    loadContactDrafts(stored)
                    sheetEditing = false
                    fieldFocused = false
                    fieldError = null
                    focusManager.clearFocus(force = true)
                    onKeyboardChange(null)
                } else {
                    dismissSheet()
                }
            } else {
            val stored = prefs.socialHandle(platform.storageKey).orEmpty()
            if (stored.isNotBlank()) {
                savedHandle = stored
                draft = stored
                editor.overwrite(stored)
                sheetEditing = false
                fieldFocused = false
                fieldError = null
                focusManager.clearFocus(force = true)
                onKeyboardChange(null)
            } else {
                dismissSheet()
            }
            }
        } else {
            dismissSheet()
        }
    }

    // From My codes: open the tapped code (or the add form) at once.
    LaunchedEffect(directOpen) {
        if (!directOpen || pendingAddContact || pendingAddPlatform != null) return@LaunchedEffect
        if (selectedPlatformKey == ContactCard.STORAGE_KEY) {
            openViewContact()
        } else {
            openView(SocialLink.fromStorageKey(selectedPlatformKey))
        }
    }

    if (directOpen) {
        // Only the code sheet below; the list lives on My codes.
    } else if (hubEmpty) {
        SocialEmptyOrbit(modifier = modifier)
    } else {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
            SocialProfileHeader(
                mark = mark,
                linkedCount = socialSlides.size + if (displayContact != null) 1 else 0
            )
            Spacer(modifier = Modifier.height(Space.block))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                displayContact?.let { card ->
                    key(ContactCard.STORAGE_KEY) {
                        ContactSwipeActionRow(
                            name = card.name,
                            summary = card.summaryLine,
                            selected = sheetOpen && focusContact,
                            onClick = { openViewContact() },
                            onEdit = { openEditContact() },
                            onDelete = { deleteContact() }
                        )
                    }
                }
                socialSlides.forEach { slide ->
                    key(slide.platform) {
                        SocialSwipeActionRow(
                            platform = slide.platform,
                            handle = displayHandle(slide.platform, slide.target.handle),
                            selected = sheetOpen && !focusContact && slide.platform == platform,
                            onClick = { openView(slide.platform) },
                            onEdit = { openEditFor(slide.platform) },
                            onDelete = { deletePlatform(slide.platform) }
                        )
                    }
                }
            }
            Text(
                text = "Tap to show the code. Swipe right to edit, left to remove.",
                style = HomeType.caption,
                color = Mute,
                modifier = Modifier.padding(top = 14.dp)
            )
        }
    }

    if (sheetOpen) {
        // Same floating card as a receipt.
        BottomUpSheet(onDismiss = { dismissSheet() }) { _ ->
            if (focusContact) {
                ContactNetworkSheet(
                    card = displayContact,
                    mark = mark,
                    editing = sheetEditing,
                    editingExisting = prefs.socialContactCard() != null,
                    nameEditor = contactNameEditor,
                    phoneEditor = contactPhoneEditor,
                    emailEditor = contactEmailEditor,
                    websiteEditor = contactWebsiteEditor,
                    dialCountry = dialCountry,
                    fieldError = fieldError,
                    nameFocus = contactNameFocus,
                    onOpenDialPicker = { dialPickerOpen = true },
                    onName = {
                        contactNameDraft = it
                        fieldError = null
                    },
                    onPhone = {
                        contactPhoneDraft = it
                        fieldError = null
                    },
                    onEmail = {
                        contactEmailDraft = it
                        fieldError = null
                    },
                    onWebsite = {
                        contactWebsiteDraft = it
                        fieldError = null
                    },
                    onSave = ::saveContact,
                    onCancelEdit = {
                        val stored = prefs.socialContactCard()
                        if (stored == null) {
                            dismissSheet()
                        } else {
                            savedContact = stored
                            loadContactDrafts(stored)
                            sheetEditing = false
                            fieldFocused = false
                            fieldError = null
                            focusManager.clearFocus(force = true)
                            onKeyboardChange(null)
                        }
                    },
                    onCopy = {
                        val card = displayContact ?: return@ContactNetworkSheet
                        if (context.copyPlainText("Contact card", card.qrPayload)) {
                            onNotice("Contact card copied")
                        } else {
                            onNotice("Couldn’t copy right now")
                        }
                    },
                    onShare = {
                        val card = displayContact ?: return@ContactNetworkSheet
                        if (!context.sharePlainText("Share contact", ContactCard.shareText(card))) {
                            onNotice("Couldn’t share right now")
                        }
                    },
                    onEdit = { openEditContact() },
                    onRemove = {
                        deleteContact()
                        dismissSheet()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
            SocialNetworkSheet(
                platform = platform,
                target = target,
                mark = mark,
                editing = sheetEditing,
                editingExisting = !prefs.socialHandle(platform.storageKey).isNullOrBlank(),
                editor = editor,
                fieldError = fieldError,
                dialCountry = dialCountry,
                onOpenDialPicker = { dialPickerOpen = true },
                focusRequester = fieldFocusRequester,
                onDraft = {
                    draft = it
                    fieldError = null
                },
                onFocused = { fieldFocused = it },
                onSave = ::saveHandle,
                onCancelEdit = {
                    val stored = prefs.socialHandle(platform.storageKey).orEmpty()
                    if (stored.isBlank()) {
                        dismissSheet()
                    } else {
                        savedHandle = stored
                        if (platform.usesPhone) {
                            loadPhoneDraftFromSaved(stored)
                        } else {
                            draft = stored
                            editor.overwrite(stored)
                        }
                        sheetEditing = false
                        fieldFocused = false
                        fieldError = null
                        focusManager.clearFocus(force = true)
                        onKeyboardChange(null)
                    }
                },
                onCopy = {
                    val t = target ?: return@SocialNetworkSheet
                    if (context.copyPlainText("${t.platform.label} profile", t.shareUrl)) {
                        onNotice("Link copied")
                    } else {
                        onNotice("Couldn’t copy right now")
                    }
                },
                onShare = {
                    val t = target ?: return@SocialNetworkSheet
                    if (!context.sharePlainText(
                            "Share ${t.platform.label}",
                            SocialLink.shareText(t)
                        )
                    ) {
                        onNotice("Couldn’t share right now")
                    }
                },
                onKeyboardDone = {
                    fieldFocused = false
                    focusManager.clearFocus(force = true)
                },
                onEdit = { openEditFor(platform) },
                onRemove = {
                    val gone = platform
                    deletePlatform(gone)
                    dismissSheet()
                },
                modifier = Modifier.fillMaxWidth()
            )
            }
        }
    }

    if (dialPickerOpen) {
        ModalBottomSheet(
            onDismissRequest = { dialPickerOpen = false },
            sheetState = dialPickerState,
            containerColor = Canvas,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            SocialDialCountryPicker(
                selected = dialCountry,
                onSelect = { country ->
                    dialCountry = country
                    dialPickerOpen = false
                    fieldError = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun SocialNetworkSheet(
    platform: SocialLink.Platform,
    target: SocialLink.Target?,
    mark: ImageBitmap?,
    editing: Boolean,
    editingExisting: Boolean,
    editor: SheetTextEditor,
    fieldError: String?,
    dialCountry: SocialDialCountry,
    onOpenDialPicker: () -> Unit,
    focusRequester: FocusRequester,
    onDraft: (String) -> Unit,
    onFocused: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onKeyboardDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The name only on the form; an open code doesn't repeat what was just tapped.
        if (editing) {
            SocialBrandMark(platform = platform, size = 40.dp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (editingExisting) "Edit ${platform.label}" else "Add ${platform.label}",
                style = HomeType.greeting,
                color = Ink,
                textAlign = TextAlign.Center
            )
        }
        if (editing) {
            Text(
                text = if (platform.usesPhone) {
                    "Pick a country code, then enter the number."
                } else {
                    "Enter your ${platform.placeholder}."
                },
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(Space.block))
            if (platform.usesPhone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DialCountryChip(dialCountry = dialCountry, onClick = onOpenDialPicker)
                    // The phone's own keyboard (My codes doesn't use the in-app one).
                    EditableSheetField(
                        editor = editor,
                        onText = onDraft,
                        placeholder = "7XX XXX XXX",
                        sanitize = { sanitizeSocialDraft(platform, it) },
                        onFocused = onFocused,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false
                        ),
                        keyboardActions = KeyboardActions(onDone = { onKeyboardDone() }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )
                }
            } else {
                EditableSheetField(
                    editor = editor,
                    onText = onDraft,
                    placeholder = if (platform.prefixHint.isNotEmpty()) {
                        "${platform.prefixHint}${platform.placeholder}"
                    } else {
                        platform.placeholder
                    },
                    sanitize = { sanitizeSocialDraft(platform, it) },
                    onFocused = onFocused,
                    // Usernames: no capitals or autocorrect from the phone's keyboard.
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        capitalization = KeyboardCapitalization.None,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false
                    ),
                    keyboardActions = KeyboardActions(onDone = { onKeyboardDone() }),
                    leadingIcon = {
                        SocialBrandMark(platform = platform, size = 22.dp)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            Text(
                text = fieldError ?: if (platform.usesPhone) {
                    "Saved as +${dialCountry.dial}… on this phone only."
                } else {
                    "Saved on this phone only."
                },
                style = HomeType.caption,
                color = if (fieldError != null) Debit else Mute,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, top = 8.dp)
            )
            Spacer(modifier = Modifier.height(Space.block))
            AccentWideButton(onClick = onSave) {
                Text(
                    text = if (editingExisting) "Save changes" else "Save profile",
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
        } else if (target != null) {
            Text(
                text = displayHandle(platform, target.handle),
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            RequestQrSlideCard(
                slide = RequestQrSlide.Social(target),
                mark = mark,
                onCopy = onCopy
            )
            Spacer(modifier = Modifier.height(Space.block))
            CodeActionRow(name = platform.label, onShare = onShare, onCopy = onCopy, onEdit = onEdit, onRemove = onRemove)
        }
    }
}

@Composable
private fun SocialProfileHeader(
    mark: ImageBitmap?,
    linkedCount: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(CardWhite)
                .border(1.dp, SoftBlue, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (mark != null) {
                Image(
                    bitmap = mark,
                    contentDescription = "LipaBill",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
            } else {
                Icon(
                    Icons.Outlined.PersonAdd,
                    contentDescription = null,
                    tint = AccentText,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Your socials",
            style = HomeType.greeting,
            color = Ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (linkedCount == 1) "1 linked" else "$linkedCount linked",
            style = HomeType.caption,
            color = Mute,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactSwipeActionRow(
    name: String,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Same swipe chrome as network rows — shared gesture, different mark.
    SocialSwipeActionRow(
        platform = SocialLink.Platform.WHATSAPP, // unused when customRow != null
        handle = summary.ifBlank { "Contact card" },
        selected = selected,
        onClick = onClick,
        onEdit = onEdit,
        onDelete = onDelete,
        modifier = modifier,
        customLabel = "Contact",
        customHandle = if (summary.isBlank()) name else "$name · $summary",
        customMark = { ContactBrandMark(size = 36.dp) },
        contentDescriptionLabel = "Contact"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SocialSwipeActionRow(
    platform: SocialLink.Platform,
    handle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    customLabel: String? = null,
    customHandle: String? = null,
    customMark: (@Composable () -> Unit)? = null,
    contentDescriptionLabel: String? = null
) {
    var removing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val dismissState = rememberSwipeToDismissBoxState(
        // Commit a bit earlier so the gesture feels decisive without a long drag.
        positionalThreshold = { distance -> distance * 0.28f }
    )
    val swipeScope = rememberCoroutineScope()
    LaunchedEffect(removing) {
        if (!removing) return@LaunchedEffect
        delay(220)
        onDelete()
    }

    AnimatedVisibility(
        visible = !removing,
        modifier = modifier.fillMaxWidth(),
        exit = fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
            shrinkVertically(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top
            )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val direction = dismissState.dismissDirection
            val offsetPx = runCatching { dismissState.requireOffset() }.getOrDefault(0f)
            val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val dragProgress = (offsetPx.absoluteValue / (widthPx * 0.42f)).coerceIn(0f, 1f)
            val reveal by animateFloatAsState(
                targetValue = if (direction == SwipeToDismissBoxValue.Settled) {
                    0f
                } else {
                    dragProgress
                },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "socialSwipeReveal"
            )
            val iconPulse by animateFloatAsState(
                targetValue = if (dragProgress >= 0.85f) 1.08f else 0.82f + 0.18f * reveal,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "socialSwipeIcon"
            )
            val rowDim by animateFloatAsState(
                targetValue = 1f - 0.06f * reveal,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "socialSwipeRow"
            )

            SwipeToDismissBox(
                state = dismissState,
                modifier = Modifier.fillMaxWidth(),
                enableDismissFromStartToEnd = true,
                enableDismissFromEndToStart = true,
                onDismiss = { value ->
                    when (value) {
                        SwipeToDismissBoxValue.EndToStart -> removing = true
                        SwipeToDismissBoxValue.StartToEnd -> {
                            onEdit()
                            // Slide back into place behind the edit sheet.
                            swipeScope.launch { dismissState.reset() }
                        }
                        SwipeToDismissBoxValue.Settled -> Unit
                    }
                },
                backgroundContent = {
                    val deleteSide = direction == SwipeToDismissBoxValue.EndToStart ||
                        (direction == SwipeToDismissBoxValue.Settled &&
                            dismissState.targetValue == SwipeToDismissBoxValue.EndToStart)
                    val editSide = direction == SwipeToDismissBoxValue.StartToEnd ||
                        (direction == SwipeToDismissBoxValue.Settled &&
                            dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                when {
                                    deleteSide -> Expense.copy(alpha = 0.18f + 0.82f * reveal)
                                    editSide -> Accent.copy(alpha = 0.18f + 0.82f * reveal)
                                    else -> Color.Transparent
                                }
                            )
                            .padding(horizontal = 22.dp),
                        contentAlignment = when {
                            deleteSide -> Alignment.CenterEnd
                            editSide -> Alignment.CenterStart
                            else -> Alignment.Center
                        }
                    ) {
                        if (deleteSide || editSide) {
                            Icon(
                                imageVector = if (deleteSide) {
                                    Icons.Outlined.Delete
                                } else {
                                    Icons.Outlined.Edit
                                },
                                contentDescription = if (deleteSide) {
                                    "Delete ${contentDescriptionLabel ?: platform.label}"
                                } else {
                                    "Edit ${contentDescriptionLabel ?: platform.label}"
                                },
                                tint = if (deleteSide) Color.White else OnAccent,
                                modifier = Modifier.graphicsLayer {
                                    alpha = reveal
                                    scaleX = iconPulse
                                    scaleY = iconPulse
                                    translationX = if (deleteSide) {
                                        (1f - reveal) * 18f
                                    } else {
                                        (reveal - 1f) * 18f
                                    }
                                }
                            )
                        }
                    }
                }
            ) {
                SocialLinkedRow(
                    platform = platform,
                    handle = customHandle ?: handle,
                    selected = selected,
                    onClick = onClick,
                    label = customLabel,
                    mark = customMark,
                    modifier = Modifier.graphicsLayer {
                        alpha = rowDim
                        scaleX = rowDim
                        scaleY = rowDim
                    }
                )
            }
        }
    }
}

@Composable
private fun SocialLinkedRow(
    platform: SocialLink.Platform,
    handle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    mark: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardWhite)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Accent else SoftBlue,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (mark != null) {
            mark()
        } else {
            SocialBrandMark(platform = platform, size = 36.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label ?: platform.label,
                style = HomeType.rowTitle,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = handle,
                style = HomeType.caption,
                color = Mute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Accent)
            )
        }
    }
}

@Composable
private fun SocialEmptyOrbit(
    modifier: Modifier = Modifier
) {
    val platforms = SocialLink.Platform.entries
    val density = LocalDensity.current
    val orbit = rememberInfiniteTransition(label = "socialEmptyOrbit")
    val angle by orbit.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    )
    val radiusPx = with(density) { 84.dp.toPx() }
    val markSize = 38.dp

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = "Share your socials",
                style = HomeType.greeting,
                color = Ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Tap + to add a Contact card or a network. Friends scan the code to save your contact or open your profile.",
                style = HomeType.body,
                color = Mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp)
            )
            Spacer(modifier = Modifier.height(28.dp))
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .border(1.dp, SoftBlue.copy(alpha = 0.85f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(SoftBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.PersonAdd,
                        contentDescription = null,
                        tint = AccentText,
                        modifier = Modifier.size(28.dp)
                    )
                }
                platforms.forEachIndexed { index, entry ->
                    val step = 360f / platforms.size
                    val deg = angle + index * step
                    val rad = Math.toRadians(deg.toDouble())
                    val x = (kotlin.math.cos(rad) * radiusPx).toFloat()
                    val y = (kotlin.math.sin(rad) * radiusPx).toFloat()
                    SocialBrandMark(
                        platform = entry,
                        size = markSize,
                        modifier = Modifier.graphicsLayer {
                            translationX = x
                            translationY = y
                            // Keep brand marks upright while the ring turns.
                            rotationZ = -deg
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun RequestEmptyState(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    cta: String,
    onCta: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SoftBlue),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = HomeType.greeting,
            color = Ink,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            style = HomeType.body,
            color = Mute,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp, start = 8.dp, end = 8.dp)
        )
        Spacer(modifier = Modifier.height(28.dp))
        AccentWideButton(onClick = onCta) {
            Text(cta, style = HomeType.rowTitle)
        }
    }
}

@Composable
internal fun RequestChip(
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
        unselectedContainer = CardWhite,
        unselectedBorder = SoftBlue
    )
}

@Composable
private fun SocialDialCountryPicker(
    selected: SocialDialCountry,
    onSelect: (SocialDialCountry) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = "Country code",
            style = HomeType.section,
            color = Ink
        )
        Text(
            text = "Used for Contact, WhatsApp, and other phone-based profiles.",
            style = HomeType.caption,
            color = Mute,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SocialDialCountries.all.forEach { country ->
                val on = country == selected ||
                    (country.dial == selected.dial && country.iso == selected.iso)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (on) Accent else CardWhite)
                        .border(
                            width = 1.dp,
                            color = if (on) Accent else SoftBlue,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelect(country) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = country.flagEmoji,
                        style = HomeType.greeting,
                        modifier = Modifier.width(36.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = country.label,
                            style = HomeType.rowTitle,
                            color = if (on) OnAccent else Ink
                        )
                        Text(
                            text = "+${country.dial}",
                            style = HomeType.caption,
                            color = if (on) OnAccent.copy(alpha = 0.85f) else Mute
                        )
                    }
                }
            }
        }
    }
}

private fun sanitizeSocialDraft(platform: SocialLink.Platform, raw: String): String =
    if (platform.usesPhone) {
        // National number only — country code is chosen separately.
        sanitizeDigits(raw, max = 12)
    } else {
        raw.filter {
            it.isLetterOrDigit() || it == '@' || it == '.' ||
                it == '_' || it == '-' || it == '/'
        }.take(64)
    }

private fun displayHandle(platform: SocialLink.Platform, handle: String): String =
    when (platform) {
        SocialLink.Platform.WHATSAPP -> "+$handle"
        SocialLink.Platform.LINKEDIN -> "/in/$handle"
        SocialLink.Platform.YOUTUBE,
        SocialLink.Platform.INSTAGRAM,
        SocialLink.Platform.X,
        SocialLink.Platform.TIKTOK,
        SocialLink.Platform.TELEGRAM,
        SocialLink.Platform.THREADS -> "@$handle"
        SocialLink.Platform.FACEBOOK -> handle
    }

/** Country-code chip that opens the dial picker; sits before a phone field. */
@Composable
internal fun DialCountryChip(dialCountry: SocialDialCountry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CardWhite)
            .border(1.dp, SoftBlue, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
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
}
