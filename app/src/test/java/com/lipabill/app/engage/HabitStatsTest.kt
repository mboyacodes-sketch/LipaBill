package com.lipabill.app.engage

import com.lipabill.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Same rules as iOS `HabitInsights.quietStreak` / `moneyKept`. */
class HabitStatsTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private val day = 24L * 60 * 60 * 1000
    private fun at(y: Int, m: Int, d: Int, hour: Int = 12) =
        LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli() + hour * 60 * 60 * 1000L
    private fun tx(id: Long, millis: Long, type: TransactionType = TransactionType.BUY_GOODS, cents: Long = 50_000, name: String? = "Shop") =
        ChallengeTransaction(id, millis, name, type, cents)

    @Test
    fun quiet_streak_counts_days_back_from_today_with_no_money_out() {
        val now = at(2026, 12, 14)
        val window = listOf(tx(1, at(2026, 12, 10)), tx(2, at(2026, 12, 11)))
        // 12, 13 and 14 Dec had no money out.
        assertEquals(3, HabitStats.quietStreak(window, now, zone))
        assertEquals(0, HabitStats.quietStreak(window + tx(3, at(2026, 12, 14, 9)), now, zone))
        assertEquals(0, HabitStats.quietStreak(emptyList(), now, zone))
    }

    @Test
    fun money_received_does_not_break_the_quiet_streak() {
        val now = at(2026, 12, 14)
        val window = listOf(tx(1, at(2026, 12, 10)), tx(2, at(2026, 12, 13), TransactionType.RECEIVED))
        assertEquals(4, HabitStats.quietStreak(window, now, zone))
    }

    @Test
    fun money_kept_is_usual_daily_spend_times_days_for_kept_challenges_only() {
        val start = at(2026, 12, 1, 0)
        // 30 days before the start: 6 food orders of 500 = 3,000 → 100 a day.
        val window = (1..6).map { tx(it.toLong(), start - it * 4 * day, cents = 50_000, name = "Glovo") } +
            tx(99, start - 30 * day + 1, TransactionType.RECEIVED, 1, "Opening")
        val kept = HabitStats.moneyKeptCents("food_delivery_3d", start, start + 3 * day, kept = true, window = window)
        assertEquals(30_000L, kept)
        assertEquals(0L, HabitStats.moneyKeptCents("food_delivery_3d", start, start + 3 * day, kept = false, window = window))
        assertEquals(0L, HabitStats.moneyKeptCents("food_delivery_3d", start, start + 3 * day, kept = true, window = emptyList()))
    }
}
