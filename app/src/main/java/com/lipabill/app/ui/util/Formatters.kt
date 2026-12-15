package com.lipabill.app.ui.util

import com.lipabill.app.data.model.ActiveRegion
import com.lipabill.app.data.model.AppRegion
import com.lipabill.app.data.model.TransactionType
import com.lipabill.app.data.model.notesValue
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.UK)

// NumberFormat is not thread-safe; one instance per thread instead of one per list row.
private val wholeAmountFormat = ThreadLocal.withInitial {
    NumberFormat.getIntegerInstance(Locale.US)
}
private val centsAmountFormat = ThreadLocal.withInitial {
    NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
}

/**
 * Symbol written in front of a whole-unit amount.
 * Kenya stays "KSh". Every other region uses [AppRegion.currencySymbol].
 */
fun moneySymbol(region: AppRegion = ActiveRegion.current): String =
    if (region == AppRegion.KENYA) "KSh" else region.currencySymbol

/** Whole units the person reads: "KSh 6,450" in Kenya, "Br 6,450" in Ethiopia, and so on. */
fun formatWholeMoney(amount: Double, region: AppRegion = ActiveRegion.current): String =
    moneySymbol(region) + " " + wholeAmountFormat.get()!!.format(Math.round(amount))

/** [formatWholeMoney] for the active region. The name stays so existing call sites share one rule. */
fun formatKsh(amount: Double): String = formatWholeMoney(amount)

fun formatKes(amount: Double?): String {
    if (amount == null) return "—"
    return centsAmountFormat.get()!!.format(amount)
}

/** Whole shillings and the ".cc" tail, so a hero amount can set them in two sizes. */
fun splitKesCents(formatted: String): Pair<String, String?> {
    val dot = formatted.lastIndexOf('.')
    if (dot <= 0 || formatted.length - dot != 3) return formatted to null
    val cents = formatted.substring(dot + 1)
    if (!cents.all { it.isDigit() }) return formatted to null
    return formatted.substring(0, dot) to formatted.substring(dot)
}

fun formatTimestamp(millis: Long): String {
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(dateTimeFormat)
}

private val eventDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM, yyyy", Locale.ENGLISH)
private val eventTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun formatTravelClock(zoned: ZonedDateTime): String = zoned.format(eventTimeFormat)

data class EventSchedule(val date: String?, val time: String?)

/** Date on one line, clock time on the other. An end instant extends whichever line it changes. */
fun formatEventSchedule(startMillis: Long?, notes: String?): EventSchedule {
    val end = notes.notesValue("Ends")?.toLongOrNull()
    return EventSchedule(
        date = startMillis?.let { formatEventDateLabel(it, end) },
        time = notes.notesValue("Time") ?: startMillis?.let { formatEventTimeLabel(it, end) }
    )
}

/** Calendar date for a pass. A second day is included when the event crosses midnight. */
private fun formatEventDateLabel(startMillis: Long, endMillis: Long? = null): String {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(startMillis).atZone(zone)
    val startDate = start.format(eventDateFormat)
    val end = endMillis?.let { Instant.ofEpochMilli(it).atZone(zone) } ?: return startDate
    if (end.toLocalDate() == start.toLocalDate()) return startDate
    return "$startDate – ${end.format(eventDateFormat)}"
}

/**
 * Clock time for a pass. Midnight-only values are dates, so they stay off this line.
 * A later end time is shown on the same line.
 */
private fun formatEventTimeLabel(startMillis: Long, endMillis: Long? = null): String? {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(startMillis).atZone(zone)
    val end = endMillis?.let { Instant.ofEpochMilli(it).atZone(zone) }
    val startText = start.format(eventTimeFormat)
    val endText = end?.format(eventTimeFormat)
    val startHasTime = start.toLocalTime() != LocalTime.MIDNIGHT
    val endHasTime = end != null && end.toLocalTime() != LocalTime.MIDNIGHT
    if (!startHasTime && !endHasTime) return null
    if (endText == null || endText == startText) return startText
    return "$startText – $endText"
}

/**
 * Event start for tickets: "Tomorrow · 7:00 pm", "Sat, 1 Oct · 7:00 pm", or date-only if midnight.
 */
fun formatEventWhen(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val zoned = Instant.ofEpochMilli(millis).atZone(zone)
    val date = zoned.toLocalDate()
    val today = LocalDate.now(zone)
    val timePart = zoned.toLocalTime()
    val hasTime = timePart.hour != 0 || timePart.minute != 0 || timePart.second != 0
    val time = if (hasTime) {
        " · " + zoned.format(DateTimeFormatter.ofPattern("h:mm a", Locale.UK))
    } else {
        ""
    }
    val day = relativeDayLabel(date, today, includeTomorrow = true) { d ->
        val pattern = if (d.year == today.year) "EEE, d MMM" else "EEE, d MMM yyyy"
        d.format(DateTimeFormatter.ofPattern(pattern, Locale.UK))
    }
    return day + time
}

private val activityClockFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.UK)
private val activityDayFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale.UK)

/** Home activity row style: "Today, 9:30 am" */
fun formatActivityTime(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val zoned = Instant.ofEpochMilli(millis).atZone(zone)
    val date = zoned.toLocalDate()
    val today = LocalDate.now(zone)
    val time = zoned.format(activityClockFormat)
    val day = relativeDayLabel(date, today, includeTomorrow = false) { d ->
        d.format(activityDayFormat)
    }
    return "$day, $time"
}

private fun relativeDayLabel(
    date: LocalDate,
    today: LocalDate,
    includeTomorrow: Boolean,
    farFormat: (LocalDate) -> String
): String = when {
    date == today -> com.lipabill.app.ui.locale.AppCopy.lookup("Today")
    includeTomorrow && date == today.plusDays(1) -> com.lipabill.app.ui.locale.AppCopy.lookup("Tomorrow")
    date == today.minusDays(1) -> com.lipabill.app.ui.locale.AppCopy.lookup("Yesterday")
    else -> farFormat(date)
}

/** Short name for the home filter chips. */
fun TransactionType.chipLabel(): String = when (this) {
    TransactionType.BUY_GOODS -> "Till"
    TransactionType.POCHI -> "Pochi"
    else -> displayLabel()
}

fun TransactionType.displayLabel(): String = when (this) {
    TransactionType.SENT -> "Sent"
    TransactionType.RECEIVED -> "Received"
    TransactionType.PAYBILL -> "Paybill"
    TransactionType.BUY_GOODS -> "Buy Goods"
    TransactionType.POCHI -> "Pochi La Biashara"
    TransactionType.WITHDRAW -> "Withdraw"
    TransactionType.DEPOSIT -> "Deposit"
    TransactionType.REVERSED -> "Reversed"
    TransactionType.FULIZA -> "Fuliza"
    TransactionType.SAVINGS -> "Savings"
    TransactionType.AIRTIME -> "Airtime"
    TransactionType.UNKNOWN -> "Unknown"
}
