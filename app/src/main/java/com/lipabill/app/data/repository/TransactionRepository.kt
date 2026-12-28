package com.lipabill.app.data.repository

import com.lipabill.app.data.distinctPaybillAccounts
import com.lipabill.app.data.parser.digitsOnly
import com.lipabill.app.data.local.dao.PaidHistoryRow
import com.lipabill.app.data.local.entity.PendingOrigin
import com.lipabill.app.data.local.dao.ClassificationRepairRow
import com.lipabill.app.BuildConfig
import com.lipabill.app.data.DemoLedger
import com.lipabill.app.data.local.dao.TransactionDao
import com.lipabill.app.data.local.entity.TransactionEntity
import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.PaidVia
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.prefs.SecurePreferences
import com.lipabill.app.data.parser.KenyanConfirmationParser
import com.lipabill.app.data.parser.MpesaSmsParser
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.sms.ConfirmationIngestion
import com.lipabill.app.data.sms.FailureLedgerMatch
import com.lipabill.app.data.sms.FailureSms
import com.lipabill.app.data.sms.InboxScan
import com.lipabill.app.data.sms.LedgerNotifier
import com.lipabill.app.data.sms.KenyanConfirmationFilter
import com.lipabill.app.data.sms.MpesaSmsFilter
import com.lipabill.app.data.sms.SmsInboxReader
import com.lipabill.app.ui.util.formatKes
import com.lipabill.app.ussd.PendingPaymentReceipt
import com.lipabill.app.ussd.UssdMenuBuilder
import com.lipabill.app.viewmodel.idsMatchingPayeeKey
import com.lipabill.app.viewmodel.payeeKey
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.lipabill.app.viewmodel.reversedOriginalCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How many statement rows were new, and how many receipts were already in the ledger. */
data class StatementInsertResult(val added: Int, val duplicates: Int)

data class SendContact(
    val transactionId: Long,
    val name: String?,
    val phone: String,
    val normalizedPhone: String,
    val fromPhoneBook: Boolean = false,
    /** How many past Send Money SMS matched this phone (consolidated). */
    val sendCount: Int = 1,
    val lastSentMillis: Long = 0L
)

/** Result of renaming every row that shares a payee key. */
data class LinkedPayeeRenameResult(
    val linkedCount: Int,
    val renamedCount: Int,
    val previousPayeeKey: String?,
    val payeeKey: String?
)

class TransactionRepository(
    private val dao: TransactionDao,
    private val inboxReader: SmsInboxReader,
    private val securePreferences: SecurePreferences,
    private val merchantDirectory: MerchantDirectory,
    private val onNewTransaction: (MpesaTransaction) -> Unit = {},
    private val onPaymentFailure: (title: String, body: String, notifyId: Int) -> Unit = { _, _, _ -> },
    var afterInsert: (suspend () -> Unit)? = null,
    /** Narrows the user's picks to what may be imported now (region ∩ enabled; SIM is dial-only). */
    private val usableSources: (AppRegion, Set<MoneySource>) -> Set<MoneySource> = { _, chosen -> chosen },
    /** Runs [block] in one database transaction, so its writes notify observers once. */
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit = { block -> block() }
) {

    private val rescanLock = Mutex()

    /**
     * Bumped when country or enabled rails change so an in-flight scan cannot
     * mark the inbox "caught up" and skip the full re-read that must follow.
     */
    private val inboxScanEpoch = AtomicInteger(0)

    /**
     * Drop high-water marks so the next import re-reads the whole inbox for
     * newly enabled wallets and banks.
     */
    fun invalidateInboxScanProgress() {
        inboxScanEpoch.incrementAndGet()
        securePreferences.resetInboxScanForRegionChange()
    }

    fun observeTransactions(
        query: String = "",
        type: TransactionType? = null,
        limit: Int = LIST_LIMIT
    ): Flow<List<MpesaTransaction>> {
        val trimmed = query.trim()
        val source = if (trimmed.isEmpty()) {
            dao.observeRecent(limit)
        } else {
            dao.observeSearch(trimmed, type, limit)
        }
        return mapListItems(source)
    }

    /**
     * Map Room rows to list items. Phones are persisted at insert / [linkPhonesByName];
     * do not re-enrich the whole list on every observe (that doubled work with nameLinks).
     */
    private fun mapListItems(source: Flow<List<TransactionEntity>>): Flow<List<MpesaTransaction>> =
        source.map { list -> list.map { it.toListItem() } }.flowOn(Dispatchers.Default)

    /**
     * Past Send Money recipients consolidated by normalized phone.
     * Sorted by send frequency (desc), then most recent send.
     */
    fun observeSendContacts(limit: Int = SEND_SCAN_LIMIT): Flow<List<SendContact>> =
        dao.observeSentWithPhone(limit)
            .map { rows -> consolidateSendContacts(rows) }
            .flowOn(Dispatchers.Default)

    fun observeMerchantSearch(
        type: TransactionType,
        query: String,
        limit: Int = 12
    ): Flow<List<MerchantHit>> = merchantDirectory.observeSearch(type, query, limit)

    /**
     * Accounts previously paid on this paybill, newest first.
     * The merchant row only keeps the last account, so earlier ones come from ledger bodies.
     */
    suspend fun paybillAccounts(identifier: String, limit: Int = 8): List<String> =
        withContext(Dispatchers.IO) {
            val digits = digitsOnly(identifier) ?: return@withContext emptyList()
            distinctPaybillAccounts(
                bodiesNewestFirst = dao.paybillBodies(digits, 40),
                lastHint = merchantDirectory.lastPaybillAccount(digits),
                limit = limit
            )
        }

    /** Full history for one ledger. Money and Fuliza are not mixed in this query. */
    fun observeWallet(fuliza: Boolean): Flow<List<MpesaTransaction>> =
        mapListItems(dao.observeWallet(if (fuliza) 1 else 0))

    /** Newest [limit] rows for Home — no SMS bodies. */
    fun observeWalletList(fuliza: Boolean, limit: Int = HOME_LIST_LIMIT): Flow<List<MpesaTransaction>> =
        mapListItems(dao.observeWalletList(if (fuliza) 1 else 0, limit))

    /** Newest [limit] ledger rows from [sources] only — Home's window, no SMS bodies. */
    fun observeLedgerWindow(sources: Set<MoneySource>, limit: Int): Flow<List<MpesaTransaction>> =
        mapListItems(dao.observeLedgerWindow(sources.map { it.name }, limit))

    /**
     * One-shot Home search. Digit-only queries skip the NOCASE name scan.
     * Cancelled by the caller when the user keeps typing ([mapLatest]).
     */
    suspend fun searchHome(
        query: String,
        sources: Set<MoneySource>,
        type: TransactionType? = null,
        fuliza: Boolean = false,
        limit: Int = HOME_SEARCH_LIMIT
    ): List<MpesaTransaction> {
        val trimmed = query.trim()
        if (trimmed.length < HOME_SEARCH_MIN_CHARS) return emptyList()
        val sourceNames = sources.map { it.name }
        val digitsOnly = trimmed.all { it.isDigit() || it == '+' }
        val rows = withContext(Dispatchers.IO) {
            when {
                fuliza && digitsOnly -> dao.searchFulizaDigits(trimmed, limit)
                fuliza -> dao.searchFulizaText(trimmed, limit)
                digitsOnly -> dao.searchLedgerDigits(sourceNames, trimmed, type, limit)
                else -> dao.searchLedgerText(sourceNames, trimmed, type, limit)
            }
        }
        return rows.map { it.toListItem() }
    }

    /** Ledger rows per source over all history. */
    fun observeSourceCounts(): Flow<Map<MoneySource, Int>> =
        dao.observeSourceCounts().map { rows -> rows.associate { it.source to it.n } }

    /** Recent Send Money rows for fee / monthly counts on the Send sheet. */
    fun observeRecentSends(limit: Int = SEND_HISTORY_LIMIT): Flow<List<MpesaTransaction>> =
        mapListItems(dao.observeRecentSends(limit))

    /** Ledger rows since [sinceMillis], no SMS bodies. */
    suspend fun ledgerSince(sinceMillis: Long): List<MpesaTransaction> = withContext(Dispatchers.IO) {
        dao.ledgerSince(sinceMillis).map { it.toListItem() }
    }

    /** Newest balance per source, for the home balance switch and money sheets. */
    fun observeLatestBalances(): Flow<Map<MoneySource, Double>> =
        dao.observeLatestBalances()
            .map { rows -> rows.associate { it.source to it.balance } }
            .flowOn(Dispatchers.Default)

    suspend fun latestMpesaBalance(): Double? = withContext(Dispatchers.IO) {
        dao.latestMpesaBalance()
    }

    fun observeById(id: Long): Flow<MpesaTransaction?> =
        dao.observeById(id).map { it?.toDomain() }.flowOn(Dispatchers.Default)

    /**
     * Notification taps prefer the stored row id, then the confirmation code
     * when that id is missing or belongs to a different payment.
     */
    suspend fun resolveReceiptId(id: Long?, code: String?): Long? = withContext(Dispatchers.IO) {
        if (id != null && id > 0L) {
            val stored = dao.codeForId(id)
            if (stored != null && (code.isNullOrBlank() || stored == code)) return@withContext id
        }
        val trimmed = code?.trim().orEmpty()
        if (trimmed.isNotEmpty()) dao.idForCode(trimmed) else null
    }

    suspend fun upsert(tx: MpesaTransaction): Boolean = withContext(Dispatchers.IO) {
        // Skip non-confirmation SMS (promos, PIN notices, etc.)
        if (tx.rawBody.isNotBlank() &&
            !ConfirmationIngestion.shouldAcceptBody(
                tx.source,
                tx.rawBody,
                securePreferences.appRegion
            )
        ) {
            return@withContext false
        }
        val enriched = if (tx.source == MoneySource.MPESA) {
            merchantDirectory.enrichIncomingSms(tx)
        } else {
            tx
        }
        val withPhone = enrichSingleFromDirectory(enriched)
        // Bank "on your M-pesa" advisory when the Safaricom credit is already stored.
        if (!withPhone.source.isWallet &&
            KenyanConfirmationParser.isBankWalletMirrorSms(withPhone.rawBody) &&
            ConfirmationIngestion.sharesKnownReceipt(withPhone.rawBody, dao.allSourceCodes().toHashSet())
        ) {
            return@withContext false
        }
        val rowId = dao.insertIgnore(TransactionEntity.fromDomain(withPhone))
        if (rowId != -1L) {
            if (withPhone.source.isWallet) {
                deleteBankWalletMirrorsSharing(withPhone)
            }
            if (LedgerNotifier.isFresh(withPhone.timestampMillis)) {
                onNewTransaction(withPhone.copy(id = rowId))
            }
            afterInsert?.invoke()
            return@withContext true
        }
        // Already present — refresh from the latest parse (fixes bad amounts).
        refreshStoredRow(withPhone)
        false
    }

    /**
     * Refresh a stored row's money fields from a fresh parse. Returns rows written (0 when
     * they already matched). A Fuliza draw reuses the payment code, so only the matching
     * family is touched: outstanding must never land on the wallet row, or Home shows it
     * as M-Pesa.
     */
    private suspend fun refreshStoredRow(tx: MpesaTransaction): Int =
        if (tx.type == TransactionType.FULIZA || MpesaSmsFilter.isFulizaConfirmation(tx.rawBody)) {
            dao.updateParsedFulizaByCode(
                source = tx.source,
                code = tx.code,
                type = TransactionType.FULIZA,
                name = tx.counterpartyName,
                amount = tx.amount,
                balance = tx.balance,
                cost = tx.cost,
                rawBody = tx.rawBody
            )
        } else {
            dao.updateParsedMoneyByCode(
                source = tx.source,
                code = tx.code,
                amount = tx.amount,
                balance = tx.balance,
                cost = tx.cost,
                rawBody = tx.rawBody
            )
        }

    /**
     * Refresh rows already in the ledger, all in one transaction. A full inbox re-read
     * meets every stored message; writing them one by one made each write re-run every
     * open ledger query (minutes of work on a long history). Only money fields change,
     * so the per-row enrichment [upsert] does for new rows is skipped.
     */
    private suspend fun refreshStoredRows(rows: List<MpesaTransaction>): Int {
        if (rows.isEmpty()) return 0
        var written = 0
        runInTransaction {
            for (tx in rows) written += refreshStoredRow(tx)
        }
        return written
    }

    /** Receipts already stored for M-PESA, so a statement preview can say what would be new. */
    suspend fun mpesaReceipts(): Set<String> = withContext(Dispatchers.IO) {
        dao.allSourceCodes().mapNotNull { key ->
            val split = key.split(':')
            if (split.size >= 2 && split[0] == MoneySource.MPESA.name) split[1] else null
        }.toSet()
    }

    /**
     * Adds statement rows that are not already in the ledger. Skips the SMS body check:
     * a statement line is not a confirmation text. Does not notify for each old payment.
     */
    suspend fun insertStatementRows(rows: List<MpesaTransaction>): StatementInsertResult =
        withContext(Dispatchers.IO) {
            if (rows.isEmpty()) return@withContext StatementInsertResult(0, 0)
            val entities = rows.map { TransactionEntity.fromDomain(it.copy(source = MoneySource.MPESA)) }
            val ids = dao.insertIgnoreAll(entities)
            val added = ids.count { it != -1L }
            if (added > 0) afterInsert?.invoke()
            StatementInsertResult(added = added, duplicates = ids.size - added)
        }

    /**
     * How often the user has paid this till / paybill / phone before, for the Scan to Pay sheet.
     * By number first: rows where LipaBill stored the dialed number (phones match by tail).
     * Only when that finds nothing, by business name: M-Pesa's till / paybill SMS don't say
     * which number was paid, so a name match may be another branch. Kept apart so the sheet
     * can say which one it is.
     */
    suspend fun scanHistory(type: TransactionType, identifier: String, codeName: String?): ScanHistory =
        withContext(Dispatchers.IO) {
            val none = PaidHistoryRow(0, null, null)
            val digits = digitsOnly(identifier) ?: return@withContext ScanHistory(none, null, null)
            val isPhone = type == TransactionType.SENT
            val byNumber = dao.paidHistory(
                type = type,
                identifier = if (isPhone) null else digits,
                phoneTail = if (isPhone) digits.takeLast(9).takeIf { it.length == 9 } else null,
                upperNames = emptyList()
            )
            if (isPhone || byNumber.count > 0) return@withContext ScanHistory(byNumber, null, null)
            val learned = merchantDirectory.learnedName(type, digits)
            val names = listOfNotNull(learned, codeName)
                .map { it.trim().uppercase(java.util.Locale.ROOT) }.filter { it.length >= 3 }.distinct()
            if (names.isEmpty()) return@withContext ScanHistory(byNumber, null, null)
            val byName = dao.paidHistory(type = type, identifier = null, phoneTail = null, upperNames = names)
            ScanHistory(byNumber, byName.takeIf { it.count > 0 }, (codeName ?: learned)?.trim())
        }

    data class ScanHistory(val byNumber: PaidHistoryRow, val byName: PaidHistoryRow?, val name: String?)

    suspend fun rememberMerchantPayment(tx: MpesaTransaction, amount: Double) {
        val origin = if (tx.paidVia == PaidVia.SCAN_TO_PAY) PendingOrigin.QR else null
        merchantDirectory.rememberOutgoing(tx, amount, origin)
    }

    /**
     * What earlier payments say about a scanned till / paybill: the name M-Pesa gave this
     * number, and another number you've paid under the code's business name.
     */
    suspend fun scanNameFacts(type: TransactionType, identifier: String, codeName: String?): ScanNameFacts {
        val digits = digitsOnly(identifier) ?: return ScanNameFacts(null, null)
        return ScanNameFacts(
            learnedName = merchantDirectory.learnedName(type, digits),
            numberForCodeName = codeName?.let { merchantDirectory.numberForNameElsewhere(type, it, digits) }
        )
    }

    data class ScanNameFacts(val learnedName: String?, val numberForCodeName: String?)

    /**
     * Failure SMS for a payment that never settled: void a matching recent ledger row,
     * consume a pending dial enrich slot, and mark an open processing receipt Failed.
     * @return true when something was corrected or the open receipt was marked failed.
     */
    suspend fun handlePaymentFailure(
        address: String?,
        body: String,
        timestampMillis: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (!FailureSms.isFailure(body)) return@withContext false
        val region = securePreferences.appRegion
        val amount = FailureSms.extractAmount(body, region) ?: return@withContext false
        val source = MoneySource.fromSender(address, region)
        val partyDigits = FailureSms.extractPartyDigits(body)
        var acted = false

        val open = PendingPaymentReceipt.peekOpen()
        if (open != null &&
            FailureLedgerMatch.matchesOpenPayment(amount, partyDigits, open, timestampMillis)
        ) {
            PendingPaymentReceipt.markFailed(open.auditId)
            acted = true
        }

        if (merchantDirectory.consumePendingForFailedAmount(amount)) {
            acted = true
        }

        val candidates = dao.ledgerSince(timestampMillis - FailureLedgerMatch.TTL_MS)
            .map { it.toDomain() }
        val voidTarget = FailureLedgerMatch.findVoidCandidate(
            amount = amount,
            source = source,
            partyDigits = partyDigits,
            candidates = candidates,
            failureAtMillis = timestampMillis
        )
        if (voidTarget != null && voidTarget.id > 0L) {
            dao.deleteByIds(listOf(voidTarget.id))
            acted = true
        }

        if (acted && LedgerNotifier.isFresh(timestampMillis)) {
            val label = source?.label ?: "Payment"
            val amountText = "${ActiveRegion.current.currencySymbol} ${formatKes(amount)}"
            onPaymentFailure(
                "$label · failed",
                "$amountText did not go through",
                body.hashCode()
            )
        }
        acted
    }

    /**
     * Import confirmations that are not already stored.
     * The first scan reads the whole inbox. Later scans only ask for messages
     * newer than the last one considered. A receipt already saved is refreshed
     * from the inbox body so a truncated multipart parse can pick up the full balance.
     * Pass [forceFullHistory] after enabling a new wallet/bank so older SMS for
     * that rail are not skipped by the high-water mark.
     * @return number of newly inserted rows
     */
    suspend fun rescanInbox(forceFullHistory: Boolean = false): Int = withContext(Dispatchers.IO) {
        rescanLock.withLock { importNewConfirmations(forceFullHistory = forceFullHistory) }
    }

    /**
     * App foreground / resume: one-shot repairs once, then a quiet inbox import.
     * Shares [rescanLock] with [rescanInbox] so SMS watcher and lifecycle do not stack.
     */
    suspend fun catchUpOnForeground(): Int = withContext(Dispatchers.IO) {
        rescanLock.withLock {
            runOneShotLedgerRepairs()
            importNewConfirmations(forceFullHistory = false)
        }
    }

    /**
     * Debug / promo only. Lands a fake confirmation that matches [snapshot]
     * so ProcessingReceipt can show Confirmed and Home gains a new row.
     * Never dials USSD. Body avoids real “Confirmed.” / balance copy for OCR gates.
     */
    suspend fun insertDemoPaymentResult(
        snapshot: PendingPaymentReceipt.Snapshot
    ): MpesaTransaction? {
        if (!BuildConfig.DEBUG) return null
        return withContext(Dispatchers.IO) {
            val prior = dao.latestMpesaBalance()
            val amount = snapshot.amount
            val nextBalance = prior?.let { it - amount }
            val code = snapshot.demoLedgerCode?.takeIf { it.isNotBlank() }
                ?: "DEMO-${System.currentTimeMillis()}"
            val party = snapshot.counterpartyName ?: snapshot.counterpartyPhone ?: "Demo"
            val phone = snapshot.counterpartyPhone
            val typeLabel = when (snapshot.type) {
                TransactionType.SENT -> "sent to"
                TransactionType.BUY_GOODS -> "paid to till"
                TransactionType.PAYBILL -> "paid to paybill"
                TransactionType.POCHI -> "sent to Pochi"
                else -> "paid to"
            }
            val tx = MpesaTransaction(
                code = code,
                type = snapshot.type,
                amount = amount,
                counterpartyName = party,
                counterpartyPhone = phone,
                timestampMillis = System.currentTimeMillis(),
                balance = nextBalance,
                cost = null,
                rawBody = "Demo payment $code. Ksh${"%.0f".format(amount)} $typeLabel $party" +
                    (phone?.let { " $it" } ?: "") +
                    ". Balance shown in app only. Not a real message. Not a PIN.",
                source = snapshot.wallet?.ledgerSource ?: MoneySource.MPESA
            )
            dao.insertIgnore(TransactionEntity.fromDomain(tx))
            if (snapshot.type == TransactionType.PAYBILL ||
                snapshot.type == TransactionType.BUY_GOODS
            ) {
                merchantDirectory.rememberOutgoing(tx, amount)
            }
            tx
        }
    }

    /**
     * Debug captures only. Skipped when SMS is on (real inbox would mix in)
     * or when the ledger already has a row. Does not open a PIN screen.
     */
    suspend fun seedDemoLedgerIfEmpty() {
        if (!BuildConfig.DEBUG) return
        if (securePreferences.sampleDataDismissed) return
        if (!securePreferences.firstRunSetupDone) return
        if (inboxReader.hasSmsPermission()) return
        if (securePreferences.payPhone.isNullOrBlank()) {
            securePreferences.payPhone = DemoLedger.REQUEST_PHONE
        }
        withContext(Dispatchers.IO) {
            if (dao.count() > 0) return@withContext
            val rows = DemoLedger.rows(System.currentTimeMillis())
            dao.insertIgnoreAll(rows)
            rows.forEach { row ->
                if (row.type == TransactionType.PAYBILL || row.type == TransactionType.BUY_GOODS) {
                    val tx = row.toDomain()
                    val amount = tx.amount ?: return@forEach
                    if (!tx.counterpartyPhone.isNullOrBlank()) {
                        merchantDirectory.rememberOutgoing(tx, amount)
                    }
                }
            }
        }
    }

    /**
     * Developer action. Inserts any missing sample rows even when the ledger
     * already has real transactions. Real rows are left in place.
     */
    suspend fun insertSampleRows(): Int {
        if (!BuildConfig.DEBUG && !BuildConfig.SIDELOAD_DISTRIBUTION) return 0
        return withContext(Dispatchers.IO) {
            dao.insertIgnoreAll(DemoLedger.rows(System.currentTimeMillis())).count { it != -1L }
        }
    }

    /** Developer action. Deletes rows whose receipt code starts with DEMO. */
    suspend fun deleteSampleRows(): Int {
        if (!BuildConfig.DEBUG && !BuildConfig.SIDELOAD_DISTRIBUTION) return 0
        return withContext(Dispatchers.IO) { dao.deleteDemoRows() }
    }

    /** One-shot purge/repair/reclassify — prefs flags make repeats free after the first pass. */
    private suspend fun runOneShotLedgerRepairs() {
        purgeNonConfirmationsIfNeeded()
        repairParsedAmountsIfNeeded()
        reclassifySavingsIfNeeded()
        reclassifyFulizaIfNeeded()
        restoreFulizaTwinsIfNeeded()
        reclassifyUnknownPartiesIfNeeded()
        repairWithdrawAgentNamesIfNeeded()
        reclassifyBankDirectionsIfNeeded()
        reclassifyBankDetailsIfNeeded()
        purgeBankWalletMirrorsIfNeeded()
        repairImportAuditIfNeeded()
    }

    /**
     * Codes of payments a stored reversal undid. List rows carry no SMS text, so money
     * pictures use this to drop the original alongside the reversal.
     */
    fun observeReversedCodes(): Flow<Set<String>> =
        dao.observeReversalBodies().map { bodies ->
            bodies.mapNotNullTo(HashSet()) { body ->
                reversedOriginalCode(
                    MpesaTransaction(code = "", type = TransactionType.REVERSED, amount = null, counterpartyName = null,
                        counterpartyPhone = null, timestampMillis = 0L, balance = null, cost = null, rawBody = body)
                )
            }
        }.flowOn(Dispatchers.Default)

    /**
     * Fixes found by re-reading a real inbox against the ledger:
     * - "Reversal of transaction … successfully reversed" stored as Sent / Received → Reversed
     * - Pochi la Biashara payments (a send with no phone number) stored as Sent → Pochi
     * - Airtel "You have received 20 Airtime from …" stored as money received → removed
     */
    suspend fun repairImportAuditIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.importAuditRepairDone) return@withContext 0
        var fixed = 0
        val drop = ArrayList<Long>()
        for (row in dao.getAllForClassification()) {
            if (row.rawBody.isBlank()) continue
            if (row.source != MoneySource.MPESA) {
                if (KenyanConfirmationFilter.isAirtimeGift(row.rawBody)) {
                    drop += row.id
                    continue
                }
                // Bank / Airtel kinds drifted as the parser improved; only re-label within the
                // same direction (a send that is really a till payment), never flip in/out.
                val next = runCatching {
                    KenyanConfirmationParser.parse(row.rawBody, row.timestampMillis, row.source)
                }.getOrNull() ?: continue
                if (next.type != row.type && next.type != TransactionType.UNKNOWN &&
                    next.type.isOutgoing() == row.type.isOutgoing()
                ) {
                    dao.updateParty(row.id, next.type, next.counterpartyName, next.counterpartyPhone)
                    fixed++
                }
                continue
            }
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = runCatching { MpesaSmsParser.parse(row.rawBody, row.timestampMillis) }.getOrNull() ?: continue
            val target = reparsed.type
            if (target == row.type) continue
            if (target != TransactionType.REVERSED && target != TransactionType.POCHI) continue
            dao.updateParty(row.id, target, reparsed.counterpartyName, reparsed.counterpartyPhone)
            fixed++
        }
        if (drop.isNotEmpty()) dao.deleteByIds(drop)
        securePreferences.importAuditRepairDone = true
        fixed + drop.size
    }

    private suspend fun importNewConfirmations(forceFullHistory: Boolean = false): Int {
        val epochAtStart = inboxScanEpoch.get()
        // Without SMS access, leave prior rows alone and do not mark backfill complete.
        if (!inboxReader.hasSmsPermission()) {
            return 0
        }
        // Re-read prefs under the lock so a settings change that invalidated the
        // scan is visible even when this pass was queued before that change.
        val region = securePreferences.appRegion
        val enabled = usableSources(region, securePreferences.enabledLedgerSources(region))
        // Nothing enabled for this country: leave the high-water mark alone.
        if (enabled.isEmpty()) return 0
        // Bank-only (or any subset) full pass leaves older SMS for later rails behind
        // the high-water mark — re-read when enabled includes a rail never fully scanned.
        // One full re-read after the Fuliza twin fix so a payment skipped behind its
        // draw (same receipt code) can land beside the Fuliza row.
        // One full re-read after the multipart balance fix so a confirmation stored
        // from its first GSM-7 part can be refreshed from the assembled inbox body.
        val restoreFulizaTwins = !securePreferences.fulizaTwinInboxDone
        val restoreMultipartBalances = !securePreferences.multipartBalanceInboxDone
        val fullHistory = InboxScan.needsFullHistory(
            forceFullHistory = forceFullHistory || restoreFulizaTwins || restoreMultipartBalances,
            walletRailsScanDone = securePreferences.walletRailsInboxScanDone,
            enabled = enabled,
            alreadyScanned = securePreferences.inboxFullyScannedSources()
        )
        val since = if (fullHistory) {
            null
        } else {
            InboxScan.newerThanMillis(
                historyImported = securePreferences.inboxHistoryImported,
                highWaterMillis = securePreferences.inboxHighWaterMillis
            )
        }
        val incoming = inboxReader.readMessages(
            newerThanMillis = since,
            region = region,
            enabled = enabled
        )
        val storedAtStart = dao.allSourceCodes().toHashSet()
        val known = storedAtStart.toHashSet()
        var newestSeen = securePreferences.inboxHighWaterMillis
        var directory: Map<String, String>? = null
        val pending = ArrayList<MpesaTransaction>()
        // Stored receipts met again in the inbox, refreshed together after the loop.
        val refreshes = ArrayList<MpesaTransaction>()
        // Settlement-twin receipt ids: a Lipa-na-KCB merchant receipt replaces its twin either way round.
        val batchTwinCodes = HashSet<String>()
        var storedTwinCodes: Set<String>? = null
        for (sms in incoming) {
            if (sms.dateMillis > newestSeen) newestSeen = sms.dateMillis
            val source = MoneySource.fromSender(sms.address, region) ?: continue
            val lipaNaKcb = KenyanConfirmationParser.isLipaNaKcbMerchantSms(sms.body)
            val settlementTwin = KenyanConfirmationParser.isSettlementTwinSms(sms.body)
            val quickCode = if (source == MoneySource.MPESA &&
                region == AppRegion.KENYA &&
                !lipaNaKcb
            ) {
                MpesaSmsParser.receiptCode(sms.body)
            } else {
                KenyanConfirmationParser.receiptCode(sms.body)
            }
            val knownKey = if (quickCode != null) {
                ConfirmationIngestion.sourceKey(
                    source,
                    quickCode,
                    fuliza = source == MoneySource.MPESA &&
                        MpesaSmsFilter.isFulizaConfirmation(sms.body)
                )
            } else {
                null
            }
            if (quickCode != null && knownKey != null && knownKey in known) {
                val twins = if (lipaNaKcb && quickCode !in batchTwinCodes) {
                    storedTwinCodes ?: storedSettlementTwinCodes().also { storedTwinCodes = it }
                } else {
                    batchTwinCodes
                }
                // Only the merchant receipt may take a code its settlement twin claimed first.
                if (!lipaNaKcb || quickCode !in twins) {
                    if (knownKey in storedAtStart) {
                        parseKnownInboxConfirmation(sms, region, enabled)?.let(refreshes::add)
                    }
                    continue
                }
                known.remove(knownKey)
            }
            // Bank settlement twin of an already-stored Lipa-na-KCB merchant receipt.
            if (settlementTwin && ConfirmationIngestion.sharesKnownReceipt(sms.body, known)) {
                continue
            }
            // Bank "received on your {wallet}" when the MNO credit (or its ref) is known.
            if (!source.isWallet &&
                KenyanConfirmationParser.isBankWalletMirrorSms(sms.body) &&
                ConfirmationIngestion.sharesKnownReceipt(sms.body, known)
            ) {
                continue
            }
            if (FailureSms.isFailure(sms.body)) {
                handlePaymentFailure(sms.address, sms.body, sms.dateMillis)
                continue
            }
            val parsed = ConfirmationIngestion.acceptAndParse(
                sms.address,
                sms.body,
                sms.dateMillis,
                region,
                enabled
            ) ?: continue
            val parsedKey = ConfirmationIngestion.sourceKey(parsed)
            if (!known.add(parsedKey)) {
                if (parsedKey in storedAtStart) {
                    refreshes.add(parsed)
                }
                continue
            }
            for (code in KenyanConfirmationParser.allReceiptCodes(sms.body)) {
                known.add("${source.name}:$code")
            }
            val enriched = if (parsed.source == MoneySource.MPESA &&
                InboxScan.mayMatchPendingDial(parsed.timestampMillis)
            ) {
                merchantDirectory.enrichIncomingSms(parsed)
            } else {
                parsed
            }
            val withPhone = if (enriched.counterpartyPhone.isNullOrBlank()) {
                val names = directory ?: buildNamePhoneDirectory(NAME_LINK_SCAN_LIMIT)
                    .also { directory = it }
                CounterpartyNameLinker.enrich(enriched, names)
            } else {
                enriched
            }
            pending.add(withPhone)
            if (settlementTwin) batchTwinCodes += KenyanConfirmationParser.allReceiptCodes(sms.body)
        }
        refreshStoredRows(refreshes)
        var inserted = 0
        val toStore = ConfirmationIngestion.dedupeConfirmationTwins(pending)
        if (toStore.isNotEmpty()) {
            // Merchant / wallet SMS landed after a twin was already stored — drop the twin rows.
            for (tx in toStore) {
                if (KenyanConfirmationParser.isLipaNaKcbMerchantSms(tx.rawBody)) {
                    deleteSettlementTwinsSharing(tx.rawBody)
                }
                if (tx.source.isWallet) {
                    deleteBankWalletMirrorsSharing(tx)
                }
            }
            val ids = dao.insertIgnoreAll(toStore.map { TransactionEntity.fromDomain(it) })
            toStore.forEachIndexed { index, tx ->
                val rowId = ids.getOrNull(index) ?: return@forEachIndexed
                if (rowId == -1L) return@forEachIndexed
                inserted++
                if (LedgerNotifier.isFresh(tx.timestampMillis)) {
                    onNewTransaction(tx.copy(id = rowId))
                }
            }
        }
        // A newer country/rails change landed while we worked — leave watermarks
        // alone so the forced follow-up scan still reads the full inbox.
        if (epochAtStart != inboxScanEpoch.get()) {
            if (inserted > 0) {
                linkPhonesByName()
                afterInsert?.invoke()
            }
            return inserted
        }
        securePreferences.smsBackfillDone = true
        securePreferences.markInboxCaughtUp(newestSeen)
        if (fullHistory) {
            securePreferences.walletRailsInboxScanDone = true
            securePreferences.markInboxFullyScanned(enabled)
        }
        if (restoreFulizaTwins) {
            securePreferences.fulizaTwinInboxDone = true
        }
        if (restoreMultipartBalances) {
            securePreferences.multipartBalanceInboxDone = true
        }
        if (inserted > 0) {
            linkPhonesByName()
            afterInsert?.invoke()
        }
        return inserted
    }

    /**
     * Re-parse a receipt already in the ledger from the assembled inbox body.
     * Live ingest used to store only the first GSM-7 part, which can cut a
     * thousands-separated balance (Ksh53,038.92 → 53.00).
     */
    private fun parseKnownInboxConfirmation(
        sms: SmsInboxReader.RawSms,
        region: AppRegion,
        enabled: Set<MoneySource>
    ): MpesaTransaction? = ConfirmationIngestion.acceptAndParse(
        sms.address,
        sms.body,
        sms.dateMillis,
        region,
        enabled
    )

    suspend fun backfillIfNeeded(): Int {
        runOneShotLedgerRepairs()
        if (securePreferences.smsBackfillDone &&
            dao.count() > 0 &&
            securePreferences.multipartBalanceInboxDone
        ) {
            return 0
        }
        // Never treat "no SMS permission" as a finished backfill — that would skip
        // re-import after the user grants access, leaving an empty history.
        if (!inboxReader.hasSmsPermission()) {
            return 0
        }
        return rescanInbox()
    }

    /**
     * Re-parse [TransactionEntity.rawBody] and fix stored amount/balance/cost when thousand
     * separators were previously misread (e.g. space/NBSP grouped amounts).
     */
    suspend fun repairParsedAmountsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.amountParseRepairDone) return@withContext 0
        val fixed = repairParsedAmounts()
        securePreferences.amountParseRepairDone = true
        fixed
    }

    private suspend fun repairParsedAmounts(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForAmountRepair()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            val fulizaBody = MpesaSmsFilter.isFulizaConfirmation(row.rawBody)
            if (fulizaBody && reparsed.type == TransactionType.FULIZA) {
                // Outstanding must not land on a non-FULIZA row (home would show it as M-Pesa).
                dao.updateParty(
                    id = row.id,
                    type = TransactionType.FULIZA,
                    name = reparsed.counterpartyName,
                    phone = reparsed.counterpartyPhone
                )
                dao.updateParsedMoney(
                    id = row.id,
                    amount = reparsed.amount ?: row.amount,
                    balance = reparsed.balance ?: row.balance,
                    cost = reparsed.cost ?: row.cost
                )
                fixed++
                continue
            }
            val amountChanged = !moneyEquals(row.amount, reparsed.amount)
            val balanceChanged = !moneyEquals(row.balance, reparsed.balance)
            val costChanged = !moneyEquals(row.cost, reparsed.cost)
            if (!amountChanged && !balanceChanged && !costChanged) continue
            dao.updateParsedMoney(
                id = row.id,
                amount = reparsed.amount ?: row.amount,
                balance = reparsed.balance ?: row.balance,
                cost = reparsed.cost ?: row.cost
            )
            fixed++
        }
        fixed
    }

    /**
     * Older parses filed M-Shwari, airtime, agent cash-in, and "sent to … for account"
     * under Sent or Unknown. Re-read stored confirmations once. Balance checks are removed.
     */
    suspend fun reclassifySavingsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.savingsClassifyRepairDone) return@withContext 0
        val fixed = reclassifySavings()
        securePreferences.savingsClassifyRepairDone = true
        fixed
    }

    private suspend fun reclassifySavings(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            if (MpesaSmsFilter.isBalanceEnquiry(row.rawBody)) {
                dao.deleteByIds(listOf(row.id))
                fixed++
                continue
            }
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            val shouldUpdate = when {
                reparsed.type == TransactionType.UNKNOWN -> false
                reparsed.type == row.type -> false
                row.type == TransactionType.UNKNOWN -> true
                row.type == TransactionType.SENT &&
                    reparsed.type != TransactionType.SENT -> true
                reparsed.type == TransactionType.SAVINGS -> true
                reparsed.type == TransactionType.FULIZA -> true
                else -> false
            }
            if (!shouldUpdate) continue
            dao.updateParty(
                id = row.id,
                type = reparsed.type,
                name = reparsed.counterpartyName ?: row.counterpartyName,
                phone = reparsed.counterpartyPhone
            )
            if (reparsed.type == TransactionType.FULIZA) {
                dao.updateParsedMoney(
                    id = row.id,
                    amount = reparsed.amount,
                    balance = reparsed.balance,
                    cost = reparsed.cost
                )
            }
            fixed++
        }
        fixed
    }

    /**
     * Fuliza draws stored under another type put outstanding in [MpesaTransaction.balance].
     * Home M-Pesa then treats that figure as the wallet balance. Re-tag them once.
     */
    suspend fun reclassifyFulizaIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.fulizaClassifyRepairDone) return@withContext 0
        val fixed = reclassifyFuliza()
        securePreferences.fulizaClassifyRepairDone = true
        fixed
    }

    private suspend fun reclassifyFuliza(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            if (!MpesaSmsFilter.isFulizaConfirmation(row.rawBody)) continue
            val reparsed = MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            if (reparsed.type != TransactionType.FULIZA) continue
            val typeWrong = row.type != TransactionType.FULIZA
            if (!typeWrong) continue
            dao.updateParty(
                id = row.id,
                type = TransactionType.FULIZA,
                name = reparsed.counterpartyName ?: row.counterpartyName,
                phone = reparsed.counterpartyPhone
            )
            dao.updateParsedMoney(
                id = row.id,
                amount = reparsed.amount,
                balance = reparsed.balance,
                cost = reparsed.cost
            )
            fixed++
        }
        fixed
    }

    /**
     * A Fuliza draw reuses the payment receipt. Older builds kept one row, so either
     * outstanding sat on the wallet figure or the payment SMS was stored as Fuliza.
     */
    suspend fun restoreFulizaTwinsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.fulizaTwinRepairDone) return@withContext 0
        val fixed = restoreFulizaTwins()
        securePreferences.fulizaTwinRepairDone = true
        fixed
    }

    private suspend fun restoreFulizaTwins(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            val draw = MpesaSmsFilter.isFulizaConfirmation(row.rawBody) &&
                reparsed.type == TransactionType.FULIZA
            if (draw) {
                if (row.type == TransactionType.FULIZA) continue
                val existing = dao.fulizaId(row.source, row.code)
                if (existing != null && existing != row.id) {
                    dao.deleteByIds(listOf(row.id))
                } else {
                    dao.updateParty(
                        id = row.id,
                        type = TransactionType.FULIZA,
                        name = reparsed.counterpartyName ?: row.counterpartyName,
                        phone = reparsed.counterpartyPhone
                    )
                    dao.updateParsedMoney(
                        id = row.id,
                        amount = reparsed.amount,
                        balance = reparsed.balance,
                        cost = reparsed.cost
                    )
                }
                fixed++
                continue
            }
            if (row.type != TransactionType.FULIZA) continue
            // Payment SMS left on a Fuliza-typed row after the draw arrived first.
            val wallet = dao.walletId(row.source, row.code)
            if (wallet != null && wallet != row.id) {
                dao.deleteByIds(listOf(row.id))
            } else {
                dao.updateParty(
                    id = row.id,
                    type = reparsed.type,
                    name = reparsed.counterpartyName ?: row.counterpartyName,
                    phone = reparsed.counterpartyPhone
                )
                dao.updateParsedMoney(
                    id = row.id,
                    amount = reparsed.amount,
                    balance = reparsed.balance,
                    cost = reparsed.cost
                )
            }
            fixed++
        }
        fixed
    }

    /**
     * Older parses left the party blank when the confirmation verb was unfamiliar.
     * Re-read those SMS once and fill the name, phone, and direction.
     */
    suspend fun reclassifyUnknownPartiesIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.unknownPartyRepairDone) return@withContext 0
        val fixed = reclassifyUnknownParties()
        securePreferences.unknownPartyRepairDone = true
        fixed
    }

    private suspend fun reclassifyUnknownParties(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.type != TransactionType.UNKNOWN) continue
            if (row.rawBody.isBlank()) continue
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            if (updatePartyIfBetter(row, reparsed, typeChanged = reparsed.type != TransactionType.UNKNOWN)) fixed++
        }
        fixed
    }

    /**
     * Older withdrawal parses kept the agent till id in the name
     * ("2873063 - Crescent Telecom…"). Home uses that string as the row title.
     */
    suspend fun repairWithdrawAgentNamesIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.withdrawAgentNameRepairDone) return@withContext 0
        val fixed = repairWithdrawAgentNames()
        securePreferences.withdrawAgentNameRepairDone = true
        fixed
    }

    private suspend fun repairWithdrawAgentNames(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source != MoneySource.MPESA) continue
            if (row.type != TransactionType.WITHDRAW) continue
            if (row.rawBody.isBlank()) continue
            if (!MpesaSmsFilter.isTransactionConfirmation(row.rawBody)) continue
            val reparsed = runCatching {
                MpesaSmsParser.parse(row.rawBody, row.timestampMillis)
            }.getOrNull() ?: continue
            if (reparsed.type != TransactionType.WITHDRAW) continue
            val name = reparsed.counterpartyName?.takeIf { it.isNotBlank() } ?: continue
            if (name == row.counterpartyName) continue
            dao.updateParty(
                id = row.id,
                type = TransactionType.WITHDRAW,
                name = name,
                phone = reparsed.counterpartyPhone
            )
            fixed++
        }
        fixed
    }

    /**
     * Bank and non-Kenya-M-Pesa wallet rows: re-read SMS wording so send/receive
     * direction matches debit/credit language (one-shot after classify fix).
     */
    suspend fun reclassifyBankDirectionsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.bankDirectionRepairDone) return@withContext 0
        val fixed = reclassifyBankDirections()
        securePreferences.bankDirectionRepairDone = true
        fixed
    }

    private suspend fun reclassifyBankDirections(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source == MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            val nextType = KenyanConfirmationParser.classify(row.rawBody)
            if (nextType == TransactionType.UNKNOWN || nextType == row.type) continue
            dao.updateParty(
                id = row.id,
                type = nextType,
                name = row.counterpartyName,
                phone = null
            )
            fixed++
        }
        fixed + purgeLipaNaKcbSettlementTwins()
    }

    /**
     * Bank / non-M-Pesa rows: re-parse SMS for merchant, till, account holder, and
     * corrected send/receive type (one-shot after richer bank party extraction).
     */
    suspend fun reclassifyBankDetailsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.bankDetailRepairDone) return@withContext 0
        val fixed = reclassifyBankDetails()
        securePreferences.bankDetailRepairDone = true
        fixed
    }

    private suspend fun reclassifyBankDetails(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllForClassification()
        var fixed = 0
        for (row in rows) {
            if (row.source == MoneySource.MPESA) continue
            if (row.rawBody.isBlank()) continue
            val reparsed = KenyanConfirmationParser.parse(
                row.rawBody,
                row.timestampMillis,
                row.source
            ) ?: continue
            val typeChanged = reparsed.type != TransactionType.UNKNOWN && reparsed.type != row.type
            if (updatePartyIfBetter(row, reparsed, typeChanged)) fixed++
        }
        fixed
    }

    /**
     * Writes the name, phone and (when [typeChanged]) type a re-read SMS found.
     * False when the re-read added nothing, so nothing was written.
     */
    private suspend fun updatePartyIfBetter(
        row: ClassificationRepairRow,
        reparsed: MpesaTransaction,
        typeChanged: Boolean
    ): Boolean {
        val name = reparsed.counterpartyName?.takeIf { it.isNotBlank() }
        val phone = reparsed.counterpartyPhone?.takeIf { it.isNotBlank() }
        val nameChanged = name != null && name != row.counterpartyName
        if (!typeChanged && !nameChanged && phone == null) return false
        dao.updateParty(
            id = row.id,
            type = if (typeChanged) reparsed.type else row.type,
            name = name,
            phone = phone
        )
        return true
    }

    /**
     * Drop bank "on your {wallet}" advisories that share a wallet ref with a stored
     * MNO credit (Coop custody → double Received / +40k for a +20k credit).
     */
    suspend fun purgeBankWalletMirrorsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.bankWalletMirrorPurgeDone) return@withContext 0
        val fixed = purgeBankWalletMirrors()
        securePreferences.bankWalletMirrorPurgeDone = true
        fixed
    }

    private suspend fun purgeBankWalletMirrors(): Int {
        val rows = dao.getAllForClassification()
        val walletCodes = rows
            .filter { it.source.isWallet }
            .flatMapTo(HashSet()) { KenyanConfirmationParser.allReceiptCodes(it.rawBody) }
        if (walletCodes.isEmpty()) return 0
        val doomed = rows.mapNotNull { row ->
            if (row.source.isWallet) return@mapNotNull null
            if (!KenyanConfirmationParser.isBankWalletMirrorSms(row.rawBody)) return@mapNotNull null
            val codes = KenyanConfirmationParser.allReceiptCodes(row.rawBody)
            if (codes.any { it in walletCodes }) row.id else null
        }
        if (doomed.isEmpty()) return 0
        dao.deleteByIds(doomed)
        return doomed.size
    }

    /** When a wallet credit lands, remove any bank advisory that cites the same ref. */
    private suspend fun deleteBankWalletMirrorsSharing(wallet: MpesaTransaction) {
        if (!wallet.source.isWallet) return
        val walletCodes = ConfirmationIngestion.receiptIdsOf(wallet)
        if (walletCodes.isEmpty()) return
        val doomed = dao.getAllForClassification().mapNotNull { row ->
            if (row.source.isWallet) return@mapNotNull null
            if (!KenyanConfirmationParser.isBankWalletMirrorSms(row.rawBody)) return@mapNotNull null
            val bankCodes = KenyanConfirmationParser.allReceiptCodes(row.rawBody)
            if (bankCodes.any { it in walletCodes }) row.id else null
        }
        if (doomed.isNotEmpty()) dao.deleteByIds(doomed)
    }

    /** Drop bank suspense twins that share a Lipa-na-KCB ref with a merchant receipt. */
    private suspend fun purgeLipaNaKcbSettlementTwins(): Int {
        val rows = dao.getAllForClassification()
        val merchants = rows.filter { KenyanConfirmationParser.isLipaNaKcbMerchantSms(it.rawBody) }
        if (merchants.isEmpty()) return 0
        val merchantCodes = merchants
            .flatMap { KenyanConfirmationParser.allReceiptCodes(it.rawBody) }
            .toHashSet()
        if (merchantCodes.isEmpty()) return 0
        val doomed = rows.mapNotNull { row ->
            if (!KenyanConfirmationParser.isSettlementTwinSms(row.rawBody)) return@mapNotNull null
            val codes = KenyanConfirmationParser.allReceiptCodes(row.rawBody)
            if (codes.any { it in merchantCodes }) row.id else null
        }
        if (doomed.isEmpty()) return 0
        dao.deleteByIds(doomed)
        return doomed.size
    }

    /** Receipt ids on stored settlement-twin rows (Pay to M-PESA Biller / One Till Suspense). */
    private suspend fun storedSettlementTwinCodes(): Set<String> =
        dao.getAllForClassification()
            .filter { KenyanConfirmationParser.isSettlementTwinSms(it.rawBody) }
            .flatMapTo(HashSet()) { KenyanConfirmationParser.allReceiptCodes(it.rawBody) }

    private suspend fun deleteSettlementTwinsSharing(body: String) {
        val codes = KenyanConfirmationParser.allReceiptCodes(body)
        if (codes.isEmpty()) return
        val doomed = dao.getAllForClassification().mapNotNull { row ->
            if (!KenyanConfirmationParser.isSettlementTwinSms(row.rawBody)) return@mapNotNull null
            if (KenyanConfirmationParser.allReceiptCodes(row.rawBody).any { it in codes }) {
                row.id
            } else {
                null
            }
        }
        if (doomed.isNotEmpty()) dao.deleteByIds(doomed)
    }

    private fun moneyEquals(a: Double?, b: Double?): Boolean {
        if (a == null && b == null) return true
        if (a == null || b == null) return false
        return kotlin.math.abs(a - b) < 0.005
    }

    /**
     * Persist name→phone links onto rows missing a phone number.
     * @return number of rows updated
     */
    suspend fun linkPhonesByName(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getNamedCounterparties(NAME_LINK_SCAN_LIMIT)
        if (rows.isEmpty()) return@withContext 0
        val directory = CounterpartyNameLinker.buildPhoneDirectory(
            names = rows.map { it.counterpartyName },
            phones = rows.map { it.counterpartyPhone }
        )
        if (directory.isEmpty()) return@withContext 0
        var updated = 0
        for (row in rows) {
            if (!row.counterpartyPhone.isNullOrBlank()) continue
            val key = CounterpartyNameLinker.normalizeName(row.counterpartyName) ?: continue
            val phone = directory[key] ?: continue
            updated += dao.updatePhoneIfMissing(row.id, phone)
        }
        updated
    }

    /** How many stored payments share the same payee identity as [tx]. */
    suspend fun countLinkedPayees(tx: MpesaTransaction): Int = withContext(Dispatchers.IO) {
        val key = payeeKey(tx) ?: return@withContext 1
        val ids = idsMatchingPayeeKey(dao.listPayeeLinkRows(), key)
        ids.size.coerceAtLeast(1)
    }

    /**
     * Rename every row linked by [payeeKey] for [fromTx]. Phones are left unchanged.
     * Returns how many rows matched and how many names were written.
     */
    suspend fun renameLinkedPayee(
        fromTx: MpesaTransaction,
        newName: String?
    ): LinkedPayeeRenameResult = withContext(Dispatchers.IO) {
        val previousKey = payeeKey(fromTx)
        val trimmed = newName?.trim()?.takeIf { it.isNotEmpty() }
        val linkedIds = if (previousKey == null) {
            listOf(fromTx.id).filter { it > 0L }
        } else {
            idsMatchingPayeeKey(dao.listPayeeLinkRows(), previousKey)
                .ifEmpty { listOf(fromTx.id).filter { it > 0L } }
        }
        val linkedCount = linkedIds.size.coerceAtLeast(1)
        if (trimmed == null || trimmed == fromTx.counterpartyName?.trim()) {
            return@withContext LinkedPayeeRenameResult(
                linkedCount = linkedCount,
                renamedCount = 0,
                previousPayeeKey = previousKey,
                payeeKey = previousKey
            )
        }
        var renamed = 0
        for (chunk in linkedIds.chunked(400)) {
            if (chunk.isEmpty()) continue
            renamed += dao.updateCounterpartyNameForIds(chunk, trimmed)
        }
        val nextKey = payeeKey(trimmed, fromTx.counterpartyPhone) ?: previousKey
        LinkedPayeeRenameResult(
            linkedCount = linkedCount,
            renamedCount = renamed,
            previousPayeeKey = previousKey,
            payeeKey = nextKey
        )
    }

    private suspend fun buildNamePhoneDirectory(limit: Int): Map<String, String> {
        val rows = dao.getNamedCounterparties(limit)
        return CounterpartyNameLinker.buildPhoneDirectory(
            names = rows.map { it.counterpartyName },
            phones = rows.map { it.counterpartyPhone }
        )
    }

    private suspend fun enrichSingleFromDirectory(tx: MpesaTransaction): MpesaTransaction {
        if (!tx.counterpartyPhone.isNullOrBlank()) return tx
        val directory = buildNamePhoneDirectory(NAME_LINK_SCAN_LIMIT)
        return CounterpartyNameLinker.enrich(tx, directory)
    }

    /**
     * One-time cleanup of rows that are not money confirmation SMS.
     * Manual/synthetic codes are kept. Does not wipe the database or touch
     * confirmation rows. Only forces a re-scan when something was actually removed.
     */
    suspend fun purgeNonConfirmationsIfNeeded(): Int = withContext(Dispatchers.IO) {
        if (securePreferences.confirmationFilterPurgeDone) return@withContext 0
        val removed = purgeNonConfirmations()
        securePreferences.confirmationFilterPurgeDone = true
        if (removed > 0) {
            // Only re-import when we deleted junk — leave smsBackfillDone alone if
            // nothing changed so updates do not thrash the inbox.
            securePreferences.smsBackfillDone = false
        }
        removed
    }

    private suspend fun purgeNonConfirmations(): Int = withContext(Dispatchers.IO) {
        val doomed = dao.getAllForPurge()
            .filter { row ->
                val code = row.code
                if (code.startsWith("MANUAL-") ||
                    code.startsWith("PROBE") ||
                    code.startsWith("DEMO")
                ) {
                    return@filter false
                }
                !ConfirmationIngestion.looksLikeStoredConfirmation(row.source, row.rawBody)
            }
            .map { it.id }
        if (doomed.isEmpty()) return@withContext 0
        doomed.chunked(200).forEach { chunk -> dao.deleteByIds(chunk) }
        doomed.size
    }

    companion object {
        const val LIST_LIMIT = 80
        const val HOME_LIST_LIMIT = 250
        /** Cap for Home typeahead so search stays scrollable and cheap. */
        const val HOME_SEARCH_LIMIT = 80
        /** Ignore 1-char queries — too many hits, not enough intent. */
        const val HOME_SEARCH_MIN_CHARS = 2
        const val SEND_SCAN_LIMIT = 250
        /** Enough recent sends for fee band + this-month counts without the full wallet. */
        const val SEND_HISTORY_LIMIT = 120
        const val NAME_LINK_SCAN_LIMIT = 500

        internal fun consolidateSendContacts(rows: List<TransactionEntity>): List<SendContact> {
            // rows are newest-first; first hit per phone is the latest send.
            data class Acc(
                val transactionId: Long,
                var name: String?,
                val phone: String,
                val normalizedPhone: String,
                var count: Int,
                val lastSentMillis: Long
            )
            val byPhone = LinkedHashMap<String, Acc>()
            for (row in rows) {
                val normalized = UssdMenuBuilder.normalizePhoneNumber(row.counterpartyPhone)
                    ?: continue
                val phone = row.counterpartyPhone?.trim().orEmpty()
                if (phone.isEmpty()) continue
                val name = row.counterpartyName?.trim()?.takeIf { it.isNotEmpty() }
                val existing = byPhone[normalized]
                if (existing == null) {
                    byPhone[normalized] = Acc(
                        transactionId = row.id,
                        name = name,
                        phone = phone,
                        normalizedPhone = normalized,
                        count = 1,
                        lastSentMillis = row.timestampMillis
                    )
                } else {
                    existing.count += 1
                    if (existing.name.isNullOrBlank() && !name.isNullOrBlank()) {
                        existing.name = name
                    }
                }
            }
            return byPhone.values
                .sortedWith(
                    compareByDescending<Acc> { it.count }
                        .thenByDescending { it.lastSentMillis }
                )
                .map { acc ->
                    SendContact(
                        transactionId = acc.transactionId,
                        name = acc.name,
                        phone = acc.phone,
                        normalizedPhone = acc.normalizedPhone,
                        sendCount = acc.count,
                        lastSentMillis = acc.lastSentMillis
                    )
                }
        }
    }
}
