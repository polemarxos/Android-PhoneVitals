package com.polemarxos.phonevitals.ui

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.polemarxos.phonevitals.bench.Benchmark
import com.polemarxos.phonevitals.bench.FullResult
import com.polemarxos.phonevitals.bench.ThrottleResult
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.BenchMath
import com.polemarxos.phonevitals.core.Csv
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.data.Db
import com.polemarxos.phonevitals.data.DayLog
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.monitor.Cpu
import com.polemarxos.phonevitals.monitor.LoggerService
import com.polemarxos.phonevitals.monitor.OverlayService
import com.polemarxos.phonevitals.monitor.Permissions
import com.polemarxos.phonevitals.monitor.Sampler
import com.polemarxos.phonevitals.monitor.Thermal
import com.polemarxos.phonevitals.sysinfo.InfoSection
import com.polemarxos.phonevitals.sysinfo.SystemInfo
import com.polemarxos.phonevitals.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Tab { Monitor, Overlay, Apps, Bench, System, Reports }

enum class LogView(val label: String) { Days("Days"), Charges("Charging"), Screen("Screen time"), Wear("Battery wear") }

data class OtherPhone(val model: String, val android: String, val result: FullResult)

enum class Range(val label: String, val ms: Long) {
    /** From when the phone was last taken off the charger ([ms] is only the fallback before there is one). */
    LastCharge("Since last charge", 24 * 3_600_000L),
    H6("6 h", 6 * 3_600_000L), H24("24 h", 24 * 3_600_000L), D7("7 days", 7 * 86_400_000L), D30("30 days", 30 * 86_400_000L);

    companion object {
        val MONITOR = listOf(LastCharge, H6, H24, D7, D30)
        val USAGE = listOf(LastCharge, H24, D7, D30)
    }
}

data class PermState(val usage: Boolean = true, val notifications: Boolean = true, val battery: Boolean = true, val overlay: Boolean = false)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()
    val prefs = Prefs(app)
    /** Always the open database (backup/restore closes and reopens it). */
    private val db: Db get() = Db.get(ctx)
    private val sampler = Sampler(app)

    var tab by mutableStateOf(Tab.Monitor)
    var showSettings by mutableStateOf(false)
    /** Bumped when a setting changes, so screens that read [prefs] redraw. */
    var prefsTick by mutableIntStateOf(0); private set
    val messages = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.BUFFERED)
    fun say(m: String) { messages.trySend(m) }

    /** For screenshots and tests: no background work, no updates. */
    var previewOnly = false

    // ---------------- Live values ----------------
    var now by mutableStateOf<Sample?>(null); private set
    var cpuLoad by mutableStateOf<Int?>(null); private set
    var cores by mutableStateOf<List<Cpu.Core>>(emptyList()); private set
    var loggerRunning by mutableStateOf(false); private set
    var overlayRunning by mutableStateOf(false); private set
    var perms by mutableStateOf(PermState()); private set
    var sensors by mutableStateOf<List<Thermal.Reading>>(emptyList()); private set

    /** Uses the zone type [type] for the CPU (or GPU) temperature; "" = automatic. */
    fun chooseSensor(gpu: Boolean, type: String) {
        if (gpu) { prefs.gpuSensor = type; Thermal.gpuOverride = type } else { prefs.cpuSensor = type; Thermal.cpuOverride = type }
        changed()
        viewModelScope.launch { refreshNow() }
    }
    private var visible = false
    private var widgetAt = 0L
    private var ticker: Job? = null

    fun setVisible(v: Boolean) {
        visible = v
        syncOverlay()
        if (v) { refreshPerms(); changed(); startTicker() }
    }

    private fun startTicker() {
        if (previewOnly || ticker?.isActive == true) return
        ticker = viewModelScope.launch {
            var n = 0
            while (isActive) {
                if (visible) {
                    refreshNow()
                    if (n % 15 == 0) reload()
                    n++
                }
                delay(2000)
            }
        }
    }

    private suspend fun refreshNow() = withContext(Dispatchers.IO) {
        val s = try { sampler.read(withApp = false) } catch (_: Exception) { null }
        val c = Cpu.coreInfo()
        val z = if (tab == Tab.System) try { Thermal.readAll() } catch (_: Exception) { emptyList() } else null
        if (s != null && !LoggerService.running && System.currentTimeMillis() - widgetAt > 60_000L) {
            widgetAt = System.currentTimeMillis()
            try { com.polemarxos.phonevitals.monitor.Widget.update(ctx, s) } catch (_: Exception) {}
        }
        withContext(Dispatchers.Main) {
            now = s; cores = c; cpuLoad = Cpu.clockLoad(c)
            if (z != null) sensors = z
            loggerRunning = LoggerService.running; overlayRunning = OverlayService.running
        }
    }

    fun refreshPerms() {
        perms = PermState(Permissions.hasUsageAccess(ctx), Permissions.hasNotifications(ctx),
            Permissions.ignoresBatteryOptimizations(ctx), Permissions.canOverlay(ctx))
        // The overlay is on by default: start it as soon as "Display over other apps" is allowed.
        if (!previewOnly && prefs.overlay && perms.overlay && !OverlayService.running) OverlayService.start(ctx)
        loggerRunning = LoggerService.running; overlayRunning = OverlayService.running
    }

    /** Called once at start: starts the logger (if on) and the overlay (if on). */
    fun startServices() {
        if (previewOnly) return
        if (prefs.logging && !LoggerService.running) LoggerService.start(ctx)
        if (prefs.overlay && Permissions.canOverlay(ctx) && !OverlayService.running) OverlayService.start(ctx)
        viewModelScope.launch { delay(800); refreshPerms() }
    }

    // ---------------- History ----------------
    var range by mutableStateOf(Range.LastCharge)
    var samples by mutableStateOf<List<Sample>>(emptyList()); private set
    var samplesFrom by mutableStateOf(0L); private set
    var samplesTo by mutableStateOf(0L); private set
    var appStats by mutableStateOf<List<Analysis.AppStat>>(emptyList()); private set
    var drainRate by mutableStateOf<Float?>(null); private set
    /** Battery %/hour over the last 3 days, with the screen on and with it off. */
    var drainOn by mutableStateOf<Float?>(null); private set
    var drainOff by mutableStateOf<Float?>(null); private set
    var storedCount by mutableStateOf(0L); private set
    /** Battery capacity (mAh) for turning mAh into % in Battery usage. */
    var capacityMah by mutableStateOf<Int?>(null)

    fun selectRange(r: Range) { range = r; viewModelScope.launch { reload() } }

    /** Stored samples plus the ones the logger still holds in memory. */
    private fun load(from: Long, to: Long): List<Sample> {
        val stored = db.samples(from, to)
        val pend = LoggerService.pendingSnapshot().filter { it.t in from until to }
        if (pend.isEmpty()) return stored
        val seen = stored.mapTo(HashSet()) { it.t }
        return (stored + pend.filter { it.t !in seen }).sortedBy { it.t }
    }

    /** Injects data for screenshots/tests. */
    fun setPreviewData(s: List<Sample>, now: Sample?) {
        val t = System.currentTimeMillis()
        samples = s; samplesFrom = t - range.ms; samplesTo = t
        appStats = Analysis.appStats(s, t, 60_000L)
        drainRate = Analysis.drainPerHour(s.filter { it.t >= t - 6 * 3_600_000L })
        this.now = now
        loggerRunning = true; storedCount = s.size.toLong()
        perms = PermState(overlay = true) // screenshots: set-up done
    }

    /** Figures since the last charge (deep sleep, max temperatures), for Battery usage. */
    var since by mutableStateOf<com.polemarxos.phonevitals.monitor.ChargeStats.Since?>(null); private set

    /** Start of the shown range (for "Since last charge", when it came off the charger). */
    var rangeFrom by mutableStateOf<Long?>(null); private set

    suspend fun reload() {
        if (previewOnly) return
        val to = System.currentTimeMillis()
        val from = if (range == Range.LastCharge) withContext(Dispatchers.IO) { com.polemarxos.phonevitals.monitor.ChargeStats.lastChargeEnd(ctx, to, (now ?: LoggerService.latest)?.plugged == true) } ?: (to - range.ms) else to - range.ms
        rangeFrom = from
        if (range == Range.LastCharge) since = withContext(Dispatchers.IO) { com.polemarxos.phonevitals.monitor.ChargeStats.get(ctx, maxAgeMs = 0) }
        val interval = prefs.intervalMin * 60_000L
        val (s, stats, rate, count) = withContext(Dispatchers.IO) {
            val s = load(from, to + 1)
            val recent = if (to - from >= 6 * 3_600_000L) s.filter { it.t >= to - 6 * 3_600_000L } else s
            Quad(s, Analysis.appStats(s, to, interval), Analysis.drainPerHour(recent), db.count())
        }
        samples = s; samplesFrom = from; samplesTo = to; appStats = stats; drainRate = rate; storedCount = count
        val (on, off) = withContext(Dispatchers.IO) {
            val r = load(to - 3 * 86_400_000L, to + 1)
            Analysis.drainPerHour(r, 20 * 60_000L, screen = true) to Analysis.drainPerHour(r, 60 * 60_000L, screen = false)
        }
        drainOn = on; drainOff = off
        if (capacityMah == null) capacityMah = withContext(Dispatchers.IO) {
            // From the last 7 days whatever range is shown (a short range often has too little charging to measure it);
            // the last good measurement is kept, so it's there right after the app opens too.
            val design = prefs.designMah.takeIf { it > 0 } ?: SystemInfo.designCapacity(ctx)
            val measured = Analysis.capacityMah(if (to - from >= 7 * 86_400_000L) s else load(to - 7 * 86_400_000L, to + 1), design)
            if (measured != null) prefs.capacityEst = measured
            // A capacity typed in Settings comes first
            prefs.designMah.takeIf { it > 0 } ?: measured ?: prefs.capacityEst.takeIf { it > 0 } ?: design
        }
        if (tab == Tab.Reports) { if (openDay == null) loadDays() else if (openDay == DayLog.dayStart(to)) loadReport() }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    // ---------------- Logs (one entry per day) ----------------
    data class DayRow(val start: Long, val summary: Analysis.Summary?, val detailed: Boolean)

    var days by mutableStateOf<List<DayRow>>(emptyList()); private set
    /** The day open in the Logs tab (local midnight), or null for the list of days. */
    var openDay by mutableStateOf<Long?>(null)
    var report by mutableStateOf<Analysis.Summary?>(null); private set
    var reportSamples by mutableStateOf<List<Sample>>(emptyList()); private set
    var reportDetailed by mutableStateOf(true); private set

    fun dayEnd(start: Long): Long = DayLog.nextDay(start)

    suspend fun loadDays() {
        if (previewOnly) return
        val interval = prefs.intervalMin * 60_000L
        val hot = prefs.hotC.toFloat()
        days = withContext(Dispatchers.IO) {
            LoggerService.flush(db)
            try { DayLog.archive(db, prefs) } catch (_: Exception) {}
            val now = System.currentTimeMillis()
            val first = db.firstSampleTime()
            val today = DayLog.dayStart(now)
            val todayS = load(today - 6 * 3_600_000L, now + 1)
            val rows = ArrayList<DayRow>()
            if (todayS.any { it.t >= today }) rows += DayRow(today, Analysis.summary(todayS, today, DayLog.nextDay(today), interval, hot), true)
            db.days().forEach { (d, json) ->
                if (d < today) rows += DayRow(d, DayLog.fromJson(json), first != null && DayLog.nextDay(d) > first)
            }
            rows
        }
        if (logView == LogView.Charges) loadCharges()
        if (logView == LogView.Wear && designMah == null) {
            designMah = withContext(Dispatchers.IO) { if (prefs.designMah > 0) prefs.designMah else SystemInfo.designCapacity(ctx) }
        }
    }

    var logView by mutableStateOf(LogView.Days)
    var charges by mutableStateOf<List<com.polemarxos.phonevitals.core.ChargeSession>>(emptyList()); private set
    var designMah by mutableStateOf<Int?>(null); private set

    fun selectLogView(v: LogView) { logView = v; viewModelScope.launch { loadDays() } }

    private suspend fun loadCharges() {
        charges = withContext(Dispatchers.IO) {
            try { DayLog.archiveCharges(db) } catch (_: Exception) {}
            val saved = db.charges().mapNotNull { DayLog.chargeFromJson(it.second) }
            val now = System.currentTimeMillis()
            // Charges not saved yet (the one going on, or one that just ended); skip any that overlap a saved one.
            val recent = com.polemarxos.phonevitals.core.History.chargeSessions(load(now - 3 * 86_400_000L, now + 1))
                .filter { r -> saved.none { it.start <= r.end && r.start <= it.end } }
            (saved + recent).sortedByDescending { it.start }
        }
    }

    fun setPreviewCharges(c: List<com.polemarxos.phonevitals.core.ChargeSession>) { charges = c }

    fun openDayAt(start: Long?) { openDay = start; if (start != null) viewModelScope.launch { loadReport() } }

    suspend fun loadReport() {
        if (previewOnly) return
        val from = openDay ?: return
        val to = DayLog.nextDay(from)
        val interval = prefs.intervalMin * 60_000L
        val hot = prefs.hotC.toFloat()
        val archived = days.firstOrNull { it.start == from }?.summary
        val (s, sum) = withContext(Dispatchers.IO) {
            val wide = load(from - 6 * 3_600_000L, to)
            val s = wide.filter { it.t >= from }
            s to if (s.isNotEmpty()) Analysis.summary(wide, from, to, interval, hot) else archived
        }
        reportSamples = s; report = sum; reportDetailed = s.isNotEmpty()
    }

    fun setPreviewReport(s: List<Sample>, from: Long, to: Long) {
        openDay = from; reportSamples = s; reportDetailed = true
        report = Analysis.summary(s, from, to, 60_000L, prefs.hotC.toFloat())
    }

    fun setPreviewDays(rows: List<DayRow>) { days = rows }

    fun exportCsv(all: Boolean) {
        viewModelScope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    val day = openDay ?: DayLog.dayStart(System.currentTimeMillis())
                    val (from, to) = if (all) 0L to Long.MAX_VALUE else day to DayLog.nextDay(day)
                    LoggerService.flush(db)
                    val first = db.firstSampleTime() ?: return@withContext null
                    val start = maxOf(from, first)
                    val end = minOf(to, System.currentTimeMillis() + 1)
                    if (db.samples(start, minOf(end, start + 86_400_000L)).isEmpty() && !all) return@withContext null
                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(if (all) System.currentTimeMillis() else from))
                    val name = if (all) "PhoneVitals-all-$stamp.csv" else "PhoneVitals-$stamp.csv"
                    val v = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, SAVE_FOLDER)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val r = ctx.contentResolver
                    val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw RuntimeException("Android refused to create the file")
                    try {
                        r.openOutputStream(uri)!!.bufferedWriter().use { w ->
                            // In 7-day pieces, so a year of readings never has to fit in memory at once.
                            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                            w.append(Csv.HEADER).append('\n')
                            var t = start
                            while (t < end) {
                                for (x in db.samples(t, minOf(end, t + 7 * 86_400_000L))) w.append(Csv.row(x, fmt)).append('\n')
                                t += 7 * 86_400_000L
                            }
                        }
                        r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                    } catch (e: Exception) {
                        r.delete(uri, null, null); throw e
                    }
                    name
                }
                say(if (name == null) "Nothing logged for that time yet" else "Saved to $SAVE_FOLDER/$name")
            } catch (e: Exception) {
                say("Export failed: ${e.message}")
            }
        }
    }

    // ---------------- System ----------------
    var info by mutableStateOf<List<InfoSection>>(emptyList()); private set
    var battery by mutableStateOf<SystemInfo.BatteryInfo?>(null); private set

    fun loadSystem() {
        if (previewOnly) return
        viewModelScope.launch {
            val (i, b) = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val est = Analysis.capacityMah(load(now - 14 * 86_400_000L, now + 1), prefs.designMah.takeIf { it > 0 } ?: SystemInfo.designCapacity(ctx))
                SystemInfo.all(ctx) to SystemInfo.battery(ctx, est, prefs.designMah)
            }
            info = i; battery = b
        }
    }

    fun setPreviewSystem(i: List<InfoSection>, b: SystemInfo.BatteryInfo?) { info = i; battery = b }

    // ---------------- Benchmark ----------------
    var benchPhase by mutableStateOf<String?>(null); private set
    var benchProgress by mutableFloatStateOf(0f); private set
    var liveThrottle by mutableStateOf<List<BenchMath.ThrottlePoint>>(emptyList()); private set
    var fullResults by mutableStateOf<List<Pair<Long, FullResult>>>(emptyList()); private set
    var throttleResults by mutableStateOf<List<Pair<Long, ThrottleResult>>>(emptyList()); private set
    var throttleMinutes by mutableIntStateOf(10)
    private var benchJob: Job? = null
    @Volatile private var benchCancel = false

    fun loadBench() {
        if (previewOnly) return
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { db.benches() }
            fullResults = rows.filter { it.kind == "full" }.mapNotNull { r -> FullResult.fromJson(r.t, r.data)?.let { r.id to it } }
            throttleResults = rows.filter { it.kind == "throttle" }.mapNotNull { r -> ThrottleResult.fromJson(r.t, r.data)?.let { r.id to it } }
            uploadPending()
            others = rows.filter { it.kind == "other" }.mapNotNull { r ->
                try {
                    val o = org.json.JSONObject(r.data)
                    FullResult.fromJson(o.optLong("t", r.t), r.data)?.let { r.id to OtherPhone(o.optString("m", "Other phone"), o.optString("a", ""), it) }
                } catch (_: Exception) { null }
            }
        }
    }

    // ---------------- Online ranking ----------------
    var ranking by mutableStateOf<List<com.polemarxos.phonevitals.bench.Online.Phone>>(emptyList()); private set
    var myModelRuns by mutableStateOf<List<com.polemarxos.phonevitals.bench.Online.Run>>(emptyList()); private set
    var onlineError by mutableStateOf<String?>(null); private set
    var onlineLoading by mutableStateOf(false); private set
    private var onlineAt = 0L

    /**
     * Uploads results not uploaded yet (when sharing is on). Results made before 1.8.0 aren't sent: their storage read
     * came from memory and would spoil the ranking.
     */
    private var uploading = false

    fun uploadPending(announce: Boolean = false) {
        if (previewOnly || !prefs.shareBench || uploading) return
        uploading = true
        viewModelScope.launch {
          try {
            val done = prefs.benchUploaded.toMutableSet()
            val todo = fullResults.map { it.second }.filter { !it.readCached && it.current && it.t.toString() !in done }.sortedBy { it.t }
            var rank = 0
            for (r in todo) {
                try {
                    rank = withContext(Dispatchers.IO) { com.polemarxos.phonevitals.bench.Online.upload(ctx, r) }
                    done += r.t.toString(); prefs.benchUploaded = done
                    com.polemarxos.phonevitals.data.DebugLog.i("Bench", "result uploaded, model rank #$rank")
                } catch (e: Exception) {
                    com.polemarxos.phonevitals.data.DebugLog.w("Bench", "upload failed", e)
                    if (announce) say("Not shared online yet: ${e.message}. It will be sent later.")
                    return@launch
                }
            }
            if (todo.isNotEmpty()) {
                if (announce && rank > 0) say("Shared online: your phone model is #$rank")
                loadOnline(force = true)
            }
          } finally { uploading = false }
        }
    }

    fun loadOnline(force: Boolean = false) {
        if (previewOnly || onlineLoading) return
        if (!force && System.currentTimeMillis() - onlineAt < 60_000L && ranking.isNotEmpty()) return
        onlineLoading = true; onlineError = null
        viewModelScope.launch {
            try {
                val (list, mine) = withContext(Dispatchers.IO) {
                    com.polemarxos.phonevitals.bench.Online.ranking() to com.polemarxos.phonevitals.bench.Online.myModel(ctx).second
                }
                ranking = list; myModelRuns = mine; onlineAt = System.currentTimeMillis()
            } catch (e: Exception) {
                onlineError = if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) "No connection to the Agora server" else (e.message ?: "error")
            } finally { onlineLoading = false }
        }
    }

    fun setPreviewOnline(r: List<com.polemarxos.phonevitals.bench.Online.Phone>, mine: List<com.polemarxos.phonevitals.bench.Online.Run>) { ranking = r; myModelRuns = mine }

    fun setPreviewBench(f: List<FullResult>, t: List<ThrottleResult>) {
        fullResults = f.mapIndexed { i, r -> i.toLong() to r }; throttleResults = t.mapIndexed { i, r -> i.toLong() to r }
    }

    fun runFull() {
        if (benchJob?.isActive == true) return
        benchCancel = false
        benchJob = viewModelScope.launch {
            benchPhase = "Starting"; benchProgress = 0f
            try {
                val r = withContext(Dispatchers.Default) {
                    Benchmark(ctx) { benchCancel }.full({ p -> viewModelScope.launch { benchPhase = p } }, { p -> benchProgress = p })
                }
                withContext(Dispatchers.IO) { db.addBench(r.t, "full", r.toJson()) }
                say("Benchmark done: ${r.total} points")
                uploadPending(announce = true)
            } catch (_: Benchmark.Cancelled) {
                say("Benchmark cancelled")
            } catch (e: Exception) {
                say("Benchmark failed: ${e.message}")
            } finally {
                benchPhase = null
                loadBench()
            }
        }
    }

    fun runThrottle() {
        if (benchJob?.isActive == true) return
        benchCancel = false
        val minutes = throttleMinutes
        benchJob = viewModelScope.launch {
            benchPhase = "Throttling test, $minutes min"; benchProgress = 0f; liveThrottle = emptyList()
            try {
                val r = withContext(Dispatchers.Default) {
                    Benchmark(ctx) { benchCancel }.throttle(minutes) { p, prog ->
                        viewModelScope.launch { liveThrottle = liveThrottle + p; benchProgress = prog }
                    }
                }
                if (r.points.size >= 3) {
                    withContext(Dispatchers.IO) { db.addBench(r.t, "throttle", r.toJson()) }
                    say(if (benchCancel) "Stopped early – result saved" else "Throttling test done")
                } else if (benchCancel) say("Throttling test cancelled")
            } catch (e: Exception) {
                say("Test failed: ${e.message}")
            } finally {
                benchPhase = null
                liveThrottle = emptyList()
                loadBench()
            }
        }
    }

    fun cancelBench() { benchCancel = true }

    fun deleteBench(id: Long) {
        viewModelScope.launch { withContext(Dispatchers.IO) { db.deleteBench(id) }; loadBench() }
    }

    // ---------------- Settings ----------------
    private fun changed() { prefsTick++; capacityMah = null }

    fun setLogging(v: Boolean) {
        prefs.logging = v
        if (v) LoggerService.start(ctx) else LoggerService.stop(ctx)
        changed()
        viewModelScope.launch { delay(500); refreshPerms() }
    }

    fun setInterval(m: Int) { prefs.intervalMin = m; if (LoggerService.running) LoggerService.sampleNow(ctx); changed() }

    /** The logger picks up the new notification refresh at once. */
    fun applyNotifRefresh() { if (LoggerService.running) LoggerService.sampleNow(ctx) }

    /** Android 13+: the logging notification moves to its own channel, and Android's switch for it opens. */
    fun hideNotification() {
        com.polemarxos.phonevitals.data.DebugLog.i("App", "hide notification asked")
        prefs.notifMode = 2; changed()
        com.polemarxos.phonevitals.monitor.Notifications.createChannels(ctx)
        applyNotifRefresh()
        if (!com.polemarxos.phonevitals.monitor.Notifications.hiddenTurnedOff(ctx)) {
            say("Turn off this notification with the switch at the top; logging keeps running")
            com.polemarxos.phonevitals.monitor.Permissions.openChannel(ctx, com.polemarxos.phonevitals.monitor.Notifications.LOGGER_HIDDEN_CHANNEL)
        }
    }

    /** The overlay is hidden while PhoneVitals is open (if chosen). */
    fun syncOverlay() { OverlayService.setAppState(visible) }

    fun updateOverlay(block: Prefs.() -> Unit) { prefs.block(); changed(); OverlayService.restyle(); syncOverlay() }

    fun setRetention(d: Int) {
        prefs.retentionDays = d; changed()
        viewModelScope.launch(Dispatchers.IO) {
            try { LoggerService.flush(db); DayLog.archive(db, prefs); db.deleteOlder(System.currentTimeMillis() - d * 86_400_000L) } catch (_: Exception) {}
        }
    }

    fun setOverlay(v: Boolean) {
        com.polemarxos.phonevitals.data.DebugLog.i("App", "overlay turned ${if (v) "on" else "off"}")
        if (v && !Permissions.canOverlay(ctx)) {
            say("Allow “Display over other apps” for PhoneVitals, then turn the overlay on again")
            Permissions.openOverlay(ctx)
            return
        }
        prefs.overlay = v
        if (v) OverlayService.start(ctx) else OverlayService.stop(ctx)
        changed()
        viewModelScope.launch { delay(500); refreshPerms() }
    }

    fun update(block: Prefs.() -> Unit) { prefs.block(); changed() }

    fun clearLog(summariesToo: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Keep the day summaries and charges unless asked: save today's and every finished day first.
                if (!summariesToo) { LoggerService.flush(db); DayLog.archive(db, prefs); DayLog.archiveCharges(db) }
                db.clearSamples()
                if (summariesToo) db.clearDays()
            }
            say("Log cleared")
            reload()
        }
    }

    // ---------------- Backup ----------------
    var busy by mutableStateOf(false); private set

    /** Copies the whole log (readings, day summaries, charges, benchmarks) to a file the user picked. */
    fun backup(uri: android.net.Uri) {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    LoggerService.flush(db)
                    Db.reset() // closing writes everything into the main file
                    val f = ctx.getDatabasePath(Db.NAME)
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { out -> f.inputStream().use { it.copyTo(out) } }
                }
                say("Backup saved")
            } catch (e: Exception) {
                say("Backup failed: ${e.message}")
            } finally { busy = false }
        }
    }

    /** Replaces the log with a backup file. */
    fun restore(uri: android.net.Uri) {
        viewModelScope.launch {
            busy = true
            val wasLogging = LoggerService.running
            try {
                withContext(Dispatchers.IO) {
                    val tmp = java.io.File(ctx.cacheDir, "restore.db")
                    ctx.contentResolver.openInputStream(uri)!!.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                    val ok = try {
                        android.database.sqlite.SQLiteDatabase.openDatabase(tmp.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { d ->
                            d.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='samples'", null).use { it.moveToFirst() && it.getInt(0) == 1 }
                        }
                    } catch (_: Exception) { false }
                    if (!ok) { tmp.delete(); throw RuntimeException("this is not a PhoneVitals backup") }
                    if (wasLogging) LoggerService.stop(ctx)
                    delay(700)
                    Db.reset()
                    val f = ctx.getDatabasePath(Db.NAME)
                    listOf("", "-wal", "-shm", "-journal").forEach { java.io.File(f.path + it).delete() }
                    tmp.copyTo(f, overwrite = true); tmp.delete()
                    db.readableDatabase // opens it and brings an older backup up to date
                }
                if (wasLogging) LoggerService.start(ctx)
                say("Backup restored")
                reload(); loadDays(); loadBench()
            } catch (e: Exception) {
                if (wasLogging && !LoggerService.running) LoggerService.start(ctx)
                say("Restore failed: ${e.message}")
            } finally { busy = false }
        }
    }

    // ---------------- Compare with other phones ----------------
    var others by mutableStateOf<List<Pair<Long, OtherPhone>>>(emptyList()); private set

    /** A short text with this phone's latest result, to paste into PhoneVitals on another phone. */
    fun shareCode(r: FullResult): String {
        val o = org.json.JSONObject(r.toJson()).apply {
            put("m", com.polemarxos.phonevitals.bench.Online.model)
            put("a", android.os.Build.VERSION.RELEASE); put("t", r.t)
        }
        return "PV1:" + android.util.Base64.encodeToString(o.toString().toByteArray(), android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE)
    }

    fun addOther(code: String): Boolean {
        return try {
            val raw = code.trim().substringAfter("PV1:", "")
            if (raw.isEmpty()) return false
            val json = String(android.util.Base64.decode(raw, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
            val o = org.json.JSONObject(json)
            FullResult.fromJson(o.optLong("t"), json) ?: return false
            viewModelScope.launch { withContext(Dispatchers.IO) { db.addBench(System.currentTimeMillis(), "other", json) }; loadBench() }
            true
        } catch (_: Exception) { false }
    }

    fun setPreviewOthers(o: List<OtherPhone>) { others = o.mapIndexed { i, x -> i.toLong() to x } }

    // ---------------- Debug log ----------------
    var showDebugLog by mutableStateOf(false)
    var debugLog by mutableStateOf(""); private set
    fun loadDebugLog() { viewModelScope.launch { debugLog = withContext(Dispatchers.IO) { com.polemarxos.phonevitals.data.DebugLog.read(ctx) } } }
    fun clearDebugLog() { com.polemarxos.phonevitals.data.DebugLog.clear(ctx); debugLog = "" }

    // ---------------- Diagnostics ----------------
    var showDiagnostics by mutableStateOf(false)
    var diagnostics by mutableStateOf<List<InfoSection>>(emptyList()); private set

    fun loadDiagnostics() {
        if (previewOnly) return
        viewModelScope.launch { diagnostics = withContext(Dispatchers.IO) { com.polemarxos.phonevitals.sysinfo.Diagnostics.collect(ctx) } }
    }

    fun setUnit(code: Int) {
        // 0 = automatic (learn again), 1 = µA, 2 = mA
        prefs.currentUnitManual = code != 0; prefs.currentUnit = code; changed()
        if (LoggerService.running) LoggerService.sampleNow(ctx)
    }

    // ---------------- Updates ----------------
    var update by mutableStateOf<Updater.Update?>(null)
    var updateProgress by mutableStateOf<Float?>(null); private set
    private var checkedAtStart = false

    fun checkForUpdate(manual: Boolean) {
        if (previewOnly) return
        if (!manual && (checkedAtStart || !prefs.checkUpdates)) return
        checkedAtStart = true
        viewModelScope.launch {
            try {
                val u = Updater.check()
                if (u != null) update = u else if (manual) say("You have the newest version (${Updater.currentVersion})")
            } catch (e: Exception) {
                if (manual) say("Could not check for updates: ${e.message}")
            }
        }
    }

    fun installUpdate() {
        val u = update ?: return
        if (!Updater.canInstall(ctx)) { Updater.openInstallPermission(ctx); return }
        viewModelScope.launch {
            try {
                updateProgress = 0f
                val apk = Updater.download(ctx, u) { updateProgress = it }
                LoggerService.flush(db)
                Updater.install(ctx, apk)
                update = null
            } catch (e: Exception) {
                say("Update failed: ${e.message}")
            } finally {
                updateProgress = null
            }
        }
    }

    override fun onCleared() { benchCancel = true }

    companion object { const val SAVE_FOLDER = "Download/PhoneVitals" }
}
