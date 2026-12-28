package com.lipabill.app.engage

import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.testTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayCategoryPromptTest {

    @Test
    fun first_send_offers_category() {
        val draft = testTransaction(
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "0712345678"
        )
        assertTrue(shouldShowPayCategoryPrompt(draft, emptyList(), emptyMap()))
        assertEquals(SpendCategory.PEOPLE, suggestedPayCategory(draft, emptyMap()))
    }

    @Test
    fun repeat_person_send_without_override_still_offers_category() {
        val draft = testTransaction(
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "0712345678"
        )
        val prior = testTransaction(
            id = 2,
            code = "OLD1",
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "254712345678"
        )
        assertTrue(shouldShowPayCategoryPrompt(draft, listOf(prior), emptyMap()))
    }

    @Test
    fun repeat_person_send_with_override_skips_category() {
        val draft = testTransaction(
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "0712345678"
        )
        val prior = testTransaction(
            id = 2,
            code = "OLD1",
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "254712345678"
        )
        val overrides = mapOf("tel:712345678" to SpendCategory.PEOPLE.id)
        assertFalse(shouldShowPayCategoryPrompt(draft, listOf(prior), overrides))
    }

    @Test
    fun first_till_offers_category() {
        val draft = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Till 5629921",
            counterpartyPhone = "5629921"
        )
        assertTrue(shouldShowPayCategoryPrompt(draft, emptyList(), emptyMap()))
        assertEquals(SpendCategory.SHOPPING, suggestedPayCategory(draft, emptyMap()))
    }

    @Test
    fun repeat_till_with_confident_auto_label_skips_category() {
        val draft = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Naivas",
            counterpartyPhone = "5629921"
        )
        val prior = testTransaction(
            id = 4,
            code = "TILL1",
            type = TransactionType.BUY_GOODS,
            counterpartyName = "NAIVAS WESTLANDS",
            counterpartyPhone = "5629921"
        )
        assertFalse(shouldShowPayCategoryPrompt(draft, listOf(prior), emptyMap()))
    }

    @Test
    fun till_sms_name_matches_placeholder_draft_by_number() {
        val draft = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Till 5629921",
            counterpartyPhone = "5629921"
        )
        val prior = testTransaction(
            id = 5,
            code = "TILL2",
            type = TransactionType.BUY_GOODS,
            counterpartyName = "NAIVAS WESTLANDS",
            counterpartyPhone = "5629921"
        )
        assertTrue(samePayee(draft, prior))
        assertFalse(shouldShowPayCategoryPrompt(draft, listOf(prior), emptyMap()))
    }

    @Test
    fun first_paybill_offers_category_repeat_skips() {
        val draft = testTransaction(
            type = TransactionType.PAYBILL,
            counterpartyName = "Paybill 888880",
            counterpartyPhone = "888880"
        )
        assertTrue(shouldShowPayCategoryPrompt(draft, emptyList(), emptyMap()))
        val prior = testTransaction(
            id = 6,
            code = "PB1",
            type = TransactionType.PAYBILL,
            counterpartyName = "KPLC PREPAID",
            counterpartyPhone = "888880"
        )
        assertFalse(shouldShowPayCategoryPrompt(draft, listOf(prior), emptyMap()))
    }

    @Test
    fun repeat_transport_hint_still_offers_category_until_override() {
        val draft = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Little Cab",
            counterpartyPhone = "123456"
        )
        val prior = testTransaction(
            id = 7,
            code = "CAB1",
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Little Cab",
            counterpartyPhone = "123456"
        )
        assertTrue(shouldShowPayCategoryPrompt(draft, listOf(prior), emptyMap()))
        val overrides = mapOf("till:123456" to SpendCategory.TRANSPORT.id)
        assertFalse(shouldShowPayCategoryPrompt(draft, listOf(prior), overrides))
    }

    @Test
    fun repeat_screen_skips_when_original_already_categorized() {
        val original = testTransaction(
            id = 9,
            code = "RPT1",
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Naivas",
            counterpartyPhone = "5629921"
        )
        assertFalse(
            shouldShowPayCategoryPrompt(
                draft = original,
                history = emptyList(),
                overrides = emptyMap(),
                repeatOf = original
            )
        )
    }

    @Test
    fun repeat_screen_offers_category_for_uncategorized_person_send() {
        val original = testTransaction(
            id = 10,
            code = "RPT2",
            type = TransactionType.SENT,
            counterpartyName = "Jane Wanjiku",
            counterpartyPhone = "0712345678"
        )
        assertTrue(
            shouldShowPayCategoryPrompt(
                draft = original,
                history = emptyList(),
                overrides = emptyMap(),
                repeatOf = original
            )
        )
    }

    @Test
    fun save_keys_include_till_alias_and_sms_name() {
        val draft = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "Till 5629921",
            counterpartyPhone = "5629921"
        )
        val prior = testTransaction(
            id = 11,
            code = "TILL3",
            type = TransactionType.BUY_GOODS,
            counterpartyName = "NAIVAS WESTLANDS",
            counterpartyPhone = "5629921"
        )
        val keys = payCategorySaveKeys(draft, listOf(prior))
        assertTrue(keys.contains("till:5629921"))
        assertTrue(keys.any { it.equals("naivas", ignoreCase = true) })
    }

    @Test
    fun resolve_reads_till_alias_override() {
        val sms = testTransaction(
            type = TransactionType.BUY_GOODS,
            counterpartyName = "NAIVAS WESTLANDS",
            counterpartyPhone = "5629921"
        )
        val resolved = resolveSpendCategory(
            sms,
            payeeKey = "naivas",
            overrides = mapOf("till:5629921" to SpendCategory.FOOD.id)
        )
        assertEquals(SpendCategory.FOOD, resolved)
    }
}
