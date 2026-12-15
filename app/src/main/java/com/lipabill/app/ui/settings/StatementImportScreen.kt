package com.lipabill.app.ui.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.statement.MpesaStatementParser
import com.lipabill.app.data.statement.StatementImport
import com.lipabill.app.data.statement.StatementPdfRead
import com.lipabill.app.data.statement.StatementPdfReader
import com.lipabill.app.ui.locale.AppCopy
import com.lipabill.app.ui.locale.script
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.Canvas
import com.lipabill.app.ui.theme.CardWhite
import com.lipabill.app.ui.theme.Expense
import com.lipabill.app.ui.theme.Hairline
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Income
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.Space
import com.lipabill.app.ui.util.displayLabel
import com.lipabill.app.ui.util.formatWholeMoney
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val statementWhen = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.UK)
private val statementDay = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
private val nairobi = ZoneId.of("Africa/Nairobi")

/**
 * Settings → Import an M-PESA statement. Same steps as iOS: pick the PDF,
 * unlock, review the labeled totals and the latest rows, then import.
 * Read on this phone. Receipts already in the ledger are skipped.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as LipaBillApp
    val scope = rememberCoroutineScope()
    var pdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var password by remember { mutableStateOf("") }
    var wrongPassword by remember { mutableStateOf(false) }
    var needsPassword by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<StatementPreview?>(null) }
    var done by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { pdfBytes = null }
    }
    BackHandler(onBack = onBack)

    fun resetToStart() {
        pdfBytes = null
        password = ""
        wrongPassword = false
        needsPassword = false
        preview = null
        done = null
        error = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            working = true
            error = null
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            if (bytes == null || bytes.isEmpty()) {
                working = false
                error = "This statement couldn’t be opened. Save the PDF to Files and try again."
                return@launch
            }
            pdfBytes = bytes
            password = ""
            wrongPassword = false
            openStatement(context, app, bytes, null) { result ->
                working = false
                when (result) {
                    is Opened.NeedPassword -> {
                        needsPassword = true
                        wrongPassword = false
                    }
                    is Opened.Failed -> {
                        pdfBytes = null
                        needsPassword = false
                        error = result.message
                    }
                    is Opened.Ready -> {
                        needsPassword = false
                        preview = result.preview
                    }
                }
            }
        }
    }

    val title = AppCopy.phrase("Import M-PESA statement")
    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = { Text(title, style = HomeType.section.script(title), color = Ink) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = AppCopy.phrase("Back"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas)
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
            when {
                done != null -> DoneBlock(added = done!!.first, duplicates = done!!.second, onBack = onBack)
                preview != null -> PreviewBlock(
                    preview = preview!!,
                    working = working,
                    onImport = {
                        val rows = preview?.rows ?: return@PreviewBlock
                        scope.launch {
                            working = true
                            val result = app.repository.insertStatementRows(rows)
                            pdfBytes = null
                            preview = null
                            working = false
                            done = result.added to result.duplicates
                        }
                    },
                    onChooseAnother = { resetToStart() }
                )
                needsPassword -> PasswordBlock(
                    wrong = wrongPassword,
                    password = password,
                    working = working,
                    onPassword = {
                        password = it
                        wrongPassword = false
                    },
                    onUnlock = {
                        val bytes = pdfBytes ?: return@PasswordBlock
                        if (password.isBlank()) return@PasswordBlock
                        scope.launch {
                            working = true
                            error = null
                            openStatement(context, app, bytes, password) { result ->
                                working = false
                                when (result) {
                                    is Opened.NeedPassword -> wrongPassword = true
                                    is Opened.Failed -> {
                                        if (result.wrongPassword) {
                                            wrongPassword = true
                                        } else {
                                            resetToStart()
                                            error = result.message
                                        }
                                    }
                                    is Opened.Ready -> {
                                        password = ""
                                        needsPassword = false
                                        preview = result.preview
                                    }
                                }
                            }
                        }
                    }
                )
                else -> StartBlock(working = working) { picker.launch(arrayOf("application/pdf")) }
            }
            if (error != null && preview == null && done == null && !needsPassword) {
                ErrorNote(error!!)
            }
        }
    }
}

private sealed class Opened {
    data class Ready(val preview: StatementPreview) : Opened()
    data object NeedPassword : Opened()
    data class Failed(val message: String, val wrongPassword: Boolean = false) : Opened()
}

private data class StatementPreview(
    val rows: List<MpesaTransaction>,
    val alreadyIn: Int,
    val first: Long?,
    val last: Long?,
    val moneyIn: Double,
    val moneyOut: Double,
    val feesMerged: Int,
    val failedSkipped: Int
)

private suspend fun openStatement(
    context: Context,
    app: LipaBillApp,
    bytes: ByteArray,
    password: String?,
    onResult: (Opened) -> Unit
) {
    val opened = withContext(Dispatchers.IO) {
        when (val read = StatementPdfReader.read(context, bytes, password)) {
            StatementPdfRead.NeedsPassword -> Opened.NeedPassword
            StatementPdfRead.WrongPassword -> Opened.Failed("", wrongPassword = true)
            StatementPdfRead.Unreadable -> Opened.Failed(
                "This statement couldn’t be opened. Save the PDF to Files and try again."
            )
            is StatementPdfRead.Text -> {
                if (!MpesaStatementParser.looksLikeStatement(read.value)) {
                    Opened.Failed(
                        "This doesn’t look like an M-PESA statement. Request a full statement from the M-PESA app and try again."
                    )
                } else {
                    val parsed = MpesaStatementParser.parse(read.value)
                    if (parsed.transactions.isEmpty()) {
                        Opened.Failed("No completed transactions were found in this statement.")
                    } else {
                        val known = app.repository.mpesaReceipts()
                        Opened.Ready(previewOf(parsed, known))
                    }
                }
            }
        }
    }
    onResult(opened)
}

private fun previewOf(parsed: StatementImport, known: Set<String>): StatementPreview {
    val rows = parsed.transactions
    val moneyIn = rows.filter {
        it.type == TransactionType.RECEIVED || it.type == TransactionType.DEPOSIT || it.type == TransactionType.REVERSED
    }.sumOf { it.amount ?: 0.0 }
    val moneyOut = rows.filter { it.type.isOutgoing() }.sumOf { it.amount ?: 0.0 }
    val times = rows.map { it.timestampMillis }
    return StatementPreview(
        rows = rows,
        alreadyIn = rows.count { it.code in known },
        first = times.minOrNull(),
        last = times.maxOrNull(),
        moneyIn = moneyIn,
        moneyOut = moneyOut,
        feesMerged = parsed.feesMerged,
        failedSkipped = parsed.failedSkipped
    )
}

@Composable
private fun StartBlock(working: Boolean, onPick: () -> Unit) {
    FormCard {
        Icon(Icons.Outlined.FindInPage, contentDescription = null, tint = AccentText, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(Space.block))
        val headline = AppCopy.phrase("Bring in your M-Pesa history")
        Text(headline, style = HomeType.greeting.script(headline), color = Ink)
        Spacer(Modifier.height(Space.block))
        val intro = AppCopy.phrase("Texts only catch new messages. A Safaricom statement fills in everything before that — read on this phone, never uploaded.")
        Text(intro, style = HomeType.body.script(intro), color = Mute)
    }
    FormCard {
        val heading = AppCopy.phrase("Get your statement")
        Text(heading, style = HomeType.section.script(heading), color = Ink)
        Spacer(Modifier.height(Space.block))
        StepLine(1, "In the M-PESA app, open Statements and request a full statement for the dates you want.")
        StepLine(2, "Safaricom emails you a PDF. It’s locked with your ID number.")
        StepLine(3, "Save the PDF, then choose it below.")
    }
    AccentButton(
        label = if (working) AppCopy.phrase("Opening…") else AppCopy.phrase("Choose statement PDF"),
        icon = if (working) null else Icons.Outlined.Folder,
        enabled = !working,
        onClick = onPick
    )
    Footnote("Transactions already in LipaBill — from texts or an earlier statement — are skipped, so you can import overlapping statements safely.")
}

@Composable
private fun PasswordBlock(
    wrong: Boolean,
    password: String,
    working: Boolean,
    onPassword: (String) -> Unit,
    onUnlock: () -> Unit
) {
    FormCard {
        val title = AppCopy.phrase("Unlock statement")
        Text(title, style = HomeType.section.script(title), color = Ink)
        Spacer(Modifier.height(Space.block))
        OutlinedTextField(
            value = password,
            onValueChange = onPassword,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onUnlock() }),
            label = { Text(AppCopy.phrase("ID or passport number")) }
        )
        Spacer(Modifier.height(Space.card))
        AccentButton(
            label = if (working) AppCopy.phrase("Opening…") else AppCopy.phrase("Unlock"),
            enabled = !working && password.isNotBlank(),
            onClick = onUnlock
        )
    }
    Footnote(
        if (wrong) {
            "That didn’t work. Safaricom statements are usually locked with the ID number on your M-PESA account."
        } else {
            "Used once to open the file on this phone. LipaBill never saves it."
        },
        color = if (wrong) Expense else Mute
    )
}

@Composable
private fun PreviewBlock(
    preview: StatementPreview,
    working: Boolean,
    onImport: () -> Unit,
    onChooseAnother: () -> Unit
) {
    val fresh = (preview.rows.size - preview.alreadyIn).coerceAtLeast(0)
    FormCard {
        val heading = AppCopy.phrase("What’s in this statement")
        Text(heading, style = HomeType.section.script(heading), color = Ink)
        Spacer(Modifier.height(Space.block))
        val income = Income
        val expense = Expense
        val facts = buildList {
            val period = preview.first?.let { first ->
                preview.last?.let { last -> "${formatDay(first)} – ${formatDay(last)}" }
            }
            if (period != null) add(Fact("Period", period))
            add(Fact("Transactions", preview.rows.size.toString()))
            add(Fact("New to LipaBill", fresh.toString(), income, emphasize = true))
            if (preview.alreadyIn > 0) add(Fact("Already in LipaBill", preview.alreadyIn.toString()))
            add(Fact("Money in", formatWholeMoney(preview.moneyIn), income))
            add(Fact("Money out", formatWholeMoney(preview.moneyOut), expense))
            if (preview.feesMerged > 0) add(Fact("Fees matched to payments", preview.feesMerged.toString()))
            if (preview.failedSkipped > 0) add(Fact("Failed rows skipped", preview.failedSkipped.toString()))
        }
        facts.forEachIndexed { index, fact ->
            if (index > 0) HorizontalDivider(color = Hairline, thickness = 1.dp)
            FactRow(fact)
        }
    }
    FormCard {
        val heading = AppCopy.phrase("Most recent")
        Text(heading, style = HomeType.section.script(heading), color = Ink)
        Spacer(Modifier.height(Space.tight))
        preview.rows.take(6).forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = Hairline, thickness = 1.dp)
            RecentRow(row)
        }
    }
    val importLabel = when {
        working -> AppCopy.phrase("Importing…")
        fresh == 0 -> AppCopy.phrase("Nothing new to import")
        fresh == 1 -> "${AppCopy.phrase("Import")} 1 ${AppCopy.phrase("transaction")}"
        else -> "${AppCopy.phrase("Import")} $fresh ${AppCopy.phrase("transactions")}"
    }
    AccentButton(label = importLabel, enabled = !working && fresh > 0, onClick = onImport)
    TextButton(onClick = onChooseAnother, modifier = Modifier.fillMaxWidth()) {
        val another = AppCopy.phrase("Choose a different file")
        Text(another, style = HomeType.rowTitle.script(another), color = AccentText)
    }
    Footnote("Check the numbers look right before importing. Anything already in LipaBill is skipped.")
}

@Composable
private fun DoneBlock(added: Int, duplicates: Int, onBack: () -> Unit) {
    FormCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Income, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(Space.card))
            Column {
                val headline = AppCopy.phrase("Added to your ledger")
                Text(headline, style = HomeType.section.script(headline), color = Income)
                val count = if (added == 1) {
                    "1 ${AppCopy.phrase("transaction")}"
                } else {
                    "$added ${AppCopy.phrase("transactions")}"
                }
                Text(count, style = HomeType.body.script(count), color = Income)
            }
        }
        if (duplicates > 0) {
            Spacer(Modifier.height(Space.block))
            val skipped = "$duplicates ${AppCopy.phrase("were already in LipaBill and were skipped.")}"
            Text(skipped, style = HomeType.body.script(skipped), color = Mute)
        }
        Spacer(Modifier.height(Space.card))
        AccentButton(label = AppCopy.phrase("Done"), onClick = onBack)
    }
}

@Composable
private fun ErrorNote(message: String) {
    FormCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Expense, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(Space.card))
            val shown = AppCopy.phrase(message)
            Text(shown, style = HomeType.body.script(shown), color = Expense)
        }
    }
}

@Composable
private fun FormCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Space.section)
            .clip(RoundedCornerShape(16.dp))
            .background(CardWhite)
            .padding(Space.card),
        content = content
    )
}

@Composable
private fun StepLine(number: Int, english: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.tight),
        verticalAlignment = Alignment.Top
    ) {
        Text("$number", style = HomeType.rowTitle, color = AccentText, modifier = Modifier.width(22.dp))
        val shown = AppCopy.phrase(english)
        Text(shown, style = HomeType.body.script(shown), color = Ink, modifier = Modifier.weight(1f))
    }
}

private data class Fact(
    val label: String,
    val value: String,
    val valueColor: Color? = null,
    val emphasize: Boolean = false
)

@Composable
private fun FactRow(fact: Fact) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.block),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shown = AppCopy.phrase(fact.label)
        Text(shown, style = HomeType.body.script(shown), color = Mute, modifier = Modifier.weight(1f))
        val style = if (fact.emphasize) HomeType.rowTitle else HomeType.body
        Text(fact.value, style = style, color = fact.valueColor ?: Ink)
    }
}

@Composable
private fun RecentRow(row: MpesaTransaction) {
    val name = row.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
        ?: row.counterpartyPhone?.trim()?.takeIf { it.isNotEmpty() }
        ?: AppCopy.phrase(row.type.displayLabel())
    val kind = AppCopy.phrase(row.type.displayLabel())
    val whenLabel = "$kind · ${formatWhen(row.timestampMillis)}"
    val amount = formatWholeMoney(row.amount ?: 0.0)
    val amountColor = if (row.type.isOutgoing()) Expense else Income
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Space.block),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = HomeType.rowTitle.script(name), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whenLabel, style = HomeType.caption.script(whenLabel), color = Mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(Space.card))
        Text(amount, style = HomeType.amount, color = amountColor)
    }
}

@Composable
private fun Footnote(english: String, color: Color = Mute) {
    val shown = AppCopy.phrase(english)
    Text(
        shown,
        style = HomeType.caption.script(shown),
        color = color,
        modifier = Modifier.padding(start = Space.gap, end = Space.gap, bottom = Space.section)
    )
}

@Composable
private fun AccentButton(
    label: String,
    enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = Space.block),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.block))
        }
        Text(label, style = HomeType.rowTitle.script(label))
    }
}

private fun formatDay(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(nairobi).format(statementDay)

private fun formatWhen(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(nairobi).format(statementWhen)
