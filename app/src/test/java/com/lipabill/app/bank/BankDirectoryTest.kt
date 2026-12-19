package com.lipabill.app.bank

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankDirectoryTest {

    private val ussd = Regex("""^\*\d{3}#$""")

    @Test
    fun every_bank_has_a_dialable_code_and_a_unique_id() {
        val ids = BankDirectory.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        BankDirectory.all.forEach { bank ->
            assertTrue("${bank.id} ${bank.ussdCode}", bank.ussdCode.matches(ussd))
            bank.altUssdCodes.forEach { assertTrue("${bank.id} alt $it", it.matches(ussd)) }
        }
    }

    @Test
    fun the_confirmed_codes_are_the_ones_sources_agree_on() {
        val confirmed = BankDirectory.all.filter { it.confidence == CodeConfidence.CONFIRMED }
            .associate { it.id to it.ussdCode }
        assertEquals("*522#", confirmed["kcb"])
        assertEquals("*667#", confirmed["coop"])
        assertEquals("*224#", confirmed["absa"])
        assertEquals("*208#", confirmed["stanbic"])
        assertEquals("*325#", confirmed["family"])
        assertEquals("*488#", confirmed["ncba"])
        assertEquals("*247#", confirmed["equity"])
    }

    @Test
    fun senders_are_pesalink_members_and_equity_is_not_one() {
        assertTrue(BankDirectory.senders.all { it.pesalink })
        assertFalse(BankDirectory.senders.any { it.id == "equity" })
        assertTrue(BankDirectory.senders.size >= 15)
    }

    @Test
    fun every_sender_can_also_receive() {
        val recipients = BankDirectory.pesalinkRecipients.map { it.id }.toSet()
        BankDirectory.senders.forEach { assertTrue(it.id, it.id in recipients) }
        assertEquals(recipients.size, BankDirectory.pesalinkRecipients.size)
    }

    @Test
    fun banks_with_a_rail_point_at_kenyan_sources() {
        BankDirectory.all.mapNotNull { it.source }.forEach { source ->
            assertTrue(source.name, source in AppRegion.KENYA.sources)
            assertFalse(source.name, source.isWallet)
        }
        assertEquals("kcb", BankDirectory.forSource(MoneySource.KCB)?.id)
    }

    @Test
    fun profiles_split_wallets_from_banks() {
        val all = setOf(MoneySource.MPESA, MoneySource.AIRTEL_MONEY, MoneySource.KCB, MoneySource.COOP)
        assertEquals(setOf(MoneySource.MPESA, MoneySource.AIRTEL_MONEY), AppProfile.MOBILE_MONEY.narrow(all))
        assertEquals(setOf(MoneySource.KCB, MoneySource.COOP), AppProfile.BANK.narrow(all))
        assertEquals(AppProfile.MOBILE_MONEY, AppProfile.fromKey(null))
        assertEquals(AppProfile.BANK, AppProfile.fromKey("BANK"))
    }
}
