package com.noorsalah.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class PrayerName(val displayName: String, val arabicName: String) {
    FAJR("Fajr", "الفجر"),
    DHUHR("Dhuhr", "الظهر"),
    ASR("Asr", "العصر"),
    MAGHRIB("Maghrib", "المغرب"),
    ISHA("Isha", "العشاء");

    companion object {
        fun fromKey(key: String?): PrayerName? = entries.firstOrNull { it.name == key }
    }
}

enum class PrayerStatus(val label: String) {
    UNLOGGED("Unlogged"),
    ON_TIME("On time"),
    LATE("Late"),
    MISSED("Missed");

    fun next(): PrayerStatus = when (this) {
        UNLOGGED -> ON_TIME
        ON_TIME -> LATE
        LATE -> MISSED
        MISSED -> UNLOGGED
    }

    companion object {
        fun fromKey(key: String?): PrayerStatus =
            entries.firstOrNull { it.name == key } ?: UNLOGGED
    }
}

enum class CalculationMethod(
    val displayName: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaMinutesAfterMaghrib: Int? = null
) {
    ISNA("ISNA (North America)", 15.0, 15.0),
    MWL("Muslim World League", 18.0, 17.0),
    UMM_AL_QURA("Umm al-Qura (Makkah)", 18.5, null, 90),
    EGYPTIAN("Egyptian General Authority", 19.5, 17.5),
    KARACHI("Univ. of Islamic Sciences, Karachi", 18.0, 18.0);

    companion object {
        fun fromKey(key: String?): CalculationMethod =
            entries.firstOrNull { it.name == key } ?: ISNA
    }
}

enum class AdhanSound(
    val displayName: String,
    val subtitle: String,
    val rawResName: String?
) {
    MAKKAH("Makkah (Masjid al-Haram)", "Classic Haramain Adhan audio", "adhan_makkah"),
    MADINAH("Madinah (Masjid an-Nabawi)", "Prophet's Mosque Adhan audio", "adhan_madinah"),
    AL_AQSA("Al-Aqsa (Jerusalem)", "Masjid al-Aqsa traditional Adhan", "adhan_alaqsa"),
    EGYPT("Cairo (Egypt)", "Classic Egyptian melodic Adhan", "adhan_egypt"),
    NASSER_AL_QATAMI("Nasser Al-Qatami", "Melodic contemporary Adhan", "adhan_qatami"),
    BASIC_NOTIFICATION("Basic Notification", "Standard phone notification chime only", null),
    SILENT("Silent Banner", "Visual notification only, no sound", null);

    val hasFullAdhanAudio: Boolean get() = rawResName != null

    companion object {
        fun fromKey(key: String?): AdhanSound =
            entries.firstOrNull { it.name == key } ?: MAKKAH
    }
}

enum class AsrSchool(val displayName: String, val shadowFactor: Int) {
    SHAFI("Standard (Shafi, Maliki, Hanbali)", 1),
    HANAFI("Hanafi", 2);

    companion object {
        fun fromKey(key: String?): AsrSchool =
            entries.firstOrNull { it.name == key } ?: SHAFI
    }
}

data class DailyPrayerTimes(
    val date: LocalDate,
    val fajr: LocalTime,
    val sunrise: LocalTime,
    val dhuhr: LocalTime,
    val asr: LocalTime,
    val maghrib: LocalTime,
    val isha: LocalTime
) {
    fun timeFor(prayer: PrayerName): LocalTime = when (prayer) {
        PrayerName.FAJR -> fajr
        PrayerName.DHUHR -> dhuhr
        PrayerName.ASR -> asr
        PrayerName.MAGHRIB -> maghrib
        PrayerName.ISHA -> isha
    }

    fun orderedEntries(): List<Pair<PrayerName, LocalTime>> = listOf(
        PrayerName.FAJR to fajr,
        PrayerName.DHUHR to dhuhr,
        PrayerName.ASR to asr,
        PrayerName.MAGHRIB to maghrib,
        PrayerName.ISHA to isha
    )
}

data class DuaItem(
    val title: String,
    val arabic: String,
    val transliteration: String,
    val english: String,
    val source: String
)

data class CityPreset(
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
    val recommendedMethod: CalculationMethod
) {
    val label: String get() = "$name, $country"
}

data class PrayerLogRecord(
    val date: LocalDate,
    val prayer: PrayerName,
    val status: PrayerStatus,
    val updatedAt: Long
) {
    val docId: String get() = "${date}_${prayer.name}"
}

data class SyncAccountState(
    val isFirebaseConfigured: Boolean = false,
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val isSyncing: Boolean = false,
    val lastSyncedAt: Long? = null,
    val errorMessage: String? = null
)

data class UserSettings(
    val latitude: Double = 40.7128,
    val longitude: Double = -74.0060,
    val locationLabel: String = "Set Location",
    val timeZoneId: String = ZoneId.systemDefault().id,
    val useAutoGps: Boolean = true,
    val hasResolvedLocation: Boolean = false,
    val calculationMethod: CalculationMethod = CalculationMethod.ISNA,
    val asrSchool: AsrSchool = AsrSchool.SHAFI,
    val adhanSound: AdhanSound = AdhanSound.MAKKAH,
    val adhanEnabled: Map<PrayerName, Boolean> = PrayerName.entries.associateWith { true },
    val weeklyDigestEnabled: Boolean = true,
    val weeklyDigestDay: DayOfWeek = DayOfWeek.SUNDAY,
    val weeklyDigestHour: Int = 19,
    val settingsUpdatedAt: Long = 0L
) {
    fun resolvedZoneId(): ZoneId =
        runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
}

data class WeeklyReflection(
    val totalEvaluated: Int,
    val onTimeCount: Int,
    val lateCount: Int,
    val missedCount: Int,
    val completionPercent: Int,
    val whatIsGoingRight: String,
    val whatToImprove: String,
    val strongestPrayer: PrayerName?,
    val weakestPrayer: PrayerName?
)
