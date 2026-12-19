package com.lipabill.app.bank

import com.lipabill.app.data.model.MoneySource

/**
 * Which space the app is showing. Mobile money is today's app; Bank holds bank rails and
 * Pesalink. One ledger and one lock underneath: a profile only picks which rails show.
 */
enum class AppProfile(val label: String) {
    MOBILE_MONEY("Mobile money"),
    BANK("Bank");

    /** The rails this profile shows, out of [sources] (already region- and Settings-filtered). */
    fun narrow(sources: Set<MoneySource>): Set<MoneySource> = when (this) {
        MOBILE_MONEY -> sources.filterTo(LinkedHashSet()) { it.isWallet }
        BANK -> sources.filterTo(LinkedHashSet()) { !it.isWallet }
    }

    companion object {
        fun fromKey(key: String?): AppProfile = entries.firstOrNull { it.name == key } ?: MOBILE_MONEY
    }
}
