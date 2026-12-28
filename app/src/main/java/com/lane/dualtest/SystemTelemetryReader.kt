package com.lane.dualtest

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File

data class BoxTelemetry(
    val primaryTempC: Float,
    val sourceLabel: String,
    val freeRamMb: Long,
    val totalRamMb: Long,
    val extraZones: List<String>
)

object SystemTelemetryReader {
    fun read(context: Context): BoxTelemetry {
        val zones = mutableListOf<Pair<String, Float>>()
        runCatching {
            val dir = File("/sys/class/thermal")
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.filter { it.name.startsWith("thermal_zone") }?.sortedBy { it.name }?.take(12)?.forEach { z ->
                    val raw = runCatching { File(z, "temp").readText().trim().toFloatOrNull() }.getOrNull()
                    val type = runCatching { File(z, "type").readText().trim() }.getOrNull() ?: z.name
                    if (raw != null) {
                        val c = if (raw > 200f) raw / 1000f else raw
                        if (c in 15f..115f) zones.add(type to c)
                    }
                }
            }
        }
        val pref = zones.firstOrNull { (t, _) -> t.contains("cpu", true) || t.contains("soc", true) || t.contains("tsens", true) }
            ?: zones.maxByOrNull { it.second }
        var tempC = pref?.second ?: -1f
        var source = pref?.first ?: "Hệ thống"
        if (tempC < 0f) {
            val batt = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val raw = batt?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            if (raw > 0) { tempC = raw / 10f; source = "Bo mạch" }
        }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        return BoxTelemetry(
            primaryTempC = if (tempC > 0f) tempC else 0f,
            sourceLabel = source,
            freeRamMb = mem.availMem / (1024L * 1024L),
            totalRamMb = mem.totalMem / (1024L * 1024L),
            extraZones = zones.take(6).map { (n, t) -> "• %-16s : %.1f°C".format(n.take(16), t) }
        )
    }
}
