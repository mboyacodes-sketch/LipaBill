package com.lipabill.app.ussd.bank

import com.lipabill.app.bank.BankDirectory
import com.lipabill.app.ussd.AdaptiveDecision
import com.lipabill.app.ussd.SimLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reply texts are written in the usual carrier shapes, not captured from live lines. */
class AirtimeCheckTest {

    private fun line(carrier: String, safaricom: Boolean = false, mcc: Int? = 639, mnc: Int? = null) =
        SimLine(1, 0, carrier, carrier, null, "SIM 1 · $carrier", safaricom, mcc, mnc)

    @Test
    fun reads_the_airtime_from_balance_replies() {
        assertEquals(12.5, AirtimeCheck.parseBalance("Bal:12.50KSH, Expiry date:2027-01-15")!!, 0.001)
        assertEquals(23.0, AirtimeCheck.parseBalance("Your airtime balance is KES 23.00. Dial *544# for bundles")!!, 0.001)
        assertEquals(1250.0, AirtimeCheck.parseBalance("Airtime Bal Ksh 1,250")!!, 0.001)
        assertEquals(0.0, AirtimeCheck.parseBalance("Bal:0.00KSH")!!, 0.001)
        assertEquals(40.0, AirtimeCheck.parseBalance("You have KES 40 airtime")!!, 0.001)
        assertNull(AirtimeCheck.parseBalance("Service unavailable. Try later"))
    }

    @Test
    fun knows_the_balance_code_per_network() {
        assertEquals("*144#", AirtimeCheck.balanceCode(line("Safaricom", safaricom = true)))
        assertEquals("*131#", AirtimeCheck.balanceCode(line("Airtel KE")))
        assertEquals("*131#", AirtimeCheck.balanceCode(line("Telkom")))
        assertNull(AirtimeCheck.balanceCode(line("Vodafone", mcc = 234, mnc = 15)))
    }

    @Test
    fun low_airtime_is_below_the_minimum() {
        assertFalse(AirtimeResult.Balance(2.0).enough)
        assertTrue(AirtimeResult.Balance(AirtimeCheck.MIN_AIRTIME).enough)
    }

    @Test
    fun a_bank_reply_about_airtime_stops_with_its_own_reason() {
        PesalinkSessionNotes.clear()
        val planner = PesalinkUssdPlanner(
            BankDirectory.byId("kcb")!!,
            BankDirectory.recipientById("coop")!!,
            "01100123456",
            "500",
            null
        )
        assertEquals(
            AdaptiveDecision.Stop("no_airtime"),
            planner.decide("You have insufficient airtime to access this service. Please top up.")
        )
        assertEquals("no_airtime", PesalinkSessionNotes.lastStop)
    }
}
