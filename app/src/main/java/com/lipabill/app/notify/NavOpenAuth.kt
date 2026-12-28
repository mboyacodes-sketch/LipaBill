package com.lipabill.app.notify

import android.content.Context
import android.content.Intent
import com.lipabill.app.LipaBillApp
import java.net.URLDecoder

/**
 * Proves an open request came from LipaBill itself.
 * MainActivity is exported, so receipt, ticket, and shortcut extras are ignored
 * unless they carry this install's token.
 */
object NavOpenAuth {
    const val EXTRA_TOKEN = "com.lipabill.app.NAV_OPEN_TOKEN"
    const val QUERY_TOKEN = "token"

    fun token(context: Context): String {
        val app = context.applicationContext as LipaBillApp
        return app.securePreferences.navOpenToken
    }

    fun matches(context: Context, intent: Intent?): Boolean {
        if (intent == null) return false
        val expected = token(context)
        if (expected.isBlank()) return false
        if (intent.getStringExtra(EXTRA_TOKEN) == expected) return true
        return tokenFromUri(intent.dataString) == expected
    }

    fun Intent.putNavToken(context: Context): Intent {
        putExtra(EXTRA_TOKEN, token(context))
        return this
    }

    internal fun tokenFromUri(dataString: String?): String? {
        val raw = dataString?.trim().orEmpty()
        val query = raw.substringAfter('?', missingDelimiterValue = "")
        if (query.isEmpty()) return null
        return query.split('&').firstNotNullOfOrNull { part ->
            if (part.substringBefore('=') != QUERY_TOKEN) return@firstNotNullOfOrNull null
            URLDecoder.decode(part.substringAfter('=', ""), Charsets.UTF_8.name())
                .takeIf { it.isNotBlank() }
        }
    }
}
