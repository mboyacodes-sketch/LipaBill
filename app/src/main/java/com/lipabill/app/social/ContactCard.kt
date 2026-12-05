package com.lipabill.app.social

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import com.lipabill.app.metrics.AppLog

/**
 * One Contact card for Request → Socials: name + phone / email / website in a
 * single QR. The QR encodes a vCard so camera apps open Add contact; [openCreate]
 * prefills Android’s create-contact screen without WRITE_CONTACTS.
 *
 * Lives next to [SocialLink] platforms — does not change how those work.
 */
data class ContactCard(
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val website: String? = null
) {
    /** Digits-only international phone when set (same shape as WhatsApp handles). */
    val phoneDigits: String? get() = phone

    /** Payload encoded into the Request QR (and copied / shared as text). */
    val qrPayload: String get() = toVCard()

    val summaryLine: String
        get() = buildList {
            phone?.takeIf { it.isNotBlank() }?.let { add("+$it") }
            email?.takeIf { it.isNotBlank() }?.let { add(it) }
            website?.takeIf { it.isNotBlank() }?.let { add(it.removePrefix("https://").removePrefix("http://")) }
        }.joinToString(" · ")

    fun toVCard(): String = buildString {
        append("BEGIN:VCARD\n")
        append("VERSION:3.0\n")
        append("FN:").append(escape(name)).append('\n')
        append("N:;").append(escape(name)).append(";;;\n")
        phone?.takeIf { it.isNotBlank() }?.let {
            append("TEL;TYPE=CELL:+").append(escape(it)).append('\n')
        }
        email?.takeIf { it.isNotBlank() }?.let {
            append("EMAIL;TYPE=INTERNET:").append(escape(it)).append('\n')
        }
        website?.takeIf { it.isNotBlank() }?.let {
            append("URL:").append(escape(it)).append('\n')
        }
        append("END:VCARD")
    }

    companion object {
        const val STORAGE_KEY = "contact"
        private const val TAG = "ContactCard"

        fun canonicalize(
            nameRaw: String?,
            phoneRaw: String?,
            emailRaw: String?,
            websiteRaw: String?
        ): ContactCard? {
            val name = nameRaw?.trim()?.replace(Regex("\\s+"), " ").orEmpty().take(80)
            if (name.isEmpty()) return null
            val phone = phoneRaw?.filter { it.isDigit() }?.takeIf { it.length in 9..15 }
            val email = normalizeEmail(emailRaw)
            val website = normalizeWebsite(websiteRaw)
            if (phone == null && email == null && website == null) return null
            return ContactCard(name = name, phone = phone, email = email, website = website)
        }

        fun parse(raw: String?): ContactCard? {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return null
            if (!text.contains("BEGIN:VCARD", ignoreCase = true)) return null
            val lines = text
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .map { unfold(it) }
            var name: String? = null
            var phone: String? = null
            var email: String? = null
            var website: String? = null
            for (line in lines) {
                val upper = line.uppercase()
                when {
                    upper.startsWith("FN:") -> name = unescape(line.substringAfter(':'))
                    upper.startsWith("N:") && name.isNullOrBlank() -> {
                        // N:Last;First;... — prefer given name, else family.
                        val parts = unescape(line.substringAfter(':')).split(';')
                        name = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                            ?: parts.firstOrNull()?.takeIf { it.isNotBlank() }
                    }
                    upper.startsWith("TEL") -> {
                        phone = line.substringAfter(':').filter { it.isDigit() }
                            .takeIf { it.length in 9..15 }
                            ?: phone
                    }
                    upper.startsWith("EMAIL") -> {
                        email = normalizeEmail(unescape(line.substringAfter(':'))) ?: email
                    }
                    upper.startsWith("URL:") || upper.startsWith("URL;") -> {
                        website = normalizeWebsite(unescape(line.substringAfter(':'))) ?: website
                    }
                }
            }
            return canonicalize(name, phone, email, website)
        }

        /**
         * Opens the system “Create contact” screen with fields prefilled.
         * User still confirms Save — no WRITE_CONTACTS permission.
         */
        fun openCreate(context: Context, card: ContactCard): Boolean {
            val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.NAME, card.name)
                card.phone?.let { digits ->
                    putExtra(ContactsContract.Intents.Insert.PHONE, "+$digits")
                    putExtra(
                        ContactsContract.Intents.Insert.PHONE_TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                }
                card.email?.let { mail ->
                    putExtra(ContactsContract.Intents.Insert.EMAIL, mail)
                    putExtra(
                        ContactsContract.Intents.Insert.EMAIL_TYPE,
                        ContactsContract.CommonDataKinds.Email.TYPE_HOME
                    )
                }
                card.website?.let { url ->
                    val values = ContentValues().apply {
                        put(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE
                        )
                        put(ContactsContract.CommonDataKinds.Website.URL, url)
                        put(
                            ContactsContract.CommonDataKinds.Website.TYPE,
                            ContactsContract.CommonDataKinds.Website.TYPE_HOME
                        )
                    }
                    putParcelableArrayListExtra(
                        ContactsContract.Intents.Insert.DATA,
                        arrayListOf(values)
                    )
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                context.startActivity(intent)
                true
            } catch (e: ActivityNotFoundException) {
                AppLog.w(TAG, "contacts_insert_missing", e)
                false
            }
        }

        fun shareText(card: ContactCard): String = buildString {
            append(card.name)
            append('\n')
            card.phone?.let { append('+').append(it).append('\n') }
            card.email?.let { append(it).append('\n') }
            card.website?.let { append(it).append('\n') }
            append('\n')
            append("Scan the LipaBill Contact code to save this card.")
        }

        private fun normalizeEmail(raw: String?): String? {
            val value = raw?.trim()?.lowercase().orEmpty()
            if (value.isEmpty()) return null
            if (value.length > 120) return null
            val at = value.indexOf('@')
            if (at <= 0 || at != value.lastIndexOf('@')) return null
            if (value.endsWith('@') || !value.substringAfter('@').contains('.')) return null
            if (value.any { it.isWhitespace() }) return null
            return value
        }

        private fun normalizeWebsite(raw: String?): String? {
            var value = raw?.trim().orEmpty()
            if (value.isEmpty()) return null
            value = value.removePrefix("http://").removePrefix("https://")
            value = value.trimStart('/').trimEnd('/')
            if (value.isEmpty() || value.length > 200) return null
            if (' ' in value) return null
            if (!value.contains('.')) return null
            return "https://$value"
        }

        private fun escape(value: String): String =
            value
                .replace("\\", "\\\\")
                .replace("\n", "\\n")
                .replace(",", "\\,")
                .replace(";", "\\;")

        private fun unescape(value: String): String =
            value
                .replace("\\n", "\n")
                .replace("\\,", ",")
                .replace("\\;", ";")
                .replace("\\\\", "\\")
                .trim()

        /** vCard line unfolding: a line starting with space/tab continues the previous. */
        private fun unfold(line: String): String = line.trimStart(' ', '\t')
    }
}
