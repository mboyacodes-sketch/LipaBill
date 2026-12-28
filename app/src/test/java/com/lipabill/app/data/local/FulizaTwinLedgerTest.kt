package com.lipabill.app.data.local

import androidx.room.Room
import com.lipabill.app.data.local.entity.TransactionEntity
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.sms.FULIZA_TWIN_DRAW_SMS
import com.lipabill.app.data.sms.FULIZA_TWIN_PAYMENT_SMS
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A Fuliza draw reuses the payment receipt; both rows must stay, and Home keeps the wallet figure. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FulizaTwinLedgerTest {

    private lateinit var db: AppDatabase

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun payment_and_fuliza_draw_with_the_same_code_both_store() = runBlocking {
        val dao = db.transactionDao()
        val paymentId = dao.insertIgnore(row(TransactionType.SENT, 0.0, FULIZA_TWIN_PAYMENT_SMS, 1L))
        val drawId = dao.insertIgnore(row(TransactionType.FULIZA, 467.63, FULIZA_TWIN_DRAW_SMS, 2L))
        assertNotEquals(-1L, paymentId)
        assertNotEquals(-1L, drawId)
        assertEquals(0.0, dao.latestMpesaBalance()!!, 0.001)
        val keys = dao.allSourceCodes().toSet()
        assertEquals(setOf("MPESA:TJ00SAMPLE", "MPESA:TJ00SAMPLE:FULIZA"), keys)
    }

    @Test
    fun refreshing_the_draw_does_not_rewrite_the_wallet_balance() = runBlocking {
        val dao = db.transactionDao()
        dao.insertIgnore(row(TransactionType.SENT, 0.0, FULIZA_TWIN_PAYMENT_SMS, 1L))
        dao.insertIgnore(row(TransactionType.FULIZA, 467.63, FULIZA_TWIN_DRAW_SMS, 2L))
        dao.updateParsedFulizaByCode(
            source = MoneySource.MPESA,
            code = "TJ00SAMPLE",
            type = TransactionType.FULIZA,
            name = "Due 16/10/26",
            amount = 463.0,
            balance = 467.63,
            cost = 4.63,
            rawBody = FULIZA_TWIN_DRAW_SMS
        )
        dao.updateParsedMoneyByCode(
            source = MoneySource.MPESA,
            code = "TJ00SAMPLE",
            amount = 850.0,
            balance = 0.0,
            cost = 13.0,
            rawBody = FULIZA_TWIN_PAYMENT_SMS
        )
        assertEquals(0.0, dao.latestMpesaBalance()!!, 0.001)
        assertEquals(2, dao.count())
    }

    private fun row(
        type: TransactionType,
        balance: Double,
        body: String,
        at: Long
    ) = TransactionEntity(
        code = "TJ00SAMPLE",
        type = type,
        amount = if (type == TransactionType.FULIZA) 463.0 else 850.0,
        counterpartyName = if (type == TransactionType.FULIZA) "Due 16/10/26" else "MAMA NJERI KIOSK",
        counterpartyPhone = null,
        timestampMillis = at,
        balance = balance,
        cost = if (type == TransactionType.FULIZA) 4.63 else 13.0,
        rawBody = body,
        source = MoneySource.MPESA
    )
}
