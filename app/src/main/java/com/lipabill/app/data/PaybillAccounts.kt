package com.lipabill.app.data

import com.lipabill.app.data.parser.extractAccount

/**
 * Distinct paybill accounts from newest payment bodies, then the merchant's last hint.
 * Order is most recently used first.
 */
internal fun distinctPaybillAccounts(
    bodiesNewestFirst: List<String>,
    lastHint: String?,
    limit: Int = 8
): List<String> {
    if (limit <= 0) return emptyList()
    val seen = LinkedHashSet<String>()
    for (body in bodiesNewestFirst) {
        val account = extractAccount(body)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        seen.add(account)
        if (seen.size >= limit) return seen.toList()
    }
    lastHint?.trim()?.takeIf { it.isNotEmpty() }?.let { seen.add(it) }
    return seen.take(limit)
}
