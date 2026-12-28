package com.lipabill.app.data.statement

import com.lipabill.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same published Safaricom layout the iOS parser is tested against. Bodies are fabricated. */
class MpesaStatementParserTest {
    private val statementText = """
    M-PESA STATEMENT
    Customer Name: JANE DOE Mobile Number: 0712345678 Email Address: jane@example.com
    Statement Period: 01 Nov 2026 - 30 Nov 2026 Request Date: 01 Dec 2026
    SUMMARY
    TRANSACTION TYPE PAID IN PAID OUT
    SEND MONEY 0.00 1,500.00
    RECEIVED MONEY 25,000.00 0.00
    DETAILED STATEMENT
    Receipt No. Completion Time Details Transaction Status Paid In Withdrawn Balance
    SKA9B8C7D6 2026-11-29 20:00:12 Pay Bill Online to 888880 - KPLC PREPAID Acc.
    37188112233 Completed -2,000.00 21,431.00
    SKA9B8C7D6 2026-11-29 20:00:12 Pay Bill Charge Completed -0.00 21,431.00
    SKB1C2D3E4 2026-11-28 13:15:40 Merchant Payment Online to 512345 - JAVA HOUSE KIMATHI Completed -350.00 23,431.00
    SKC5D6E7F8 2026-11-27 18:02:05 Customer Transfer to 2547******432 - JANE WANJIKU Completed -1,500.00 23,781.00
    SKC5D6E7F8 2026-11-27 18:02:05 Customer Transfer of Funds Charge Completed -22.00 25,281.00
    SKD9E8F7G6 2026-11-26 09:00:00 Customer Withdrawal At Agent Till 123456 - QUICK AGENT SHOP Completed -2,000.00 25,303.00
    SKD9E8F7G6 2026-11-26 09:00:00 Withdrawal Charge Completed -29.00 27,303.00
    SKE1F2G3H4 2026-11-25 07:30:00 Customer Transfer to 2547******999 - PETER Failed -5,000.00 27,332.00
    SKF5G6H7J8 2026-11-25 08:45:21 Funds received from 2547******123 - JOHN KAMAU Completed 25,000.00 27,332.00
    SKG9H8J7K6 2026-11-24 10:10:10 Recharge for Customer Completed -100.00 2,332.00
    SKH1J2K3L4 2026-11-23 12:00:00 Customer Payment to Small Business to 2547******111 - MAMA MBOGA Completed -150.00 2,432.00
    SKJ5K6L7M8 2026-11-22 16:20:00 OverDraft of Credit Party Completed 300.00 2,582.00
    Page 1 of 1
    Disclaimer: This record is produced for your information only.
    """.trimIndent()

    @Test
    fun readsEveryCompletedRowWithFeesMerged() {
        val result = MpesaStatementParser.parse(statementText)
        assertEquals(8, result.transactions.size)
        assertEquals(1, result.failedSkipped)
        assertEquals(2, result.feesMerged)

        fun row(code: String) = result.transactions.firstOrNull { it.code == code }

        val paybill = row("SKA9B8C7D6")
        assertEquals(TransactionType.PAYBILL, paybill?.type)
        assertEquals("KPLC PREPAID", paybill?.counterpartyName)
        assertEquals(2_000.0, paybill?.amount)
        assertEquals(21_431.0, paybill?.balance)

        val sent = row("SKC5D6E7F8")
        assertEquals(TransactionType.SENT, sent?.type)
        assertEquals(22.0, sent?.cost)
        assertEquals("JANE WANJIKU", sent?.counterpartyName)

        assertEquals(TransactionType.BUY_GOODS, row("SKB1C2D3E4")?.type)
        assertEquals("JAVA HOUSE KIMATHI", row("SKB1C2D3E4")?.counterpartyName)
        assertEquals(TransactionType.WITHDRAW, row("SKD9E8F7G6")?.type)
        assertEquals(29.0, row("SKD9E8F7G6")?.cost)
        assertEquals(TransactionType.RECEIVED, row("SKF5G6H7J8")?.type)
        assertEquals(TransactionType.AIRTIME, row("SKG9H8J7K6")?.type)
        assertEquals(TransactionType.POCHI, row("SKH1J2K3L4")?.type)
        assertEquals(TransactionType.FULIZA, row("SKJ5K6L7M8")?.type)
        assertNull(row("SKE1F2G3H4"))

        val moneyIn = result.transactions.filter {
            it.type == TransactionType.RECEIVED || it.type == TransactionType.DEPOSIT ||
                it.type == TransactionType.REVERSED
        }.sumOf { it.amount ?: 0.0 }
        val moneyOut = result.transactions.filter { it.type.isOutgoing() }.sumOf { it.amount ?: 0.0 }
        assertEquals(25_000.0, moneyIn, 0.001)
        assertEquals(6_100.0, moneyOut, 0.001)
        assertEquals("SKA9B8C7D6", result.transactions.first().code)
    }

    @Test
    fun payment_and_fuliza_draw_sharing_a_receipt_are_both_kept() {
        val text = """
            M-PESA STATEMENT
            Receipt No. Completion Time Details Transaction Status Paid In Withdrawn Balance
            TJ00SAMPLE 2026-09-16 12:41:00 Customer Transfer to MAMA NJERI KIOSK Completed -850.00 0.00
            TJ00SAMPLE 2026-09-16 12:41:00 Customer Transfer of Funds Charge Completed -13.00 0.00
            TJ00SAMPLE 2026-09-16 12:41:01 OverDraft of Credit Party Completed 463.00 0.00
        """.trimIndent()
        val result = MpesaStatementParser.parse(text)
        assertEquals(2, result.transactions.size)
        val payment = result.transactions.first { it.type != TransactionType.FULIZA }
        val draw = result.transactions.first { it.type == TransactionType.FULIZA }
        assertEquals("TJ00SAMPLE", payment.code)
        assertEquals("TJ00SAMPLE", draw.code)
        assertEquals(0.0, payment.balance!!, 0.001)
        assertEquals(13.0, payment.cost!!, 0.001)
        assertEquals(null, draw.cost)
    }

    @Test
    fun recognisesStatementsAndRejectsOtherPdfText() {
        assertTrue(MpesaStatementParser.looksLikeStatement(statementText))
        assertFalse(MpesaStatementParser.looksLikeStatement("Invoice #123 Total due KES 4,000.00"))
    }
}
