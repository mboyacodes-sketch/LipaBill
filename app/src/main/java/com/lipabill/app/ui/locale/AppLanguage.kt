package com.lipabill.app.ui.locale

import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.core.os.LocaleListCompat
import com.lipabill.app.LipaBillApp
import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.ui.permissions.FirstRunWizard
import com.lipabill.app.ui.permissions.IntroSlide
import com.lipabill.app.ui.permissions.SmsPermissionDisclosure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI language. Amharic is offered only in Ethiopia. Other countries follow the phone.
 * The saved choice is kept, and it applies again when the country is Ethiopia.
 */
enum class AppLanguage(val storage: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    AMHARIC("am");

    companion object {
        fun from(storage: String?): AppLanguage =
            entries.firstOrNull { it.storage == storage } ?: SYSTEM

        fun usesAmharic(language: AppLanguage, deviceLanguage: String, region: AppRegion): Boolean {
            if (region != AppRegion.ETHIOPIA) return false
            return when (language) {
                AMHARIC -> true
                ENGLISH -> false
                SYSTEM -> deviceLanguage.equals("am", ignoreCase = true)
            }
        }
    }
}

object AppLanguageController {
    private val _language = MutableStateFlow(AppLanguage.SYSTEM)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun restore(storage: String?, region: AppRegion) {
        val language = AppLanguage.from(storage)
        _language.value = language
        applyFor(region)
    }

    fun set(language: AppLanguage) {
        _language.value = language
        applyFor(ActiveRegion.current)
    }

    /** Amharic is applied only while the country is Ethiopia. */
    fun applyFor(region: AppRegion) {
        val effective = if (region == AppRegion.ETHIOPIA) _language.value else AppLanguage.SYSTEM
        applyLocales(effective)
    }

    /**
     * Resource strings (`stringResource`) follow this list. System clears it so
     * the phone language wins. Language-only tags leave the country on the SIM
     * and on the saved region.
     */
    private fun applyLocales(language: AppLanguage) {
        val desired = when (language) {
            AppLanguage.SYSTEM -> LocaleListCompat.getEmptyLocaleList()
            AppLanguage.ENGLISH -> LocaleListCompat.forLanguageTags("en")
            AppLanguage.AMHARIC -> LocaleListCompat.forLanguageTags("am")
        }
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() == desired.toLanguageTags()) return
        AppCompatDelegate.setApplicationLocales(desired)
    }
}

@Composable
fun rememberUsesAmharic(): Boolean {
    val language by AppLanguageController.language.collectAsState()
    val region by (LocalContext.current.applicationContext as LipaBillApp).appRegion.collectAsState()
    val device = LocaleList.getDefault().get(0)?.language ?: "en"
    return AppLanguage.usesAmharic(language, device, region)
}

/** Montserrat has no Ethiopic letters. System Noto draws those glyphs. */
fun TextStyle.script(text: String): TextStyle {
    val ethiopic = text.any { ch ->
        val code = ch.code
        code in 0x1200..0x139F || code in 0x2D80..0x2DDF || code in 0xAB00..0xAB2F
    }
    return if (ethiopic) copy(fontFamily = FontFamily.Default) else this
}

/**
 * First-draft Amharic for the screens people actually use.
 * Money words still need a native speaker. Unlisted lines stay English.
 */
object AppCopy {
    private val countryAmharic = mapOf(
        "Kenya" to "ኬንያ",
        "Tanzania" to "ታንዛኒያ",
        "Uganda" to "ዩጋንዳ",
        "Rwanda" to "ሩዋንዳ",
        "Ethiopia" to "ኢትዮጵያ"
    )

    @Composable
    fun text(english: String, amharic: String): String =
        if (rememberUsesAmharic()) amharic else english

    @Composable
    fun phrase(english: String): String {
        if (!rememberUsesAmharic()) return english
        return phrases[english] ?: english
    }

    /** Same map, for labels built outside composition (rows, notifications, PDFs). */
    fun lookup(english: String): String {
        val device = java.util.Locale.getDefault().language
        if (!AppLanguage.usesAmharic(AppLanguageController.language.value, device, ActiveRegion.current)) return english
        return phrases[english] ?: english
    }

    @Composable
    fun duePhrase(daysAway: Long, mayBe: Boolean = false): String {
        val base = when {
            daysAway == 0L -> "is due today"
            daysAway == 1L -> "is due tomorrow"
            daysAway > 1L -> "is due in $daysAway days"
            daysAway == -1L -> "was due yesterday"
            else -> "was due ${-daysAway} days ago"
        }
        if (!rememberUsesAmharic()) {
            return if (mayBe) base.replace("is due", "may be due") else base
        }
        return when {
            daysAway == 0L -> if (mayBe) "ዛሬ ሊከፈል ይችላል" else "ዛሬ የሚከፈል"
            daysAway == 1L -> if (mayBe) "ነገ ሊከፈል ይችላል" else "ነገ የሚከፈል"
            daysAway > 1L -> if (mayBe) "በ$daysAway ቀን ውስጥ ሊከፈል ይችላል" else "በ$daysAway ቀን ውስጥ የሚከፈል"
            daysAway == -1L -> "ትናንት መከፈል ነበረበት"
            else -> "ከ${-daysAway} ቀን በፊት መከፈል ነበረበት"
        }
    }

    @Composable
    fun perDay(amount: String): String =
        if (rememberUsesAmharic()) "በቀን $amount" else "$amount a day"

    /** The safe-to-spend leftover, named so it is not read as a daily rate. */
    @Composable
    fun amountLeft(amount: String): String =
        text("$amount left", "$amount ቀርቷል")

    @Composable
    fun nothingHeldBack(): String =
        text("Nothing held back", "ምንም አልተያዘም")

    @Composable
    fun introSlides(): List<IntroSlide> {
        val english = FirstRunWizard.INTRO_SLIDES
        if (!rememberUsesAmharic()) return english
        val names = AppRegion.entries.filter { it.canSendPay }.map { countryAmharic[it.label] ?: it.label }
        val joined = if (names.size <= 1) names.joinToString()
        else names.dropLast(1).joinToString("፣ ") + " እና " + names.last()
        return listOf(
            IntroSlide(
                "ገንዘብዎ።\nአንድ ግልጽ ታሪክ።",
                "ቦርሳዎች እና ባንኮች በአንድ ቦታ፣ ከሚደርሱዎት መልዕክቶች። ከዚያ ይላኩ፣ ይክፈሉ፣ ወይም ፓስ ያሳዩ።"
            ),
            IntroSlide(
                "ገንዘብ ይላኩ።\nያለ ጭንቀት።",
                "በ$joined በጥቂት ንክኪ ይላኩ እና ይክፈሉ፣ በትክክለኛው ሲም። የሚስጥር ቁጥርዎ አይቀመጥም።"
            ),
            IntroSlide(
                "ትንሽ እርምጃ።\nትልቅ እቅድ።",
                "ገንዘብዎን ያቅዱ፣ ትኬቶችዎን ያስቀምጡ፣ እና ወጪውን ይመልከቱ።"
            )
        )
    }

    @Composable
    fun introFooter(): String = text(
        FirstRunWizard.INTRO_FOOTER,
        "በዚህ ስልክ ላይ ተመስጥሮ ይቀመጣል። በLipaBill አገልጋይ ላይ ምንም አይቀመጥም።"
    )

    private val phrases = mapOf(
        "Skip" to "ዝለል",
        "Skip to app" to "ወደ መተግበሪያው ዝለል",
        "Continue" to "ቀጥል",
        "Get started" to "ጀምር",
        "Safe to spend" to "ዛሬ መውጣት የሚቻል",
        "A day" to "በቀን",
        "Days left" to "የቀሩ ቀናት",
        "Payday" to "የደመወዝ ቀን",
        "End of the month" to "የወሩ መጨረሻ",
        "Income day" to "የገቢ ቀን",
        "Out of" to "ከ",
        "Held back" to "የተያዘ",
        "Nothing" to "ምንም",
        "Shows once a message with your balance arrives." to "ቀሪ ሂሳብ ያለው መልዕክት ሲደርስ ይታያል።",
        "Habits" to "ልማዶች",
        "Weekly check-in" to "የሳምንቱ ምርመራ",
        "Nothing here yet" to "እስካሁን ምንም የለም",
        "Pull down to load payment messages from the wallets and banks you chose." to
            "ከመረጧቸው ቦርሳዎች እና ባንኮች የክፍያ መልዕክቶችን ለመጫን ወደ ታች ይጎትቱ።",
        "Your transactions will show up here" to "ክፍያዎችዎ እዚህ ይታያሉ",
        "Allow SMS so LipaBill can read confirmation texts and show " +
            "where your money went. Encrypted on this phone. " +
            "It does not send SMS or read OTPs." to
            "LipaBill የክፍያ ማረጋገጫ መልዕክቶችን አንብቦ ገንዘብዎ የት እንደሄደ ያሳያል። በዚህ ስልክ ላይ ተመስጥሮ ይቀመጣል። ኤስኤምኤስ አይልክም፣ የአንድ ጊዜ የይለፍ ቃልም አያነብም።",
        "Language" to "ቋንቋ",
        "Phone" to "ስልክ",
        "Home, Insights, Habits, Request, and Settings follow this choice." to
            "መነሻ፣ ግንዛቤ፣ ልማዶች፣ ጥያቄ እና ቅንብሮች ይህን ምርጫ ይከተላሉ።",
        "Home" to "መነሻ",
        "Insights" to "ግንዛቤ",
        "Fuliza insights" to "የፉሊዛ ግንዛቤ",
        "Settings" to "ቅንብሮች",
        "Request" to "ጥያቄ",
        "Transactions" to "ግብይቶች",
        "Me" to "እኔ",
        "Scan" to "ቃኝ",
        "Scan to pay" to "ለመክፈል ቃኝ",
        "Scan to Pay" to "ለመክፈል ቃኝ",
        "Passes" to "ፓሶች",
        "Send" to "ላክ",
        "Pay" to "ክፈል",
        "Add" to "ጨምር",
        "Edit" to "አርም",
        "Save" to "አስቀምጥ",
        "Cancel" to "ሰርዝ",
        "Delete" to "አጥፋ",
        "Share" to "አጋራ",
        "Back" to "ተመለስ",
        "Done" to "ተጠናቋል",
        "OK" to "እሺ",
        "Apply" to "ተግብር",
        "Start" to "ጀምር",
        "Filter" to "ማጣሪያ",
        "Show" to "አሳይ",
        "See all" to "ሁሉንም አሳይ",
        "Show all" to "ሁሉንም አሳይ",
        "Show all history" to "ሙሉ ታሪክ አሳይ",
        "Clear all" to "ሁሉንም አጽዳ",
        "Clear filter" to "ማጣሪያ አጽዳ",
        "All" to "ሁሉ",
        "Favourites" to "ተወዳጆች",
        "Favorites" to "ተወዳጆች",
        "Today" to "ዛሬ",
        "Yesterday" to "ትናንት",
        "Tomorrow" to "ነገ",
        "Country" to "ሀገር",
        "Country and wallets" to "ሀገር እና ቦርሳዎች",
        "Region" to "ክልል",
        "Wallets and banks" to "ቦርሳዎች እና ባንኮች",
        "Payments" to "ክፍያዎች",
        "Socials" to "ማህበራዊ",
        "Security" to "ደህንነት",
        "About" to "ስለ",
        "Privacy" to "ግላዊነት",
        "Support" to "ድጋፍ",
        "Email" to "ኢሜይል",
        "Appearance" to "ገጽታ",
        "Dark mode" to "ጨለማ ገጽ",
        "Dark screens for night use. Passes stay white so they scan." to
            "ለሌሊት ጨለማ ገጾች። ፓሶች እንዲቃኙ ነጭ ሆነው ይቀራሉ።",
        "Text size" to "የጽሑፍ መጠን",
        "System" to "ስልክ",
        "Light" to "ብርሃን",
        "Dark" to "ጨለማ",
        "Small" to "ትንሽ",
        "Default" to "መደበኛ",
        "Medium" to "መካከለኛ",
        "Large" to "ትልቅ",
        "Extra large" to "በጣም ትልቅ",
        "XL" to "በጣም ትልቅ",
        "Your preferences" to "ምርጫዎችዎ",
        "Money sources" to "የገንዘብ ምንጮች",
        "Automatic import" to "ራስ-ሰር ማስገባት",
        "M-PESA statement" to "የM-PESA መግለጫ",
        "Import M-PESA statement" to "የM-PESA መግለጫ አስገባ",
        "Import an M-PESA statement" to "የM-PESA መግለጫ አስገባ",
        "Choose" to "ምረጥ",
        "Bring in your M-Pesa history" to "የM-Pesa ታሪክዎን ያስገቡ",
        "Texts only catch new messages. A Safaricom statement fills in everything before that — read on this phone, never uploaded." to
            "ጽሑፎች አዲስ መልዕክቶችን ብቻ ይይዛሉ። የSafaricom መግለጫ ከዚያ በፊት ያለውን ሁሉ ይሞላል — በዚህ ስልክ ላይ ይነበባል፣ አይላክም።",
        "Get your statement" to "መግለጫዎን ያግኙ",
        "In the M-PESA app, open Statements and request a full statement for the dates you want." to
            "በM-PESA መተግበሪያ ውስጥ መግለጫዎችን ከፍተው ለሚፈልጓቸው ቀናት ሙሉ መግለጫ ይጠይቁ።",
        "Safaricom emails you a PDF. It’s locked with your ID number." to
            "Safaricom PDF ይልክልዎታል። በመታወቂያ ቁጥርዎ ተቆልፏል።",
        "Save the PDF, then choose it below." to "PDFውን ያስቀምጡ፣ ከዚያ ከታች ይምረጡት።",
        "Transactions already in LipaBill — from texts or an earlier statement — are skipped, so you can import overlapping statements safely." to
            "በLipaBill ውስጥ ያሉ ግብይቶች — ከጽሑፍ ወይም ከቀድሞ መግለጫ — ይዘላሉ፣ ስለዚህ የተደራረቡ መግለጫዎችን በደህና ማስገባት ይችላሉ።",
        "Used once to open the file on this phone. LipaBill never saves it." to
            "ፋይሉን በዚህ ስልክ ላይ ለመክፈት አንድ ጊዜ ይጠቅማል። LipaBill አያስቀምጠውም።",
        "New to LipaBill" to "ለLipaBill አዲስ",
        "Already in LipaBill" to "በLipaBill ውስጥ ያለ",
        "Money in" to "ገንዘብ ገቢ",
        "Money out" to "ገንዘብ ወጪ",
        "Fees matched to payments" to "ከክፍያዎች ጋር የተያያዙ ኮሚሽኖች",
        "Failed rows skipped" to "ያልተሳኩ ረድፎች ተዘልለዋል",
        "Most recent" to "በጣም የቅርብ",
        "Choose a different file" to "ሌላ ፋይል ይምረጡ",
        "Nothing new to import" to "የሚገባ አዲስ ነገር የለም",
        "transaction" to "ግብይት",
        "transactions" to "ግብይቶች",
        "Check the numbers look right before importing. Anything already in LipaBill is skipped." to
            "ከማስገባትዎ በፊት ቁጥሮቹ ትክክል መሆናቸውን ያረጋግጡ። በLipaBill ውስጥ ያለ ሁሉ ይዘላል።",
        "Added to your ledger" to "ወደ መዝገብዎ ታክሏል",
        "were already in LipaBill and were skipped." to "በLipaBill ውስጥ ነበሩ እና ተዘልለዋል።",
        "Bring in older M-PESA payments from a Safaricom statement. Payments already read from texts are skipped." to
            "የቆዩ የM-PESA ክፍያዎችን ከSafaricom መግለጫ ያስገቡ። ከጽሑፍ የተነበቡ ክፍያዎች ይዘላሉ።",
        "SMS already brings in new confirmations. A Safaricom statement fills in older M-PESA payments, including ones whose texts are gone. It’s read on this phone and never uploaded." to
            "ኤስኤምኤስ አዲስ ማረጋገጫዎችን ያስገባል። የSafaricom መግለጫ ጽሑፋቸው የጠፋባቸውንም ጨምሮ የቆዩ የM-PESA ክፍያዎችን ይሞላል። በዚህ ስልክ ላይ ይነበባል፣ አይላክም።",
        "In the M-PESA app, open Statements and request a full statement. Safaricom emails a PDF locked with your ID number. Save it, then choose it here." to
            "በM-PESA መተግበሪያ ውስጥ መግለጫዎችን ከፍተው ሙሉ መግለጫ ይጠይቁ። Safaricom በመታወቂያ ቁጥር የተቆለፈ PDF ይልካል። ያስቀምጡት፣ ከዚያ እዚህ ይምረጡት።",
        "Choose statement PDF" to "የመግለጫ PDF ይምረጡ",
        "Opening…" to "እየተከፈተ ነው…",
        "Unlock statement" to "መግለጫውን ክፈት",
        "Unlock" to "ክፈት",
        "ID or passport number" to "መታወቂያ ወይም ፓስፖርት ቁጥር",
        "Safaricom locks this PDF with the ID or passport number on your M-PESA account." to
            "Safaricom ይህን PDF በM-PESA መለያዎ ላይ ባለው መታወቂያ ወይም ፓስፖርት ቁጥር ይቆልፈዋል።",
        "That didn’t work. Safaricom statements are usually locked with the ID number on your M-PESA account." to
            "አልሰራም። የSafaricom መግለጫዎች ብዙውን ጊዜ በM-PESA መለያዎ ላይ ባለው መታወቂያ ቁጥር ይቆለፋሉ።",
        "This statement couldn’t be opened. Save the PDF to Files and try again." to
            "ይህ መግለጫ ሊከፈት አልቻለም። PDFውን ወደ ፋይሎች ያስቀምጡ እና እንደገና ይሞክሩ።",
        "This doesn’t look like an M-PESA statement. Request a full statement from the M-PESA app and try again." to
            "ይህ የM-PESA መግለጫ አይመስልም። ከM-PESA መተግበሪያ ሙሉ መግለጫ ጠይቀው እንደገና ይሞክሩ።",
        "No completed transactions were found in this statement." to "በዚህ መግለጫ ውስጥ የተጠናቀቀ ግብይት አልተገኘም።",
        "What’s in this statement" to "በዚህ መግለጫ ውስጥ ያለው",
        "Import" to "አስገባ",
        "Importing…" to "እየገባ ነው…",
        "Nothing new. Every payment in this statement was already in LipaBill." to
            "አዲስ ነገር የለም። በዚህ መግለጫ ውስጥ ያለው ክፍያ ሁሉ በLipaBill ውስጥ ነበር።",
        "Hide balance" to "ቀሪ ሂሳብ ደብቅ",
        "Require Face ID or passcode" to "Face ID ወይም የይለፍ ኮድ ጠይቅ",
        "Lock after" to "ከዚህ በኋላ ቆልፍ",
        "Ask to unlock again after you've been away this long." to
            "ለዚህ ያህል ጊዜ ከሄዱ በኋላ እንደገና ለመክፈት ይጠይቃል።",
        "Lock now" to "አሁን ቆልፍ",
        "Immediately" to "ወዲያው",
        "1 min" to "1 ደቂቃ",
        "2 min" to "2 ደቂቃ",
        "5 min" to "5 ደቂቃ",
        "10 min" to "10 ደቂቃ",
        "15 min" to "15 ደቂቃ",
        "30 min" to "30 ደቂቃ",
        "Off" to "ጠፍቷል",
        "Privacy policy" to "የግላዊነት ፖሊሲ",
        "Encrypted on this iPhone" to "በዚህ አይፎን ላይ ተመስጥሯል",
        "No account or PIN needed" to "መለያ ወይም ፒን አያስፈልግም",
        "Fill payment screens" to "የክፍያ ገጾችን ሙላ",
        "Keep payments ready" to "ክፍያዎች ዝግጁ ይሁኑ",
        "Allow unrestricted battery use and add LipaBill to Never sleeping apps, so payments don't stop halfway." to
            "ባትሪ ያለ ገደብ እንዲሰራ ፍቀዱ እና LipaBillን ወደ የማይተኙ መተግበሪያዎች ይጨምሩ፣ ክፍያ በመሃል ላይ እንዳይቆም።",
        "Automatic repeat" to "ራስ-ሰር ድገማ",
        "Repeats a past payment for you. When off, LipaBill copies the details so you can pay yourself." to
            "ያለፈ ክፍያን ይደግማል። ሲጠፋ LipaBill ዝርዝሩን ይቀዳል እርስዎ እራስዎ እንዲከፍሉ።",
        "Opt in to Fuliza" to "ፉሊዛን ያብሩ",
        "Opens Safaricom’s Fuliza screens on *334#." to "የSafaricom ፉሊዛ ገጾችን በ*334# ይከፍታል።",
        "Evening before" to "ከአንድ ቀን በፊት ማታ",
        "A reminder the day before." to "ከአንድ ቀን በፊት ማስታወሻ።",
        "Ahead of time" to "አስቀድሞ",
        "A reminder a few hours before it starts." to "ከመጀመሩ ጥቂት ሰዓታት በፊት ማስታወሻ።",
        "Morning of" to "በዕለቱ ጠዋት",
        "For events starting by 9 am, this comes two hours earlier." to
            "እስከ 9 ሰዓት ለሚጀምሩ ዝግጅቶች ይህ ሁለት ሰዓት ቀድሞ ይመጣል።",
        "Payment SIM" to "የክፍያ ሲም",
        "Allow SIM access to choose the line." to "መስመሩን ለመምረጥ የሲም ፈቃድ ይስጡ።",
        "Allow" to "ፍቀድ",
        "No SIM in this phone." to "በዚህ ስልክ ሲም የለም።",
        "Check for updates" to "ዝማኔ ፈልግ",
        "Kenya" to "ኬንያ",
        "Tanzania" to "ታንዛኒያ",
        "Uganda" to "ዩጋንዳ",
        "Rwanda" to "ሩዋንዳ",
        "Ethiopia" to "ኢትዮጵያ",
        "Sent" to "የተላከ",
        "Received" to "የገባ",
        "Spent" to "የወጣ",
        "Paybill" to "ፔይቢል",
        "Buy Goods" to "ዕቃ ግዢ",
        "Till" to "ቲል",
        "Pochi" to "ፖቺ",
        "Pochi La Biashara" to "ፖቺ ላ ቢያሻራ",
        "Withdraw" to "ገንዘብ አውጣ",
        "Withdrawal" to "ገንዘብ ማውጣት",
        "Deposit" to "ገንዘብ አስገባ",
        "Reversed" to "የተመለሰ",
        "Reversal" to "መመለስ",
        "Savings" to "ቁጠባ",
        "Airtime" to "ኤርታይም",
        "Unknown" to "ያልታወቀ",
        "Payment" to "ክፍያ",
        "Manual" to "በእጅ",
        "Bank" to "ባንክ",
        "Other" to "ሌላ",
        "Food" to "ምግብ",
        "Essentials" to "አስፈላጊዎች",
        "Transport" to "መጓጓዣ",
        "Bills" to "ሂሳቦች",
        "People" to "ሰዎች",
        "Shopping" to "ግዢ",
        "On track" to "በመንገድ ላይ",
        "Watch" to "ተመልከት",
        "Over" to "አልፏል",
        "Week" to "ሳምንት",
        "Month" to "ወር",
        "Year" to "ዓመት",
        "New" to "አዲስ",
        "due" to "የሚከፈል",
        "Period" to "ጊዜ",
        "Coming up" to "የሚመጣ",
        "Savings goals" to "የቁጠባ ግቦች",
        "Budgets this month" to "የዚህ ወር በጀቶች",
        "Your plan" to "እቅድዎ",
        "Not a bill" to "ሂሳብ አይደለም",
        "Yes, it repeats" to "አዎ፣ ይደገማል",
        "Not yet" to "ገና አይደለም",
        "Nothing moved this day" to "በዚህ ቀን ምንም አልተንቀሳቀሰም",
        "Show these in transactions" to "እነዚህን በግብይቶች አሳይ",
        "Check in now" to "አሁን ይመዝገቡ",
        "Filter payments" to "ክፍያዎችን አጣራ",
        "Your payments will show here" to "ክፍያዎችዎ እዚህ ይታያሉ",
        "No payments found yet" to "ገና ክፍያ አልተገኘም",
        "Allow SMS" to "ኤስኤምኤስ ፍቀድ",
        "Allow SMS to see your transactions" to "ግብይቶችዎን ለማየት ኤስኤምኤስ ይፍቀዱ",
        "Reading your messages…" to "መልዕክቶችዎን በማንበብ ላይ…",
        "Check my messages now" to "መልዕክቶቼን አሁን ፈትሽ",
        "Your weekly check-in is ready" to "የሳምንቱ ምርመራ ዝግጁ ነው",
        "A look back at last week" to "የባለፈው ሳምንት እይታ",
        "See plan" to "እቅዱን አሳይ",
        "See Fuliza" to "ፉሊዛን አሳይ",
        "Show Fuliza messages" to "የፉሊዛ መልዕክቶችን አሳይ",
        "Daily charges since your last Fuliza message are not in this amount." to "ከመጨረሻው የፉሊዛ መልዕክት በኋላ ያሉት ዕለታዊ ክፍያዎች በዚህ መጠን ውስጥ የሉም።",
        "Open pass" to "ፓሱን ክፈት",
        "3 quick guesses about your week" to "ስለ ሳምንትዎ 3 ፈጣን ግምቶች",
        "Overdraft on M-Pesa" to "በM-Pesa ላይ ተጨማሪ ብድር",
        "Fuliza" to "ፉሊዛ",
        "Amount" to "መጠን",
        "Number" to "ቁጥር",
        "Account" to "ሂሳብ",
        "Contact" to "እውቂያ",
        "codes people can scan" to "ሰዎች ሊቃኙት የሚችሉት ኮዶች",
        "Swipe to see your other payment details" to "ሌሎች የክፍያ ዝርዝሮችዎን ለማየት ያንሸራትቱ",
        "Swipe to see your other socials" to "ሌሎች ማህበራዊ መለያዎችዎን ለማየት ያንሸራትቱ",
        "Tap the code to copy the link" to "ሊንኩን ለመቅዳት ኮዱን ይንኩ",
        "Keep the same code" to "ተመሳሳይ ኮድ ጠብቅ",
        "Get paid with a QR" to "በQR ኮድ ክፍያ ይቀበሉ",
        "Add payment details" to "የክፍያ ዝርዝር ጨምር",
        "Pay link" to "የክፍያ ሊንክ",
        "Link copied" to "ሊንኩ ተቀድቷል",
        "Couldn’t copy right now" to "አሁን መቅዳት አልተቻለም",
        "Couldn’t share right now" to "አሁን ማጋራት አልተቻለም",
        "Stays the same every day." to "በየቀኑ ተመሳሳይ ነው።",
        "Refreshes each day." to "በየቀኑ ይታደሳል።",
        "No end date" to "የማብቂያ ቀን የለም",
        "Valid today only" to "ዛሬ ብቻ ይሰራል",
        "Mobile money number" to "የሞባይል ገንዘብ ቁጥር",
        "Till number" to "የቲል ቁጥር",
        "Paybill number" to "የፔይቢል ቁጥር",
        "Account number" to "የሂሳብ ቁጥር",
        "Buy Goods till that should receive the money." to "ገንዘቡ የሚገባበት የዕቃ ግዢ ቲል።",
        "Paybill and account that should receive the money." to "ገንዘቡ የሚገባበት ፔይቢል እና ሂሳብ።",
        "Allow camera" to "ካሜራ ፍቀድ",
        "Pick a screenshot instead" to "በምትኩ ቅጽበታዊ ገጽ ይምረጡ",
        "Country code" to "የሀገር ኮድ",
        "Used for Contact, WhatsApp, and other phone-based profiles." to
            "ለእውቂያ፣ ዋትስአፕ እና ሌሎች በስልክ ለሚሰሩ መገለጫዎች ይውላል።",
        "Add transaction" to "ግብይት ጨምር",
        "Paste message" to "መልዕክት ለጥፍ",
        "Type it in" to "እራስዎ ይጻፉ",
        "Confirmation message" to "የማረጋገጫ መልዕክት",
        "Check before saving" to "ከማስቀመጥዎ በፊት ይፈትሹ",
        "Type it in instead" to "በምትኩ እራስዎ ይጻፉ",
        "How" to "እንዴት",
        "Type" to "ዓይነት",
        "Try again" to "እንደገና ሞክር",
        "Nothing in your ledger matches this filter." to "በመዝገብዎ ውስጥ ይህ ማጣሪያ ምንም አላገኘም።",
        "LipaBill is locked" to "LipaBill ተቆልፏል",
        "Use Face ID or your device passcode to open your money history." to
            "የገንዘብ ታሪክዎን ለመክፈት Face ID ወይም የስልክዎን የይለፍ ኮድ ይጠቀሙ።",
        "Copy receipt code" to "የደረሰኝ ኮድ ቅዳ",
        "Delete transaction" to "ግብይቱን አጥፋ",
        "This removes the transaction from your encrypted ledger." to
            "ይህ ግብይቱን ከተመሰጠረው መዝገብዎ ያስወግዳል።",
        "Review destination" to "መድረሻውን ይገምግሙ",
        "Confirm the recipient in your payment app before sending." to
            "ከመላክዎ በፊት ተቀባዩን በክፍያ መተግበሪያዎ ያረጋግጡ።",
        "Pay in your M-Pesa or wallet app. LipaBill can’t send payments on iPhone." to
            "በM-Pesa ወይም በቦርሳ መተግበሪያዎ ይክፈሉ። LipaBill በአይፎን ላይ ክፍያ መላክ አይችልም።",
        "Quiet week" to "ጸጥ ያለ ሳምንት",
        "Pause food delivery" to "የምግብ ማድረስ አቁም",
        "Fee-light week" to "የዝቅተኛ ክፍያ ሳምንት",
        "Payday pause" to "የደመወዝ ቀን እረፍት",
        "Cash-out free week" to "ገንዘብ ሳያወጡ ሳምንት",
        "Skip a payee" to "አንድ ተቀባይ ይዝለሉ",
        "Weekly review" to "የሳምንት ግምገማ",
        "End challenge" to "ፈተናውን ጨርስ",
        "Try this challenge" to "ይህን ፈተና ሞክር",
        "Not me" to "እኔ አይደለሁም",
        "Not me — hide this" to "እኔ አይደለሁም — ይህን ደብቅ",
        "Running" to "በሂደት ላይ",
        "Start challenge" to "ፈተና ጀምር",
        "Day by day" to "ቀን በቀን",
        "Past challenges" to "ያለፉ ፈተናዎች",
        "Mark week as reviewed" to "ሳምንቱን እንደተገመገመ ምልክት አድርግ",
        "Reviewed this week" to "በዚህ ሳምንት ተገምግሟል",
        "Your first review arrives after a full week of payments." to
            "የመጀመሪያው ግምገማ ከሙሉ የክፍያ ሳምንት በኋላ ይመጣል።",
        "Three challenges are running — finish or end one to start another." to
            "ሦስት ፈተናዎች እየሄዱ ነው — ሌላ ለመጀመር አንዱን ይጨርሱ ወይም ያቁሙ።",
        "Skip someone" to "አንድን ሰው ይዝለሉ",
        "Someone else" to "ሌላ ሰው",
        "Recent" to "የቅርብ ጊዜ",
        "Name what you are saving for. Savings transfers in the ledger fill it in." to
            "የሚቆጥቡለትን ይሰይሙ። በመዝገቡ ውስጥ ያሉ የቁጠባ ዝውውሮች ይሞሉታል።",
        "No goals yet. Add rent, school fees, or an emergency pot." to
            "ገና ግብ የለም። ኪራይ፣ የትምህርት ክፍያ ወይም የድንገተኛ ገንዘብ ይጨምሩ።",
        "New goal" to "አዲስ ግብ",
        "Edit goal" to "ግብ አርም",
        "Delete goal" to "ግብ አጥፋ",
        "Reach by" to "እስከዚህ ድረስ",
        "Monthly limits by category. Pace updates as payments land in the ledger." to
            "በዓይነት ወርሃዊ ገደቦች። ክፍያ ሲገባ ፍጥነቱ ይታደሳል።",
        "No budgets yet. Add one for food, bills, transport, or shopping." to
            "ገና በጀት የለም። ለምግብ፣ ሂሳብ፣ መጓጓዣ ወይም ግዢ አንድ ይጨምሩ።",
        "Budget" to "በጀት",
        "What you can spend after bills due before payday." to
            "ከደመወዝ በፊት ከሚከፈሉ ሂሳቦች በኋላ ማውጣት የሚችሉት።",
        "Standing bills detected from your ledger — never rewritten into history." to
            "ከመዝገብዎ የተገኙ ቋሚ ሂሳቦች — ወደ ታሪክ አይፃፉም።",
        "Does this repeat?" to "ይህ ይደገማል?",
        "Confirm a bill to pin it in Coming up. Mark Not a bill to hide it." to
            "ሂሳቡን በሚመጡት ውስጥ ለማስቀመጥ ያረጋግጡ። ለመደበቅ ሂሳብ አይደለም ይበሉ።",
        "No money went out in this week." to "በዚህ ሳምንት ገንዘብ አልወጣም።",
        "No money went out in this month." to "በዚህ ወር ገንዘብ አልወጣም።",
        "No money went out in this year." to "በዚህ ዓመት ገንዘብ አልወጣም።",
        "Person" to "ሰው",
        "Business" to "ንግድ",
        "Added to your history" to "ወደ ታሪክዎ ታክሏል",
        "Example: your payments will look like this" to "ምሳሌ፦ ክፍያዎችዎ ይህን ይመስላሉ",
        "Manual entry stays available. Disabled sources are hidden from your home filters." to
            "በእጅ ማስገባት ይቀራል። የጠፉ ምንጮች ከመነሻ ማጣሪያዎች ይደበቃሉ።",
        "Add M-Pesa confirmations automatically with an iOS Shortcuts automation." to
            "የM-Pesa ማረጋገጫዎችን በiOS Shortcuts ራስ-ሰር ያስገቡ።",
        "System follows your iPhone’s Text Size. Medium is the iPhone default; Small fits more on screen, and Large and Extra large make LipaBill’s text bigger." to
            "ስልክ የአይፎንዎን የጽሑፍ መጠን ይከተላል። መካከለኛ የአይፎን መደበኛ ነው። ትንሽ በገጹ ላይ ተጨማሪ ያስገባል፣ ትልቅ እና በጣም ትልቅ የLipaBill ጽሑፍን ያሳድጋሉ።",
        "Lock LipaBill when you leave it and require authentication when you return. Immediately locks as soon as you switch away." to
            "LipaBillን ሲለቁት ይቆልፋል እና ሲመለሱ ማረጋገጫ ይጠይቃል። ወዲያው ከሄዱ ወዲያው ይቆልፋል።",
        "Developer" to "ገንቢ",
        "Load sample data" to "የናሙና መረጃ ጫን",
        "Remove sample data" to "የናሙና መረጃ አስወግድ",
        "Screen recording" to "የማያ ቀረጻ",
        "Show mock details unblurred" to "የናሙና ዝርዝር ግልጽ አሳይ",
        "Till code any app can scan" to "ማንኛውም መተግበሪያ ሊቃነው የሚችል የቲል ኮድ",
        "Skip setup wizard" to "የማዋቀር ጠንቋይን ዝለል",
        "Replay setup wizard" to "የማዋቀር ጠንቋይን እንደገና ክፈት",
        "No one place stands out this period." to "በዚህ ጊዜ አንድ ቦታ አይለይም።",
        "Remove" to "አስወግድ",
        "What for" to "ለምን",
        "By when" to "መቼ",
        "Monthly limit (KSh)" to "ወርሃዊ ገደብ",
        "Target (KSh)" to "ግብ",
        "Last payments" to "የመጨረሻ ክፍያዎች",
        "iOS preview" to "የአይኦኤስ ቅድመ እይታ",
        FirstRunWizard.WELCOME_TITLE to "ገንዘብዎ።\nአንድ ግልጽ ታሪክ።",
        FirstRunWizard.WELCOME_BODY to
            "ቦርሳዎች እና ባንኮች በአንድ ቦታ፣ ከሚደርሱዎት መልዕክቶች። ከዚያ ይላኩ፣ ይክፈሉ፣ ወይም ፓስ ያሳዩ።",
        FirstRunWizard.PROVIDERS_TITLE to "የትኞቹን ቦርሳዎች እና ባንኮች ይጠቀማሉ?",
        FirstRunWizard.PROVIDERS_BODY to
            "ቦርሳዎች በዚህ ስልክ ውስጥ ካሉ ሲሞች ጋር ይገናኛሉ። የሚጠቀሙባቸውን ባንኮች ይጨምሩ። እስከ 5 ይምረጡ። በቅንብሮች መቀየር ይችላሉ።",
        SmsPermissionDisclosure.TITLE to "ለገንዘብ አስተዳደር ኤስኤምኤስ",
        SmsPermissionDisclosure.STANDARD_BODY to
            "የLipaBill ዋና ሥራ በስልኩ ላይ የገንዘብ አስተዳደር ነው። ያበሩዋቸውን የቦርሳ እና የባንክ ማረጋገጫ መልዕክቶች አንብቦ የተመሰጠረ ታሪክ፣ ቀሪ ሂሳብ እና የወጪ እይታ ይገነባል፣ እና በራስ-ሰር ያዘምናል። ማረጋገጫዎቹ በዚህ ስልክ ላይ ተመስጥረው ይቀራሉ፣ አይጫኑም አይጋሩም። LipaBill ኤስኤምኤስ አይልክም፣ የአንድ ጊዜ የይለፍ ቃል አያነብም፣ የመልዕክት መተግበሪያዎም አይደለም። ያለ ኤስኤምኤስ መቀጠል ይችላሉ። ታሪኩ ፈቃድ እስኪሰጡ ባዶ ይቆያል።",
        "SMS access is on. Your money history can now load on this phone." to
            "የኤስኤምኤስ ፈቃድ በርቷል። የገንዘብ ታሪክዎ አሁን በዚህ ስልክ ላይ መጫን ይችላል።"
    )
}
