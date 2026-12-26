package ua.kpi.energyhousing.data.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import ua.kpi.energyhousing.core.monitor.CpuScope
import ua.kpi.energyhousing.core.monitor.CpuTimes
import ua.kpi.energyhousing.core.monitor.ResourceSnapshot
import java.io.File

/** Джерело показників; у тестах підміняється послідовністю заданих значень. */
fun interface ResourceSource {
    fun stream(periodMs: Long): Flow<ResourceSnapshot>
}

/**
 * Показники пристрою через офіційні API: ActivityManager (пам'ять), ACTION_BATTERY_CHANGED (батарея),
 * TrafficStats (мережа), StatFs (сховище). Зчитування йде у Dispatchers.IO, тому не блокує інтерфейс,
 * а припиняється разом із корутиною, коли екран закрито.
 */
class AndroidResourceSource(private val context: Context) : ResourceSource {
    private val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val cores = Runtime.getRuntime().availableProcessors()

    override fun stream(periodMs: Long): Flow<ResourceSnapshot> = flow {
        var cpu = cpuTimes()
        var rx = TrafficStats.getTotalRxBytes()
        var tx = TrafficStats.getTotalTxBytes()
        var at = SystemClock.elapsedRealtime()
        delay(300) // CPU і мережа – накопичувальні лічильники, для першого значення потрібні два виміри
        while (true) {
            val c = cpuTimes()
            val now = SystemClock.elapsedRealtime()
            val r = TrafficStats.getTotalRxBytes()
            val t = TrafficStats.getTotalTxBytes()
            val dt = (now - at).coerceAtLeast(1)
            emit(snapshot(if (c.first == cpu.first) CpuTimes.usage(cpu.second, c.second) else 0f, c.first, speed(rx, r, dt), speed(tx, t, dt)))
            cpu = c; rx = r; tx = t; at = now
            delay(periodMs)
        }
    }.flowOn(Dispatchers.IO)

    /** -1 (UNSUPPORTED) означає, що пристрій не рахує трафік. */
    private fun speed(prev: Long, cur: Long, dtMs: Long) = if (prev < 0 || cur < prev) 0 else (cur - prev) * 1000 / dtMs

    /**
     * До Android 7 завантаження всього пристрою можна прочитати з /proc/stat. Новіші версії забороняють це,
     * тому рахуємо процесорний час власного процесу відносно часу всіх ядер.
     */
    private fun cpuTimes(): Pair<CpuScope, CpuTimes> {
        val system = runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }.getOrNull()?.let(CpuTimes::parse)
        return if (system != null) CpuScope.SYSTEM to system
        else CpuScope.PROCESS to CpuTimes(Process.getElapsedCpuTime(), SystemClock.elapsedRealtime() * cores)
    }

    private fun snapshot(cpu: Float, scope: CpuScope, rx: Long, tx: Long): ResourceSnapshot {
        val mem = ActivityManager.MemoryInfo().also(activity::getMemoryInfo)
        // «Липкий» broadcast: система одразу повертає останній стан батареї, слухач не потрібен
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val fs = StatFs(context.filesDir.path)
        return ResourceSnapshot(
            System.currentTimeMillis(), cpu, scope, cores, mem.totalMem - mem.availMem, mem.totalMem, level * 100 / scale,
            (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0, (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            rx, tx, fs.totalBytes - fs.availableBytes, fs.totalBytes,
        )
    }
}
