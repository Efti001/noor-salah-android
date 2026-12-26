package com.noorsalah.app.data

import android.content.Context
import com.noorsalah.app.widget.SalahWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class SalahRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = SalahDatabaseHelper(appContext)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _logRevision = MutableStateFlow(0L)
    val logRevision: StateFlow<Long> = _logRevision.asStateFlow()

    @Volatile
    var onLocalLogWritten: ((PrayerLogRecord) -> Unit)? = null

    @Volatile
    var onLocalSettingsWritten: ((UserSettings) -> Unit)? = null

    private fun loadSettings(): UserSettings {
        val lat = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(40.7128))
        )
        val lon = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_LON, java.lang.Double.doubleToRawLongBits(-74.0060))
        )
        val label = prefs.getString(KEY_LOC_LABEL, "Set Location") ?: "Set Location"
        val zoneId = prefs.getString(KEY_TIMEZONE, ZoneId.systemDefault().id) ?: ZoneId.systemDefault().id
        val useAutoGps = prefs.getBoolean(KEY_AUTO_GPS, true)
        val hasResolvedLocation = prefs.getBoolean(KEY_HAS_LOC, false)
        val method = CalculationMethod.fromKey(prefs.getString(KEY_CALC_METHOD, CalculationMethod.ISNA.name))
        val school = AsrSchool.fromKey(prefs.getString(KEY_ASR_SCHOOL, AsrSchool.SHAFI.name))
        val adhanSound = AdhanSound.fromKey(prefs.getString(KEY_ADHAN_SOUND, AdhanSound.MAKKAH.name))
        val adhanMap = PrayerName.entries.associateWith { prayer ->
            prefs.getBoolean("${KEY_ADHAN_PREFIX}${prayer.name}", true)
        }
        val weeklyEnabled = prefs.getBoolean(KEY_WEEKLY_ENABLED, true)
        val weeklyDayVal = prefs.getInt(KEY_WEEKLY_DAY, DayOfWeek.SUNDAY.value)
        val weeklyDay = runCatching { DayOfWeek.of(weeklyDayVal) }.getOrDefault(DayOfWeek.SUNDAY)
        val weeklyHour = prefs.getInt(KEY_WEEKLY_HOUR, 19)
        val updatedAt = prefs.getLong(KEY_SETTINGS_UPDATED_AT, 0L)

        return UserSettings(
            latitude = lat,
            longitude = lon,
            locationLabel = label,
            timeZoneId = zoneId,
            useAutoGps = useAutoGps,
            hasResolvedLocation = hasResolvedLocation,
            calculationMethod = method,
            asrSchool = school,
            adhanSound = adhanSound,
            adhanEnabled = adhanMap,
            weeklyDigestEnabled = weeklyEnabled,
            weeklyDigestDay = weeklyDay,
            weeklyDigestHour = weeklyHour,
            settingsUpdatedAt = updatedAt
        )
    }

    private fun commitSettings(notifySync: Boolean = true) {
        val fresh = loadSettings()
        _settings.value = fresh
        SalahWidgetProvider.refreshAllWidgets(appContext)
        if (notifySync) {
            onLocalSettingsWritten?.invoke(fresh)
        }
    }

    fun updateLocation(
        latitude: Double,
        longitude: Double,
        label: String,
        zoneId: String = ZoneId.systemDefault().id,
        useAutoGps: Boolean = _settings.value.useAutoGps,
        recommendedMethod: CalculationMethod? = null
    ) {
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
            .putLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(latitude))
            .putLong(KEY_LON, java.lang.Double.doubleToRawLongBits(longitude))
            .putString(KEY_LOC_LABEL, label)
            .putString(KEY_TIMEZONE, zoneId)
            .putBoolean(KEY_AUTO_GPS, useAutoGps)
            .putBoolean(KEY_HAS_LOC, true)
            .putLong(KEY_SETTINGS_UPDATED_AT, now)

        if (recommendedMethod != null && !prefs.getBoolean(KEY_METHOD_USER_SET, false)) {
            editor.putString(KEY_CALC_METHOD, recommendedMethod.name)
        }

        editor.apply()
        commitSettings()
    }

    fun setUseAutoGps(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_AUTO_GPS, enabled)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    fun updateCalculationMethod(method: CalculationMethod) {
        prefs.edit()
            .putString(KEY_CALC_METHOD, method.name)
            .putBoolean(KEY_METHOD_USER_SET, true)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    fun updateAsrSchool(school: AsrSchool) {
        prefs.edit()
            .putString(KEY_ASR_SCHOOL, school.name)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    fun updateAdhanSound(sound: AdhanSound) {
        prefs.edit()
            .putString(KEY_ADHAN_SOUND, sound.name)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    fun toggleAdhan(prayer: PrayerName) {
        val current = _settings.value.adhanEnabled[prayer] ?: true
        prefs.edit()
            .putBoolean("${KEY_ADHAN_PREFIX}${prayer.name}", !current)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    fun setWeeklyDigestEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_WEEKLY_ENABLED, enabled)
            .putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis())
            .apply()
        commitSettings()
    }

    /**
     * Applies settings pulled from another device / backup if newer than local settings.
     */
    fun applyRemoteSettingsIfNewer(remote: UserSettings): Boolean {
        val local = _settings.value
        if (remote.settingsUpdatedAt <= local.settingsUpdatedAt) return false

        val editor = prefs.edit()
            .putLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(remote.latitude))
            .putLong(KEY_LON, java.lang.Double.doubleToRawLongBits(remote.longitude))
            .putString(KEY_LOC_LABEL, remote.locationLabel)
            .putString(KEY_TIMEZONE, remote.timeZoneId)
            .putBoolean(KEY_AUTO_GPS, remote.useAutoGps)
            .putBoolean(KEY_HAS_LOC, remote.hasResolvedLocation)
            .putString(KEY_CALC_METHOD, remote.calculationMethod.name)
            .putString(KEY_ASR_SCHOOL, remote.asrSchool.name)
            .putString(KEY_ADHAN_SOUND, remote.adhanSound.name)
            .putBoolean(KEY_WEEKLY_ENABLED, remote.weeklyDigestEnabled)
            .putInt(KEY_WEEKLY_DAY, remote.weeklyDigestDay.value)
            .putInt(KEY_WEEKLY_HOUR, remote.weeklyDigestHour)
            .putLong(KEY_SETTINGS_UPDATED_AT, remote.settingsUpdatedAt)

        PrayerName.entries.forEach { prayer ->
            editor.putBoolean("${KEY_ADHAN_PREFIX}${prayer.name}", remote.adhanEnabled[prayer] ?: true)
        }
        editor.apply()
        commitSettings(notifySync = false)
        return true
    }

    fun setPrayerStatus(date: LocalDate, prayer: PrayerName, status: PrayerStatus) {
        val record = db.upsertPrayerStatus(date, prayer, status)
        _logRevision.value = _logRevision.value + 1
        SalahWidgetProvider.refreshAllWidgets(appContext)
        onLocalLogWritten?.invoke(record)
    }

    fun getLogs(startDate: LocalDate, endDate: LocalDate): Map<LocalDate, Map<PrayerName, PrayerStatus>> {
        return db.getLogsInRange(startDate, endDate)
    }

    fun getAllRecords(): List<PrayerLogRecord> = db.getAllRecords()

    fun mergeRemoteRecords(records: List<PrayerLogRecord>): Int {
        val applied = db.mergeRecords(records)
        if (applied > 0) {
            _logRevision.value = _logRevision.value + 1
            SalahWidgetProvider.refreshAllWidgets(appContext)
        }
        return applied
    }

    fun exportBackupJson(): String {
        return BackupSerializer.exportToJson(_settings.value, db.getAllRecords())
    }

    fun importBackupJson(rawJson: String): Int {
        val payload = BackupSerializer.parseBackupJson(rawJson)
        val mergedLogs = mergeRemoteRecords(payload.records)
        if (payload.settings != null) {
            applyRemoteSettingsIfNewer(payload.settings)
        }
        return mergedLogs
    }

    fun getLastSyncedAt(): Long? {
        val v = prefs.getLong(KEY_LAST_SYNCED_AT, -1L)
        return if (v > 0L) v else null
    }

    fun setLastSyncedAt(epochMillis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNCED_AT, epochMillis).apply()
    }

    companion object {
        private const val PREFS_NAME = "noor_salah_prefs"
        private const val KEY_LAT = "latitude_bits"
        private const val KEY_LON = "longitude_bits"
        private const val KEY_LOC_LABEL = "location_label"
        private const val KEY_TIMEZONE = "location_timezone"
        private const val KEY_AUTO_GPS = "use_auto_gps"
        private const val KEY_HAS_LOC = "has_resolved_location"
        private const val KEY_CALC_METHOD = "calc_method"
        private const val KEY_METHOD_USER_SET = "calc_method_user_set"
        private const val KEY_ASR_SCHOOL = "asr_school"
        private const val KEY_ADHAN_SOUND = "adhan_sound"
        private const val KEY_ADHAN_PREFIX = "adhan_enabled_"
        private const val KEY_WEEKLY_ENABLED = "weekly_enabled"
        private const val KEY_WEEKLY_DAY = "weekly_day"
        private const val KEY_WEEKLY_HOUR = "weekly_hour"
        private const val KEY_SETTINGS_UPDATED_AT = "settings_updated_at"
        private const val KEY_LAST_SYNCED_AT = "last_synced_at"

        @Volatile
        private var instance: SalahRepository? = null

        fun getInstance(context: Context): SalahRepository {
            return instance ?: synchronized(this) {
                instance ?: SalahRepository(context).also { instance = it }
            }
        }
    }
}
