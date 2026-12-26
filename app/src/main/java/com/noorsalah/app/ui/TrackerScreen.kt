package com.noorsalah.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.engine.PrayerTimeCalculator
import com.noorsalah.app.ui.theme.SoftCoral
import com.noorsalah.app.ui.theme.WarmGold
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val FULL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy")
private val SHORT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScreen(
    state: SalahUiState,
    onCycleCell: (LocalDate, PrayerName) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSendWeeklyAlertNow: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Weekly, 1 = Monthly

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Tracker",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Weekly & monthly consistency",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SingleChoiceSegmentedButtonRow {
                listOf("Weekly", "Monthly").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (selectedTab == 0) {
            WeeklySection(
                state = state,
                onCycleCell = onCycleCell,
                onSendWeeklyAlertNow = onSendWeeklyAlertNow
            )
        } else {
            MonthlySection(
                state = state,
                onCycleCell = onCycleCell,
                onPrevMonth = onPrevMonth,
                onNextMonth = onNextMonth
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WeeklySection(
    state: SalahUiState,
    onCycleCell: (LocalDate, PrayerName) -> Unit,
    onSendWeeklyAlertNow: () -> Unit
) {
    // 7-day x 5-prayer dot grid
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("This Week", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Tap any dot to edit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Day header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1.4f))
                state.weekDates.forEach { date ->
                    val isToday = date == state.today
                    Text(
                        text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            PrayerName.entries.forEach { prayer ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = prayer.displayName,
                        modifier = Modifier.weight(1.4f),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    state.weekDates.forEach { date ->
                        val status = state.weekLogs[date]?.get(prayer) ?: PrayerStatus.UNLOGGED
                        val isFuture = PrayerTimeCalculator.isFuturePrayer(
                            date = date,
                            prayerTime = state.todayTimes.timeFor(prayer),
                            today = state.today,
                            now = state.currentTime
                        )
                        val dotColor = when {
                            isFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            status == PrayerStatus.ON_TIME -> MaterialTheme.colorScheme.primary
                            status == PrayerStatus.LATE -> WarmGold
                            status == PrayerStatus.MISSED -> SoftCoral
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .clickable { onCycleCell(date, prayer) }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LegendDot("On time", MaterialTheme.colorScheme.primary)
                LegendDot("Late", WarmGold)
                LegendDot("Missed", SoftCoral)
            }
        }
    }

    // Weekly Reflection Summary Card
    val reflection = state.weeklyReflection
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "WEEKLY REFLECTION",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${reflection.completionPercent}% completed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatTile("On time", reflection.onTimeCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                StatTile("Late", reflection.lateCount.toString(), WarmGold, Modifier.weight(1f))
                StatTile("Missed", reflection.missedCount.toString(), SoftCoral, Modifier.weight(1f))
            }

            InsightBox(
                title = "What you're doing right",
                body = reflection.whatIsGoingRight,
                accentColor = MaterialTheme.colorScheme.primary
            )

            InsightBox(
                title = "What to work on",
                body = reflection.whatToImprove,
                accentColor = WarmGold
            )

            FilledTonalButton(
                onClick = onSendWeeklyAlertNow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Send Weekly Reflection Notification Now")
            }
        }
    }
}

@Composable
private fun MonthlySection(
    state: SalahUiState,
    onCycleCell: (LocalDate, PrayerName) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit
) {
    var selectedDate by remember(state.selectedMonth) {
        mutableStateOf(
            if (state.selectedMonth.year == state.today.year &&
                state.selectedMonth.month == state.today.month
            ) {
                state.today
            } else {
                state.selectedMonth.atDay(1)
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.selectedMonth.format(MONTH_FORMATTER),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.monthlyOverallPercent}% overall · Tap any date",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            // Weekday labels (M..S)
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Text(
                        text = d,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val firstDay = state.selectedMonth.atDay(1)
            val leadingBlanks = firstDay.dayOfWeek.value - 1 // Monday = 1 -> 0 blanks
            val daysInMonth = state.selectedMonth.lengthOfMonth()
            val totalCells = leadingBlanks + daysInMonth
            val rows = (totalCells + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0 until 7) {
                            val cellIdx = row * 7 + col
                            val dayNum = cellIdx - leadingBlanks + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val date = state.selectedMonth.atDay(dayNum)
                                val isFuture = date.isAfter(state.today)
                                val prayedCount = state.monthLogs[date]?.values?.count {
                                    it == PrayerStatus.ON_TIME || it == PrayerStatus.LATE
                                } ?: 0

                                val cellBg = when {
                                    isFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    prayedCount == 5 -> MaterialTheme.colorScheme.primary
                                    prayedCount == 4 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                    prayedCount == 3 -> WarmGold.copy(alpha = 0.8f)
                                    prayedCount in 1..2 -> SoftCoral.copy(alpha = 0.75f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                                val textColor = if (!isFuture && prayedCount >= 3) Color.White else MaterialTheme.colorScheme.onSurface
                                val isToday = date == state.today
                                val isSelected = date == selectedDate

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cellBg)
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    2.5.dp,
                                                    MaterialTheme.colorScheme.onSurface,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                isToday -> Modifier.border(
                                                    1.5.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                else -> Modifier
                                            }
                                        )
                                        .clickable { selectedDate = date },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Selected Day Detail Card (shows all 5 prayers & exact times for the tapped date)
    SelectedDayCard(
        date = selectedDate,
        state = state,
        onCyclePrayer = { prayer -> onCycleCell(selectedDate, prayer) }
    )

    // Monthly consistency per prayer
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Consistency by Prayer",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            PrayerName.entries.forEach { prayer ->
                val pct = state.monthlyPrayerPercentages[prayer] ?: 0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(prayer.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("$pct%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (pct >= 80) MaterialTheme.colorScheme.primary else WarmGold,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDayCard(
    date: LocalDate,
    state: SalahUiState,
    onCyclePrayer: (PrayerName) -> Unit
) {
    val dayLogs = state.monthLogs[date].orEmpty()
    val prayedCount = dayLogs.values.count { it == PrayerStatus.ON_TIME || it == PrayerStatus.LATE }
    val dayTimes = remember(date, state.settings) {
        PrayerTimeCalculator.calculate(
            date = date,
            latitude = state.settings.latitude,
            longitude = state.settings.longitude,
            zoneId = state.settings.resolvedZoneId(),
            method = state.settings.calculationMethod,
            asrSchool = state.settings.asrSchool
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = date.format(FULL_DATE_FORMATTER),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (date.isAfter(state.today)) "Future date · View times only (cannot log ahead)" else "Tap any prayer to update status",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$prayedCount/5",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            dayTimes.orderedEntries().forEach { (prayer, time) ->
                val status = dayLogs[prayer] ?: PrayerStatus.UNLOGGED
                val isFuture = PrayerTimeCalculator.isFuturePrayer(
                    date = date,
                    prayerTime = time,
                    today = state.today,
                    now = state.currentTime
                )
                val dotColor = when {
                    isFuture -> MaterialTheme.colorScheme.surfaceVariant
                    status == PrayerStatus.ON_TIME -> MaterialTheme.colorScheme.primary
                    status == PrayerStatus.LATE -> WarmGold
                    status == PrayerStatus.MISSED -> SoftCoral
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val symbol = when {
                    isFuture -> "◷"
                    status == PrayerStatus.ON_TIME -> "✓"
                    status == PrayerStatus.LATE -> "◔"
                    status == PrayerStatus.MISSED -> "✕"
                    else -> "○"
                }
                val symbolColor = if (isFuture || status == PrayerStatus.UNLOGGED) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    Color.White
                }
                val statusText = if (isFuture) "Upcoming" else status.label

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isFuture) 0.55f else 1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCyclePrayer(prayer) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = symbol,
                                color = symbolColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text(
                                text = prayer.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = time.format(SHORT_TIME_FORMATTER),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFuture || status == PrayerStatus.UNLOGGED) MaterialTheme.colorScheme.onSurfaceVariant else dotColor
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InsightBox(title: String, body: String, accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accentColor)
            Text(text = body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
