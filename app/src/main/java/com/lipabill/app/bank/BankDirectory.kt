package com.lipabill.app.bank

import com.lipabill.app.data.model.MoneySource

/** How sure we are of a bank's USSD code. Shown in the app so nobody trusts a guess. */
enum class CodeConfidence {
    /** Two or more current sources agree (bank site, Safaricom list, 2026 dial-tested list). */
    CONFIRMED,
    /** One source only, or sources disagree. Dial-test on a real line before relying on it. */
    UNVERIFIED
}

/**
 * A Kenyan bank LipaBill can drive over USSD.
 *
 * @param ussdCode main code dialled from the line registered with the bank.
 * @param altUssdCodes other codes seen in public lists (merged or legacy menus).
 * @param pesalink true when the bank is a Pesalink member, so its USSD can send bank to bank.
 * @param source the ledger rail whose SMS this bank sends, when LipaBill already reads them.
 * @param menuNames words the bank uses for itself in other banks' Pesalink lists.
 */
data class KenyanBank(
    val id: String,
    val name: String,
    val shortName: String,
    val ussdCode: String,
    val altUssdCodes: List<String> = emptyList(),
    val confidence: CodeConfidence,
    val pesalink: Boolean,
    val source: MoneySource? = null,
    val mpesaPaybill: String? = null,
    val menuNames: List<String> = listOf(shortName),
    /** Brand colour for the bank tile, ARGB. */
    val color: Long
)

/**
 * Kenyan banks with a USSD code, checked 16 Dec 2026 against public lists
 * (Safaricom's mobile banking codes, paybillke.com's 2026 dial-tested table,
 * bank Pesalink pages). Banks without a known USSD code are left out: LipaBill
 * can only drive what it can dial. Pesalink membership follows IPSL's member
 * list on its Dec 2026 campaign.
 */
object BankDirectory {

    val all: List<KenyanBank> = listOf(
        KenyanBank(
            id = "kcb", name = "KCB Bank", shortName = "KCB",
            ussdCode = "*522#", confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.KCB, mpesaPaybill = "522522",
            menuNames = listOf("KCB", "Kenya Commercial"), color = 0xFF00A14BL
        ),
        KenyanBank(
            id = "coop", name = "Co-operative Bank", shortName = "Co-op",
            ussdCode = "*667#", confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.COOP, mpesaPaybill = "400200",
            menuNames = listOf("Co-op", "Cooperative", "Co-operative"), color = 0xFF00843DL
        ),
        KenyanBank(
            id = "absa", name = "Absa Bank Kenya", shortName = "Absa",
            ussdCode = "*224#", confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.ABSA, mpesaPaybill = "303030",
            menuNames = listOf("Absa", "Barclays"), color = 0xFFDC0032L
        ),
        KenyanBank(
            id = "stanbic", name = "Stanbic Bank", shortName = "Stanbic",
            ussdCode = "*208#", confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.STANBIC, mpesaPaybill = "600100",
            menuNames = listOf("Stanbic", "CFC Stanbic"), color = 0xFF0033A1L
        ),
        KenyanBank(
            id = "family", name = "Family Bank", shortName = "Family",
            ussdCode = "*325#", confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.FAMILY, mpesaPaybill = "222111",
            menuNames = listOf("Family"), color = 0xFF1C3F94L
        ),
        KenyanBank(
            id = "ncba", name = "NCBA Bank", shortName = "NCBA",
            ussdCode = "*488#", altUssdCodes = listOf("*654#"),
            confidence = CodeConfidence.CONFIRMED, pesalink = true,
            source = MoneySource.NCBA, mpesaPaybill = "880100",
            menuNames = listOf("NCBA", "NIC", "CBA"), color = 0xFF0A1F44L
        ),
        KenyanBank(
            id = "equity", name = "Equity Bank", shortName = "Equity",
            ussdCode = "*247#", confidence = CodeConfidence.CONFIRMED,
            // Not on IPSL's Dec 2026 member list.
            pesalink = false,
            source = MoneySource.EQUITY, mpesaPaybill = "247247",
            menuNames = listOf("Equity"), color = 0xFFA32A29L
        ),
        KenyanBank(
            id = "im", name = "I&M Bank", shortName = "I&M",
            ussdCode = "*458#", altUssdCodes = listOf("*758#"),
            confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.I_AND_M,
            menuNames = listOf("I&M", "I and M", "IM Bank"), color = 0xFFE30613L
        ),
        KenyanBank(
            id = "dtb", name = "Diamond Trust Bank", shortName = "DTB",
            ussdCode = "*382#", altUssdCodes = listOf("*385#"),
            confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.DTB,
            menuNames = listOf("DTB", "Diamond Trust"), color = 0xFF003B71L
        ),
        KenyanBank(
            id = "stanchart", name = "Standard Chartered", shortName = "StanChart",
            ussdCode = "*722#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.STANCHART,
            menuNames = listOf("Standard Chartered", "StanChart", "SCB"), color = 0xFF0473EAL
        ),
        KenyanBank(
            id = "nbk", name = "National Bank", shortName = "National",
            ussdCode = "*625#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.NBK, mpesaPaybill = "547700",
            menuNames = listOf("National Bank", "NBK"), color = 0xFF00703CL
        ),
        KenyanBank(
            id = "sidian", name = "Sidian Bank", shortName = "Sidian",
            ussdCode = "*527#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.SIDIAN, mpesaPaybill = "111999",
            menuNames = listOf("Sidian"), color = 0xFF5B2C83L
        ),
        KenyanBank(
            id = "gtbank", name = "GTBank Kenya", shortName = "GTBank",
            ussdCode = "*878#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            source = MoneySource.GTBANK,
            menuNames = listOf("GTBank", "GT Bank", "Guaranty Trust"), color = 0xFFDD4F05L
        ),
        KenyanBank(
            id = "ecobank", name = "Ecobank Kenya", shortName = "Ecobank",
            ussdCode = "*335#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            mpesaPaybill = "700201",
            menuNames = listOf("Ecobank"), color = 0xFF005B82L
        ),
        KenyanBank(
            id = "boa", name = "Bank of Africa", shortName = "BOA",
            ussdCode = "*987#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            mpesaPaybill = "972900",
            menuNames = listOf("Bank of Africa", "BOA"), color = 0xFF1B5E9EL
        ),
        KenyanBank(
            id = "faulu", name = "Faulu Bank", shortName = "Faulu",
            ussdCode = "*339#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            menuNames = listOf("Faulu"), color = 0xFFF39200L
        ),
        KenyanBank(
            id = "hfc", name = "HFC Bank", shortName = "HFC",
            ussdCode = "*231#", altUssdCodes = listOf("*618#"),
            confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            menuNames = listOf("HFC", "HF Group", "Housing Finance"), color = 0xFF00558CL
        ),
        KenyanBank(
            id = "credit", name = "Credit Bank", shortName = "Credit Bank",
            ussdCode = "*669#", altUssdCodes = listOf("*699#"),
            confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            menuNames = listOf("Credit Bank"), color = 0xFF8C1D40L
        ),
        KenyanBank(
            id = "uba", name = "UBA Kenya", shortName = "UBA",
            ussdCode = "*368#", confidence = CodeConfidence.UNVERIFIED, pesalink = true,
            menuNames = listOf("UBA", "United Bank for Africa"), color = 0xFFD71920L
        )
    )

    /**
     * Pesalink members someone can send *to*. A bank needs no USSD code to receive, so
     * this is wider than [all]: the IPSL Dec 2026 member list.
     */
    val pesalinkRecipients: List<RecipientBank> =
        all.filter { it.pesalink }.map { RecipientBank(it.id, it.name, it.menuNames) } + listOf(
            RecipientBank("sbm", "SBM Bank", listOf("SBM")),
            RecipientBank("caritas", "Caritas Microfinance Bank", listOf("Caritas")),
            RecipientBank("victoria", "Victoria Commercial Bank", listOf("Victoria")),
            RecipientBank("access", "Access Bank Kenya", listOf("Access")),
            RecipientBank("citi", "Citibank", listOf("Citi")),
            RecipientBank("prime", "Prime Bank", listOf("Prime")),
            RecipientBank("paramount", "Paramount Bank", listOf("Paramount")),
            RecipientBank("choice", "Choice Microfinance Bank", listOf("Choice")),
            RecipientBank("stima", "Stima Sacco", listOf("Stima")),
            RecipientBank("cib", "Commercial International Bank", listOf("CIB", "Commercial International")),
            RecipientBank("abc", "African Banking Corporation", listOf("ABC", "African Banking")),
            RecipientBank("consolidated", "Consolidated Bank", listOf("Consolidated")),
            RecipientBank("mwalimu", "Mwalimu National Sacco", listOf("Mwalimu")),
            RecipientBank("kwft", "Kenya Women Microfinance Bank", listOf("KWFT", "Kenya Women"))
        ).sortedBy { it.name }

    /** Banks LipaBill can send from: Pesalink members with a USSD code. */
    val senders: List<KenyanBank> get() = all.filter { it.pesalink }

    fun byId(id: String): KenyanBank? = all.firstOrNull { it.id == id }

    fun recipientById(id: String): RecipientBank? = pesalinkRecipients.firstOrNull { it.id == id }

    fun forSource(source: MoneySource): KenyanBank? = all.firstOrNull { it.source == source }
}

/** A bank that can receive Pesalink, named the ways USSD menus write it. */
data class RecipientBank(val id: String, val name: String, val menuNames: List<String>)
