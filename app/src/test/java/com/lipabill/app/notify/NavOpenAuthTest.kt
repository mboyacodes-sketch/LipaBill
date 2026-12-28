package com.lipabill.app.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavOpenAuthTest {

    @Test
    fun token_is_read_from_the_receipt_query() {
        assertEquals(
            "open-token",
            NavOpenAuth.tokenFromUri("lipabill://receipt/42?code=ABC123&token=open-token")
        )
    }

    @Test
    fun missing_or_blank_token_is_ignored() {
        assertNull(NavOpenAuth.tokenFromUri(null))
        assertNull(NavOpenAuth.tokenFromUri("lipabill://receipt/42?code=ABC123"))
        assertNull(NavOpenAuth.tokenFromUri("lipabill://receipt/42?code=ABC123&token="))
    }
}
