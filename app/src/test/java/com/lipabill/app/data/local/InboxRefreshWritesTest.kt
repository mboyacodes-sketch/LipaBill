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

/**
 * A full inbox re-read meets every stored message. Refreshing a row that already matches
 * must write nothing: each write re-runs every open ledger query, and 3.7.0 spent minutes
 * doing that once per message on a long history.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class InboxRefreshWritesTest {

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

    private suspend fun storeWalletRow(balance: Double, body: String) {
        db.transactionDao().insertIgnore(
            TransactionEntity(
                code = "ULSR77PI9N",
                type = TransactionType.RECEIVED,
                amount = 50_000.0,
                counterpartyName = "CO-OPBANK CORPORATE M-PESA PAYMENTS",
                counterpartyPhone = "5186899",
                timestampMillis = 1L,
                balance = balance,
                cost = null,
                rawBody = body,
                source = MoneySource.MPESA
            )
        )
    }

    private suspend fun storeFulizaRow() {
        db.transactionDao().insertIgnore(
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
    }

    private suspend fun refreshWallet(balance: Double, body: String): Int =
        db.transactionDao().updateParsedMoneyByCode(
            source = MoneySource.MPESA,
            code = "ULSR77PI9N",
            amount = 50_000.0,
            balance = balance,
            cost = null,
            rawBody = body
        )

    private suspend fun refreshFuliza(name: String?, balance: Double = 467.63): Int =
        db.transactionDao().updateParsedFulizaByCode(
            source = MoneySource.MPESA,
            code = "ULSR77PI9N",
            type = TransactionType.FULIZA,
            name = name,
            amount = 463.0,
            balance = balance,
            cost = 4.63,
            rawBody = FULIZA_TWIN_DRAW_SMS
        )

    @Test
    fun an_unchanged_wallet_row_is_not_written() = runBlocking {
        storeWalletRow(53_038.92, RECEIVE_ULSR77PI9N_SMS)
        repeat(500) {
            assertEquals(0, refreshWallet(53_038.92, RECEIVE_ULSR77PI9N_SMS))
        }
    }

    @Test
    fun a_changed_wallet_row_is_still_written() = runBlocking {
        // Stored from the first GSM-7 part: balance cut to 53.00.
        storeWalletRow(53.0, RECEIVE_ULSR77PI9N_SMS.take(153))
        assertEquals(1, refreshWallet(53_038.92, RECEIVE_ULSR77PI9N_SMS))
        assertEquals(53_038.92, db.transactionDao().latestMpesaBalance()!!, 0.001)
        assertEquals(0, refreshWallet(53_038.92, RECEIVE_ULSR77PI9N_SMS))
    }

    @Test
    fun an_unchanged_fuliza_row_is_not_written() = runBlocking {
        storeFulizaRow()
        assertEquals(0, refreshFuliza(name = "Due 16/10/26"))
        // No name in the parse keeps the stored one, so nothing changes either.
        assertEquals(0, refreshFuliza(name = null))
    }

    @Test
    fun a_changed_fuliza_row_is_still_written() = runBlocking {
        storeFulizaRow()
        assertEquals(1, refreshFuliza(name = "Due 16/10/26", balance = 500.0))
    }

    @Test
    fun refreshing_the_wallet_leg_leaves_its_fuliza_twin_alone() = runBlocking {
        storeWalletRow(53.0, RECEIVE_ULSR77PI9N_SMS.take(153))
        storeFulizaRow()
        assertEquals(1, refreshWallet(53_038.92, RECEIVE_ULSR77PI9N_SMS))
        assertEquals(0, refreshFuliza(name = "Due 16/10/26"))
        assertEquals(2, db.transactionDao().count())
    }
}
