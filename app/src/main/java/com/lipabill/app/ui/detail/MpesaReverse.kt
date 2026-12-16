package com.lipabill.app.ui.detail

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.lipabill.app.data.model.MpesaTransaction
import com.lipabill.app.data.model.TransactionType

/** Safaricom DIY reverse window — slightly under 24h so the option doesn't linger. */
internal const val REVERSE_WINDOW_MS = 23L * 60 * 60 * 1000

/**
 * Opens Messages to Safaricom reverse short code 456 with the original
 * confirmation SMS body. Incoming credits cannot be reversed. Outgoing
 * payments stay valid within [REVERSE_WINDOW_MS].
 */
fun canRequestMpesaReverse(
    tx: MpesaTransaction,
    nowMs: Long = System.currentTimeMillis()
): Boolean {
    if (!tx.type.isOutgoing() || tx.type == TransactionType.SAVINGS || tx.type == TransactionType.AIRTIME) {
        return false
    }
    if (tx.rawBody.isBlank()) return false
    val age = nowMs - tx.timestampMillis
    return age in 0 until REVERSE_WINDOW_MS
}

fun openMpesaReverseSms(context: android.content.Context, tx: MpesaTransaction) {
    if (!canRequestMpesaReverse(tx)) {
        Toast.makeText(
            context,
            "Reversal is only available within about 24 hours of the payment",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val body = tx.rawBody.trim()
    if (body.isEmpty()) {
        Toast.makeText(
            context,
            "This receipt has no original message to forward to 456",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("smsto:456")
        putExtra("sms_body", body)
        putExtra("android.intent.extra.TEXT", body)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Couldn’t open Messages", Toast.LENGTH_SHORT).show()
    }
}

/**
 * The confirmation message up to and including its balance, such as
 * "New M-PESA balance is Ksh1,234.56." What follows (transaction cost, daily
 * limit, adverts) is left out. Falls back to the receipt code when there is
 * no message.
 */
internal fun shareTextFor(tx: MpesaTransaction): String {
    val body = tx.rawBody.trim()
    return if (body.isEmpty()) tx.code else trimAfterBalance(body)
}

/** First "balance <amount>" in the message, with the full stop that ends it. */
private val BALANCE_END = Regex(
    "\\bbal(?:ance)?\\b\\.?(?:\\s+is)?[\\s:]*(?:ksh|kes|etb|birr|usd)?[\\s.]*\\d[\\d,]*(?:\\.\\d+)?\\.?",
    RegexOption.IGNORE_CASE
)

/** Cuts [body] after its balance. Returns it whole when it states no balance. */
internal fun trimAfterBalance(body: String): String {
    val match = BALANCE_END.find(body) ?: return body.trim()
    return body.substring(0, match.range.last + 1).trim()
}
