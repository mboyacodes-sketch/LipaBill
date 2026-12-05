package com.lipabill.app.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactCardTest {

    @Test
    fun canonicalize_requires_name_and_one_field() {
        assertNull(ContactCard.canonicalize("Ada", null, null, null))
        assertNull(ContactCard.canonicalize("", "254712345678", null, null))
        val card = ContactCard.canonicalize(
            "  Ada   Otieno ",
            "+254 712 345 678",
            "Ada@Example.COM",
            "lipabill.app"
        )
        assertNotNull(card)
        assertEquals("Ada Otieno", card!!.name)
        assertEquals("254712345678", card.phone)
        assertEquals("ada@example.com", card.email)
        assertEquals("https://lipabill.app", card.website)
    }

    @Test
    fun vcard_round_trips() {
        val card = ContactCard(
            name = "Ada Otieno",
            phone = "254712345678",
            email = "ada@example.com",
            website = "https://lipabill.app"
        )
        val parsed = ContactCard.parse(card.toVCard())
        assertEquals(card, parsed)
        assertTrue(card.qrPayload.startsWith("BEGIN:VCARD"))
        assertTrue(card.qrPayload.contains("TEL;TYPE=CELL:+254712345678"))
    }

    @Test
    fun parse_rejects_non_vcard() {
        assertNull(ContactCard.parse("https://lipabill.app/s/instagram/natgeo"))
        assertNull(ContactCard.parse("not a card"))
    }

    @Test
    fun share_text_lists_fields() {
        val text = ContactCard.shareText(
            ContactCard(name = "Ada", phone = "254700000001", email = "a@b.co")
        )
        assertTrue(text.contains("Ada"))
        assertTrue(text.contains("+254700000001"))
        assertTrue(text.contains("a@b.co"))
        assertFalse(text.contains("BEGIN:VCARD"))
    }
}
