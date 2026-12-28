package com.lipabill.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.sheet.BottomUpSheet
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lipabill.app.BuildConfig
import com.lipabill.app.MarketingLinks
import com.lipabill.app.ui.components.AccentGlyphBadge
import com.lipabill.app.ui.util.openHttpsUrl
import com.lipabill.app.ui.util.openMailto
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.groupedProviderCatalog
import com.lipabill.app.R
import com.lipabill.app.data.local.entity.RepeatAttemptEntity
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.AppLanguage
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.permissions.rememberAccessibilityToggleCoach
import com.lipabill.app.ui.privacy.RecordingCapture
import com.lipabill.app.ui.privacy.recordingPrivacyCover
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.formatActivityTime
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ussd.PaymentDialResolver
import com.lipabill.app.ussd.RepeatOutcome
import com.lipabill.app.ussd.SimLine
import com.lipabill.app.viewmodel.SettingsViewModel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: (() -> Unit)? = null,
    onRequestPhoneStatePermission: () -> Unit = {},
    onRequestAccessibilityConsent: () -> Unit = {},
    onRequestOemSurvival: () -> Unit = {},
    onOptInFuliza: () -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    onRequestSms: () -> Unit = {},
    onImportStatement: () -> Unit = {},
    onReplayFirstRun: () -> Unit = {},
    onSkipSetupWizard: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val attempts by viewModel.recentAttempts.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var prevA11yEnabled by remember { mutableStateOf<Boolean?>(null) }
    val a11yCoach = rememberAccessibilityToggleCoach(
        currentlyEnabled = state.lipaBillA11yEnabled,
        onOpenSettings = { viewModel.onAccessibilityToggleConfirmed(state.lipaBillA11yEnabled) }
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.lipaBillA11yEnabled) {
        val prev = prevA11yEnabled
        if (prev != null && prev != state.lipaBillA11yEnabled) {
            snackbar.showSnackbar(
                if (state.lipaBillA11yEnabled) {
                    "Send, Pay, and Repeat are on"
                } else {
                    "Send, Pay, and Repeat stay off until you turn this back on"
                }
            )
        }
        prevA11yEnabled = state.lipaBillA11yEnabled
    }

    a11yCoach.Dialog()

    Scaffold(
        modifier = modifier,
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    val shown = AppCopy.phrase("Settings")
                    Text(shown, style = HomeType.greeting.script(shown), color = Ink)
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Ink
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Canvas,
                    titleContentColor = Ink,
                    navigationIconContentColor = Ink
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.page, vertical = Space.pageV)
        ) {
            SettingsSection("Wallets & banks", Icons.Outlined.AccountBalanceWallet) {
                SettingsChoiceBlock(
                    title = "Country",
                    hint = when {
                        BuildConfig.DEBUG ->
                            "Test app: any country can be picked. Tracking money in ${state.region.label}."
                        state.simRegions.isNotEmpty() ->
                            "Only countries of the SIMs in this phone. Tracking money in ${state.region.label}."
                        state.region.canSendPay ->
                            "Tracking money in ${state.region.label}. Send and Pay use M-PESA."
                        else ->
                            "Tracking money in ${state.region.label}. Send and Pay work with M-PESA in Kenya for now."
                    },
                    options = AppRegion.entries.map { it to "${it.flagEmoji}  ${it.label}" },
                    selected = state.region,
                    onSelect = viewModel::setRegion,
                    isEnabled = { it in state.selectableRegions }
                )
                SettingsDivider()
                var walletsOpen by rememberSaveable { mutableStateOf(false) }
                SettingsNavRow(
                    title = "Wallets and banks",
                    subtitle = walletSummary(state.providerChoices, state.enabledSources),
                    showChevron = true,
                    onClick = { walletsOpen = true }
                )
                if (walletsOpen) {
                    WalletsSheet(
                        groups = groupedProviderCatalog(state.region),
                        selected = state.enabledSources,
                        locked = state.lockedSources,
                        numberHints = state.walletNumberHints,
                        hint = if (state.needsPhoneStatePermission) {
                            "Allow phone access so LipaBill can match wallets to your SIMs. Pick up to 5."
                        } else {
                            "Wallets are matched to the SIMs in this phone. Pick up to 5."
                        },
                        onToggle = viewModel::toggleProvider,
                        onDismiss = { walletsOpen = false }
                    )
                }
            }
            if (state.region == AppRegion.ETHIOPIA) {
                SettingsSection(AppCopy.phrase("Language"), Icons.Outlined.Language) {
                    SettingsChoiceBlock(
                        title = AppCopy.phrase("Language"),
                        hint = "Home, Insights, Habits, Request, and Settings follow this choice.",
                        options = listOf(
                            AppLanguage.SYSTEM to AppCopy.phrase("Phone"),
                            AppLanguage.ENGLISH to "English",
                            AppLanguage.AMHARIC to "አማርኛ"
                        ),
                        selected = state.appLanguage,
                        onSelect = viewModel::setAppLanguage
                    )
                }
            }

            SettingsSection("Bring in transactions", Icons.Outlined.Sms) {
                SettingsNavRow(
                    title = "Payment texts",
                    subtitle = if (state.smsGranted) {
                        "On. Confirmations from the wallets and banks you picked come in on their own."
                    } else {
                        "Off. Turn on so payments come in on their own. Only money texts are read."
                    },
                    action = if (state.smsGranted) "Manage" else "Turn on",
                    actionEmphasis = !state.smsGranted,
                    onClick = {
                        if (state.smsGranted) openAppDetails(context) else onRequestSms()
                    }
                )
                if (state.region == AppRegion.KENYA) {
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Import an M-PESA statement",
                        subtitle = "Bring in older M-PESA payments from a Safaricom statement. Payments already read from texts are skipped.",
                        action = "Choose",
                        onClick = onImportStatement
                    )
                }
            }

            if (state.region.canSendPay) {
                SettingsSection("Payments", Icons.Outlined.Payments) {
                    SimChoices(
                        region = state.region,
                        needsPermission = state.needsPhoneStatePermission,
                        lines = state.simLines,
                        selectedId = state.preferredSimSubscriptionId,
                        enabledSources = state.enabledSources,
                        onAllow = onRequestPhoneStatePermission,
                        onSelect = viewModel::setPreferredSim
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Fill payment screens",
                        subtitle = if (state.lipaBillA11yEnabled) {
                            "On. Send, Pay, and Repeat are available."
                        } else {
                            "Off. Send, Pay, and Repeat stay off until this is on."
                        },
                        action = if (state.lipaBillA11yEnabled) "Turn off" else "Turn on",
                        actionEmphasis = !state.lipaBillA11yEnabled,
                        onClick = {
                            if (state.lipaBillA11yEnabled) {
                                a11yCoach.requestToggle()
                            } else {
                                onRequestAccessibilityConsent()
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Keep payments ready",
                        subtitle = "Allow unrestricted battery use and add LipaBill to Never sleeping apps, so payments don't stop halfway.",
                        action = "Open",
                        onClick = onRequestOemSurvival
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Automatic repeat",
                        subtitle = "Repeats a past payment for you. When off, LipaBill copies the details so you can pay yourself.",
                        checked = state.repeatEnabled,
                        onCheckedChange = viewModel::setRepeatEnabled
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Opt in to Fuliza",
                        subtitle = "Opens Safaricom’s Fuliza screens on *334#.",
                        action = "Start",
                        onClick = onOptInFuliza
                    )
                    if (attempts.isNotEmpty()) {
                        SettingsDivider()
                        var showAttempts by rememberSaveable { mutableStateOf(false) }
                        SettingsNavRow(
                            title = "Last payments",
                            subtitle = "How your recent Send, Pay and Repeat went.",
                            action = if (showAttempts) "Hide" else "Show",
                            onClick = { showAttempts = !showAttempts }
                        )
                        if (showAttempts) {
                            attempts.take(3).forEach { attempt ->
                                RecentAttemptRow(attempt)
                            }
                            Spacer(modifier = Modifier.height(Space.card))
                        }
                    }
                }
            }

            SettingsSection("Appearance", Icons.Outlined.Palette) {
                SettingsChoiceBlock(
                    title = "Theme",
                    hint = "System follows your phone. Passes stay white so they scan.",
                    options = listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    selected = state.themeMode,
                    onSelect = viewModel::setThemeMode
                )
                SettingsDivider()
                SettingsChoiceBlock(
                    title = "Text size",
                    options = TEXT_SIZE_CHOICES.map { it.sp to it.label },
                    selected = nearestTextSizeChoice(state.fontSizeSp).sp,
                    onSelect = viewModel::setFontSizeSp
                )
            }

            SettingsSection("Pass reminders", Icons.Outlined.ConfirmationNumber) {
                val leads = state.passReminderLeadTimes
                SettingsChoiceBlock(
                    title = "Evening before",
                    hint = "A reminder the day before.",
                    options = listOf(-1 to "Off", 18 to "6 PM", 20 to "8 PM"),
                    selected = leads.dayBeforeHour,
                    onSelect = { viewModel.setPassReminderLeadTimes(leads.copy(dayBeforeHour = it)) }
                )
                SettingsDivider()
                SettingsChoiceBlock(
                    title = "Ahead of time",
                    hint = "A reminder a few hours before it starts.",
                    options = listOf(-1 to "Off", 2 to "2 h", 12 to "12 h", 24 to "24 h", 48 to "48 h"),
                    selected = leads.hoursBefore,
                    onSelect = { viewModel.setPassReminderLeadTimes(leads.copy(hoursBefore = it)) }
                )
                SettingsDivider()
                SettingsChoiceBlock(
                    title = "Morning of",
                    hint = "For events starting by 9 am, this comes two hours earlier.",
                    options = listOf(-1 to "Off", 6 to "6 AM", 8 to "8 AM"),
                    selected = leads.morningHour,
                    onSelect = { viewModel.setPassReminderLeadTimes(leads.copy(morningHour = it)) }
                )
            }

            SettingsSection("Security", Icons.Outlined.Shield) {
                SettingsSwitchRow(
                    title = "App lock",
                    subtitle = "Ask for your fingerprint, face or screen lock to open LipaBill.",
                    checked = state.lockOn,
                    onCheckedChange = viewModel::setLockOn
                )
                if (state.lockOn) {
                    SettingsDivider()
                    SettingsChoiceBlock(
                        title = "Lock after",
                        hint = "Ask to unlock again after you've been away this long.",
                        options = lockMinuteChoices(state.timeoutMinutes).map { it to minutesLabel(it) },
                        selected = state.timeoutMinutes,
                        onSelect = { viewModel.setTimeoutMinutes(it) }
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Lock now",
                        onClick = { viewModel.lockNow() }
                    )
                }
            }

            SettingsSection("Privacy & help", Icons.Outlined.Lock) {
                PrivacyPromise("Encrypted on this phone")
                PrivacyPromise("No account or PIN needed")
                PrivacyPromise("Only money texts are read, and nothing is uploaded")
                SettingsDivider()
                SettingsNavRow(
                    title = "Privacy policy",
                    subtitle = "SMS, Accessibility, and what’s on this phone.",
                    showChevron = true,
                    onClick = { openHttps(context, MarketingLinks.PRIVACY) }
                )
                SettingsDivider()
                SettingsNavRow(
                    title = "Support",
                    subtitle = "Guides on lipabill.app",
                    showChevron = true,
                    onClick = { openHttps(context, MarketingLinks.SUPPORT) }
                )
                SettingsDivider()
                SettingsNavRow(
                    title = "Email",
                    subtitle = MarketingLinks.SUPPORT_EMAIL,
                    showChevron = true,
                    onClick = { openSupportEmail(context, MarketingLinks.SUPPORT_EMAIL) }
                )
            }
            SettingsSection("About", Icons.Outlined.Info) {
                SettingsNavRow(
                    title = stringResource(R.string.settings_check_update),
                    subtitle = "LipaBill ${BuildConfig.VERSION_NAME}",
                    showChevron = true,
                    onClick = onCheckForUpdate
                )
            }

            if (RecordingCapture.available) {
                SettingsSection("Developer", Icons.Outlined.Code) {
                    SettingsSwitchRow(
                        title = "Screen recording",
                        subtitle = "On by default for debug. Clears capture protection, blurs ledger PII, and shows dummy Request codes.",
                        checked = state.recordingPrivacy,
                        onCheckedChange = viewModel::setRecordingPrivacy
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Show mock details unblurred",
                        subtitle = "For screenshots of the sample transactions. Only works while SMS access is off, so real transactions stay blurred.",
                        checked = state.sharpDemoDetails,
                        onCheckedChange = viewModel::setSharpDemoDetails
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Till code any app can scan",
                        subtitle = "Testing only. Request shows your Till as a standard QR the M-Pesa app and banks can read, instead of a LipaBill link. Kenya only.",
                        checked = state.interopTillQr,
                        onCheckedChange = viewModel::setInteropTillQr
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Open Send and Pay gates",
                        subtitle = "On by default in debug. Send, Pay, Repeat, and Scan work without a matching SIM, phone access, or Fill payment screens. Turn off to use the real gates. Debug still never dials.",
                        checked = state.openPaymentGates,
                        onCheckedChange = viewModel::setOpenPaymentGates
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = "Skip setup wizard",
                        subtitle = "Open Home without first-run. Permissions stay as they are. Turn off and use Replay to walk through setup again.",
                        checked = state.skipSetupWizard,
                        onCheckedChange = { enabled ->
                            viewModel.setSkipSetupWizard(enabled)
                            if (enabled) onSkipSetupWizard()
                        }
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Replay setup wizard",
                        subtitle = "Opens the first-run flow again. Your history and settings stay as they are.",
                        showChevron = true,
                        onClick = onReplayFirstRun
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Load sample data",
                        subtitle = "Fills Home, Insights, Habits, and Request with sample transactions, codes, and socials. Turns screen recording off. Your real transactions stay.",
                        showChevron = true,
                        onClick = {
                            viewModel.loadSamplePack { message ->
                                scope.launch { snackbar.showSnackbar(message) }
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsNavRow(
                        title = "Remove sample data",
                        subtitle = "Deletes sample transactions and the sample pass. Request codes stay until you edit them.",
                        showChevron = true,
                        onClick = {
                            viewModel.removeSamplePack { message ->
                                scope.launch { snackbar.showSnackbar(message) }
                            }
                        }
                    )
                }
            }

            if (state.region.canSendPay) {
                Text(
                    text = "Your PIN is typed on LipaBill’s keypad and never stored.",
                    style = HomeType.caption,
                    color = Mute,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(Space.section))
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Space.section)
            .clip(RoundedCornerShape(16.dp))
            .background(CardWhite)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = Space.card,
                end = Space.card,
                top = Space.card,
                bottom = Space.block
            )
        ) {
            AccentGlyphBadge(icon, size = 36.dp)
            Spacer(modifier = Modifier.width(12.dp))
            val shown = AppCopy.phrase(title)
            Text(shown, style = HomeType.section.script(shown), color = Ink)
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Column(
            modifier = Modifier.padding(horizontal = Space.card),
            content = content
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = Hairline, thickness = 1.dp)
}

@Composable
private fun SettingsChoiceBlock(
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Space.card)
    ) {
        val shownTitle = AppCopy.phrase(title)
        Text(shownTitle, style = HomeType.rowTitle.script(shownTitle), color = Ink)
        if (hint != null) {
            val shownHint = AppCopy.phrase(hint)
            Spacer(modifier = Modifier.height(Space.tight))
            Text(shownHint, style = HomeType.caption.script(shownHint), color = Mute)
        }
        Spacer(modifier = Modifier.height(Space.gap))
        content()
    }
}

/** A [SettingsChoiceBlock] whose answer is one chip out of [options] (value to label). */
@Composable
private fun <T> SettingsChoiceBlock(
    title: String,
    hint: String? = null,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    isEnabled: (T) -> Boolean = { true }
) {
    // One row with the current value; the choices open in a small menu instead of a row of pills.
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second.orEmpty()
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.DropdownList) { expanded = true }
                .padding(vertical = Space.card)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val shownTitle = AppCopy.phrase(title)
                Text(shownTitle, style = HomeType.rowTitle.script(shownTitle), color = Ink)
                if (hint != null) {
                    val shownHint = AppCopy.phrase(hint)
                    Spacer(modifier = Modifier.height(Space.tight))
                    Text(shownHint, style = HomeType.caption.script(shownHint), color = Mute)
                }
            }
            Spacer(modifier = Modifier.width(Space.gap))
            val shownValue = AppCopy.phrase(current)
            Text(shownValue, style = HomeType.label.script(shownValue), color = AccentText, maxLines = 1)
            Icon(Icons.Outlined.UnfoldMore, contentDescription = null, tint = AccentText, modifier = Modifier.size(18.dp))
        }
        Box(modifier = Modifier.align(Alignment.TopEnd)) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = CardWhite,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.widthIn(min = 180.dp)
            ) {
                options.forEach { (value, label) ->
                    val shown = AppCopy.phrase(label)
                    DropdownMenuItem(
                        text = { Text(shown, style = HomeType.body.script(shown), color = if (isEnabled(value)) Ink else Mute) },
                        trailingIcon = if (value == selected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, tint = AccentText, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                        enabled = isEnabled(value),
                        onClick = {
                            expanded = false
                            onSelect(value)
                        }
                    )
                }
            }
        }
    }
}

/** "M-PESA, KCB +2" for the Wallets and banks row. */
private fun walletSummary(catalog: List<MoneySource>, picked: Set<MoneySource>): String {
    val names = catalog.filter { it in picked }.map { it.label }
    if (names.isEmpty()) return "None picked"
    return if (names.size <= 2) names.joinToString(", ") else "${names.take(2).joinToString(", ")} +${names.size - 2}"
}

/** Wallets and banks as a checklist in a sheet, grouped like setup. */
@Composable
private fun WalletsSheet(
    groups: List<Pair<String, List<MoneySource>>>,
    selected: Set<MoneySource>,
    locked: Map<MoneySource, String>,
    numberHints: Map<MoneySource, String>,
    hint: String,
    onToggle: (MoneySource) -> Unit,
    onDismiss: () -> Unit
) {
    BottomUpSheet(onDismiss = onDismiss) { close ->
        val title = AppCopy.phrase("Wallets and banks")
        Text(title, style = HomeType.section.script(title), color = Ink, modifier = Modifier.padding(horizontal = Space.card))
        val shownHint = AppCopy.phrase(hint)
        Text(
            shownHint,
            style = HomeType.caption.script(shownHint),
            color = Mute,
            modifier = Modifier.padding(start = Space.card, end = Space.card, top = Space.tight, bottom = Space.gap)
        )
        groups.forEach { (group, sources) ->
            val shownGroup = AppCopy.phrase(group).uppercase()
            Text(
                shownGroup,
                style = HomeType.label,
                color = Mute,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Space.card, top = Space.card, bottom = Space.tight)
            )
            sources.forEach { source ->
                val reason = locked[source]
                val on = source in selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = reason == null, role = Role.Checkbox) { onToggle(source) }
                        .padding(horizontal = Space.card, vertical = Space.gap + 2.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val name = numberHints[source]?.let { "${source.label} · $it" } ?: source.label
                        Text(
                            name,
                            style = HomeType.rowTitle,
                            color = if (reason == null) Ink else Mute,
                            modifier = Modifier.recordingPrivacyCover()
                        )
                        if (reason != null) {
                            Text(AppCopy.phrase(reason), style = HomeType.caption, color = Mute)
                        }
                    }
                    if (on) {
                        Icon(Icons.Outlined.Check, contentDescription = AppCopy.phrase("Picked"), tint = AccentText, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(Space.card))
        Button(
            onClick = { close {} },
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.card)
        ) {
            Text(AppCopy.phrase("Done"))
        }
        Spacer(modifier = Modifier.height(Space.card))
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = Space.card)
    ) {
        val shownTitle = AppCopy.phrase(title)
        val shownSubtitle = AppCopy.phrase(subtitle)
        Column(modifier = Modifier.weight(1f)) {
            Text(shownTitle, style = HomeType.rowTitle.script(shownTitle), color = Ink)
            Spacer(modifier = Modifier.height(Space.tight))
            Text(shownSubtitle, style = HomeType.caption.script(shownSubtitle), color = Mute)
        }
        Spacer(modifier = Modifier.width(Space.card))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAccent,
                checkedTrackColor = Accent,
                uncheckedThumbColor = OnAccent,
                uncheckedTrackColor = Mute.copy(alpha = 0.35f)
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    action: String = "",
    actionEmphasis: Boolean = false,
    showChevron: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = Space.card)
    ) {
        val shownTitle = AppCopy.phrase(title)
        val shownSubtitle = subtitle?.let { AppCopy.phrase(it) }
        val shownAction = AppCopy.phrase(action)
        Column(modifier = Modifier.weight(1f)) {
            Text(shownTitle, style = HomeType.rowTitle.script(shownTitle), color = Ink)
            if (shownSubtitle != null) {
                Spacer(modifier = Modifier.height(Space.tight))
                Text(shownSubtitle, style = HomeType.caption.script(shownSubtitle), color = Mute)
            }
        }
        if (shownAction.isNotEmpty()) {
            Spacer(modifier = Modifier.width(Space.card))
            Text(
                text = shownAction,
                style = HomeType.body.script(shownAction),
                color = if (actionEmphasis) AccentText else Mute
            )
        }
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Mute
            )
        }
    }
}

@Composable
private fun SimChoices(
    region: AppRegion,
    needsPermission: Boolean,
    lines: List<SimLine>,
    selectedId: Int?,
    enabledSources: Set<MoneySource>,
    onAllow: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val eligible = remember(region, lines, enabledSources) {
        PaymentDialResolver.eligibleLines(region, lines, enabledSources)
    }
    val others = remember(eligible, lines) {
        lines.filterNot { line -> eligible.any { it.subscriptionId == line.subscriptionId } }
    }
    when {
        needsPermission -> {
            SettingsNavRow(
                title = "Payment SIM",
                subtitle = "Allow SIM access to choose the line.",
                action = "Allow",
                actionEmphasis = true,
                onClick = onAllow
            )
        }
        lines.isEmpty() -> {
            Column(modifier = Modifier.padding(vertical = Space.card)) {
                Text(AppCopy.phrase("Payment SIM"), style = HomeType.rowTitle.script(AppCopy.phrase("Payment SIM")), color = Ink)
                Spacer(modifier = Modifier.height(Space.tight))
                Text(AppCopy.phrase("No SIM in this phone."), style = HomeType.caption.script(AppCopy.phrase("No SIM in this phone.")), color = Mute)
            }
        }
        eligible.isEmpty() -> {
            Column(modifier = Modifier.padding(vertical = Space.card)) {
                Text(AppCopy.phrase("Payment SIM"), style = HomeType.rowTitle.script(AppCopy.phrase("Payment SIM")), color = Ink)
                Spacer(modifier = Modifier.height(Space.tight))
                Text(
                    PaymentDialResolver.payUnavailableMessage(region, enabledSources),
                    style = HomeType.caption,
                    color = Expense
                )
                lines.forEach { line ->
                    Text(
                        text = line.label,
                        style = HomeType.caption,
                        color = Mute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = Space.tight)
                            .recordingPrivacyCover()
                    )
                }
            }
        }
        else -> {
            if (eligible.size == 1) {
                val line = eligible.first()
                Column(modifier = Modifier.padding(vertical = Space.card)) {
                    Text(AppCopy.phrase("Payment SIM"), style = HomeType.rowTitle.script(AppCopy.phrase("Payment SIM")), color = Ink)
                    Spacer(modifier = Modifier.height(Space.tight))
                    Text(
                        text = line.label,
                        style = HomeType.caption,
                        color = Mute,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.recordingPrivacyCover()
                    )
                    if (others.isNotEmpty()) {
                        Text(
                            text = others.joinToString { it.label },
                            style = HomeType.caption,
                            color = Mute,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(top = Space.tight)
                                .recordingPrivacyCover()
                        )
                    }
                }
            } else {
                Text(
                    text = "Payment SIM",
                    style = HomeType.rowTitle,
                    color = Ink,
                    modifier = Modifier.padding(top = Space.card)
                )
                Text(
                    text = "Used for Send, Pay, and Repeat in ${region.label}.",
                    style = HomeType.caption,
                    color = Mute,
                    modifier = Modifier.padding(top = Space.tight, bottom = Space.gap)
                )
                eligible.forEach { line ->
                    val selected = selectedId == line.subscriptionId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                onClick = { onSelect(line.subscriptionId) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = Space.gap)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = Accent,
                                unselectedColor = Hairline
                            )
                        )
                        Spacer(modifier = Modifier.width(Space.gap))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = line.label,
                                style = HomeType.body,
                                color = Ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.recordingPrivacyCover()
                            )
                            if (selected) {
                                Text(
                                    text = "Used for Send and Pay",
                                    style = HomeType.caption,
                                    color = AccentText
                                )
                            }
                        }
                    }
                }
                if (others.isNotEmpty()) {
                    Text(
                        text = others.joinToString { it.label },
                        style = HomeType.caption,
                        color = Mute,
                        modifier = Modifier
                            .padding(bottom = Space.card)
                            .recordingPrivacyCover()
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentAttemptRow(attempt: RepeatAttemptEntity) {
    val who = attempt.counterpartyName ?: attempt.counterpartyPhone ?: "Unknown"
    val amount = attempt.amount?.let { formatKes(it) }
    val detail = listOfNotNull(amount, who, formatActivityTime(attempt.createdAtMillis))
        .joinToString(" · ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.gap)
    ) {
        Text(outcomeLabel(attempt.outcome), style = HomeType.body, color = Ink)
        Text(
            text = detail,
            style = HomeType.caption,
            color = Mute,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.recordingPrivacyCover()
        )
    }
}

internal data class TextSizeChoice(val sp: Int, val label: String)

internal val TEXT_SIZE_CHOICES = listOf(
    TextSizeChoice(10, "Small"),
    TextSizeChoice(12, "Medium"),
    TextSizeChoice(14, "Large"),
    TextSizeChoice(18, "Extra large")
)

internal fun lockMinuteChoices(current: Int): List<Int> {
    val preset = listOf(0, 1, 2, 5, 10, 15, 30)
    return if (current in preset) preset else (preset + current).sorted().distinct()
}

internal fun nearestTextSizeChoice(sp: Int): TextSizeChoice =
    TEXT_SIZE_CHOICES.minBy { abs(it.sp - sp) }

internal fun minutesLabel(minutes: Int): String =
    when (minutes) {
        0 -> "Immediately"
        1 -> "1 min"
        else -> "$minutes min"
    }

private fun outcomeLabel(outcome: RepeatOutcome): String = when (outcome) {
    RepeatOutcome.COMPLETED_TO_PIN -> "Reached the PIN screen"
    RepeatOutcome.USER_CANCELLED -> "Cancelled"
    RepeatOutcome.AUTH_FAILED -> "Unlock failed"
    RepeatOutcome.ABORTED_MISMATCH -> "Payment screen didn’t match"
    RepeatOutcome.ABORTED_ERROR -> "Couldn’t finish"
    RepeatOutcome.MANUAL_COPY -> "Details copied"
}

private fun openHttps(context: android.content.Context, url: String) {
    context.openHttpsUrl(url)
}

private fun openSupportEmail(context: android.content.Context, email: String) {
    context.openMailto(email, subject = "LipaBill support")
}

/** One plain line of what LipaBill promises about your data. */
@Composable
private fun PrivacyPromise(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = Space.tight + 4.dp)
    ) {
        Icon(Icons.Outlined.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        val shown = AppCopy.phrase(text)
        Text(shown, style = HomeType.body.script(shown), color = Ink)
    }
}

private fun openAppDetails(context: android.content.Context) {
    val intent = android.content.Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.fromParts("package", context.packageName, null)
    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}
