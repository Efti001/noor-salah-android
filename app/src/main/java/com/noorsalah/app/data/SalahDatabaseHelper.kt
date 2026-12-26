package com.noorsalah.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

class SalahDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LOGS (
                date TEXT NOT NULL,
                prayer TEXT NOT NULL,
                status TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (date, prayer)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_logs_date ON $TABLE_LOGS(date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema v1
    }

    /**
     * Persists a prayer status with timestamp. Keeps UNLOGGED as a timestamped tombstone
     * so clearing a prayer syncs properly across devices.
     */
    fun upsertPrayerStatus(
        date: LocalDate,
        prayer: PrayerName,
        status: PrayerStatus,
        updatedAt: Long = System.currentTimeMillis()
    ): PrayerLogRecord {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("date", date.toString())
            put("prayer", prayer.name)
            put("status", status.name)
            put("updated_at", updatedAt)
        }
        db.insertWithOnConflict(TABLE_LOGS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return PrayerLogRecord(date, prayer, status, updatedAt)
    }

    fun getLogsInRange(startDate: LocalDate, endDate: LocalDate): Map<LocalDate, Map<PrayerName, PrayerStatus>> {
        val result = mutableMapOf<LocalDate, MutableMap<PrayerName, PrayerStatus>>()
        val db = readableDatabase
        db.query(
            TABLE_LOGS,
            arrayOf("date", "prayer", "status"),
            "date >= ? AND date <= ?",
            arrayOf(startDate.toString(), endDate.toString()),
            null,
            null,
            "date ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val date = runCatching { LocalDate.parse(cursor.getString(0)) }.getOrNull() ?: continue
                val prayer = PrayerName.fromKey(cursor.getString(1)) ?: continue
                val status = PrayerStatus.fromKey(cursor.getString(2))
                if (status != PrayerStatus.UNLOGGED) {
                    result.getOrPut(date) { mutableMapOf() }[prayer] = status
                }
            }
        }
        return result
    }

    fun getAllRecords(): List<PrayerLogRecord> {
        val records = mutableListOf<PrayerLogRecord>()
        val db = readableDatabase
        db.query(
            TABLE_LOGS,
            arrayOf("date", "prayer", "status", "updated_at"),
            null,
            null,
            null,
            null,
            "date ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val date = runCatching { LocalDate.parse(cursor.getString(0)) }.getOrNull() ?: continue
                val prayer = PrayerName.fromKey(cursor.getString(1)) ?: continue
                val status = PrayerStatus.fromKey(cursor.getString(2))
                val updatedAt = cursor.getLong(3)
                records.add(PrayerLogRecord(date, prayer, status, updatedAt))
            }
        }
        return records
    }

    /**
     * Merges incoming records from another phone or cloud using last-write-wins (updated_at).
     * Returns the number of local rows inserted or updated.
     */
    fun mergeRecords(incoming: List<PrayerLogRecord>): Int {
        if (incoming.isEmpty()) return 0
        val db = writableDatabase
        var applied = 0
        db.beginTransaction()
        try {
            val existingTimestamps = mutableMapOf<String, Long>()
            db.query(
                TABLE_LOGS,
                arrayOf("date", "prayer", "updated_at"),
                null,
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val key = "${cursor.getString(0)}_${cursor.getString(1)}"
                    existingTimestamps[key] = cursor.getLong(2)
                }
            }

            for (record in incoming) {
                val existingTs = existingTimestamps[record.docId]
                if (existingTs == null || record.updatedAt > existingTs) {
                    val values = ContentValues().apply {
                        put("date", record.date.toString())
                        put("prayer", record.prayer.name)
                        put("status", record.status.name)
                        put("updated_at", record.updatedAt)
                    }
                    db.insertWithOnConflict(TABLE_LOGS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                    existingTimestamps[record.docId] = record.updatedAt
                    applied++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return applied
    }

    companion object {
        private const val DB_NAME = "noor_salah.db"
        private const val DB_VERSION = 1
        private const val TABLE_LOGS = "prayer_logs"
    }
}
