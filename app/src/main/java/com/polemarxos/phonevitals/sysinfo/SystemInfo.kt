package com.polemarxos.phonevitals.sysinfo

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.view.Display
import com.polemarxos.phonevitals.bench.Gl
import com.polemarxos.phonevitals.monitor.Cpu
import com.polemarxos.phonevitals.monitor.Thermal
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

data class InfoSection(val title: String, val rows: List<Pair<String, String>>)

object SystemInfo {
    fun bytes(b: Long): String = when {
        b >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> String.format(Locale.US, "%.0f MB", b / (1L shl 20).toDouble())
        else -> "$b B"
    }

    fun ghz(khz: Long): String = String.format(Locale.US, "%.2f GHz", khz / 1_000_000.0)

    fun duration(ms: Long): String {
        val m = ms / 60_000
        val d = m / 1440; val h = m % 1440 / 60; val min = m % 60
        return when { d > 0 -> "${d} d ${h} h"; h > 0 -> "${h} h ${min} min"; else -> "$min min" }
    }

    /** A system property via the getprop tool (allowed for apps), or null. */
    fun prop(name: String): String? = try {
        val p = ProcessBuilder("getprop", name).redirectErrorStream(true).start()
        p.inputStream.bufferedReader().readText().trim().ifEmpty { null }.also { p.waitFor() }
    } catch (_: Exception) { null }

    fun all(ctx: Context): List<InfoSection> = listOf(
        device(), cpu(), gpu(ctx), memory(ctx), display(ctx), cameras(ctx), network(ctx), sensors(ctx),
    )

    fun device(): InfoSection {
        val os = prop("ro.mi.os.version.name")?.let { "HyperOS $it" }
            ?: prop("ro.miui.ui.version.name")?.let { "MIUI $it" }
            ?: prop("ro.build.version.oneui")?.let { "One UI $it" }
        return InfoSection("Device", listOfNotNull(
            "Model" to com.polemarxos.phonevitals.bench.Online.model.let { m -> if (m == Build.MODEL) "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} $m" else m },
            "Model number" to Build.MODEL,
            "Code name" to Build.DEVICE,
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            os?.let { "System" to it },
            "Security patch" to Build.VERSION.SECURITY_PATCH,
            "Build" to Build.DISPLAY,
            "Kernel" to (System.getProperty("os.version") ?: "–"),
            "ABI" to Build.SUPPORTED_ABIS.joinToString(", "),
            "Up time" to duration(SystemClock.elapsedRealtime()),
        ))
    }

    fun cpu(): InfoSection {
        val cores = Cpu.coreInfo()
        val clusters = cores.groupBy { it.maxKhz }.entries.sortedByDescending { it.key ?: 0 }
            .joinToString(" + ") { (max, list) -> "${list.size} × " + (max?.let { ghz(it) } ?: "?") }
        val soc = if (Build.VERSION.SDK_INT >= 31) listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it != Build.UNKNOWN && it.isNotBlank() }.joinToString(" ") else ""
        val hw = try { File("/proc/cpuinfo").readLines().firstOrNull { it.startsWith("Hardware") }?.substringAfter(':')?.trim() } catch (_: Exception) { null }
        return InfoSection("Processor", listOfNotNull(
            "Chip" to soc.ifEmpty { hw ?: Build.HARDWARE },
            "Cores" to "${Cpu.cores}",
            "Clusters" to clusters,
            "Board" to Build.BOARD,
            "CPU temperature" to (Thermal.temps().cpu?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Hidden by the system"),
        ))
    }

    @Volatile private var glInfo: Gl.Info? = null

    fun gpu(ctx: Context): InfoSection {
        val g = glInfo ?: Gl.info().also { glInfo = it }
        val pm = ctx.packageManager
        val vulkan = pm.systemAvailableFeatures.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version
        val vk = vulkan?.let { "${it shr 22}.${(it shr 12) and 0x3ff}" }
        return InfoSection("Graphics", listOfNotNull(
            "GPU" to (g?.renderer ?: "–"),
            "Vendor" to (g?.vendor ?: "–"),
            "OpenGL ES" to (g?.version ?: "–"),
            "Vulkan" to (vk ?: "No"),
            "Camera temperature" to (Thermal.temps().camera?.let { String.format(Locale.US, "%.1f °C", it) } ?: "No camera sensor shown to apps"),
            "GPU temperature" to (Thermal.temps().gpu?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Hidden by the system"),
        ))
    }

    fun memory(ctx: Context): InfoSection {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val data = StatFs(Environment.getDataDirectory().path)
        return InfoSection("Memory and storage", listOf(
            "RAM" to bytes(mi.totalMem),
            "RAM free" to "${bytes(mi.availMem)} (${if (mi.totalMem > 0) mi.availMem * 100 / mi.totalMem else 0}%)",
            "Storage" to bytes(data.totalBytes),
            "Storage free" to "${bytes(data.availableBytes)} (${if (data.totalBytes > 0) data.availableBytes * 100 / data.totalBytes else 0}%)",
        ))
    }

    @Suppress("DEPRECATION")
    fun display(ctx: Context): InfoSection {
        val d = ctx.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return InfoSection("Display", emptyList())
        val mode = d.mode
        val rates = d.supportedModes.map { it.refreshRate }.distinct().sorted().joinToString(", ") { String.format(Locale.US, "%.0f", it) } + " Hz"
        val m = ctx.resources.displayMetrics
        val inches = sqrt((mode.physicalWidth / m.xdpi).let { it * it } + (mode.physicalHeight / m.ydpi).let { it * it })
        val hdr = d.hdrCapabilities?.supportedHdrTypes?.toList()?.mapNotNull {
            when (it) { 1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> null }
        }?.joinToString(", ")?.ifEmpty { null }
        return InfoSection("Display", listOfNotNull(
            "Resolution" to "${mode.physicalWidth} × ${mode.physicalHeight}",
            "Size" to String.format(Locale.US, "%.1f″", inches),
            "Density" to "${m.densityDpi} dpi",
            "Refresh now" to String.format(Locale.US, "%.0f Hz", d.refreshRate),
            "Refresh rates" to rates,
            "HDR" to (hdr ?: "No"),
        ))
    }

    fun cameras(ctx: Context): InfoSection {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return InfoSection("Cameras", emptyList())
        val rows = try {
            cm.cameraIdList.map { id ->
                val c = cm.getCameraCharacteristics(id)
                val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_FRONT -> "Front"; CameraCharacteristics.LENS_FACING_BACK -> "Back"; else -> "External"
                }
                val px = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                val mp = px?.let { String.format(Locale.US, "%.0f MP", it.width * it.height / 1_000_000.0) } ?: "?"
                val f = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
                val ap = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
                "$facing camera $id" to listOfNotNull(mp, f?.let { String.format(Locale.US, "%.1f mm", it) }, ap?.let { String.format(Locale.US, "f/%.1f", it) }).joinToString(" · ")
            }
        } catch (_: Exception) { emptyList() }
        return InfoSection("Cameras", rows)
    }

    fun network(ctx: Context): InfoSection {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = try { cm?.getNetworkCapabilities(cm.activeNetwork) } catch (_: Exception) { null }
        val type = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        return InfoSection("Network", listOfNotNull(
            "Connection" to type,
            caps?.let { "Speed estimate" to "↓ ${it.linkDownstreamBandwidthKbps / 1000} Mbit/s · ↑ ${it.linkUpstreamBandwidthKbps / 1000} Mbit/s" },
            caps?.let { "Metered" to if (it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) "No" else "Yes" },
            tm?.simOperatorName?.takeIf { it.isNotBlank() }?.let { "SIM" to it },
            tm?.networkOperatorName?.takeIf { it.isNotBlank() }?.let { "Mobile network" to it },
        ))
    }

    fun sensors(ctx: Context): InfoSection {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val list = sm?.getSensorList(Sensor.TYPE_ALL).orEmpty()
        return InfoSection("Sensors (${list.size})", list.map { it.name to it.vendor })
    }

    // ---- Battery ----

    data class BatteryInfo(
        val level: Int, val status: String, val health: String, val technology: String, val tempC: Float, val voltageMv: Int,
        val plug: String, val cycles: Int?, val chargeUah: Long, val nowMah: Int?, val designMah: Int?, val designFromUser: Boolean,
        val chargeTimeLeftMs: Long?,
    ) {
        val healthPct: Int? get() = if (nowMah != null && designMah != null && designMah > 0) (nowMah * 100 / designMah) else null
    }

    /** Design capacity Android was told about (hidden PowerProfile), or null. */
    fun designCapacity(ctx: Context): Int? = try {
        val c = Class.forName("com.android.internal.os.PowerProfile")
        val p = c.getConstructor(Context::class.java).newInstance(ctx)
        (c.getMethod("getBatteryCapacity").invoke(p) as Double).toInt().takeIf { it in 500..30_000 }
    } catch (_: Throwable) { null }

    fun battery(ctx: Context, estimateMah: Int?, userDesign: Int): BatteryInfo {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val level = (i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / scale
        val status = when (i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"; BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"; BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"; else -> "Unknown"
        }
        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"; BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"; BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"; else -> "Unknown"
        }
        val plug = when (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Charger"; BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"; 8 -> "Dock"; else -> "Not plugged in"
        }
        val cycles = i?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 }
        val cc = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 && it != Long.MIN_VALUE } ?: 0
        val design = if (userDesign > 0) userDesign else designCapacity(ctx)
        val nowMah = estimateMah ?: com.polemarxos.phonevitals.core.Battery.capacityMah(cc, level)
        return BatteryInfo(
            level, status, health, i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "–",
            (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            com.polemarxos.phonevitals.core.Battery.normalizeVoltage(i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0),
            plug, cycles, cc, nowMah, design, userDesign > 0,
            bm?.computeChargeTimeRemaining()?.takeIf { it > 0 },
        )
    }
}
