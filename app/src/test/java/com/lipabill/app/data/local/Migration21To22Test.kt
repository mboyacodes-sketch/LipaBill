package com.lipabill.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.lipabill.app.resolveRepoFile
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Fuliza draws share the payment receipt, so uniqueness includes type. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration21To22Test {

    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var db: SupportSQLiteDatabase

    private fun schema(version: Int): Map<String, String> {
        val file = resolveRepoFile("app/schemas/com.lipabill.app.data.local.AppDatabase/$version.json")
            ?: error("schema $version.json not found")
        val entities = JSONObject(file.readText()).getJSONObject("database").getJSONArray("entities")
        return (0 until entities.length()).associate { i ->
            val e = entities.getJSONObject(i)
            e.getString("tableName") to e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName"))
        }
    }

    @Before
    fun open() {
        val context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("m21.db")
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("m21.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(21) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        db = helper.writableDatabase
        db.execSQL(schema(21).getValue("transactions"))
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_source_code` " +
                "ON `transactions` (`source`, `code`)"
        )
    }

    @After
    fun close() = helper.close()

    @Test
    fun payment_and_fuliza_can_share_a_receipt_after_migrate() {
        db.execSQL(
            "INSERT INTO transactions (code, type, amount, timestampMillis, balance, rawBody, source) " +
                "VALUES ('TJ00SAMPLE', 'SENT', 850.0, 1, 0.0, 'payment', 'MPESA')"
        )
        AppDatabaseMigrations.MIGRATION_21_22.migrate(db)
        db.execSQL(
            "INSERT INTO transactions (code, type, amount, timestampMillis, balance, rawBody, source) " +
                "VALUES ('TJ00SAMPLE', 'FULIZA', 463.0, 2, 467.63, 'draw', 'MPESA')"
        )
        db.query("SELECT COUNT(*) FROM transactions WHERE code = 'TJ00SAMPLE'").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        db.query(
            "SELECT balance FROM transactions WHERE source = 'MPESA' AND type != 'FULIZA' " +
                "AND balance IS NOT NULL ORDER BY timestampMillis DESC LIMIT 1"
        ).use {
            assertTrue(it.moveToFirst())
            assertEquals(0.0, it.getDouble(0), 0.001)
        }
    }

    @Test
    fun registered() {
        assertTrue(AppDatabaseMigrations.ALL.any { it.startVersion == 21 && it.endVersion == 22 })
    }
}
