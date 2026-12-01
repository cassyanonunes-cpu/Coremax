package com.coremax.core.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.coremax.core.privileged.PrivilegedShell
import java.io.File

/** Origem do dado, exibida na interface (brief: diferenciar tempo real de amostragem). */
enum class DataSource(val label: String) {
    REALTIME("tempo real"),
    SAMPLED("amostrado pelo sistema"),
    SHIZUKU("via Shizuku"),
}

data class MemorySnapshot(
    val totalBytes: Long,
    val availableBytes: Long,
    val thresholdBytes: Long,
    val lowMemory: Boolean,
) {
    val usedFraction: Float get() = if (totalBytes == 0L) 0f else 1f - availableBytes.toFloat() / totalBytes
}

/** Pressure Stall Information (arquivos em /proc/pressure). Percentual do tempo com tarefas travadas. */
data class PressureSnapshot(val someAvg10: Float, val someAvg60: Float, val fullAvg10: Float?)

data class ThermalSnapshot(
    val status: Int,
    val headroom: Float?,
    val batteryTempC: Float?,
) {
    val statusLabel: String
        get() = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Leve"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severo"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergência"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Desligamento"
            else -> "Desconhecido"
        }
}

data class BatterySnapshot(val levelPercent: Int?, val charging: Boolean?, val tempC: Float?)

data class ProcessUsage(val pid: Int, val name: String, val cpuPercent: Float)

data class LiveSnapshot(
    val timestampMs: Long,
    val memory: MemorySnapshot,
    val thermal: ThermalSnapshot,
    val battery: BatterySnapshot,
    val displayHz: Float?,
    val cores: List<CpuCore>,
    val coresSource: DataSource?,
    val memoryPressure: PressureSnapshot?,
    val cpuPressure: PressureSnapshot?,
)

/** Coleta periódica de métricas. As leituras privilegiadas são opcionais. */
class LiveSampler(context: Context, private val shell: PrivilegedShell) {

    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(ActivityManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)

    suspend fun sample(): LiveSnapshot {
        val battery = readBattery()
        var cores = DeviceInspector.readCores()
        var coresSource: DataSource? = DataSource.REALTIME
        if (cores.all { it.currentKhz == null }) {
            cores = readCoresViaShell(cores) ?: cores
            coresSource = if (cores.any { it.currentKhz != null }) DataSource.SHIZUKU else null
        }
        return LiveSnapshot(
            timestampMs = System.currentTimeMillis(),
            memory = readMemory(),
            thermal = ThermalSnapshot(
                status = powerManager.currentThermalStatus,
                headroom = powerManager.getThermalHeadroom(10).takeUnless { it.isNaN() },
                batteryTempC = battery.tempC,
            ),
            battery = battery,
            displayHz = DeviceInspector.readDisplay(appContext)?.currentHz,
            cores = cores,
            coresSource = coresSource,
            memoryPressure = readPressure("memory"),
            cpuPressure = readPressure("cpu"),
        )
    }

    /** Processos com maior uso de CPU segundo "dumpsys cpuinfo" (janela recente calculada pelo sistema). */
    suspend fun topProcesses(limit: Int = 8): List<ProcessUsage>? {
        if (!shell.isReady) return null
        val result = shell.exec("dumpsys", "cpuinfo")
        if (!result.isSuccess) return null
        return parseCpuInfo(result.stdout).take(limit)
    }

    private fun readMemory(): MemorySnapshot {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return MemorySnapshot(info.totalMem, info.availMem, info.threshold, info.lowMemory)
    }

    private fun readBattery(): BatterySnapshot {
        val intent: Intent? = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatterySnapshot(null, null, null)
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        return BatterySnapshot(
            levelPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            charging = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> true
                -1 -> null
                else -> false
            },
            tempC = if (temp == Int.MIN_VALUE) null else temp / 10f,
        )
    }

    private suspend fun readPressure(kind: String): PressureSnapshot? {
        val path = "/proc/pressure/$kind"
        val direct = try {
            File(path).readText()
        } catch (e: Exception) {
            null
        }
        val text = direct ?: if (shell.isReady) shell.exec("cat", path).takeIf { it.isSuccess }?.stdout else null
        return text?.let { parsePressure(it) }
    }

    private suspend fun readCoresViaShell(fallback: List<CpuCore>): List<CpuCore>? {
        if (!shell.isReady) return null
        return fallback.map { core ->
            val base = "/sys/devices/system/cpu/cpu${core.index}/cpufreq"
            val cur = shell.exec("cat", "$base/scaling_cur_freq").takeIf { it.isSuccess }?.output?.toLongOrNull()
            val max = core.maxKhz
                ?: shell.exec("cat", "$base/cpuinfo_max_freq").takeIf { it.isSuccess }?.output?.toLongOrNull()
            core.copy(currentKhz = cur, maxKhz = max)
        }
    }

    companion object {
        private val PSI_REGEX = Regex("""(some|full) avg10=([\d.]+) avg60=([\d.]+)""")
        private val CPUINFO_REGEX = Regex("""^\s*([\d.]+)% (\d+)/([^:]+):""")

        fun parsePressure(text: String): PressureSnapshot? {
            var some: Pair<Float, Float>? = null
            var fullAvg10: Float? = null
            PSI_REGEX.findAll(text).forEach { m ->
                val avg10 = m.groupValues[2].toFloatOrNull() ?: return@forEach
                val avg60 = m.groupValues[3].toFloatOrNull() ?: return@forEach
                if (m.groupValues[1] == "some") some = avg10 to avg60 else fullAvg10 = avg10
            }
            val s = some ?: return null
            return PressureSnapshot(s.first, s.second, fullAvg10)
        }

        fun parseCpuInfo(text: String): List<ProcessUsage> =
            text.lineSequence().mapNotNull { line ->
                val m = CPUINFO_REGEX.find(line) ?: return@mapNotNull null
                val pct = m.groupValues[1].toFloatOrNull() ?: return@mapNotNull null
                val pid = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                ProcessUsage(pid, m.groupValues[3].trim(), pct)
            }.sortedByDescending { it.cpuPercent }.toList()
    }
}
