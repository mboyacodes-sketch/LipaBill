package com.lipabill.app.data.local

import androidx.room.Room
import com.lipabill.app.data.local.entity.TransactionEntity
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.sms.FULIZA_TWIN_DRAW_SMS
import com.lipabill.app.data.sms.RECEIVE_ULSR77PI9N_SMS
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A truncated multipart confirmation must not keep Home on the cut-off balance. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MultipartBalanceLedgerTest {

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
    fun refreshing_the_full_inbox_body_restores_the_wallet_balance() = runBlocking {
        val dao = db.transactionDao()
        val truncated = RECEIVE_ULSR77PI9N_SMS.take(153)
        dao.insertIgnore(
            TransactionEntity(
                code = "ULSR77PI9N",
                type = TransactionType.RECEIVED,
                amount = 50_000.0,
                counterpartyName = "CO-OPBANK CORPORATE M-PESA PAYMENTS",
                counterpartyPhone = "5186899",
                timestampMillis = 1L,
                balance = 53.0,
                cost = null,
                rawBody = truncated,
                source = MoneySource.MPESA
            )
        )
        assertEquals(53.0, dao.latestMpesaBalance()!!, 0.001)

        dao.updateParsedMoneyByCode(
            source = MoneySource.MPESA,
            code = "ULSR77PI9N",
            amount = 50_000.0,
            balance = 53_038.92,
            cost = null,
            rawBody = RECEIVE_ULSR77PI9N_SMS
        )
        assertEquals(53_038.92, dao.latestMpesaBalance()!!, 0.001)
    }

    @Test
    fun refreshing_the_wallet_row_does_not_rewrite_fuliza_outstanding() = runBlocking {
        val dao = db.transactionDao()
        dao.insertIgnore(
            TransactionEntity(
                code = "ULSR77PI9N",
                type = TransactionType.RECEIVED,
                amount = 50_000.0,
                counterpartyName = "CO-OPBANK CORPORATE M-PESA PAYMENTS",
                counterpartyPhone = "5186899",
                timestampMillis = 1L,
                balance = 53.0,
                cost = null,
                rawBody = RECEIVE_ULSR77PI9N_SMS.take(153),
                source = MoneySource.MPESA
            )
        )
        dao.insertIgnore(
            TransactionEntity(
                code = "ULSR77PI9N",
                type = TransactionType.FULIZA,
                amount = 463.0,
                counterpartyName = "Due 16/10/26",
                counterpartyPhone = null,
                timestampMillis = 2L,
                balance = 467.63,
                cost = 4.63,
                rawBody = FULIZA_TWIN_DRAW_SMS,
                source = MoneySource.MPESA
            )
        )
        dao.updateParsedMoneyByCode(
            source = MoneySource.MPESA,
            code = "ULSR77PI9N",
            amount = 50_000.0,
            balance = 53_038.92,
            cost = null,
            rawBody = RECEIVE_ULSR77PI9N_SMS
        )
        assertEquals(53_038.92, dao.latestMpesaBalance()!!, 0.001)
        dao.updateParsedFulizaByCode(
            source = MoneySource.MPESA,
            code = "ULSR77PI9N",
            type = TransactionType.FULIZA,
            name = "Due 16/10/26",
            amount = 463.0,
            balance = 467.63,
            cost = 4.63,
            rawBody = FULIZA_TWIN_DRAW_SMS
        )
        assertEquals(53_038.92, dao.latestMpesaBalance()!!, 0.001)
        assertEquals(2, dao.count())
    }
}
