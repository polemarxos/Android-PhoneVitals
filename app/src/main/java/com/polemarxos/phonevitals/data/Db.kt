package com.polemarxos.phonevitals.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.polemarxos.phonevitals.core.Sample

/** The log (one small row per stored sample) and the benchmark results. */
class Db private constructor(context: Context) : SQLiteOpenHelper(context, "vitals.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE samples (t INTEGER PRIMARY KEY, level INTEGER, temp REAL, volt INTEGER, cur INTEGER, plugged INTEGER, " +
                "plug INTEGER, thermal INTEGER, screen INTEGER, cpu REAL, cc INTEGER, app TEXT)"
        )
        db.execSQL("CREATE TABLE bench (id INTEGER PRIMARY KEY AUTOINCREMENT, t INTEGER, kind TEXT, data TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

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
            "SELECT t, level, temp, volt, cur, plugged, plug, thermal, screen, cpu, cc, app FROM samples WHERE t >= ? AND t < ? ORDER BY t",
            arrayOf(from.toString(), to.toString())
        ).use { c ->
            while (c.moveToNext()) out += Sample(
                c.getLong(0), c.getInt(1), c.getFloat(2), c.getInt(3), c.getInt(4), c.getInt(5) != 0, c.getInt(6), c.getInt(7),
                c.getInt(8) != 0, if (c.isNull(9)) null else c.getFloat(9), c.getLong(10), if (c.isNull(11)) null else c.getString(11),
            )
        }
        return out
    }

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

    companion object {
        @Volatile private var instance: Db? = null
        fun get(context: Context): Db = instance ?: synchronized(this) { instance ?: Db(context.applicationContext).also { instance = it } }
    }
}
