package com.polemarxos.phonevitals.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Csv {
    const val HEADER = "time,battery_percent,battery_temp_c,voltage_mv,current_ma,power_w,on_charger,thermal_status,screen_on,cpu_temp_c,charge_counter_uah,app,gpu_temp_c"

    fun field(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun row(s: Sample, fmt: SimpleDateFormat): String = listOf(
        fmt.format(Date(s.t)), s.level.toString(), "%.1f".format(Locale.US, s.tempC), s.voltageMv.toString(),
        s.currentMa.toString(), "%.2f".format(Locale.US, s.watts), if (s.plugged) "1" else "0",
        Battery.thermalName(s.thermal), if (s.screenOn) "1" else "0",
        s.cpuTempC?.let { "%.1f".format(Locale.US, it) } ?: "", s.chargeUah.toString(), field(s.app ?: ""),
        s.gpuTempC?.let { "%.1f".format(Locale.US, it) } ?: "",
    ).joinToString(",")

    fun write(samples: List<Sample>, out: Appendable) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        out.append(HEADER).append('\n')
        for (s in samples) out.append(row(s, fmt)).append('\n')
    }
}
