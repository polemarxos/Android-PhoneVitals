package com.polemarxos.phonevitals.data

import com.polemarxos.phonevitals.core.Analysis
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * One summary per day, saved when the day is over. Detailed readings are deleted after the time set in
 * Settings, but these summaries stay, so every day can still be looked at in the Logs tab.
 */
object DayLog {
    fun dayStart(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun nextDay(start: Long): Long = Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis

    /** Saves a summary for every finished day that has readings but no summary yet. Call before old readings are deleted. */
    fun archive(db: Db, prefs: Prefs, now: Long = System.currentTimeMillis()) {
        val first = db.firstSampleTime() ?: return
        val have = db.days().mapTo(HashSet()) { it.first }
        val today = dayStart(now)
        var d = dayStart(first)
        var guard = 0
        while (d < today && guard++ < 4000) {
            val next = nextDay(d)
            if (d !in have) {
                val s = db.samples(d, next)
                if (s.isNotEmpty()) db.putDay(d, toJson(Analysis.summary(s, d, next, prefs.intervalMin * 60_000L, prefs.hotC.toFloat(), now)))
            }
            d = next
        }
    }

    private fun JSONObject.opt(k: String, v: Any?) { if (v != null) put(k, v) }
    private fun JSONObject.f(k: String): Float? = if (has(k) && !isNull(k)) getDouble(k).toFloat() else null
    private fun JSONObject.l(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null

    fun toJson(s: Analysis.Summary): String = JSONObject().apply {
        put("from", s.from); put("to", s.to); put("n", s.count)
        opt("maxT", s.maxTemp?.toDouble()); opt("maxAt", s.maxTempAt); opt("maxApp", s.maxTempApp)
        opt("minT", s.minTemp?.toDouble()); opt("avgT", s.avgTemp?.toDouble())
        put("screen", s.screenOnMs); put("chg", s.chargingMs); put("logged", s.loggedMs)
        opt("drain", s.drainPerHour?.toDouble()); put("charged", s.chargedPct); put("used", s.usedPct)
        opt("maxW", s.maxChargeW?.toDouble()); put("hot", s.hotMs)
        opt("cpu", s.maxCpuTemp?.toDouble()); opt("gpu", s.maxGpuTemp?.toDouble())
        put("apps", JSONArray().apply {
            s.topApps.forEach { a ->
                put(JSONObject().apply {
                    put("app", a.app); put("ms", a.ms); put("avg", a.avgTemp.toDouble()); put("max", a.maxTemp.toDouble())
                    opt("drain", a.avgDrainMa); opt("cpu", a.avgCpuTemp?.toDouble())
                })
            }
        })
    }.toString()

    fun fromJson(json: String): Analysis.Summary? = try {
        val o = JSONObject(json)
        val apps = o.optJSONArray("apps") ?: JSONArray()
        Analysis.Summary(
            o.getLong("from"), o.getLong("to"), o.getInt("n"),
            o.f("maxT"), o.l("maxAt"), if (o.has("maxApp")) o.getString("maxApp") else null,
            o.f("minT"), o.f("avgT"), o.getLong("screen"), o.getLong("chg"), o.getLong("logged"),
            o.f("drain"), o.getInt("charged"), o.getInt("used"), o.f("maxW"), o.getLong("hot"),
            (0 until apps.length()).map { i ->
                val a = apps.getJSONObject(i)
                Analysis.AppStat(a.getString("app"), a.getLong("ms"), a.getDouble("avg").toFloat(), a.getDouble("max").toFloat(),
                    if (a.has("drain")) a.getInt("drain") else null, a.f("cpu"))
            },
            o.f("cpu"), o.f("gpu"),
        )
    } catch (_: Exception) { null }
}
