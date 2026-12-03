package com.lipabill.app.ui.receipt

import com.lipabill.app.ussd.RepeatOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentResultTest {
    private fun result(
        confirmed: Boolean = false,
        failed: Boolean = false,
        outcome: RepeatOutcome? = null,
        detail: String? = null
    ) = paymentResult(confirmed, failed, outcome, detail, "M-PESA", waitedLong = true)

    @Test
    fun confirmed_payment_is_success_without_retry() {
        val r = result(confirmed = true, outcome = RepeatOutcome.COMPLETED_TO_PIN)
        assertEquals(PaymentResultTag.SUCCESS, r.tag)
        assertFalse(r.canRetry)
    }

    @Test
    fun known_failures_can_be_retried() {
        assertTrue(result(failed = true).canRetry)
        assertTrue(result(outcome = RepeatOutcome.ABORTED_ERROR, detail = "insufficient_funds").canRetry)
        assertTrue(result(outcome = RepeatOutcome.USER_CANCELLED, detail = "confirm_no").canRetry)
    }

    @Test
    fun stops_that_may_follow_the_pin_never_offer_retry() {
        listOf("session_timeout", "inject_failed", "service_interrupted", "driver_error").forEach {
            val r = result(outcome = RepeatOutcome.ABORTED_ERROR, detail = it)
            assertEquals(PaymentResultTag.UNSURE, r.tag)
            assertFalse(it, r.canRetry)
        }
        assertFalse(result(outcome = RepeatOutcome.ABORTED_MISMATCH, detail = "insufficient").canRetry)
        assertFalse(result(outcome = RepeatOutcome.USER_CANCELLED, detail = "user_cancelled").canRetry)
    }

    @Test
    fun waiting_states_never_offer_retry() {
        assertEquals(PaymentResultTag.WAITING, result(outcome = RepeatOutcome.USER_CANCELLED, detail = "pending").tag)
        val slow = result(outcome = RepeatOutcome.COMPLETED_TO_PIN)
        assertEquals("Still waiting", slow.title)
        assertFalse(slow.canRetry)
    }
}
