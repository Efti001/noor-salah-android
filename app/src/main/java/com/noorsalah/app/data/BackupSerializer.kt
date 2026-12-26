package com.noorsalah.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

data class BackupPayload(
    val version: Int,
    val exportedAt: Long,
    val settings: UserSettings?,
    val records: List<PrayerLogRecord>
)

/**
 * Portable JSON backup/migration serializer and conflict-resolution merge helper.
 */
object BackupSerializer {
    const val FORMAT_VERSION = 1

    fun exportToJson(settings: UserSettings, records: List<PrayerLogRecord>): String {
        val root = JSONObject()
        root.put("app", "NoorSalah")
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("latitude", settings.latitude)
            put("longitude", settings.longitude)
            put("locationLabel", settings.locationLabel)
            put("timeZoneId", settings.timeZoneId)
            put("useAutoGps", settings.useAutoGps)
            put("hasResolvedLocation", settings.hasResolvedLocation)
            put("calculationMethod", settings.calculationMethod.name)
            put("asrSchool", settings.asrSchool.name)
            put("adhanSound", settings.adhanSound.name)
            put("weeklyDigestEnabled", settings.weeklyDigestEnabled)
            put("weeklyDigestDay", settings.weeklyDigestDay.value)
            put("weeklyDigestHour", settings.weeklyDigestHour)
            put("settingsUpdatedAt", settings.settingsUpdatedAt)

            val adhanObj = JSONObject()
            PrayerName.entries.forEach { prayer ->
                adhanObj.put(prayer.name, settings.adhanEnabled[prayer] ?: true)
            }
            put("adhanEnabled", adhanObj)
        }
        root.put("settings", settingsObj)

        val logsArray = JSONArray()
        for (record in records) {
            logsArray.put(
                JSONObject().apply {
                    put("date", record.date.toString())
                    put("prayer", record.prayer.name)
                    put("status", record.status.name)
                    put("updatedAt", record.updatedAt)
                }
            )
        }
        root.put("logs", logsArray)

        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): BackupPayload {
        val root = JSONObject(rawJson)
        val version = root.optInt("version", FORMAT_VERSION)
        val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())

        val settings = root.optJSONObject("settings")?.let { s ->
            val adhanObj = s.optJSONObject("adhanEnabled")
            val adhanMap = PrayerName.entries.associateWith { prayer ->
                adhanObj?.optBoolean(prayer.name, true) ?: true
            }
            val dayVal = s.optInt("weeklyDigestDay", DayOfWeek.SUNDAY.value)
            UserSettings(
                latitude = s.optDouble("latitude", 40.7128),
                longitude = s.optDouble("longitude", -74.0060),
                locationLabel = s.optString("locationLabel", "Set Location"),
                timeZoneId = s.optString("timeZoneId", ZoneId.systemDefault().id),
                useAutoGps = s.optBoolean("useAutoGps", true),
                hasResolvedLocation = s.optBoolean("hasResolvedLocation", false),
                calculationMethod = CalculationMethod.fromKey(s.optString("calculationMethod")),
                asrSchool = AsrSchool.fromKey(s.optString("asrSchool")),
                adhanSound = AdhanSound.fromKey(s.optString("adhanSound")),
                adhanEnabled = adhanMap,
                weeklyDigestEnabled = s.optBoolean("weeklyDigestEnabled", true),
                weeklyDigestDay = runCatching { DayOfWeek.of(dayVal) }.getOrDefault(DayOfWeek.SUNDAY),
                weeklyDigestHour = s.optInt("weeklyDigestHour", 19),
                settingsUpdatedAt = s.optLong("settingsUpdatedAt", exportedAt)
            )
        }

        val records = mutableListOf<PrayerLogRecord>()
        val logsArray = root.optJSONArray("logs")
        if (logsArray != null) {
            for (i in 0 until logsArray.length()) {
                val item = logsArray.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                val prayer = PrayerName.fromKey(item.optString("prayer")) ?: continue
                val status = PrayerStatus.fromKey(item.optString("status"))
                val updatedAt = item.optLong("updatedAt", exportedAt)
                records.add(PrayerLogRecord(date, prayer, status, updatedAt))
            }
        }

        return BackupPayload(
            version = version,
            exportedAt = exportedAt,
            settings = settings,
            records = records
        )
    }

    /**
     * Pure last-write-wins merge across two device timelines.
     */
    fun mergeRecordLists(
        local: List<PrayerLogRecord>,
        remote: List<PrayerLogRecord>
    ): List<PrayerLogRecord> {
        val merged = linkedMapOf<String, PrayerLogRecord>()
        for (rec in local) {
            val prev = merged[rec.docId]
            if (prev == null || rec.updatedAt >= prev.updatedAt) {
                merged[rec.docId] = rec
            }
        }
        for (rec in remote) {
            val prev = merged[rec.docId]
            if (prev == null || rec.updatedAt > prev.updatedAt) {
                merged[rec.docId] = rec
            }
        }
        return merged.values.sortedWith(compareBy<PrayerLogRecord> { it.date }.thenBy { it.prayer.ordinal })
    }
}
