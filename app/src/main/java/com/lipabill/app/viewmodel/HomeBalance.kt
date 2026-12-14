package com.lipabill.app.viewmodel

import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.MoneySource
import com.lipabill.app.ussd.LineGatedSources
import com.lipabill.app.ussd.PaymentWallet
import com.lipabill.app.ussd.SimLine
import java.time.LocalDate

/**
 * Home balance switcher: every enabled mobile-money wallet in the region.
 * A balance can arrive in an SMS without that SIM still being in the phone.
 * Send and Pay stay dial-gated and are not implied by a wallet being listed here.
 * Primary first, then wallets whose SIM is in the phone, then the rest by name.
 * Banks stay off this list.
 */
internal fun balanceWalletChoices(
    region: AppRegion,
    enabled: Set<MoneySource>,
    lines: List<SimLine>
): List<MoneySource> {
    val onPhone = LineGatedSources.onPhone(region, lines)
    return enabled
        .filter { it.isWallet && it in region.sources }
        .sortedWith(
            compareByDescending<MoneySource> { it == region.primaryWallet }
                .thenByDescending { it in onPhone }
                .thenBy { it.label }
        )
}

/**
 * Whose balance the pill shows. Pill pick wins (independent of history chips); then the
 * active dial wallet while it is still a choice; then the first listed wallet.
 * When nothing is dialable yet, prefer an enabled wallet (waiting for its SIM), else a
 * bank from [enabled] — never invent M-Pesa for a bank-only picture.
 */
internal fun resolveBalanceSource(
    active: MoneySource?,
    choices: List<MoneySource>,
    pillPick: MoneySource?,
    primary: MoneySource,
    enabled: Set<MoneySource>
): MoneySource? =
    pillPick?.takeIf { it in choices }
        ?: active?.takeIf { it in choices }
        ?: choices.firstOrNull()
        ?: primary.takeIf { it in enabled }
        ?: enabled.firstOrNull { it.isWallet }
        ?: enabled.sortedBy { it.label }.firstOrNull()

/**
 * Balance a Send/Pay/Repeat sheet shows: the wallet it will dial, never another SIM's figure.
 * Before a wallet is resolved, falls back to the home balance.
 */
fun sheetBalance(
    dialWallet: PaymentWallet?,
    balances: Map<MoneySource, Double>,
    homeBalance: Double?
): Double? = if (dialWallet != null) balances[dialWallet.ledgerSource] else homeBalance


/** One wallet card on the home balance stack. */
data class WalletCardUi(
    val source: MoneySource,
    /** "Safaricom · SIM 1"; null when the phone hasn't shared its lines. */
    val lineLabel: String?,
    /** Last four digits of the line's number, when the SIM exposes it. */
    val lastDigits: String?,
    val balance: Double?,
    /** Carrier ("Safaricom"); null without a line. */
    val network: String? = null,
    /** 1-based SIM slot; null without a line. */
    val simSlot: Int? = null
)

/**
 * Cards for the home stack: one per wallet with an active line; a single card for the
 * balance source when there are none (no SIM access yet, or a bank filter in focus).
 */
internal fun walletCards(
    region: AppRegion,
    choices: List<MoneySource>,
    shown: MoneySource?,
    lines: List<SimLine>,
    balances: Map<MoneySource, Double>
): List<WalletCardUi> {
    val sources = when {
        shown != null && shown in choices -> choices
        shown != null -> listOf(shown)
        else -> choices
    }
    return sources.map { source ->
        val line = lines.firstOrNull { LineGatedSources.sourceFor(region, it) == source }
        WalletCardUi(
            source = source,
            lineLabel = line?.let { "${networkOf(region, it)} · SIM ${it.simSlotIndex + 1}" },
            lastDigits = line?.numberHint?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.length == 4 },
            balance = balances[source],
            network = line?.let { networkOf(region, it) },
            simSlot = line?.simSlotIndex?.plus(1)
        )
    }
}

/** The wallet network's brand for [line], falling back to what the SIM reports. */
private fun networkOf(region: AppRegion, line: SimLine): String =
    LineGatedSources.sourceFor(region, line)?.let { LineGatedSources.networkName(region, it) } ?: line.carrierName

/**
 * Line under the home balance. Fuliza shows when it is due. A wallet shows its line.
 * Send and Pay are mentioned only where dialing is actually offered.
 */
internal fun walletBoardStatus(
    account: WalletAccount,
    card: WalletCardUi?,
    selected: MoneySource?,
    dialWallet: MoneySource?,
    fulizaDue: LocalDate?,
    today: LocalDate = LocalDate.now(),
    offersSendPay: Boolean = true
): String {
    if (account == WalletAccount.FULIZA) {
        return if (fulizaDue != null) {
            fulizaDueCopy(fulizaDue, today).replaceFirstChar { it.uppercase() } +
                " · daily charges since then aren't included"
        } else {
            "Nothing owed on Fuliza"
        }
    }
    if (card == null) return ""
    val line = listOfNotNull(
        card.lineLabel,
        card.lastDigits?.let { "number ending $it" }
    ).joinToString(" · ")
    if (!offersSendPay) return line
    val pay = when {
        card.source != selected -> "Choose ${card.source.label} to send and pay from it"
        card.lineLabel == null -> "Allow phone access to pay from this line"
        card.source == dialWallet -> "Send and Pay use this wallet"
        else -> "Send and Pay still use ${dialWallet?.label ?: "another line"}"
    }
    return if (line.isBlank()) pay else "$line · $pay"
}
