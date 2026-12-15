package com.polemarxos.phonevitals.bench

import android.content.Context
import android.os.Build
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.update.Updater
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Benchmark results on the Agora server (the same server as the Agora hub). Sent: a random id made for this install
 * (not tied to the phone or the person), maker, model, code name, Android version, app version and the scores.
 * Nothing else; the server keeps no IP address.
 */
object Online {
    const val BASE = "https://boardgamesagk.duckdns.org/hub/bench"

    data class Phone(val device: String, val maker: String, val model: String, val runs: Int, val units: Int, val score: Int, val best: Int,
                     val cpu1: Int?, val cpuN: Int?, val gpu: Int?, val ram: Int?, val storage: Int?)
    data class Run(val t: Long, val total: Int, val cpu1: Int, val cpuN: Int, val gpu: Int?, val ram: Int, val storage: Int, val mine: Boolean)

    /** This install's random id (made once). */
    fun installId(ctx: Context): String {
        val p = Prefs(ctx)
        return p.benchId.ifEmpty { UUID.randomUUID().toString().also { p.benchId = it } }
    }

    /** Android's code name of this phone model (e.g. "nezha"), reduced to the characters the server accepts. */
    val device: String get() = Build.DEVICE.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(40).ifEmpty { "unknown" }
    /**
     * The name people know the phone by. Xiaomi (and others) report a model number as Build.MODEL (e.g. "2512BPNDAG")
     * and keep the marketing name ("Xiaomi 17 Ultra") in a system property.
     */
    val model: String by lazy {
        listOf("ro.product.marketname", "ro.product.vendor.marketname", "ro.product.odm.marketname", "ro.config.marketing_name")
            .firstNotNullOfOrNull { com.polemarxos.phonevitals.sysinfo.SystemInfo.prop(it)?.trim()?.takeIf { v -> v.isNotEmpty() } }
            ?.take(60) ?: Build.MODEL.take(60)
    }
    val maker: String get() = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }.take(30)

    private fun http(method: String, url: String, body: String?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "PhoneVitals/${Updater.currentVersion}")
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 404) throw RuntimeException("the Agora server doesn't have benchmarks yet (it needs its update)")
            if (code !in 200..299) throw RuntimeException("server answered $code")
            return text
        } finally { c.disconnect() }
    }

    /** Uploads one result; returns this phone model's place in the ranking (or 0). */
    fun upload(ctx: Context, r: FullResult): Int {
        val o = JSONObject().apply {
            put("id", installId(ctx)); put("maker", maker); put("model", model); put("device", device)
            put("android", Build.VERSION.RELEASE); put("v", Updater.currentVersion)
            put("cpu1", r.cpuSingle); put("cpuN", r.cpuMulti); put("gpu", r.gpu ?: JSONObject.NULL); put("ram", r.ram); put("storage", r.storage)
            put("total", r.total); put("sv", r.scale)
        }
        return JSONObject(http("POST", BASE, o.toString())).optInt("rank", 0)
    }

    private fun JSONObject.intOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null

    private fun phone(o: JSONObject) = Phone(o.getString("device"), o.optString("maker"), o.optString("model"), o.optInt("runs"), o.optInt("units"),
        o.optInt("score"), o.optInt("best"), o.intOrNull("cpu1"), o.intOrNull("cpuN"), o.intOrNull("gpu"), o.intOrNull("ram"), o.intOrNull("storage"))

    /** The ranking of phone models, best first. */
    fun ranking(): List<Phone> {
        val a: JSONArray = JSONObject(http("GET", BASE, null)).getJSONArray("phones")
        return (0 until a.length()).map { phone(a.getJSONObject(it)) }
    }

    /** Every uploaded run of this phone model; [Run.mine] marks this install's own. */
    fun myModel(ctx: Context): Pair<Phone?, List<Run>> {
        val o = JSONObject(http("POST", "$BASE/phone", JSONObject().put("device", device).put("id", installId(ctx)).toString()))
        val runs = o.getJSONArray("runs")
        return (o.optJSONObject("phone")?.let { phone(it) }) to (0 until runs.length()).map { i ->
            val r = runs.getJSONObject(i)
            Run(r.getLong("t"), r.getInt("total"), r.getInt("cpu1"), r.getInt("cpuN"), r.intOrNull("gpu"), r.getInt("ram"), r.getInt("storage"), r.optBoolean("mine"))
        }
    }
}
