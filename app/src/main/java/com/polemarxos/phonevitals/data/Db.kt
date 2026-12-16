package com.polemarxos.phonevitals.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.polemarxos.phonevitals.core.Sample

/** The log (one small row per stored sample) and the benchmark results. */
class Db private constructor(val ctx: Context) : SQLiteOpenHelper(ctx, "vitals.db", null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE samples (t INTEGER PRIMARY KEY, level INTEGER, temp REAL, volt INTEGER, cur INTEGER, plugged INTEGER, " +
                "plug INTEGER, thermal INTEGER, screen INTEGER, cpu REAL, cc INTEGER, app TEXT, gpu REAL)"
        )
        db.execSQL("CREATE TABLE bench (id INTEGER PRIMARY KEY AUTOINCREMENT, t INTEGER, kind TEXT, data TEXT)")
        db.execSQL(DAYS)
        db.execSQL(CHARGES)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE samples ADD COLUMN gpu REAL")
            // 1.0.x could read a limit zone (a fixed 95 °C) as the CPU temperature: those values are wrong.
            db.execSQL("UPDATE samples SET cpu = NULL")
        }
        if (oldVersion < 3) db.execSQL(DAYS)
        if (oldVersion < 4) db.execSQL(CHARGES)
        if (oldVersion < 5) {
            // Up to 1.3.0 a µA reading under 20 000 (an idle phone drawing under 20 mA) was taken as mA, giving 1–20 A
            // with the screen off. Put those back to mA, and rebuild the day summaries from the corrected readings.
            db.execSQL("UPDATE samples SET cur = cur / 1000 WHERE screen = 0 AND plugged = 0 AND ABS(cur) >= 1000 AND ABS(cur) < 20000")
            db.execSQL("DELETE FROM days")
        }
    }

    fun insert(samples: List<Sample>) {
        if (samples.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val v = ContentValues()
            for (s in samples) {
                v.clear()
                v.put("t", s.t); v.put("level", s.level); v.put("temp", s.tempC); v.put("volt", s.voltageMv); v.put("cur", s.currentMa)
                v.put("plugged", if (s.plugged) 1 else 0); v.put("plug", s.plugType); v.put("thermal", s.thermal)
                v.put("screen", if (s.screenOn) 1 else 0)
                if (s.cpuTempC != null) v.put("cpu", s.cpuTempC) else v.putNull("cpu")
                v.put("cc", s.chargeUah)
                if (s.app != null) v.put("app", s.app) else v.putNull("app")
                if (s.gpuTempC != null) v.put("gpu", s.gpuTempC) else v.putNull("gpu")
                db.insertWithOnConflict("samples", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun samples(from: Long, to: Long): List<Sample> {
        val out = ArrayList<Sample>()
        readableDatabase.rawQuery(
            "SELECT t, level, temp, volt, cur, plugged, plug, thermal, screen, cpu, cc, app, gpu FROM samples WHERE t >= ? AND t < ? ORDER BY t",
            arrayOf(from.toString(), to.toString())
        ).use { c ->
            while (c.moveToNext()) out += Sample(
                c.getLong(0), c.getInt(1), c.getFloat(2), c.getInt(3), c.getInt(4), c.getInt(5) != 0, c.getInt(6), c.getInt(7),
                c.getInt(8) != 0, if (c.isNull(9)) null else c.getFloat(9), c.getLong(10), if (c.isNull(11)) null else c.getString(11),
                if (c.isNull(12)) null else c.getFloat(12),
            )
        }
        return out
    }

    /** Time of the last stored reading before [before] that was (or wasn't) on the charger. */
    fun lastPlugged(plugged: Boolean, before: Long): Long? = readableDatabase.rawQuery(
        "SELECT MAX(t) FROM samples WHERE plugged = ? AND t < ?", arrayOf(if (plugged) "1" else "0", before.toString())
    ).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    fun firstSampleTime(): Long? = readableDatabase.rawQuery("SELECT MIN(t) FROM samples", null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
    }

    fun count(): Long = readableDatabase.rawQuery("SELECT COUNT(*) FROM samples", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0 }

    fun deleteOlder(t: Long) { writableDatabase.delete("samples", "t < ?", arrayOf(t.toString())) }

    fun clearSamples() { writableDatabase.delete("samples", null, null) }

    data class BenchRow(val id: Long, val t: Long, val kind: String, val data: String)

    fun addBench(t: Long, kind: String, data: String): Long =
        writableDatabase.insert("bench", null, ContentValues().apply { put("t", t); put("kind", kind); put("data", data) })

    fun benches(): List<BenchRow> {
        val out = ArrayList<BenchRow>()
        readableDatabase.rawQuery("SELECT id, t, kind, data FROM bench ORDER BY t DESC LIMIT 200", null).use { c ->
            while (c.moveToNext()) out += BenchRow(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3))
        }
        return out
    }

    fun deleteBench(id: Long) { writableDatabase.delete("bench", "id = ?", arrayOf(id.toString())) }

    /** Day summaries: [start] is local midnight of the day. Small, kept forever. */
    fun putDay(start: Long, data: String) {
        writableDatabase.insertWithOnConflict("days", null, ContentValues().apply { put("day", start); put("data", data) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun days(): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        readableDatabase.rawQuery("SELECT day, data FROM days ORDER BY day DESC", null).use { c -> while (c.moveToNext()) out += c.getLong(0) to c.getString(1) }
        return out
    }

    fun clearDays() { writableDatabase.delete("days", null, null); writableDatabase.delete("charges", null, null) }

    fun putCharge(start: Long, data: String) {
        writableDatabase.insertWithOnConflict("charges", null, ContentValues().apply { put("start", start); put("data", data) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun charges(): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        readableDatabase.rawQuery("SELECT start, data FROM charges ORDER BY start DESC", null).use { c -> while (c.moveToNext()) out += c.getLong(0) to c.getString(1) }
        return out
    }

    companion object {
        private const val DAYS = "CREATE TABLE days (day INTEGER PRIMARY KEY, data TEXT)"
        private const val CHARGES = "CREATE TABLE charges (start INTEGER PRIMARY KEY, data TEXT)"
        const val NAME = "vitals.db"
        @Volatile private var instance: Db? = null
        fun get(context: Context): Db = instance ?: synchronized(this) { instance ?: Db(context.applicationContext).also { instance = it } }

        /** Closes the database (backup and restore copy the file); the next [get] opens it again. */
        fun reset() = synchronized(this) { instance?.close(); instance = null }
    }
}
