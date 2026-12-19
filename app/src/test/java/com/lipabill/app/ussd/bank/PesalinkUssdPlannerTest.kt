package com.lipabill.app.ussd.bank

import com.lipabill.app.bank.BankDirectory
import com.lipabill.app.bank.BankTransferDraft
import com.lipabill.app.bank.RecipientBank
import com.lipabill.app.bank.problem

import com.lipabill.app.ussd.AdaptiveDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Menu texts here are written in the shapes bank USSD menus use (numbered rows, paged bank
 * lists, free-text prompts). They are not captures from real lines; the bank survey adds those.
 */
class PesalinkUssdPlannerTest {

    private val kcb = BankDirectory.byId("kcb")!!
    private val coop = BankDirectory.recipientById("coop")!!

    private fun planner(recipient: RecipientBank = coop) =
        PesalinkUssdPlanner(kcb, recipient, account = "0110 0123 456", amount = "85000", reference = "Term 1 fees")

    private fun AdaptiveDecision.typed(): String = (this as AdaptiveDecision.Type).value

    @Test
    fun walks_a_kcb_style_menu_to_the_confirm() {
        val p = planner()
        assertEquals("2", p.decide("KCB\n1. My Account\n2. Send Money\n3. Withdraw Cash\n4. Pay Bill\n5. Loans").typed())
        assertEquals("3", p.decide("Send Money\n1. To M-PESA\n2. To KCB Account\n3. PesaLink Instant Transfer\n0. Back").typed())
        assertEquals("1", p.decide("PesaLink\n1. Send to Account\n2. Send to Phone").typed())
        assertEquals(
            "3",
            p.decide("Select bank\n1. Absa\n2. Stanbic\n3. Co-operative Bank\n4. NCBA\n98. Next").typed()
        )
        assertEquals("01100123456", p.decide("Enter recipient account number").typed())
        assertFalse(p.readyForPin)
        assertEquals("85000", p.decide("Enter amount").typed())
        assertEquals("Term 1 fees", p.decide("Enter reference/narration").typed())
        assertTrue(p.readyForPin)
        assertEquals(AdaptiveDecision.Confirm, p.decide("Send KES 85,000 to ST MARYS SCHOOL Co-op 01100123456?\n1. Yes\n2. No"))
        assertEquals(AdaptiveDecision.Finish, p.decide("Your request has been received and is being processed."))
        assertEquals(3, p.progress)
    }

    @Test
    fun pages_through_the_bank_list_until_the_recipient_shows() {
        val p = planner(BankDirectory.recipientById("sidian")!!)
        assertEquals("1", p.decide("1. PesaLink\n2. Own account").typed())
        assertEquals("98", p.decide("1. Absa\n2. Co-op Bank\n3. DTB\n98. More").typed())
        assertEquals("99", p.decide("1. NCBA\n2. Prime Bank\n99. Next").typed())
        assertEquals("2", p.decide("1. Stanbic\n2. Sidian Bank\n3. UBA").typed())
    }

    @Test
    fun stops_when_the_recipient_bank_is_missing_from_the_list() {
        val p = planner(BankDirectory.recipientById("mwalimu")!!)
        assertEquals(
            AdaptiveDecision.Stop("recipient_bank_not_listed"),
            p.decide("1. Absa\n2. Co-op Bank\n3. DTB")
        )
    }

    @Test
    fun a_bank_that_asks_for_the_pin_first_still_gets_every_field() {
        val p = planner()
        // The driver handles the PIN screen itself; the planner sees the menu after it.
        assertEquals("2", p.decide("Welcome\n1. Balance\n2. Funds Transfer\n3. Airtime").typed())
        assertEquals("1", p.decide("1. Pesalink\n2. Within bank").typed())
        assertEquals("2", p.decide("1. KCB\n2. Co-operative Bank\n3. Equity").typed())
        assertEquals("01100123456", p.decide("Enter account no.").typed())
        assertEquals("85000", p.decide("Enter amount (KES)").typed())
        assertTrue(p.readyForPin)
    }

    @Test
    fun never_picks_mpesa_loans_or_own_account_on_the_way() {
        val p = planner()
        assertEquals(
            AdaptiveDecision.Stop("no_pesalink_option"),
            p.decide("1. Send to M-PESA\n2. Loans\n3. Own account transfer")
        )
    }

    @Test
    fun stops_instead_of_guessing() {
        assertEquals(AdaptiveDecision.Stop("asked_for_phone"), planner().decide("Enter recipient phone number"))
        assertEquals(
            AdaptiveDecision.Stop("confirm_before_details"),
            planner().decide("Confirm?\n1. Yes\n2. No")
        )
        assertEquals(AdaptiveDecision.Stop("bank_declined"), planner().decide("Transaction failed. Insufficient funds"))
        val p = planner()
        p.decide("Enter amount")
        assertEquals(AdaptiveDecision.Stop("amount_asked_twice"), p.decide("Enter amount"))
    }

    @Test
    fun loading_screens_wait() {
        assertEquals(AdaptiveDecision.Wait, planner().decide("Please wait..."))
        assertEquals(AdaptiveDecision.Wait, planner().decide(""))
    }

    @Test
    fun menu_plan_dials_the_sender_and_shows_its_name() {
        val draft = BankTransferDraft(kcb, coop, "01100123456", 1500.0, null, "School")
        val plan = pesalinkMenuPlan(draft)
        assertEquals("*522#", plan.ussdCode)
        assertEquals("KCB", plan.badge)
        assertEquals(1, plan.actions.size)
        assertTrue(draft.isValid)
        assertEquals("Check the account number", draft.copy(account = "12").problem())
    }

    @Test
    fun a_sim_not_set_up_for_mobile_banking_stops_as_not_registered() {
        PesalinkSessionNotes.clear()
        assertEquals(
            AdaptiveDecision.Stop("not_registered"),
            planner().decide("Welcome to KCB\n1. Register\n2. Accept terms and conditions")
        )
        assertEquals("not_registered", PesalinkSessionNotes.lastStop)
        assertEquals(AdaptiveDecision.Stop("not_registered"), planner().decide("Enter your national ID number"))
        assertEquals(AdaptiveDecision.Stop("not_registered"), planner().decide("Dear customer, you are not registered for this service."))
    }

    @Test
    fun a_registered_menu_with_pesalink_still_goes_through() {
        // "Register" rows next to Pesalink don't stop a registered user.
        assertEquals("2", planner().decide("1. Register for Pesalink phone\n2. PesaLink\n3. Loans").typed())
    }
}
