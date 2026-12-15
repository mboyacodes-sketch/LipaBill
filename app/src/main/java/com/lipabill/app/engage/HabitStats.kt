package com.lipabill.app.engage

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The three Habits tiles shared with iOS (`HabitInsights.quietStreak` / `moneyKept`):
 * quiet streak, challenges kept and money kept. Same rules on both apps.
 */
object HabitStats {
    private const val DAY = 24L * 60L * 60L * 1000L
    private const val BASELINE_DAYS = 30L
    private const val MIN_BASELINE_DAYS = 3.0

    /** Days in a row, ending today, with no money out. Stops at the first day the window knows. */
    fun quietStreak(window: List<ChallengeTransaction>, now: Long, zone: ZoneId): Int {
        if (window.isEmpty()) return 0
        fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val spendDays = window
            .filter { CategoryMatcher.matches(CategoryRules.anyOutgoing, it) }
            .map { day(it.timestampMillis) }
            .toSet()
        val firstDay = day(window.minOf { it.timestampMillis })
        var cursor = day(now)
        var streak = 0
        while (!cursor.isBefore(firstDay) && cursor !in spendDays) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** Usual daily spend on [rule] in the 30 days before [start]; null with under 3 days of history. */
    fun baselineDailyCents(rule: CategoryRule, window: List<ChallengeTransaction>, start: Long): Double? {
        val first = window.minOfOrNull { it.timestampMillis } ?: return null
        if (first >= start) return null
        val windowStart = maxOf(start - BASELINE_DAYS * DAY, first)
        val days = (start - windowStart).toDouble() / DAY
        if (days < MIN_BASELINE_DAYS) return null
        val total = window
            .filter { it.timestampMillis in windowStart until start }
            .filter { CategoryMatcher.matches(rule, it) }
            .sumOf { it.amountCents }
        return total / days
    }

    /** Money not spent thanks to a kept challenge: usual daily spend × its days. 0 when not kept. */
    fun moneyKeptCents(
        templateId: String,
        startAt: Long,
        endAt: Long,
        kept: Boolean,
        window: List<ChallengeTransaction>
    ): Long {
        if (!kept) return 0L
        val template = ChallengeTemplates.byId(templateId) ?: return 0L
        val rule = CategoryRules.byId(template.categoryId) ?: return 0L
        val baseline = baselineDailyCents(rule, window, startAt) ?: return 0L
        val days = ((endAt - startAt) / DAY).coerceAtLeast(1L)
        return Math.round(baseline * days)
    }
}
