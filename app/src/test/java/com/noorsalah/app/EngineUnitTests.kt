package com.noorsalah.app

import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.data.BackupSerializer
import com.noorsalah.app.data.CalculationMethod
import com.noorsalah.app.data.PrayerLogRecord
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.UserSettings
import com.noorsalah.app.engine.PrayerTimeCalculator
import com.noorsalah.app.engine.QiblaCalculator
import com.noorsalah.app.engine.WeeklyReflectionEngine
import com.noorsalah.app.sensors.LocationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class EngineUnitTests {

    @Test
    fun qiblaFromNewYorkIsNortheastAround58Degrees() {
        val bearing = QiblaCalculator.bearingDegrees(40.7128, -74.0060)
        assertTrue("Expected NYC Qibla near 58.5°, got $bearing", bearing in 57.5..59.5)
        val distance = QiblaCalculator.distanceKm(40.7128, -74.0060)
        assertTrue("Expected NYC->Makkah ~10,300 km, got $distance", distance in 10100..10500)
    }

    @Test
    fun qiblaFromLondonIsSoutheastAround119Degrees() {
        val bearing = QiblaCalculator.bearingDegrees(51.5074, -0.1278)
        assertTrue("Expected London Qibla near 119°, got $bearing", bearing in 118.0..120.5)
    }

    @Test
    fun prayerTimesInNewYorkDecemberAreOrderedAndRealistic() {
        val date = LocalDate.of(2026, 12, 24)
        val times = PrayerTimeCalculator.calculate(
            date = date,
            latitude = 40.7128,
            longitude = -74.0060,
            zoneId = ZoneId.of("America/New_York"),
            method = CalculationMethod.ISNA
        )

        assertTrue(times.fajr.isBefore(times.sunrise))
        assertTrue(times.sunrise.isBefore(times.dhuhr))
        assertTrue(times.dhuhr.isBefore(times.asr))
        assertTrue(times.asr.isBefore(times.maghrib))
        assertTrue(times.maghrib.isBefore(times.isha))

        // Winter solstice NYC sanity bounds
        assertTrue("Fajr should be 5:30-6:15 AM, got ${times.fajr}", times.fajr.isAfter(LocalTime.of(5, 30)) && times.fajr.isBefore(LocalTime.of(6, 15)))
        assertTrue("Maghrib should be 4:25-4:50 PM, got ${times.maghrib}", times.maghrib.isAfter(LocalTime.of(16, 25)) && times.maghrib.isBefore(LocalTime.of(16, 50)))
    }

    @Test
    fun weeklyReflectionCountsMissedAndFindsStrongestAndWeakest() {
        val today = LocalDate.of(2026, 12, 27)
        val dates = (6L downTo 0L).map { today.minusDays(it) }
        val logs = dates.associateWith {
            mapOf(
                PrayerName.FAJR to PrayerStatus.MISSED,
                PrayerName.DHUHR to PrayerStatus.ON_TIME,
                PrayerName.ASR to PrayerStatus.ON_TIME,
                PrayerName.MAGHRIB to PrayerStatus.ON_TIME,
                PrayerName.ISHA to PrayerStatus.LATE
            )
        }

        val reflection = WeeklyReflectionEngine.evaluate(
            dates = dates,
            logsByDate = logs,
            today = today,
            now = LocalTime.of(23, 59)
        )

        assertEquals(35, reflection.totalEvaluated)
        assertEquals(7, reflection.missedCount)
        assertEquals(21, reflection.onTimeCount)
        assertEquals(7, reflection.lateCount)
        assertEquals(PrayerName.FAJR, reflection.weakestPrayer)
        assertTrue(reflection.whatToImprove.contains("Fajr"))
    }

    @Test
    fun locationChangesPrayerTimesAndRecommendedMethod() {
        val date = LocalDate.of(2026, 12, 24)
        val nyc = PrayerTimeCalculator.calculate(date, 40.7128, -74.0060, ZoneId.of("America/New_York"), CalculationMethod.ISNA)
        val makkah = PrayerTimeCalculator.calculate(date, 21.4225, 39.8262, ZoneId.of("Asia/Riyadh"), CalculationMethod.UMM_AL_QURA)

        assertNotEquals(nyc.maghrib, makkah.maghrib)
        assertEquals(CalculationMethod.ISNA, LocationHelper.recommendedMethodFor(40.7128, -74.0060))
        assertEquals(CalculationMethod.UMM_AL_QURA, LocationHelper.recommendedMethodFor(21.4225, 39.8262))
        assertEquals(CalculationMethod.EGYPTIAN, LocationHelper.recommendedMethodFor(30.0444, 31.2357))
        assertEquals(CalculationMethod.KARACHI, LocationHelper.recommendedMethodFor(24.8607, 67.0011))
    }

    @Test
    fun backupJsonRoundTripAndCrossDeviceMergePreservesNewestStatus() {
        val day = LocalDate.of(2026, 12, 26)
        val oldPhoneLogs = listOf(
            PrayerLogRecord(day, PrayerName.FAJR, PrayerStatus.MISSED, updatedAt = 1_000L),
            PrayerLogRecord(day, PrayerName.DHUHR, PrayerStatus.ON_TIME, updatedAt = 2_000L)
        )
        val newPhoneLogs = listOf(
            // User updated Fajr later on the new phone
            PrayerLogRecord(day, PrayerName.FAJR, PrayerStatus.LATE, updatedAt = 3_000L),
            PrayerLogRecord(day, PrayerName.ASR, PrayerStatus.ON_TIME, updatedAt = 3_500L)
        )

        val merged = BackupSerializer.mergeRecordLists(oldPhoneLogs, newPhoneLogs)
        assertEquals(3, merged.size)
        assertEquals(PrayerStatus.LATE, merged.first { it.prayer == PrayerName.FAJR }.status)
        assertEquals(PrayerStatus.ON_TIME, merged.first { it.prayer == PrayerName.DHUHR }.status)
        assertEquals(PrayerStatus.ON_TIME, merged.first { it.prayer == PrayerName.ASR }.status)

        val settings = UserSettings(
            latitude = 43.6532,
            longitude = -79.3832,
            locationLabel = "Toronto, Canada",
            timeZoneId = "America/Toronto",
            calculationMethod = CalculationMethod.ISNA,
            adhanSound = AdhanSound.MADINAH,
            settingsUpdatedAt = 5_000L
        )
        val exported = BackupSerializer.exportToJson(settings, merged)
        val parsed = BackupSerializer.parseBackupJson(exported)

        assertEquals(3, parsed.records.size)
        assertEquals("Toronto, Canada", parsed.settings?.locationLabel)
        assertEquals(AdhanSound.MADINAH, parsed.settings?.adhanSound)
        assertEquals(5_000L, parsed.settings?.settingsUpdatedAt)
    }

    @Test
    fun futurePrayerGuardBlocksUpcomingTodayAndFutureDates() {
        val today = LocalDate.of(2026, 12, 26)
        val now = LocalTime.of(15, 0) // 3:00 PM

        // Past date is always loggable
        assertFalse(PrayerTimeCalculator.isFuturePrayer(today.minusDays(1), LocalTime.of(20, 0), today, now))
        // Today's prayer that already started is loggable
        assertFalse(PrayerTimeCalculator.isFuturePrayer(today, LocalTime.of(12, 5), today, now))
        assertFalse(PrayerTimeCalculator.isFuturePrayer(today, LocalTime.of(15, 0), today, now))
        // Today's prayer that hasn't entered yet is blocked
        assertTrue(PrayerTimeCalculator.isFuturePrayer(today, LocalTime.of(16, 35), today, now))
        // Any future date is blocked
        assertTrue(PrayerTimeCalculator.isFuturePrayer(today.plusDays(1), LocalTime.of(5, 30), today, now))
    }

    @Test
    fun currentPrayerTracksActiveWindowThroughoutTheDay() {
        val date = LocalDate.of(2026, 12, 24)
        val times = PrayerTimeCalculator.calculate(
            date = date,
            latitude = 40.7128,
            longitude = -74.0060,
            zoneId = ZoneId.of("America/New_York"),
            method = CalculationMethod.ISNA
        )

        assertNull(PrayerTimeCalculator.currentPrayer(times, times.fajr.minusMinutes(10)))
        assertEquals(PrayerName.FAJR, PrayerTimeCalculator.currentPrayer(times, times.fajr))
        assertEquals(PrayerName.DHUHR, PrayerTimeCalculator.currentPrayer(times, times.dhuhr.plusMinutes(30)))
        assertEquals(PrayerName.ASR, PrayerTimeCalculator.currentPrayer(times, times.asr.plusMinutes(5)))
        assertEquals(PrayerName.MAGHRIB, PrayerTimeCalculator.currentPrayer(times, times.maghrib.plusMinutes(5)))
        assertEquals(PrayerName.ISHA, PrayerTimeCalculator.currentPrayer(times, times.isha.plusMinutes(30)))
    }
}
