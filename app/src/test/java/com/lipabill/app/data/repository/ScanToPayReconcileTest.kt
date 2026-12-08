package com.lipabill.app.data.repository

import androidx.room.Room
import com.lipabill.app.data.local.AppDatabase
import com.lipabill.app.data.local.entity.PendingOrigin
import com.lipabill.app.data.local.entity.TransactionEntity
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.PaidVia
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.pay.ScanPayHandoff
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Scan to Pay: pending QR dial → matching SMS gets tagged; history lookup by till. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ScanToPayReconcileTest {

    private lateinit var db: AppDatabase
    private lateinit var directory: MerchantDirectory

    @Before
    fun open() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        directory = MerchantDirectory(db.merchantDao(), MerchantSnapshotStore(context))
        ScanPayHandoff.clear()
    }

    @After
    fun close() {
        db.close()
        ScanPayHandoff.clear()
    }

    private fun dial(type: TransactionType, id: String) = MpesaTransaction(
        code = "",
        type = type,
        amount = 350.0,
        counterpartyName = null,
        counterpartyPhone = id,
        timestampMillis = System.currentTimeMillis(),
        balance = null,
        cost = null,
        rawBody = ""
    )

    private fun sms(at: Long, amount: Double = 350.0, name: String = "PREMIER 001 CAFE") = MpesaTransaction(
        code = "TLA1B2C3D4",
        type = TransactionType.BUY_GOODS,
        amount = amount,
        counterpartyName = name,
        counterpartyPhone = null,
        timestampMillis = at,
        balance = 1000.0,
        cost = 0.0,
        rawBody = "TLA1B2C3D4 Confirmed. Ksh350.00 paid to $name."
    )

    @Test
    fun qr_dial_then_matching_sms_is_tagged_scan_to_pay() = runBlocking {
        directory.rememberOutgoing(dial(TransactionType.BUY_GOODS, "4992342"), 350.0, PendingOrigin.QR)
        val out = directory.enrichIncomingSms(sms(System.currentTimeMillis()))
        assertEquals(PaidVia.SCAN_TO_PAY, out.paidVia)
        assertEquals("4992342", out.counterpartyPhone)
    }

    @Test
    fun ordinary_dial_is_not_tagged() = runBlocking {
        directory.rememberOutgoing(dial(TransactionType.BUY_GOODS, "4992342"), 350.0)
        assertNull(directory.enrichIncomingSms(sms(System.currentTimeMillis())).paidVia)
    }

    @Test
    fun sms_more_than_ten_minutes_after_dial_is_linked_but_not_tagged() = runBlocking {
        directory.rememberOutgoing(dial(TransactionType.BUY_GOODS, "4992342"), 350.0, PendingOrigin.QR)
        val late = System.currentTimeMillis() + MerchantDirectory.QR_MATCH_WINDOW_MS + 60_000
        val out = directory.enrichIncomingSms(sms(late))
        assertNull(out.paidVia)
        assertEquals("4992342", out.counterpartyPhone)
    }

    @Test
    fun different_amount_is_not_matched() = runBlocking {
        directory.rememberOutgoing(dial(TransactionType.BUY_GOODS, "4992342"), 350.0, PendingOrigin.QR)
        assertNull(directory.enrichIncomingSms(sms(System.currentTimeMillis(), amount = 400.0)).paidVia)
    }

    @Test
    fun paid_via_survives_the_database() = runBlocking {
        val tagged = sms(System.currentTimeMillis()).copy(paidVia = PaidVia.SCAN_TO_PAY)
        val id = db.transactionDao().insertIgnore(TransactionEntity.fromDomain(tagged))
        assertTrue(id > 0)
        val all = db.query("SELECT paidVia FROM transactions", null)
        all.use {
            assertTrue(it.moveToFirst())
            assertEquals(PaidVia.SCAN_TO_PAY, it.getString(0))
        }
    }

    @Test
    fun history_counts_by_dialed_till_and_by_learned_name() = runBlocking {
        val dao = db.transactionDao()
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        // Dialed through LipaBill: number stored.
        dao.insertIgnore(TransactionEntity.fromDomain(sms(now - 3 * day, 200.0).copy(code = "A1", counterpartyPhone = "4992342")))
        // Plain SMS rows that only carry the business name.
        dao.insertIgnore(TransactionEntity.fromDomain(sms(now - 2 * day, 300.0).copy(code = "A2")))
        dao.insertIgnore(TransactionEntity.fromDomain(sms(now - day, 350.0, name = "Premier 001 Cafe ").copy(code = "A3")))
        // Someone else.
        dao.insertIgnore(TransactionEntity.fromDomain(sms(now, 999.0, name = "OTHER SHOP").copy(code = "A4")))

        val byNumberOnly = dao.paidHistory(TransactionType.BUY_GOODS, "4992342", null, emptyList())
        assertEquals(1, byNumberOnly.count)

        val withName = dao.paidHistory(
            TransactionType.BUY_GOODS, "4992342", null, listOf("PREMIER 001 CAFE")
        )
        assertEquals(3, withName.count)
        assertEquals(350.0, withName.lastAmount!!, 0.001)
        assertEquals(now - day, withName.lastAtMillis)

        val none = dao.paidHistory(TransactionType.BUY_GOODS, "1111111", null, emptyList())
        assertEquals(0, none.count)
        assertNull(none.lastAtMillis)
    }

    @Test
    fun handoff_only_counts_when_number_and_amount_are_unchanged() {
        ScanPayHandoff.arm(TransactionType.BUY_GOODS, "4992342", 350.0)
        assertFalse(ScanPayHandoff.consumeIfMatches(dial(TransactionType.BUY_GOODS, "4992343"), 350.0))
        assertFalse(ScanPayHandoff.consumeIfMatches(dial(TransactionType.BUY_GOODS, "4992342"), 400.0))
        assertFalse(ScanPayHandoff.consumeIfMatches(dial(TransactionType.PAYBILL, "4992342"), 350.0))
        assertTrue(ScanPayHandoff.consumeIfMatches(dial(TransactionType.BUY_GOODS, "4992342"), 350.0))
        // Used once.
        assertFalse(ScanPayHandoff.consumeIfMatches(dial(TransactionType.BUY_GOODS, "4992342"), 350.0))
    }

    @Test
    fun handoff_matches_phone_in_either_format_and_expires() {
        ScanPayHandoff.arm(TransactionType.SENT, "254712345678", 100.0)
        assertTrue(ScanPayHandoff.consumeIfMatches(dial(TransactionType.SENT, "0712345678"), 100.0))

        ScanPayHandoff.arm(TransactionType.SENT, "0712345678", 100.0, nowMillis = 0L)
        assertFalse(
            ScanPayHandoff.consumeIfMatches(
                dial(TransactionType.SENT, "0712345678"), 100.0, nowMillis = ScanPayHandoff.TTL_MS + 1
            )
        )
    }
}
