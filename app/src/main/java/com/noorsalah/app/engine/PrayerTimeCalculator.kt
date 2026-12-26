package com.noorsalah.app.engine

import com.noorsalah.app.data.AsrSchool
import com.noorsalah.app.data.CalculationMethod
import com.noorsalah.app.data.DailyPrayerTimes
import com.noorsalah.app.data.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline astronomical Salah time calculator based on standard solar coordinates
 * (Meeus / PrayTimes equations). Requires no network API.
 */
object PrayerTimeCalculator {

    /**
     * Returns true if the given prayer on [date] has not yet begun relative to [today] and [now].
     * Prevents logging prayers for future dates or upcoming prayers later today.
     */
    fun isFuturePrayer(
        date: LocalDate,
        prayerTime: LocalTime,
        today: LocalDate,
        now: LocalTime
    ): Boolean {
        return when {
            date.isAfter(today) -> true
            date.isBefore(today) -> false
            else -> now.isBefore(prayerTime)
        }
    }

    /**
     * Returns the currently active prayer window (most recent prayer whose start time <= [now]),
     * or null if [now] is before today's Fajr.
     */
    fun currentPrayer(times: DailyPrayerTimes, now: LocalTime): PrayerName? {
        return times.orderedEntries().lastOrNull { (_, time) -> !now.isBefore(time) }?.first
    }

    fun calculate(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
        method: CalculationMethod = CalculationMethod.ISNA,
        asrSchool: AsrSchool = AsrSchool.SHAFI
    ): DailyPrayerTimes {
        val tzOffsetHours = zoneId.rules.getOffset(date.atStartOfDay()).totalSeconds / 3600.0
        val jd = julianDate(date.year, date.monthValue, date.dayOfMonth) - longitude / (15.0 * 24.0)

        // Initial approximations in fractional day
        var tFajr = 5.0 / 24.0
        var tSunrise = 6.0 / 24.0
        var tDhuhr = 12.0 / 24.0
        var tAsr = 13.0 / 24.0
        var tSunset = 18.0 / 24.0
        var tIsha = 19.0 / 24.0

        // Two refinement iterations improve accuracy to within ~10 seconds
        repeat(2) {
            tFajr = sunAngleTime(jd + tFajr, latitude, method.fajrAngle, ccw = true) / 24.0
            tSunrise = sunAngleTime(jd + tSunrise, latitude, 0.833, ccw = true) / 24.0
            tDhuhr = midDay(jd + tDhuhr) / 24.0
            tAsr = asrTime(jd + tAsr, latitude, asrSchool.shadowFactor.toDouble()) / 24.0
            tSunset = sunAngleTime(jd + tSunset, latitude, 0.833, ccw = false) / 24.0
            tIsha = if (method.ishaAngle != null) {
                sunAngleTime(jd + tIsha, latitude, method.ishaAngle, ccw = false) / 24.0
            } else {
                tSunset + (method.ishaMinutesAfterMaghrib ?: 90) / (60.0 * 24.0)
            }
        }

        val adjust = tzOffsetHours - longitude / 15.0
        val fajrHours = fixHour(tFajr * 24.0 + adjust)
        val sunriseHours = fixHour(tSunrise * 24.0 + adjust)
        val dhuhrHours = fixHour(tDhuhr * 24.0 + adjust + 2.0 / 60.0) // +2 min safety after zenith
        val asrHours = fixHour(tAsr * 24.0 + adjust)
        val maghribHours = fixHour(tSunset * 24.0 + adjust)
        val ishaHours = if (method.ishaAngle != null) {
            fixHour(tIsha * 24.0 + adjust)
        } else {
            fixHour(maghribHours + (method.ishaMinutesAfterMaghrib ?: 90) / 60.0)
        }

        return DailyPrayerTimes(
            date = date,
            fajr = hoursToLocalTime(fajrHours),
            sunrise = hoursToLocalTime(sunriseHours),
            dhuhr = hoursToLocalTime(dhuhrHours),
            asr = hoursToLocalTime(asrHours),
            maghrib = hoursToLocalTime(maghribHours),
            isha = hoursToLocalTime(ishaHours)
        )
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private data class SunPosition(val declinationDeg: Double, val equationOfTimeHours: Double)

    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2.0 * g))
        val e = 23.439 - 0.00000036 * d

        val ra = datan2(dcos(e) * dsin(l), dcos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = dasin(dsin(e) * dsin(l))
        return SunPosition(decl, eqt)
    }

    private fun midDay(jd: Double): Double {
        val eqt = sunPosition(jd).equationOfTimeHours
        return fixHour(12.0 - eqt)
    }

    private fun sunAngleTime(jd: Double, latitude: Double, depressionDeg: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd).declinationDeg
        val noon = midDay(jd)
        val numerator = -dsin(depressionDeg) - dsin(decl) * dsin(latitude)
        val denominator = dcos(decl) * dcos(latitude)
        val cosVal = (numerator / denominator).coerceIn(-0.9999, 0.9999)
        val t = dacos(cosVal) / 15.0
        return noon + if (ccw) -t else t
    }

    private fun asrTime(jd: Double, latitude: Double, shadowFactor: Double): Double {
        val decl = sunPosition(jd).declinationDeg
        val angle = -darccot(shadowFactor + dtan(abs(latitude - decl)))
        return sunAngleTime(jd, latitude, angle, ccw = false)
    }

    private fun hoursToLocalTime(hours: Double): LocalTime {
        val totalMinutes = (fixHour(hours) * 60.0).roundToInt() % (24 * 60)
        val h = (totalMinutes / 60).coerceIn(0, 23)
        val m = (totalMinutes % 60).coerceIn(0, 59)
        return LocalTime.of(h, m)
    }

    private fun fixAngle(a: Double): Double {
        val res = a - 360.0 * floor(a / 360.0)
        return if (res < 0) res + 360.0 else res
    }

    private fun fixHour(h: Double): Double {
        val res = h - 24.0 * floor(h / 24.0)
        return if (res < 0) res + 24.0 else res
    }

    private fun dtr(d: Double) = d * PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / PI
    private fun dsin(d: Double) = sin(dtr(d))
    private fun dcos(d: Double) = cos(dtr(d))
    private fun dtan(d: Double) = tan(dtr(d))
    private fun dasin(x: Double) = rtd(asin(x.coerceIn(-1.0, 1.0)))
    private fun dacos(x: Double) = rtd(acos(x.coerceIn(-1.0, 1.0)))
    private fun datan2(y: Double, x: Double) = rtd(atan2(y, x))
    private fun darccot(x: Double) = rtd(atan(1.0 / x))
}
