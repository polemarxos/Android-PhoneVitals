package com.polemarxos.phonevitals.data

import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.ChargeSession
import com.polemarxos.phonevitals.core.History
import com.polemarxos.phonevitals.core.Night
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
        val design = prefs.designMah.takeIf { it > 0 } ?: com.polemarxos.phonevitals.sysinfo.SystemInfo.designCapacity(db.ctx)
        var d = dayStart(first)
        var guard = 0
        while (d < today && guard++ < 4000) {
            val next = nextDay(d)
            if (d !in have) {
                val s = db.samples(d - 6 * 3_600_000L, next)
                if (s.any { it.t >= d }) db.putDay(d, toJson(Analysis.summary(s, d, next, prefs.intervalMin * 60_000L, prefs.hotC.toFloat(), now, design)))
            }
            d = next
        }
    }

    /** Saves every finished charge from the detailed readings (kept forever, like the day summaries). */
    fun archiveCharges(db: Db) {
        val first = db.firstSampleTime() ?: return
        val saved = db.charges()
        val have = saved.mapTo(HashSet()) { it.first }
        // Only readings after the last saved charge (a day of overlap): never the whole log, which can be a year long.
        val lastEnd = saved.mapNotNull { chargeFromJson(it.second)?.end }.maxOrNull()
        val from = if (lastEnd != null) maxOf(first, lastEnd - 86_400_000L) else first
        var t = from
        val now = System.currentTimeMillis()
        // In 7-day pieces, so memory stays small even on the first run after a long log.
        var carry = emptyList<com.polemarxos.phonevitals.core.Sample>()
        while (t <= now) {
            val part = carry + db.samples(t, t + 7 * 86_400_000L)
            val sessions = History.chargeSessions(part)
            for (c in sessions) if (!c.ongoing && c.start !in have && c.end < t + 7 * 86_400_000L - History.CHARGE_JOIN_MS) {
                db.putCharge(c.start, chargeJson(c)); have += c.start
            }
            // A charge running over the edge of the piece is finished in the next one.
            val open = sessions.lastOrNull()?.takeIf { it.end >= t + 7 * 86_400_000L - History.CHARGE_JOIN_MS }
            carry = if (open != null) part.filter { it.t >= open.start } else emptyList()
            t += 7 * 86_400_000L
        }
    }

    fun chargeJson(c: ChargeSession): String = JSONObject().apply {
        put("s", c.start); put("e", c.end); put("p0", c.startPct); put("p1", c.endPct); put("w", c.maxW.toDouble())
        put("tmax", c.maxTemp.toDouble()); put("tavg", c.avgTemp.toDouble()); put("plug", c.plugType)
    }.toString()

    fun chargeFromJson(s: String): ChargeSession? = try {
        val o = JSONObject(s)
        ChargeSession(o.getLong("s"), o.getLong("e"), o.getInt("p0"), o.getInt("p1"), o.getDouble("w").toFloat(),
            o.getDouble("tmax").toFloat(), o.getDouble("tavg").toFloat(), o.getInt("plug"), false)
    } catch (_: Exception) { null }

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
        opt("cpu", s.maxCpuTemp?.toDouble()); opt("gpu", s.maxGpuTemp?.toDouble()); opt("cap", s.capacityMah)
        s.night?.let { n ->
            put("night", JSONObject().apply {
                put("s", n.start); put("e", n.end); put("used", n.usedPct); put("rate", n.perHour.toDouble())
                opt("ma", n.avgMa); put("t", n.avgTemp.toDouble())
            })
        }
        put("apps", JSONArray().apply {
            s.topApps.forEach { a ->
                put(JSONObject().apply {
                    put("app", a.app); put("ms", a.ms); put("avg", a.avgTemp.toDouble()); put("max", a.maxTemp.toDouble())
                    opt("drain", a.avgDrainMa); opt("cpu", a.avgCpuTemp?.toDouble()); put("mah", a.drainMah)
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
                    if (a.has("drain")) a.getInt("drain") else null, a.f("cpu"), a.optDouble("mah", 0.0))
            },
            o.f("cpu"), o.f("gpu"), if (o.has("cap")) o.getInt("cap") else null,
            o.optJSONObject("night")?.let { n ->
                Night(n.getLong("s"), n.getLong("e"), n.getInt("used"), n.getDouble("rate").toFloat(), if (n.has("ma")) n.getInt("ma") else null, n.getDouble("t").toFloat())
            },
        )
    } catch (_: Exception) { null }
}
