package com.lipabill.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PaybillAccountsTest {

    @Test
    fun keeps_distinct_accounts_newest_first() {
        val accounts = distinctPaybillAccounts(
            bodiesNewestFirst = listOf(
                "Account METER-2",
                "Paid. Account METER-1 on 1/1/24",
                "Account METER-2"
            ),
            lastHint = "METER-2"
        )
        assertEquals(listOf("METER-2", "METER-1"), accounts)
    }

    @Test
    fun adds_last_hint_when_bodies_have_no_account() {
        val accounts = distinctPaybillAccounts(
            bodiesNewestFirst = listOf("Paybill payment confirmed"),
            lastHint = "SHOP-9"
        )
        assertEquals(listOf("SHOP-9"), accounts)
    }

    @Test
    fun respects_limit() {
        val accounts = distinctPaybillAccounts(
            bodiesNewestFirst = listOf(
                "Account A1",
                "Account A2",
                "Account A3"
            ),
            lastHint = null,
            limit = 2
        )
        assertEquals(listOf("A1", "A2"), accounts)
    }
}
