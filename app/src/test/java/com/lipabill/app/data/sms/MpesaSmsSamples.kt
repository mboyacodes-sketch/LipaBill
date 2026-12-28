package com.lipabill.app.data.sms

/** Confirmation SMS shared by parser, filter, and ingestion tests. */
internal const val FULIZA_DRAW_100_SMS =
    "UI3E552R94 Confirmed. Fuliza M-PESA amount is Ksh 100.00. Access Fee charged Ksh 1.00. " +
        "Total Fuliza M-PESA outstanding amount is Ksh192.97 due on 02/10/26. " +
        "To check daily charges, Dial *334#OK Select Query Charges"

internal const val FULIZA_DRAW_40_SMS =
    "UI3E551JPG Confirmed. Fuliza M-PESA amount is Ksh 40.00. Access Fee charged Ksh 0.40. " +
        "Total Fuliza M-PESA outstanding amount is Ksh61.67 due on 02/10/26. " +
        "To check daily charges, Dial *334#OK Select Query Charges"

/** Live-style draw: no space after Ksh on the outstanding figure. */
internal const val FULIZA_DRAW_UKLOH2TGDD_SMS =
    "UKLOH2TGDD Confirmed. Fuliza M-PESA amount is Ksh 1.00. Access Fee charged Ksh 0.01. " +
        "Total Fuliza M-PESA outstanding amount is Ksh3472.12 due on 19/12/26. " +
        "To check daily charges, Dial *334#OK Select Query Charges"

internal const val FULIZA_REPAY_FULL_SMS =
    "OHK0S6F6UU Confirmed. Ksh 592.42 from your M-PESA has been used to fully pay " +
        "your outstanding Fuliza M-PESA. Available Fuliza M-PESA limit is Ksh 1500.00. " +
        "M-PESA balance is Ksh707.58."

internal const val FULIZA_TWIN_PAYMENT_SMS =
    "TJ00SAMPLE Confirmed. Ksh850.00 sent to MAMA NJERI 0712345678 on 16/9/26 at 12:41 PM. " +
        "New M-PESA balance is Ksh0.00. Transaction cost, Ksh13.00."

internal const val FULIZA_TWIN_DRAW_SMS =
    "TJ00SAMPLE Confirmed. Fuliza M-PESA amount is Ksh 463.00. Access Fee charged Ksh 4.63. " +
        "Total Fuliza M-PESA outstanding amount is Ksh 467.63 due on 16/10/26."

/** Live agent withdrawal: missing spaces after Confirmed. and AM, daily-limit tail. */
internal const val WITHDRAW_ULOR777IQM_SMS =
    "ULOR777IQM Confirmed.on 24/12/26 at 10:04 AMWithdraw Ksh5,000.00 from 2873063 - " +
        "Crescent Telecom TrustMark KAREN New M-PESA balance is Ksh48.92. Transaction cost, Ksh69.00. " +
        "Amount you can transact within the day is 487,970.00. Get a Lipa Na M-PESA Till online: " +
        "https://m-pesaforbusiness.co.ke/"

/**
 * Live Co-op receive. Length 209, so GSM-7 splits after 153 characters at
 * "Ksh53," and the next part starts "038.92".
 */
internal const val RECEIVE_ULSR77PI9N_SMS =
    "ULSR77PI9N Confirmed.You have received Ksh50,000.00 from CO-OPBANK CORPORATE M-PESA PAYMENTS 5186899 on 28/12/26 at 11:16 AM New M-PESA balance is Ksh53,038.92.  See all your balances now https://saf.cx/kWQpy."

internal const val GSM7_MULTIPART_CHARS = 153

internal const val REVERSAL_JULIUS_SMS =
    "UJ4R7Q7R31 confirmed. Your original transaction UJ3R78QL2Z in favour of " +
        "JULIUS VIAZI SUPPLIER has been reversed successfully on 4/10/26 at 8:15 PM " +
        "and Ksh125.00 has been credited to your M-PESA account. " +
        "Your new M-PESA account balance is Ksh4,801.97."
