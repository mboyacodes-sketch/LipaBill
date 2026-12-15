package com.lipabill.app.ui.engage

import androidx.compose.foundation.background
import com.lipabill.app.ui.theme.lipaTextButtonColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lipabill.app.R
import com.lipabill.app.engage.BadgeProgress
import com.lipabill.app.engage.ChallengeStatus
import com.lipabill.app.engage.HabitLevel
import com.lipabill.app.engage.HabitLevels
import com.lipabill.app.engage.WeeklySummary
import com.lipabill.app.ui.theme.Accent
import com.lipabill.app.ui.theme.AccentText
import com.lipabill.app.ui.theme.HomeType
import com.lipabill.app.ui.theme.Income
import com.lipabill.app.ui.theme.Ink
import com.lipabill.app.ui.theme.Mute
import com.lipabill.app.ui.theme.OnAccent
import com.lipabill.app.ui.theme.SoftBlue
import com.lipabill.app.ui.util.displayLabel
import com.lipabill.app.ui.util.formatKsh
import com.lipabill.app.viewmodel.PastChallenge
import com.lipabill.app.viewmodel.challengeSubject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Pieces of the one-page Habits home. Same order, wording and layout as iOS `HabitsView`:
 * level → three tiles → weekly review → your challenges → badges → what we noticed →
 * try a challenge → past challenges.
 */

/** White card: level number disc, "Level n · Name", points to next, seven-segment path. */
@Composable
internal fun LevelProgressCard(points: Int, level: HabitLevel) {
    val next = level.nextMinPoints
    val detail = if (next != null) {
        stringResource(R.string.habits_points_to_next, points, next - points, levelName(level.number + 1))
    } else {
        stringResource(R.string.habits_points_top_line, points)
    }
    val title = stringResource(R.string.habits_level_line, level.number, levelName(level.number))
    HabitsCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics { contentDescription = "$title. $detail" }
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Accent),
                contentAlignment = Alignment.Center
            ) {
                Text(level.number.toString(), style = HomeType.section, color = OnAccent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = HomeType.rowTitle, color = Ink, fontWeight = FontWeight.SemiBold)
                Text(detail, style = HomeType.body, color = Mute)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            HabitLevels.thresholds.indices.forEach { index ->
                val number = index + 1
                val fill = when {
                    number < level.number -> 1f
                    number > level.number -> 0f
                    else -> level.progress(points)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(SoftBlue)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fill)
                            .clip(CircleShape)
                            .background(Accent)
                    )
                }
            }
        }
    }
}

/** Quiet streak · challenges kept · money kept. Same tiles as iOS `ProgressStrip`. */
@Composable
internal fun HabitTiles(
    quietStreak: Int,
    history: List<PastChallenge>,
    moneyKeptCents: Long,
    feesDodgedCents: Long
) {
    val finished = history.count { it.status != ChallengeStatus.CANCELLED.name }
    val kept = history.count { it.kept }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        HabitTile(
            icon = Icons.Outlined.Eco,
            tint = Income,
            value = quietStreak.toString(),
            unit = stringResource(if (quietStreak == 1) R.string.habits_tile_day else R.string.habits_tile_days),
            label = stringResource(R.string.habits_tile_quiet),
            modifier = Modifier.weight(1f)
        )
        HabitTile(
            icon = Icons.Outlined.Verified,
            tint = AccentText,
            value = if (finished == 0) "—" else "$kept/$finished",
            unit = null,
            label = stringResource(R.string.habits_tile_kept),
            modifier = Modifier.weight(1f)
        )
        HabitTile(
            icon = Icons.Outlined.Payments,
            tint = Income,
            value = if (moneyKeptCents > 0) formatKsh(moneyKeptCents / 100.0) else "—",
            unit = null,
            label = stringResource(R.string.habits_tile_money),
            modifier = Modifier.weight(1f)
        )
    }
    // Kept from the old level card: fees a kept zero-fee week saved (same line on iOS).
    if (feesDodgedCents > 0) {
        Text(
            stringResource(R.string.habits_fees_dodged_line, formatKsh(feesDodgedCents / 100.0)),
            style = HomeType.caption,
            color = Mute,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
    }
}

@Composable
private fun HabitTile(
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    value: String,
    unit: String?,
    label: String,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .clip(HabitsTokens.CardShape)
            .background(com.lipabill.app.ui.theme.CardWhite)
            .padding(14.dp)
            .clearAndSetSemantics { contentDescription = "$label: $value ${unit.orEmpty()}" },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = HomeType.section, color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
            if (unit != null) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = HomeType.caption, color = Mute, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(label, style = HomeType.caption, color = Mute, maxLines = 2)
    }
}

/**
 * Last week in three facts, like iOS `WeeklyReviewCard`. The button keeps Android's
 * 3-guess check-in game; finishing it is what marks the week reviewed.
 */
@Composable
internal fun WeeklyReviewCard(
    summary: WeeklySummary?,
    checkInDone: Boolean,
    streak: Int,
    onPlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HabitsTokens.CardShape)
            .background(SoftBlue)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.habits_weekly_review),
                style = HomeType.rowTitle,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (streak > 0) {
                Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, tint = AccentText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.habits_week_streak_chip, streak), style = HomeType.caption, color = AccentText, fontWeight = FontWeight.SemiBold)
            }
        }
        if (summary == null || summary.daysCounted < 7) {
            Text(stringResource(R.string.habits_review_first), style = HomeType.body, color = Mute)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ReviewFact(
                    value = formatKsh(summary.spendCents / 100.0),
                    label = stringResource(R.string.habits_review_out),
                    detail = changeText(summary),
                    modifier = Modifier.weight(1f)
                )
                ReviewFact(
                    value = summary.quietDays.toString(),
                    label = stringResource(
                        if (summary.quietDays == 1) R.string.habits_review_quiet_day else R.string.habits_review_quiet_days
                    ),
                    detail = stringResource(R.string.habits_review_no_money_out),
                    modifier = Modifier.weight(1f)
                )
                ReviewFact(
                    value = summary.byCategory.maxByOrNull { it.cents }?.type?.displayLabel() ?: "—",
                    label = stringResource(R.string.habits_review_biggest),
                    detail = stringResource(R.string.habits_review_category),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (checkInDone) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Income, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.habits_review_done), style = HomeType.label, color = Ink, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)
            ) {
                Text(stringResource(R.string.habits_review_play), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun changeText(summary: WeeklySummary): String {
    if (summary.previousSpendCents <= 0L) return stringResource(R.string.habits_review_first_week)
    val change = ((summary.spendCents - summary.previousSpendCents) * 100.0 / summary.previousSpendCents).roundToInt()
    if (change == 0) return stringResource(R.string.habits_review_same)
    return stringResource(R.string.habits_review_vs, if (change > 0) "▲" else "▼", abs(change))
}

@Composable
private fun ReviewFact(value: String, label: String, detail: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(com.lipabill.app.ui.theme.CardWhite)
            .padding(12.dp)
    ) {
        Text(value, style = HomeType.rowTitle, color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = HomeType.caption, color = Ink, fontWeight = FontWeight.SemiBold)
        Text(detail, style = HomeType.caption, color = Mute)
    }
}

/** Badges inline: earned first, six until expanded. The full Badges page stays one tap away. */
@Composable
internal fun BadgesInline(badges: List<BadgeProgress>, onOpenAll: () -> Unit) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val ordered = badges.sortedWith(
        compareByDescending<BadgeProgress> { it.earned }
            .thenByDescending { it.current.toFloat() / it.badge.target }
    )
    val shown = if (showsAll) ordered else ordered.take(6)
    SectionHeader(
        title = stringResource(R.string.habits_badges),
        action = stringResource(R.string.habits_badges_count, badges.count { it.earned }, badges.size),
        onAction = onOpenAll
    )
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shown.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { CollectionCell(it, Modifier.weight(1f)) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (ordered.size > 6) {
        TextButton(colors = lipaTextButtonColors(), onClick = { showsAll = !showsAll }, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(if (showsAll) R.string.habits_show_fewer else R.string.habits_show_all_badges),
                color = AccentText,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Kept, ended and stopped challenges, four until expanded. Same rows as iOS `HistoryRow`. */
@Composable
internal fun PastChallengesSection(history: List<PastChallenge>) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    SectionHeader(
        title = stringResource(R.string.habits_past_challenges),
        action = stringResource(R.string.habits_past_kept, history.count { it.kept })
    )
    Spacer(Modifier.height(12.dp))
    val shown = if (showsAll) history else history.take(4)
    HabitsCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)) {
        shown.forEachIndexed { index, past ->
            PastChallengeRow(past)
            if (index < shown.lastIndex) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(com.lipabill.app.ui.theme.Hairline))
            }
        }
    }
    if (history.size > 4) {
        TextButton(colors = lipaTextButtonColors(), onClick = { showsAll = !showsAll }) {
            Text(
                if (showsAll) stringResource(R.string.habits_show_less) else stringResource(R.string.habits_show_all_count, history.size),
                color = AccentText,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private val PastDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

@Composable
private fun PastChallengeRow(past: PastChallenge) {
    val (icon, tint, status) = when (past.status) {
        ChallengeStatus.COMPLETED.name -> Triple(Icons.Outlined.Verified, Income, stringResource(R.string.habits_past_status_kept))
        ChallengeStatus.BROKEN.name -> Triple(Icons.Outlined.HighlightOff, com.lipabill.app.ui.theme.Expense, stringResource(R.string.habits_past_status_broken))
        else -> Triple(Icons.Outlined.DoNotDisturbOn, Mute, stringResource(R.string.habits_past_status_ended))
    }
    val subject = challengeSubject(past.templateId)
    val name = challengePlayingName(subject, com.lipabill.app.engage.ChallengeTemplates.payeeOf(past.templateId), past.totalDays)
    val date = Instant.ofEpochMilli(past.endAt).atZone(ZoneId.systemDefault()).format(PastDate)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = HomeType.rowTitle, color = Ink, maxLines = 1)
            Text("$status · $date", style = HomeType.caption, color = Mute)
        }
        if (past.keptCents > 0) {
            Text(formatKsh(past.keptCents / 100.0), style = HomeType.label, color = Income, fontWeight = FontWeight.SemiBold)
        }
    }
}
