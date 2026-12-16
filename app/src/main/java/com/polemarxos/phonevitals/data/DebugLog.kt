package com.polemarxos.phonevitals.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * A small log of what the app did and what went wrong (services started or stopped, permissions, widget and
 * overlay changes, errors, crashes), kept on the phone in one file of at most ~256 KB. Shown in
 * Settings → About → Debug log, where it can be shared or cleared. Nothing leaves the phone unless shared.
 */
object DebugLog {
    private const val MAX = 256 * 1024L
    private const val KEEP = 128 * 1024
    @Volatile private var file: File? = null
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "debuglog").apply { isDaemon = true } }
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    /** Call from every entry point (activity, services, widget); also records crashes. Safe to call often. */
    fun init(ctx: Context) {
        if (file != null) return
        synchronized(this) {
            if (file != null) return
            file = File(ctx.applicationContext.filesDir, "debug.log")
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                // Written at once (not on the log thread): the app is about to close
                try { write("CRASH", "${t.name}: ${e.stackTraceToString().take(4000)}") } catch (_: Throwable) {}
                previous?.uncaughtException(t, e)
            }
        }
    }

    fun i(tag: String, msg: String) = add("I", "$tag: $msg")
    fun w(tag: String, msg: String, e: Throwable? = null) = add("W", "$tag: $msg" + (e?.let { " — ${it.javaClass.simpleName}: ${it.message}" } ?: ""))
    fun e(tag: String, msg: String, e: Throwable? = null) = add("E", "$tag: $msg" + (e?.let { "\n" + it.stackTraceToString().take(2000) } ?: ""))

    private fun add(level: String, msg: String) {
        if (file == null) return
        try { io.execute { try { write(level, msg) } catch (_: Exception) {} } } catch (_: Exception) {}
    }

    @Synchronized private fun write(level: String, msg: String) {
        val f = file ?: return
        f.appendText("${fmt.format(Date())} $level ${android.os.Process.myPid()} $msg\n")
        if (f.length() > MAX) {
            // Keep the newest half, starting at a whole line
            val text = f.readText()
            val cut = text.length - KEEP
            val start = text.indexOf('\n', cut.coerceAtLeast(0)) + 1
            f.writeText("…older lines removed…\n" + text.substring(start))
        }
    }

    fun read(ctx: Context): String = try {
        File(ctx.applicationContext.filesDir, "debug.log").takeIf { it.exists() }?.readText() ?: ""
    } catch (_: Exception) { "" }

    fun clear(ctx: Context) {
        io.execute { try { synchronized(this) { File(ctx.applicationContext.filesDir, "debug.log").writeText("") } } catch (_: Exception) {} }
    }

    /** Header for a shared log: app, phone and Android version. */
    fun header(version: String): String =
        "PhoneVitals $version · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE}) · Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})\n\n"
}
