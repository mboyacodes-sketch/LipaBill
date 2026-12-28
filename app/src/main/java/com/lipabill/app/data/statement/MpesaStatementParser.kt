package com.lipabill.app.data.statement

import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * One completed row of a Safaricom M-PESA statement, ready for the ledger.
 * Fees that shared a receipt are already folded into [MpesaTransaction.cost].
 */
data class StatementImport(
    val transactions: List<MpesaTransaction> = emptyList(),
    val failedSkipped: Int = 0,
    val feesMerged: Int = 0
)

/**
 * Reads Safaricom M-PESA statement text (as extracted from the PDF) into ledger rows.
 * Built from the published column layout. PDF viewers wrap lines, so a row is found
 * by its receipt and timestamp, not by its position on the page.
 */
object MpesaStatementParser {
    private val nairobi = ZoneId.of("Africa/Nairobi")
    private val dateWithSeconds = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val dateWithMinutes = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private val rowStart = Regex(
        """\b([A-Z0-9]{10})\s+(\d{4}-\d{2}-\d{2})\s+(\d{2}:\d{2}(?::\d{2})?)\s+"""
    )
    private val statusThenAmounts = Regex(
        """\s(Completed|Failed|Reversed|Cancelled|Declined|Pending|Expired)\s+((?:-?[\d,]+\.\d{2}\s*){1,3})"""
    )
    private val amountToken = Regex("""-?[\d,]+\.\d{2}""")
    private val partyLead = Regex("""(?i)\b(?:to|from|till)\b\s+""")
    private val partyTail = Regex(
        """(?i)\s+acc(?:ount)?\.?\s*.*$|\s+via\s+api.*$|\s+original conversation.*$"""
    )
    private val phoneLead = Regex("""^\+?[\d*]{9,13}""")
    private val phoneDrop = Regex("""^\+?[\d*]+\s*-?\s*""")

    fun looksLikeStatement(text: String): Boolean {
        val lower = text.lowercase()
        return (lower.contains("m-pesa") || lower.contains("mpesa")) &&
            (lower.contains("receipt no") || lower.contains("completion time") || lower.contains("detailed statement"))
    }

    fun parse(text: String): StatementImport = transactions(rows(text))

    fun rows(text: String): List<StatementRow> {
        val flat = text.replace("\r", " ").replace("\n", " ").replace(Regex("""\s+"""), " ")
        val starts = rowStart.findAll(flat).toList()
        val rows = ArrayList<StatementRow>(starts.size)
        for ((index, start) in starts.withIndex()) {
            val end = if (index + 1 < starts.size) starts[index + 1].range.first else flat.length
            val chunk = flat.substring(start.range.first, end)
            val receipt = start.groupValues[1]
            val day = start.groupValues[2]
            val time = start.groupValues[3]
            val whenMillis = completionMillis(day, time) ?: continue
            val tail = statusThenAmounts.find(chunk) ?: continue
            val status = tail.groupValues[1]
            val amountsText = tail.groupValues[2]
            val headerEnd = rowStart.find(chunk)?.range?.last?.plus(1) ?: 0
            val details = chunk.substring(headerEnd, tail.range.first).trim()
            val values = amountToken.findAll(amountsText).map { parseSigned(it.value) }.toList()
            if (values.size < 2 || values.any { it == null }) continue
            val numbers = values.filterNotNull()
            val balance = numbers.last()
            val movement = numbers.dropLast(1)
            val signed: Double?
            val unsigned: Double
            if (movement.size >= 2) {
                val paidIn = kotlin.math.abs(movement[0])
                val withdrawn = kotlin.math.abs(movement[1])
                signed = if (paidIn > 0.0) paidIn else -withdrawn
                unsigned = if (paidIn > 0.0) paidIn else withdrawn
            } else {
                unsigned = kotlin.math.abs(movement[0])
                signed = if (movement[0] < 0.0) movement[0] else null
            }
            if (unsigned <= 0.0) continue
            rows.add(
                StatementRow(
                    receipt = receipt,
                    completedAtMillis = whenMillis,
                    details = details,
                    status = status,
                    signedAmount = signed,
                    unsignedAmount = unsigned,
                    balance = balance
                )
            )
        }
        return rows
    }

    private fun transactions(rows: List<StatementRow>): StatementImport {
        val completed = rows.filter { it.status.equals("Completed", ignoreCase = true) }
        val fees = HashMap<String, Double>()
        val main = ArrayList<StatementRow>()
        var feesMerged = 0
        for (row in completed) {
            if (isCharge(row.details)) {
                fees[row.receipt] = (fees[row.receipt] ?: 0.0) + row.unsignedAmount
                feesMerged += 1
            } else {
                main.add(row)
            }
        }
        val seen = HashSet<String>()
        val built = main.sortedBy { it.completedAtMillis }.mapNotNull { row ->
            val reading = classify(row.details)
            // Payment and Fuliza draw share a receipt; keep both legs.
            val family = if (reading.type == TransactionType.FULIZA) "FULIZA" else "WALLET"
            if (!seen.add("${row.receipt}:$family")) return@mapNotNull null
            MpesaTransaction(
                code = row.receipt,
                type = reading.type,
                amount = row.unsignedAmount,
                counterpartyName = reading.name,
                counterpartyPhone = reading.phone,
                timestampMillis = row.completedAtMillis,
                balance = row.balance,
                cost = if (reading.type == TransactionType.FULIZA) null else fees[row.receipt],
                rawBody = "${row.receipt} ${row.details}",
                source = MoneySource.MPESA
            )
        }
        return StatementImport(
            transactions = built.asReversed(),
            failedSkipped = rows.size - completed.size,
            feesMerged = feesMerged
        )
    }

    fun isCharge(details: String): Boolean {
        val lower = details.lowercase()
        return lower.endsWith(" charge") || lower.contains(" charge ") || lower.startsWith("charge") ||
            lower.contains("transaction cost")
    }

    fun classify(details: String): Reading {
        val lower = details.lowercase()
        val type = when {
            lower.contains("reversal") -> TransactionType.REVERSED
            lower.contains("overdraft of credit party") || lower.contains("od loan") ||
                lower.contains("fuliza") || lower.contains("overdraw") -> TransactionType.FULIZA
            lower.contains("m-shwari") || lower.contains("mshwari") ->
                if (lower.contains("withdraw")) TransactionType.DEPOSIT else TransactionType.SAVINGS
            lower.contains("airtime") || lower.contains("recharge for customer") -> TransactionType.AIRTIME
            lower.contains("withdrawal") || lower.contains("withdraw") -> TransactionType.WITHDRAW
            lower.contains("deposit of funds") || lower.contains("deposit") -> TransactionType.DEPOSIT
            lower.contains("pay bill") || lower.contains("paybill") -> TransactionType.PAYBILL
            lower.contains("small business") || lower.contains("pochi") -> TransactionType.POCHI
            lower.contains("merchant payment") || lower.contains("buy goods") ||
                lower.contains("till") -> TransactionType.BUY_GOODS
            lower.contains("received") || lower.contains("business payment from") ||
                lower.contains("from") -> TransactionType.RECEIVED
            lower.contains("transfer to") || lower.contains("send money") ||
                lower.contains(" to ") -> TransactionType.SENT
            else -> TransactionType.UNKNOWN
        }
        return when (type) {
            TransactionType.AIRTIME -> Reading(type, "Airtime", null)
            TransactionType.SAVINGS, TransactionType.DEPOSIT ->
                if (lower.contains("shwari")) Reading(type, "M-Shwari", null) else party(details, type)
            TransactionType.FULIZA -> Reading(type, "Fuliza M-PESA", null)
            else -> party(details, type)
        }
    }

    private fun party(details: String, type: TransactionType): Reading {
        var text = details
        partyLead.find(text)?.let { text = text.substring(it.range.last + 1) }
        text = partyTail.replace(text, "")
        var phone: String? = null
        phoneLead.find(text)?.let { match ->
            val token = match.value
            val digits = token.count { it.isDigit() }
            if (digits >= 6 && (token.contains('*') || token.length >= 10)) phone = token
        }
        text = phoneDrop.replace(text, "").trim(' ', '-', '.', ',')
        return Reading(type, text.ifEmpty { null }, phone)
    }

    private fun completionMillis(day: String, time: String): Long? = runCatching {
        val formatter = if (time.length > 5) dateWithSeconds else dateWithMinutes
        LocalDateTime.parse("$day $time", formatter).atZone(nairobi).toInstant().toEpochMilli()
    }.getOrNull()

    private fun parseSigned(raw: String): Double? {
        val negative = raw.startsWith("-")
        val value = raw.removePrefix("-").replace(",", "").toDoubleOrNull() ?: return null
        return if (negative) -value else value
    }
}

data class StatementRow(
    val receipt: String,
    val completedAtMillis: Long,
    val details: String,
    val status: String,
    val signedAmount: Double?,
    val unsignedAmount: Double,
    val balance: Double?
)

data class Reading(val type: TransactionType, val name: String?, val phone: String?)
