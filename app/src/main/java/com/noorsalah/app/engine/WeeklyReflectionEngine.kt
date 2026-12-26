package com.noorsalah.app.engine

import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.WeeklyReflection
import java.time.LocalDate
import java.time.LocalTime

/**
 * Generates weekly Salah accountability metrics:
 * - how many Salah were missed
 * - what the user is doing right
 * - what the user needs to improve
 */
object WeeklyReflectionEngine {

    private data class PrayerCounters(
        val prayer: PrayerName,
        var onTime: Int = 0,
        var late: Int = 0,
        var missed: Int = 0
    )

    fun evaluate(
        dates: List<LocalDate>,
        logsByDate: Map<LocalDate, Map<PrayerName, PrayerStatus>>,
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now(),
        todayPrayerTimes: Map<PrayerName, LocalTime> = emptyMap()
    ): WeeklyReflection {
        val counters = PrayerName.entries.associateWith { PrayerCounters(it) }
        var totalEvaluated = 0
        var onTimeCount = 0
        var lateCount = 0
        var missedCount = 0

        for (date in dates) {
            if (date.isAfter(today)) continue
            val dayLogs = logsByDate[date].orEmpty()

            for (prayer in PrayerName.entries) {
                val status = dayLogs[prayer] ?: PrayerStatus.UNLOGGED
                val isFutureToday = date == today &&
                    (todayPrayerTimes[prayer]?.isAfter(now) == true) &&
                    status == PrayerStatus.UNLOGGED

                if (isFutureToday) continue

                totalEvaluated++
                val counter = counters.getValue(prayer)
                when (status) {
                    PrayerStatus.ON_TIME -> {
                        onTimeCount++
                        counter.onTime++
                    }
                    PrayerStatus.LATE -> {
                        lateCount++
                        counter.late++
                    }
                    PrayerStatus.MISSED -> {
                        missedCount++
                        counter.missed++
                    }
                    PrayerStatus.UNLOGGED -> {
                        // Past days left unlogged count as missed in weekly accountability
                        if (date.isBefore(today)) {
                            missedCount++
                            counter.missed++
                        } else {
                            totalEvaluated--
                        }
                    }
                }
            }
        }

        val prayedTotal = onTimeCount + lateCount
        val completionPercent = if (totalEvaluated > 0) {
            ((prayedTotal * 100.0) / totalEvaluated).toInt()
        } else {
            0
        }

        val strongest = counters.values
            .filter { it.onTime + it.late > 0 }
            .maxWithOrNull(compareBy<PrayerCounters> { it.onTime }.thenBy { -it.missed })

        val weakest = counters.values
            .filter { it.missed > 0 || it.late > 0 }
            .maxWithOrNull(compareBy<PrayerCounters> { it.missed }.thenBy { it.late })

        val whatIsGoingRight = when {
            totalEvaluated == 0 || prayedTotal == 0 ->
                "You're set up and ready — tap each prayer on the Today screen as you pray to start tracking your strengths."
            missedCount == 0 && lateCount == 0 ->
                "MashaAllah! Every logged prayer this week ($onTimeCount/$totalEvaluated) was prayed on time."
            strongest != null && strongest.onTime >= 5 ->
                "Strong discipline on ${strongest.prayer.displayName} (${strongest.onTime} days on time). Overall completion is $completionPercent%."
            strongest != null ->
                "Your most consistent prayer this week is ${strongest.prayer.displayName} (${strongest.onTime + strongest.late} prayed). Keep building from that anchor."
            else ->
                "You prayed $prayedTotal of $totalEvaluated Salah this week ($completionPercent%)."
        }

        val whatToImprove = when {
            totalEvaluated == 0 ->
                "Log your daily prayers for a few days so your weekly check-in can spot patterns."
            weakest != null && weakest.missed > 0 -> {
                val timesWord = if (weakest.missed == 1) "time" else "times"
                val tip = when (weakest.prayer) {
                    PrayerName.FAJR -> "Try placing your phone slightly out of reach with Fajr Adhan enabled."
                    PrayerName.ASR -> "A quick pause right at Asr Adhan helps protect it during busy afternoons."
                    PrayerName.ISHA -> "Try praying Isha soon after the Adhan before winding down for sleep."
                    else -> "Keep ${weakest.prayer.displayName} Adhan turned on and pray within 10 minutes of the alert."
                }
                "${weakest.prayer.displayName} was missed ${weakest.missed} $timesWord this week. $tip"
            }
            weakest != null && weakest.late > 0 -> {
                val timesWord = if (weakest.late == 1) "time" else "times"
                "No missed prayers, but ${weakest.prayer.displayName} was prayed late ${weakest.late} $timesWord. Aim to respond right when the Adhan sounds."
            }
            else ->
                "You missed 0 prayers this week. Keep your routine steady and add a short sunnah or dua after each Salah."
        }

        return WeeklyReflection(
            totalEvaluated = totalEvaluated,
            onTimeCount = onTimeCount,
            lateCount = lateCount,
            missedCount = missedCount,
            completionPercent = completionPercent,
            whatIsGoingRight = whatIsGoingRight,
            whatToImprove = whatToImprove,
            strongestPrayer = strongest?.prayer,
            weakestPrayer = weakest?.prayer
        )
    }
}
