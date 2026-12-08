package com.lipabill.app.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.lipabill.app.resolveRepoFile
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Scan to Pay columns: v19 tables + two nullable columns, existing rows untouched. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration19To20Test {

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
        context.deleteDatabase("m19.db")
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("m19.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        db = helper.writableDatabase
        for (table in listOf("transactions", "pending_merchant_payments")) {
            db.execSQL(schema(19).getValue(table))
        }
    }

    @After
    fun close() = helper.close()

    private fun columns(table: String): Set<String> =
        db.query("PRAGMA table_info(`$table`)").use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
        }

    @Test
    fun adds_nullable_columns_and_keeps_rows() {
        db.execSQL(
            "INSERT INTO transactions (code, type, amount, timestampMillis, rawBody, source) " +
                "VALUES ('X1', 'BUY_GOODS', 350.0, 1, 'body', 'MPESA')"
        )
        AppDatabaseMigrations.MIGRATION_19_20.migrate(db)
        assertTrue("paidVia" in columns("transactions"))
        assertTrue("origin" in columns("pending_merchant_payments"))
        db.query("SELECT code, paidVia FROM transactions").use {
            assertTrue(it.moveToFirst())
            assertEquals("X1", it.getString(0))
            assertNull(it.getString(1))
        }
    }

    @Test
    fun registered_and_v20_only_adds_the_two_columns() {
        assertTrue(AppDatabaseMigrations.ALL.any { it.startVersion == 19 && it.endVersion == 20 })
        val v19 = schema(19)
        val v20 = schema(20)
        assertEquals(v19.keys, v20.keys)
        for ((table, sql) in v20) {
            val expected = when (table) {
                // ALTER TABLE ADD COLUMN appends; Room's createSql lists it last too.
                "transactions" -> v19.getValue(table).removeSuffix(")") + ", `paidVia` TEXT)"
                "pending_merchant_payments" -> v19.getValue(table).removeSuffix(")") + ", `origin` TEXT)"
                else -> v19.getValue(table)
            }
            assertEquals(table, expected, sql)
        }
    }
}
