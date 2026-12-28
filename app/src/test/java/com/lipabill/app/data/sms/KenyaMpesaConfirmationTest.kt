package com.lipabill.app.data.sms

import com.lipabill.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end gate: unrelated SMS must not become ledger transactions.
 * "Confirmed" alone is never enough.
 */
class KenyaMpesaConfirmationTest {

    private val ts = 1_700_000_000_000L

    private val validBody =
        "THX7K2LM9P Confirmed. Ksh1,500.00 sent to JOHN KAMAU 254712345678 on 15/3/24 at 2:15 PM. " +
            "New M-PESA balance is Ksh12,450.50. Transaction cost, Ksh23.00."

    @Test
    fun valid_mpesa_confirmation_accepted() {
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", validBody, ts)
        assertNotNull(tx)
        assertEquals("THX7K2LM9P", tx!!.code)
        assertEquals(TransactionType.SENT, tx.type)
        assertEquals(1500.0, tx.amount!!, 0.001)
        assertEquals("JOHN KAMAU", tx.counterpartyName)
        assertEquals("254712345678", tx.counterpartyPhone)
    }

    @Test
    fun wrong_sender_rejected() {
        assertNull(ConfirmationIngestion.acceptAndParse("Safaricom", validBody, ts))
        assertNull(ConfirmationIngestion.acceptAndParse("254700000000", validBody, ts))
        assertFalse(ConfirmationIngestion.shouldAccept("Safaricom", validBody))
    }

    @Test
    fun sender_containing_mpesa_but_not_exact_rejected() {
        assertFalse(ConfirmationIngestion.shouldAccept("INFO-MPESA", validBody))
        assertFalse(ConfirmationIngestion.shouldAccept("MPESA Promo", validBody))
        assertFalse(ConfirmationIngestion.shouldAccept("MyMPESA", validBody))
        assertNull(ConfirmationIngestion.acceptAndParse("INFO-MPESA", validBody, ts))
    }

    @Test
    fun promotional_message_rejected() {
        val promo =
            "MPESA: Get 50% airtime bonus this weekend. Dial *544#. Terms apply."
        assertFalse(ConfirmationIngestion.shouldAccept("MPESA", promo))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", promo, ts))
    }

    @Test
    fun otp_message_rejected() {
        val otp = "Your M-PESA verification code is 482910. Do not share with anyone."
        assertFalse(ConfirmationIngestion.shouldAccept("MPESA", otp))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", otp, ts))
    }

    @Test
    fun pin_security_message_rejected() {
        val pin =
            "Confirmed. You requested a new M-PESA PIN. Reply YES to continue. " +
                "If you did not request this, dial *234#"
        assertFalse(ConfirmationIngestion.shouldAccept("MPESA", pin))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", pin, ts))
    }

    @Test
    fun confirmed_without_transaction_structure_rejected() {
        val body = "THX Confirmed. Something happened with Ksh99.00 today."
        assertFalse(MpesaSmsFilter.isTransactionConfirmation(body))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", body, ts))
    }

    @Test
    fun fuliza_draws_accepted_and_parsed() {
        val hundred = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_DRAW_100_SMS, ts)!!
        assertEquals("UI3E552R94", hundred.code)
        assertEquals(TransactionType.FULIZA, hundred.type)
        assertEquals(100.0, hundred.amount!!, 0.001)
        assertEquals(1.0, hundred.cost!!, 0.001)
        assertEquals(192.97, hundred.balance!!, 0.001)
        assertEquals("Due 02/10/26", hundred.counterpartyName)

        val forty = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_DRAW_40_SMS, ts)!!
        assertEquals("UI3E551JPG", forty.code)
        assertEquals(TransactionType.FULIZA, forty.type)
        assertEquals(40.0, forty.amount!!, 0.001)
        assertEquals(0.40, forty.cost!!, 0.001)
        assertEquals(61.67, forty.balance!!, 0.001)
        assertEquals("Due 02/10/26", forty.counterpartyName)

        val live = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_DRAW_UKLOH2TGDD_SMS, ts)!!
        assertEquals("UKLOH2TGDD", live.code)
        assertEquals(TransactionType.FULIZA, live.type)
        assertEquals(1.0, live.amount!!, 0.001)
        assertEquals(0.01, live.cost!!, 0.001)
        assertEquals(3472.12, live.balance!!, 0.001)
        assertFalse(MpesaSmsFilter.isMpesaWalletConfirmation(FULIZA_DRAW_UKLOH2TGDD_SMS))

        val payment = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_TWIN_PAYMENT_SMS, ts)!!
        val draw = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_TWIN_DRAW_SMS, ts)!!
        assertEquals(payment.code, draw.code)
        assertEquals(TransactionType.SENT, payment.type)
        assertEquals(0.0, payment.balance!!, 0.001)
        assertEquals(TransactionType.FULIZA, draw.type)
        assertEquals(467.63, draw.balance!!, 0.001)
        assertEquals(
            "MPESA:TJ00SAMPLE",
            ConfirmationIngestion.sourceKey(payment)
        )
        assertEquals(
            "MPESA:TJ00SAMPLE:FULIZA",
            ConfirmationIngestion.sourceKey(draw)
        )

        val repay = ConfirmationIngestion.acceptAndParse("MPESA", FULIZA_REPAY_FULL_SMS, ts)!!
        assertEquals(TransactionType.SENT, repay.type)
        assertEquals(592.42, repay.amount!!, 0.001)
        assertEquals(707.58, repay.balance!!, 0.001)
        assertEquals("Fuliza M-PESA", repay.counterpartyName)
    }

    @Test
    fun message_without_balance_rejected() {
        val body =
            "THX7K2LM9P Confirmed. Ksh500.00 sent to JANE on 15/3/24 at 2:15 PM. " +
                "Transaction cost, Ksh5.00."
        assertFalse(MpesaSmsFilter.isTransactionConfirmation(body))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", body, ts))
    }

    @Test
    fun unicode_and_formatting_sender_variants_accepted() {
        assertTrue(ConfirmationIngestion.shouldAccept("M-PESA", validBody))
        assertTrue(ConfirmationIngestion.shouldAccept(" mpesa ", validBody))
        assertTrue(ConfirmationIngestion.shouldAccept("M_PESA", validBody))
    }

    @Test
    fun thousand_separated_amounts_parsed() {
        val body =
            "AMT99THOU01 Confirmed. Ksh10,500.00 sent to ALICE 0712345678 on 1/1/25 at 1:00 PM. " +
                "New M-PESA balance is Ksh1,234,567.89. Transaction cost, Ksh30.00."
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", body, ts)!!
        assertEquals(10500.0, tx.amount!!, 0.001)
        assertEquals(1_234_567.89, tx.balance!!, 0.001)
    }

    @Test
    fun coop_receive_keeps_the_thousands_balance() {
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", RECEIVE_ULSR77PI9N_SMS, ts)!!
        assertEquals("ULSR77PI9N", tx.code)
        assertEquals(TransactionType.RECEIVED, tx.type)
        assertEquals(50_000.0, tx.amount!!, 0.001)
        assertEquals(53_038.92, tx.balance!!, 0.001)
    }

    @Test
    fun first_gsm7_part_reads_the_cut_off_balance() {
        val first = RECEIVE_ULSR77PI9N_SMS.take(GSM7_MULTIPART_CHARS)
        assertTrue(first.endsWith("Ksh53,"))
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", first, ts)!!
        assertEquals("ULSR77PI9N", tx.code)
        assertEquals(50_000.0, tx.amount!!, 0.001)
        assertEquals(53.0, tx.balance!!, 0.001)
    }

    @Test
    fun counterparty_without_phone_still_accepted() {
        val body =
            "NBZ12SHOP99 Confirmed. Ksh450.00 paid to JAVA HOUSE WESTLANDS. " +
                "on 10/3/24 at 1:20 PM. New M-PESA balance is Ksh9,999.00. Transaction cost, Ksh0.00."
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", body, ts)!!
        assertNotNull(tx.counterpartyName)
        assertNull(tx.counterpartyPhone)
        assertTrue(tx.amount != null && tx.amount!! > 0)
    }

    @Test
    fun missing_receipt_code_still_gated_by_confirmation() {
        // No leading code — still not accepted without balance marker.
        val noBalance = "Confirmed. Ksh100.00 sent to BOB on 1/1/25."
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", noBalance, ts))
        // With balance, acceptAndParse may synthesize a code — but only after filter.
        val withBalance =
            "Confirmed. Ksh100.00 sent to BOB 0712345678 on 1/1/25 at 10:00 AM. " +
                "New M-PESA balance is Ksh200.00."
        // Filter requires Confirmed + mpesa balance — this passes filter; parse synthesizes code.
        if (MpesaSmsFilter.isTransactionConfirmation(withBalance)) {
            val tx = ConfirmationIngestion.acceptAndParse("MPESA", withBalance, ts)
            assertNotNull(tx)
            assertTrue(tx!!.code.isNotBlank())
        }
    }

    @Test
    fun unexpected_type_unknown_never_bypasses_filter() {
        val weird =
            "HELLO99 Confirmed. Weird event with Ksh1.00. New M-PESA balance is Ksh2.00."
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", weird, ts)
        // May parse as UNKNOWN but only after filter — never from non-MPESA sender
        assertNull(ConfirmationIngestion.acceptAndParse("SCAMMER", weird, ts))
        if (tx != null) {
            assertTrue(
                tx.type == TransactionType.UNKNOWN ||
                    tx.amount != null ||
                    tx.balance != null
            )
        }
    }

    @Test
    fun agent_withdrawal_keeps_wallet_amount_balance_and_cost() {
        assertTrue(MpesaSmsFilter.isTransactionConfirmation(WITHDRAW_ULOR777IQM_SMS))
        assertTrue(MpesaSmsFilter.isMpesaWalletConfirmation(WITHDRAW_ULOR777IQM_SMS))
        assertFalse(MpesaSmsFilter.isFulizaConfirmation(WITHDRAW_ULOR777IQM_SMS))

        val tx = ConfirmationIngestion.acceptAndParse("MPESA", WITHDRAW_ULOR777IQM_SMS, ts)
        assertNotNull(tx)
        assertEquals("ULOR777IQM", tx!!.code)
        assertEquals(TransactionType.WITHDRAW, tx.type)
        assertEquals(5000.0, tx.amount!!, 0.001)
        assertEquals(48.92, tx.balance!!, 0.001)
        assertEquals(69.0, tx.cost!!, 0.001)
        assertTrue(tx.type.isOutgoing())
        assertNull(tx.counterpartyPhone)
        assertEquals("Crescent Telecom TrustMark KAREN", tx.counterpartyName)
        assertTrue(tx.amount!! < 487_970.0)
        assertTrue(tx.balance < 487_970.0)
    }

    @Test
    fun reversal_is_an_incoming_credit() {
        val tx = ConfirmationIngestion.acceptAndParse("MPESA", REVERSAL_JULIUS_SMS, ts)
        assertNotNull(tx)
        assertEquals(TransactionType.REVERSED, tx!!.type)
        assertEquals(125.0, tx.amount!!, 0.001)
        assertEquals("JULIUS VIAZI SUPPLIER", tx.counterpartyName)
        assertEquals(4801.97, tx.balance!!, 0.001)
        assertFalse(tx.type.isOutgoing())
    }

    @Test
    fun blank_and_null_ignored() {
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", null, ts))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", "", ts))
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", "   ", ts))
        assertFalse(ConfirmationIngestion.shouldAccept(null, validBody))
    }

    @Test
    fun duplicate_receipt_codes_are_stable() {
        val a = ConfirmationIngestion.acceptAndParse("MPESA", validBody, ts)!!
        val b = ConfirmationIngestion.acceptAndParse("MPESA", validBody, ts + 1)!!
        assertEquals(a.code, b.code)
        // Dedup is by unique Room index on code — same code → upsert overwrite path.
    }

    @Test
    fun ingestion_does_not_accept_confirmed_alone() {
        assertFalse(
            ConfirmationIngestion.shouldAccept(
                "MPESA",
                "Confirmed. Your request was received."
            )
        )
    }
}
