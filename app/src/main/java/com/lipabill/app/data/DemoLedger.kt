package com.lipabill.app.data

import com.lipabill.app.data.local.entity.TransactionEntity
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.social.ContactCard
import com.lipabill.app.social.SocialLink
import java.util.Calendar

/**
 * Fake rows for debug captures. Names, phones, and codes are sample copy —
 * not inbox SMS, not a PIN, not a real confirmation.
 *
 * Maestro appId: `com.lipabill.app` — see `.maestro/promo.yaml`
 * Home: Send, Pay, Insights, Passes, Transactions
 * Wizard: Next, Use these, Continue without SMS, Not now, Continue without
 * Maestro may walk the DEBUG demo payment (steps → PIN → Confirmed) —
 * that path never dials USSD and never stores PIN digits.
 */
object DemoLedger {

    /** Request QR destinations. Matches Ada Demo; allowed by promo/scan-pii.sh. */
    const val REQUEST_PHONE = "0700000001"
    const val REQUEST_TILL = "123456"
    const val REQUEST_PAYBILL = "888888"
    const val REQUEST_ACCOUNT = "ADA01"

    /** Socials shown on Request while Screen recording is on (sharp dummy copy). */
    fun requestSocialHandle(platform: SocialLink.Platform): String = when (platform) {
        SocialLink.Platform.WHATSAPP -> "254712345678"
        SocialLink.Platform.INSTAGRAM -> "natgeo"
        SocialLink.Platform.X -> "NASA"
        SocialLink.Platform.FACEBOOK -> "lipabill"
        SocialLink.Platform.TIKTOK -> "lipabill"
        SocialLink.Platform.YOUTUBE -> "lipabill"
        SocialLink.Platform.TELEGRAM -> "lipabill"
        SocialLink.Platform.LINKEDIN -> "lipabill"
        SocialLink.Platform.THREADS -> "lipabill"
    }

    /** Contact card shown on Request while Screen recording is on. */
    val requestContactCard: ContactCard = ContactCard(
        name = "Ada Otieno",
        phone = "254712345678",
        email = "ada@example.com",
        website = "https://lipabill.app"
    )

    /**
     * Sample SGR booking SMS for debug Passes seed / Maestro stills.
     * Matches [com.lipabill.app.data.tickets.BookingConfirmationParser] examples.
     */
    const val SGR_BOOKING_SMS =
        "Booking Confirmed. Ref No: KRCX1Y2Z3. Train: Nairobi to Mombasa E2. " +
            "Date: 20/09/2026. Time: 08:00 AM. Seat: Coach 5, Seat 42. Amount Paid: KES 1,500."

    fun rows(nowMillis: Long): List<TransactionEntity> {
        val day = 24L * 60 * 60 * 1000
        val due = Calendar.getInstance().apply { timeInMillis = nowMillis; add(Calendar.DATE, 2) }
        val dueText = "due on ${due.get(Calendar.DAY_OF_MONTH)}/${due.get(Calendar.MONTH) + 1}/${due.get(Calendar.YEAR) % 100}"
        return listOf(
            row(
                code = "DEMO01",
                type = TransactionType.RECEIVED,
                amount = 500.0,
                name = "Ada Demo",
                phone = "0700000001",
                at = nowMillis - 2 * 60 * 60 * 1000,
                balance = 12_450.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO02",
                type = TransactionType.SENT,
                amount = 200.0,
                name = "Sam Sample",
                phone = "0700000002",
                at = nowMillis - day,
                balance = 11_950.0,
                cost = 7.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO03",
                type = TransactionType.PAYBILL,
                amount = 1_200.0,
                name = "Demo Paybill",
                phone = "888888",
                at = nowMillis - 2 * day,
                balance = 10_750.0,
                cost = 22.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO04",
                type = TransactionType.BUY_GOODS,
                amount = 350.0,
                name = "Demo Grocers",
                phone = "123456",
                at = nowMillis - 3 * day,
                balance = 10_400.0,
                cost = 6.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO05",
                type = TransactionType.RECEIVED,
                amount = 2_000.0,
                name = "Sample Salary",
                phone = null,
                at = nowMillis - 4 * day,
                balance = 10_900.0,
                source = MoneySource.KCB
            ),
            row(
                code = "DEMO06",
                type = TransactionType.SENT,
                amount = 150.0,
                name = "Airtel Sample",
                phone = "0700000003",
                at = nowMillis - 5 * day,
                balance = 800.0,
                source = MoneySource.AIRTEL_MONEY
            ),
            // Newest M-Pesa balance stays DEMO01 (2 hours ago). Fuliza is older so it
            // does not replace the wallet figure, and it is due in two days.
            row(
                code = "DEMO07",
                type = TransactionType.FULIZA,
                amount = 850.0,
                name = "Fuliza",
                phone = null,
                at = nowMillis - 3 * 60 * 60 * 1000,
                balance = 850.0,
                source = MoneySource.MPESA,
                rawBody = "Demo confirmation DEMO07. Fuliza outstanding $dueText. Not a real message. Not a PIN."
            ),
            row(
                code = "DEMO08",
                type = TransactionType.AIRTIME,
                amount = 100.0,
                name = "Airtime",
                phone = null,
                at = nowMillis - 5 * 60 * 60 * 1000,
                balance = 12_350.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO09",
                type = TransactionType.WITHDRAW,
                amount = 2_000.0,
                name = "Agent Sample",
                phone = "0700000004",
                at = nowMillis - 6 * day,
                balance = 10_400.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO10",
                type = TransactionType.SENT,
                amount = 400.0,
                name = "Cafe Sample",
                phone = "0700000005",
                at = nowMillis - 9 * day,
                balance = 9_800.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO11",
                type = TransactionType.REVERSED,
                amount = 400.0,
                name = "Cafe Sample",
                phone = "0700000005",
                at = nowMillis - 8 * day,
                balance = 10_200.0,
                source = MoneySource.MPESA,
                rawBody = "Demo reversal DEMO11 of DEMO10. Not a real message. Not a PIN."
            ),
            row(
                code = "DEMO12",
                type = TransactionType.BUY_GOODS,
                amount = 420.0,
                name = "Demo Grocers",
                phone = "123456",
                at = nowMillis - day,
                balance = 11_500.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO13",
                type = TransactionType.BUY_GOODS,
                amount = 380.0,
                name = "Demo Grocers",
                phone = "123456",
                at = nowMillis - 10 * day,
                balance = 9_400.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO14",
                type = TransactionType.BUY_GOODS,
                amount = 890.0,
                name = "Glovo",
                phone = "555111",
                at = nowMillis - 2 * day,
                balance = 11_100.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO15",
                type = TransactionType.PAYBILL,
                amount = 1_100.0,
                name = "Netflix",
                phone = "444555",
                at = nowMillis - 12 * day,
                balance = 8_200.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO16",
                type = TransactionType.SENT,
                amount = 300.0,
                name = "Jane Sample",
                phone = "0700000006",
                at = nowMillis - 3 * day,
                balance = 10_800.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO17",
                type = TransactionType.SAVINGS,
                amount = 500.0,
                name = "M-Shwari",
                phone = null,
                at = nowMillis - 4 * day,
                balance = 10_300.0,
                source = MoneySource.MPESA
            ),
            // Four Kenya Power bills, 30 days apart, next one due in two days.
            row(
                code = "DEMO20",
                type = TransactionType.PAYBILL,
                amount = 2_500.0,
                name = "Kenya Power",
                phone = "888880",
                at = daysBefore(nowMillis, 28),
                balance = 8_000.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO21",
                type = TransactionType.PAYBILL,
                amount = 2_500.0,
                name = "Kenya Power",
                phone = "888880",
                at = daysBefore(nowMillis, 58),
                balance = 7_500.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO22",
                type = TransactionType.PAYBILL,
                amount = 2_500.0,
                name = "Kenya Power",
                phone = "888880",
                at = daysBefore(nowMillis, 88),
                balance = 7_000.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO23",
                type = TransactionType.PAYBILL,
                amount = 2_500.0,
                name = "Kenya Power",
                phone = "888880",
                at = daysBefore(nowMillis, 118),
                balance = 6_500.0,
                source = MoneySource.MPESA
            ),
            row(
                code = "DEMO30",
                type = TransactionType.RECEIVED,
                amount = 45_000.0,
                name = "Sample Salary",
                phone = null,
                at = salaryAt(nowMillis, 1),
                balance = 45_000.0,
                source = MoneySource.KCB
            ),
            row(
                code = "DEMO31",
                type = TransactionType.RECEIVED,
                amount = 45_000.0,
                name = "Sample Salary",
                phone = null,
                at = salaryAt(nowMillis, 2),
                balance = 45_000.0,
                source = MoneySource.KCB
            ),
            row(
                code = "DEMO32",
                type = TransactionType.RECEIVED,
                amount = 45_000.0,
                name = "Sample Salary",
                phone = null,
                at = salaryAt(nowMillis, 3),
                balance = 45_000.0,
                source = MoneySource.KCB
            )
        )
    }

    private fun daysBefore(nowMillis: Long, days: Int): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = nowMillis
        calendar.add(Calendar.DATE, -days)
        calendar.set(Calendar.HOUR_OF_DAY, 11)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun salaryAt(nowMillis: Long, monthsAgo: Int): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = nowMillis
        calendar.add(Calendar.MONTH, -monthsAgo)
        calendar.set(Calendar.DAY_OF_MONTH, 25)
        calendar.set(Calendar.HOUR_OF_DAY, 8)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun row(
        code: String,
        type: TransactionType,
        amount: Double,
        name: String,
        phone: String?,
        at: Long,
        balance: Double?,
        cost: Double? = null,
        source: MoneySource,
        rawBody: String? = null
    ) = TransactionEntity(
        code = code,
        type = type,
        amount = amount,
        counterpartyName = name,
        counterpartyPhone = phone,
        timestampMillis = at,
        balance = balance,
        cost = cost,
        rawBody = rawBody ?: "Demo confirmation $code. Not a real message. Not a PIN.",
        source = source
    )
}
