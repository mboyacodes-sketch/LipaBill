package com.lipabill.app.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankRecordsTest {

    @Test
    fun linked_bank_round_trips() {
        val link = LinkedBank("kcb", "4821", 3, 1_700_000_000_000L)
        assertEquals(link, LinkedBank.decode(link.encode()))
        assertEquals(LinkedBank("coop", null, -1, 5L), LinkedBank.decode(LinkedBank("coop", null, -1, 5L).encode()))
    }

    @Test
    fun unknown_or_broken_links_are_dropped() {
        assertNull(LinkedBank.decode("nobank||1|2"))
        assertNull(LinkedBank.decode("kcb|1"))
    }

    @Test
    fun payee_round_trips_and_strips_separators() {
        val p = BankPayee("coop", "01100123456", "ST MARYS SCHOOL", "St. Mary's | fees", 9L, 3)
        val back = BankPayee.decode(p.encode())!!
        assertEquals("St. Mary's   fees", back.label)
        assertEquals("01100123456", back.account)
        assertEquals("ST MARYS SCHOOL", back.confirmedName)
        assertEquals(3, back.timesSent)
    }

    @Test
    fun account_numbers_normalise_and_validate() {
        assertEquals("0110012345", normalizeAccountNumber("0110 012-345"))
        assertTrue(isPlausibleAccount("1234 5678"))
        assertFalse(isPlausibleAccount("123"))
    }

    @Test
    fun account_tail_is_read_from_bank_sms() {
        assertEquals("4821", accountTailFromSms("Dear Customer, your A/C XXXXXX4821 has been debited with KES 500.00"))
        assertEquals("1290", accountTailFromSms("KES 2,000.00 credited to account ending 1290 on 12/12/26"))
        assertEquals("7788", accountTailFromSms("Acct ****7788 debited KES 100"))
        assertNull(accountTailFromSms("Your M-PESA balance is Ksh 100"))
    }
}
