package com.lipabill.app.ui.permissions

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.ussd.PaymentWallet
import com.lipabill.app.ussd.SimLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugPaymentGatesTest {

    private fun line(
        id: Int,
        carrier: String,
        mcc: Int?,
        mnc: Int?
    ) = SimLine(
        subscriptionId = id,
        simSlotIndex = id - 1,
        displayName = carrier,
        carrierName = carrier,
        numberHint = null,
        label = "SIM $id · $carrier",
        isSafaricom = carrier == "Safaricom",
        mcc = mcc,
        mnc = mnc
    )

    private val tMobile = line(1, "T-Mobile", 310, 260)
    private val safaricom = line(2, "Safaricom", 639, 2)

    @Test
    fun kenya_demo_line_is_safaricom_mpesa() {
        val demo = DebugPaymentGates.demoPayLine(AppRegion.KENYA)
        assertNotNull(demo)
        assertEquals(DebugPaymentGates.DEMO_SUBSCRIPTION_ID, demo!!.subscriptionId)
        assertEquals(PaymentWallet.SAFARICOM_MPESA, demo.payWalletFor(AppRegion.KENYA))
        assertTrue(demo.isPayEligible(AppRegion.KENYA))
    }

    @Test
    fun uganda_demo_line_is_mtn_momo() {
        val demo = DebugPaymentGates.demoPayLine(AppRegion.UGANDA)
        assertNotNull(demo)
        assertEquals(PaymentWallet.MTN_UGANDA, demo!!.payWalletFor(AppRegion.UGANDA))
    }

    @Test
    fun regions_without_send_pay_have_no_demo_line() {
        assertNull(DebugPaymentGates.demoPayLine(AppRegion.TANZANIA))
        assertNull(DebugPaymentGates.demoPayLine(AppRegion.ETHIOPIA))
    }

    @Test
    fun closed_gates_leave_real_lines_alone() {
        val lines = DebugPaymentGates.paymentLines(
            AppRegion.KENYA,
            listOf(tMobile),
            gatesOpen = false
        )
        assertEquals(listOf(tMobile), lines)
        assertFalse(lines.any { it.isPayEligible(AppRegion.KENYA) })
    }

    @Test
    fun open_gates_add_demo_line_when_no_pay_sim() {
        val lines = DebugPaymentGates.paymentLines(
            AppRegion.KENYA,
            listOf(tMobile),
            gatesOpen = true
        )
        assertEquals(2, lines.size)
        assertTrue(lines.any { it.subscriptionId == DebugPaymentGates.DEMO_SUBSCRIPTION_ID })
        assertTrue(lines.any { it.isPayEligible(AppRegion.KENYA) })
    }

    @Test
    fun open_gates_keep_a_real_pay_sim() {
        val lines = DebugPaymentGates.paymentLines(
            AppRegion.KENYA,
            listOf(safaricom),
            gatesOpen = true
        )
        assertEquals(listOf(safaricom), lines)
    }
}
