package com.lipabill.app.data.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingSmsTest {

    @Test
    fun single_part_stays_intact() {
        val assembled = IncomingSms.assemble(
            listOf(IncomingSms.Part("MPESA", RECEIVE_ULSR77PI9N_SMS, 1L))
        )
        assertEquals(1, assembled.size)
        assertEquals("MPESA", assembled[0].address)
        assertEquals(RECEIVE_ULSR77PI9N_SMS, assembled[0].body)
        assertEquals(1L, assembled[0].timestampMillis)
    }

    @Test
    fun gsm7_parts_join_the_coop_receive_balance() {
        val first = RECEIVE_ULSR77PI9N_SMS.take(GSM7_MULTIPART_CHARS)
        val second = RECEIVE_ULSR77PI9N_SMS.drop(GSM7_MULTIPART_CHARS)
        val assembled = IncomingSms.assemble(
            listOf(
                IncomingSms.Part("MPESA", first, 10L),
                IncomingSms.Part("MPESA", second, 10L)
            )
        )
        assertEquals(1, assembled.size)
        assertEquals(RECEIVE_ULSR77PI9N_SMS, assembled[0].body)
        assertEquals(10L, assembled[0].timestampMillis)
    }

    @Test
    fun different_senders_stay_separate() {
        val assembled = IncomingSms.assemble(
            listOf(
                IncomingSms.Part("MPESA", "one", 1L),
                IncomingSms.Part("MPESA", "two", 1L),
                IncomingSms.Part("airtelmoney", "three", 2L)
            )
        )
        assertEquals(2, assembled.size)
        assertEquals("onetwo", assembled[0].body)
        assertEquals("three", assembled[1].body)
        assertEquals("airtelmoney", assembled[1].address)
    }
}
