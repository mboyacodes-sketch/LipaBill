package com.lipabill.app.data.sms

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.ussd.PaymentWallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ethiopia reads texts only (no Send / Pay). Sample wording follows public telebirr and
 * M-PESA Ethiopia receipts; replace with real texts once we have some.
 */
class EthiopiaIngestionTest {

    private val ts = 1_700_000_000_000L
    private val et = AppRegion.ETHIOPIA

    private val telebirrSent =
        "Dear Abebe \nYou have transferred ETB 500.00 to Kebede Alemu (2519****5678) on " +
            "12/05/2026 14:22:10. Your transaction number is CEL4ABCD12. The service fee is ETB 0.87 " +
            "and 15% VAT on the service fee is ETB 0.13. Your current E-Money Account balance is " +
            "ETB 1,234.56. To download your payment information please click this link: " +
            "https://transactioninfo.ethiotelecom.et/receipt/CEL4ABCD12.\n\nThank you for using telebirr\nEthio telecom"

    private val telebirrReceived =
        "Dear Abebe \nYou have received ETB 1,000.00 from Kebede Alemu(2519****5678) on " +
            "12/05/2026 09:10:11. Your transaction number is CEL1XYZ789. Your current E-Money Account " +
            "balance is ETB 2,234.56.\nThank you for using telebirr\nEthio telecom"

    private val telebirrMerchant =
        "Dear Abebe \nYou have paid ETB 250.00 for goods purchased from 512345 - Shoa Supermarket on " +
            "13/05/2026 18:01:02. Your transaction number is CEM2QWE345. The service fee is ETB 0.00. " +
            "Your current E-Money Account balance is ETB 984.56.\nThank you for using telebirr"

    private val mpesaEtSent =
        "SBK1ABC2DE Confirmed. ETB 100.00 sent to ABEBE KEBEDE 251712345678 on 5/6/26 at 10:15 AM. " +
            "New M-PESA balance is ETB 900.00. Transaction cost, ETB 0.00."

    private val cbeDebit =
        "Dear Abebe your Account 1*****5678 has been debited with ETB 2,000.00. " +
            "Your Current Balance is ETB 12,345.67. Thank you for Banking with CBE!"

    @Test
    fun ethiopia_is_a_text_only_country() {
        assertEquals(et, AppRegion.fromIso("ET"))
        assertEquals(et, AppRegion.fromMccOrNull(636))
        assertEquals("ETB", et.currencyCode)
        assertFalse(et.canSendPay)
        assertFalse(et.hasFuliza)
        assertTrue(PaymentWallet.forRegion(et).isEmpty())
    }

    @Test
    fun telebirr_short_code_only_counts_in_ethiopia() {
        assertEquals(MoneySource.TELEBIRR, MoneySource.fromSender("127", et))
        assertNull(MoneySource.fromSender("127", AppRegion.KENYA))
        assertEquals(MoneySource.CBE, MoneySource.fromSender("CBE", et))
        assertNull(MoneySource.fromSender("CBE", AppRegion.KENYA))
    }

    @Test
    fun birr_amounts_are_recognised_but_not_words_that_contain_br() {
        assertTrue(et.matchesCurrency("You have received ETB 1,000.00"))
        assertTrue(et.matchesCurrency("Birr 100.00 sent to"))
        assertTrue(et.matchesCurrency("Br 50 paid"))
        assertFalse(et.matchesCurrency("Visit the library 24 hours"))
        assertFalse(et.matchesCurrency("Acc nbr 123456"))
    }

    @Test
    fun telebirr_send_is_read() {
        val tx = ConfirmationIngestion.acceptAndParse("127", telebirrSent, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(MoneySource.TELEBIRR, tx.source)
        assertEquals(TransactionType.SENT, tx.type)
        assertEquals(500.0, tx.amount!!, 0.001)
        assertEquals("CEL4ABCD12", tx.code)
        assertEquals(1234.56, tx.balance!!, 0.001)
        assertEquals(0.87, tx.cost!!, 0.001)
        assertEquals("Kebede Alemu", tx.counterpartyName)
    }

    @Test
    fun telebirr_receive_is_read() {
        val tx = ConfirmationIngestion.acceptAndParse("127", telebirrReceived, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(TransactionType.RECEIVED, tx.type)
        assertEquals(1000.0, tx.amount!!, 0.001)
        assertEquals("CEL1XYZ789", tx.code)
        assertEquals(2234.56, tx.balance!!, 0.001)
        assertEquals("Kebede Alemu", tx.counterpartyName)
    }

    @Test
    fun telebirr_shop_payment_is_read() {
        val tx = ConfirmationIngestion.acceptAndParse("127", telebirrMerchant, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(TransactionType.BUY_GOODS, tx.type)
        assertEquals(250.0, tx.amount!!, 0.001)
        assertEquals("CEM2QWE345", tx.code)
        assertEquals("Shoa Supermarket", tx.counterpartyName)
        assertEquals("512345", tx.counterpartyPhone)
    }

    @Test
    fun mpesa_ethiopia_uses_the_general_reader_not_kenya() {
        val tx = ConfirmationIngestion.acceptAndParse("M-PESA", mpesaEtSent, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(MoneySource.MPESA, tx.source)
        assertEquals(TransactionType.SENT, tx.type)
        assertEquals(100.0, tx.amount!!, 0.001)
        assertEquals("SBK1ABC2DE", tx.code)
        assertEquals(900.0, tx.balance!!, 0.001)
        assertEquals("ABEBE KEBEDE", tx.counterpartyName)
        assertEquals("251712345678", tx.counterpartyPhone)
    }

    @Test
    fun cbe_debit_is_read() {
        val tx = ConfirmationIngestion.acceptAndParse("CBE", cbeDebit, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(MoneySource.CBE, tx.source)
        assertEquals(TransactionType.SENT, tx.type)
        assertEquals(2000.0, tx.amount!!, 0.001)
        assertEquals(12345.67, tx.balance!!, 0.001)
    }

    private val zemenDebit =
        "Dear Customer, your account 103****1234 has been debited with ETB 5,000.00 on 09-Dec-2026. " +
            "Ref: FT26AB00CD003333. Available Balance: ETB 12,450.00. View receipt: https://zemenbank.com"

    @Test
    fun zemen_bank_is_an_ethiopian_source() {
        for (sender in listOf("ZEMEN", "ZemenBank", "Zemen Bank", "ZEMEN-BANK")) {
            assertEquals(sender, MoneySource.ZEMEN, MoneySource.fromSender(sender, et))
        }
        assertNull(MoneySource.fromSender("ZemenBank", AppRegion.KENYA))
        assertTrue(MoneySource.ZEMEN in et.sources)
    }

    @Test
    fun zemen_debit_is_read() {
        val tx = ConfirmationIngestion.acceptAndParse("ZemenBank", zemenDebit, ts, et)
        assertNotNull(tx)
        tx!!
        assertEquals(MoneySource.ZEMEN, tx.source)
        assertEquals(5000.0, tx.amount!!, 0.001)
        assertEquals(12450.0, tx.balance!!, 0.001)
        assertEquals("FT26AB00CD003333", tx.code)
        assertTrue(tx.type.isOutgoing())
    }

    @Test
    fun kenya_texts_are_ignored_in_ethiopia() {
        val kenya = "THX7K2LM9P Confirmed. Ksh1,500.00 sent to JOHN KAMAU 254712345678 on 15/3/24 at 2:15 PM. " +
            "New M-PESA balance is Ksh12,450.50. Transaction cost, Ksh23.00."
        assertNull(ConfirmationIngestion.acceptAndParse("MPESA", kenya, ts, et))
    }

    @Test
    fun telebirr_promos_and_codes_are_ignored() {
        assertNull(
            ConfirmationIngestion.acceptAndParse(
                "127",
                "Your telebirr verification code is 482913. Do not share this code.",
                ts,
                et
            )
        )
        assertNull(
            ConfirmationIngestion.acceptAndParse(
                "127",
                "Get 20% bonus! Dial *127# to buy packages with telebirr from ETB 10.",
                ts,
                et
            )
        )
    }
}
