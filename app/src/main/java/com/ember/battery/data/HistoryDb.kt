package com.ember.battery.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Sample(
    val ts: Long,
    val level: Int,
    val currentMa: Int,
    val voltageMv: Int,
    val tempC: Float,
    val charging: Boolean,
    val screenOn: Boolean,
) {
    val wattage: Float get() = currentMa * voltageMv / 1_000_000f
}

data class Session(
    val id: Long = 0,
    val charging: Boolean,
    val startTs: Long,
    val endTs: Long?,
    val startLevel: Int,
    val endLevel: Int,
    /** Time and percentage moved with the screen on / off (discharge: dropped, charge: gained). */
    val screenOnMs: Long = 0,
    val screenOffMs: Long = 0,
    val screenOnDelta: Float = 0f,
    val screenOffDelta: Float = 0f,
    val startCounterUah: Long? = null,
    val endCounterUah: Long? = null,
    val peakWatt: Float = 0f,
    val maxTempC: Float = 0f,
) {
    val durationMs: Long get() = ((endTs ?: System.currentTimeMillis()) - startTs).coerceAtLeast(0)
    val deltaPercent: Int get() = if (charging) endLevel - startLevel else startLevel - endLevel
    /** %/hour across the whole session. */
    val ratePerHour: Float get() = if (durationMs > 0) deltaPercent / (durationMs / 3_600_000f) else 0f
}

data class HealthPoint(val ts: Long, val capacityMah: Int, val designMah: Int) {
    val percent: Float get() = if (designMah > 0) capacityMah * 100f / designMah else 0f
}

class HistoryDb private constructor(context: Context) :
    SQLiteOpenHelper(context, "ember_history.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE samples(
                ts INTEGER PRIMARY KEY, level INTEGER, current_ma INTEGER, voltage_mv INTEGER,
                temp_c REAL, charging INTEGER, screen_on INTEGER)"""
        )
        db.execSQL(
            """CREATE TABLE sessions(
                id INTEGER PRIMARY KEY AUTOINCREMENT, charging INTEGER, start_ts INTEGER, end_ts INTEGER,
                start_level INTEGER, end_level INTEGER, screen_on_ms INTEGER, screen_off_ms INTEGER,
                screen_on_delta REAL, screen_off_delta REAL, start_counter INTEGER, end_counter INTEGER,
                peak_watt REAL, max_temp REAL)"""
        )
        db.execSQL("CREATE TABLE health(ts INTEGER PRIMARY KEY, capacity_mah INTEGER, design_mah INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // ---------- samples ----------

    fun insertSample(s: Sample) {
        writableDatabase.insertWithOnConflict("samples", null, ContentValues().apply {
            put("ts", s.ts); put("level", s.level); put("current_ma", s.currentMa)
            put("voltage_mv", s.voltageMv); put("temp_c", s.tempC)
            put("charging", if (s.charging) 1 else 0); put("screen_on", if (s.screenOn) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun samplesSince(sinceTs: Long): List<Sample> =
        readableDatabase.rawQuery("SELECT * FROM samples WHERE ts >= ? ORDER BY ts", arrayOf(sinceTs.toString()))
            .use { c -> buildList { while (c.moveToNext()) add(c.toSample()) } }

    private fun Cursor.toSample() = Sample(
        ts = getLong(getColumnIndexOrThrow("ts")),
        level = getInt(getColumnIndexOrThrow("level")),
        currentMa = getInt(getColumnIndexOrThrow("current_ma")),
        voltageMv = getInt(getColumnIndexOrThrow("voltage_mv")),
        tempC = getFloat(getColumnIndexOrThrow("temp_c")),
        charging = getInt(getColumnIndexOrThrow("charging")) == 1,
        screenOn = getInt(getColumnIndexOrThrow("screen_on")) == 1,
    )

    // ---------- sessions ----------

    private fun Session.values() = ContentValues().apply {
        put("charging", if (charging) 1 else 0); put("start_ts", startTs)
        if (endTs != null) put("end_ts", endTs) else putNull("end_ts")
        put("start_level", startLevel); put("end_level", endLevel)
        put("screen_on_ms", screenOnMs); put("screen_off_ms", screenOffMs)
        put("screen_on_delta", screenOnDelta); put("screen_off_delta", screenOffDelta)
        if (startCounterUah != null) put("start_counter", startCounterUah) else putNull("start_counter")
        if (endCounterUah != null) put("end_counter", endCounterUah) else putNull("end_counter")
        put("peak_watt", peakWatt); put("max_temp", maxTempC)
    }

    fun insertSession(s: Session): Long = writableDatabase.insert("sessions", null, s.values())

    fun updateSession(s: Session) {
        writableDatabase.update("sessions", s.values(), "id = ?", arrayOf(s.id.toString()))
    }

    fun openSession(): Session? =
        readableDatabase.rawQuery("SELECT * FROM sessions WHERE end_ts IS NULL ORDER BY start_ts DESC LIMIT 1", null)
            .use { c -> if (c.moveToFirst()) c.toSession() else null }

    fun sessionsSince(sinceTs: Long): List<Session> =
        readableDatabase.rawQuery(
            "SELECT * FROM sessions WHERE start_ts >= ? OR end_ts IS NULL ORDER BY start_ts DESC",
            arrayOf(sinceTs.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.toSession()) } }

    private fun Cursor.toSession(): Session {
        fun longOrNull(col: String): Long? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getLong(it) }
        return Session(
            id = getLong(getColumnIndexOrThrow("id")),
            charging = getInt(getColumnIndexOrThrow("charging")) == 1,
            startTs = getLong(getColumnIndexOrThrow("start_ts")),
            endTs = longOrNull("end_ts"),
            startLevel = getInt(getColumnIndexOrThrow("start_level")),
            endLevel = getInt(getColumnIndexOrThrow("end_level")),
            screenOnMs = getLong(getColumnIndexOrThrow("screen_on_ms")),
            screenOffMs = getLong(getColumnIndexOrThrow("screen_off_ms")),
            screenOnDelta = getFloat(getColumnIndexOrThrow("screen_on_delta")),
            screenOffDelta = getFloat(getColumnIndexOrThrow("screen_off_delta")),
            startCounterUah = longOrNull("start_counter"),
            endCounterUah = longOrNull("end_counter"),
            peakWatt = getFloat(getColumnIndexOrThrow("peak_watt")),
            maxTempC = getFloat(getColumnIndexOrThrow("max_temp")),
        )
    }

    // ---------- health ----------

    fun insertHealth(h: HealthPoint) {
        writableDatabase.insertWithOnConflict("health", null, ContentValues().apply {
            put("ts", h.ts); put("capacity_mah", h.capacityMah); put("design_mah", h.designMah)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun healthPoints(): List<HealthPoint> =
        readableDatabase.rawQuery("SELECT * FROM health ORDER BY ts", null).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    HealthPoint(
                        c.getLong(c.getColumnIndexOrThrow("ts")),
                        c.getInt(c.getColumnIndexOrThrow("capacity_mah")),
                        c.getInt(c.getColumnIndexOrThrow("design_mah")),
                    )
                )
            }
        }

    // ---------- maintenance ----------

    /** Keeps 30 days of samples and 180 days of sessions; health history is kept forever. */
    fun prune(now: Long = System.currentTimeMillis()) {
        writableDatabase.delete("samples", "ts < ?", arrayOf((now - 30L * DAY).toString()))
        writableDatabase.delete("sessions", "end_ts IS NOT NULL AND end_ts < ?", arrayOf((now - 180L * DAY).toString()))
    }

    fun clearAll() {
        writableDatabase.apply {
            delete("samples", null, null)
            delete("sessions", null, null)
            delete("health", null, null)
        }
    }

    companion object {
        const val DAY = 86_400_000L
        @Volatile private var instance: HistoryDb? = null
        fun get(context: Context): HistoryDb =
            instance ?: synchronized(this) {
                instance ?: HistoryDb(context.applicationContext).also { instance = it }
            }
    }
}
