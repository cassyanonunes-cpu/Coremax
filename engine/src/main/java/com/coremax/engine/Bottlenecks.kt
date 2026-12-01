package com.coremax.engine

import android.os.PowerManager
import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.LiveSnapshot

enum class Severity { INFO, WARNING, CRITICAL }

data class Finding(val title: String, val detail: String, val severity: Severity)

/** Regras de detecção de gargalos a partir de dados medidos. Cada regra cita o dado que a disparou. */
object BottleneckAnalyzer {

    fun analyze(
        device: DeviceProfile,
        snapshot: LiveSnapshot,
        animationScales: List<Float>?,
    ): List<Finding> {
        val findings = mutableListOf<Finding>()

        if (snapshot.memory.lowMemory) {
            findings += Finding(
                "Memória baixa",
                "O sistema sinalizou lowMemory: ${mb(snapshot.memory.availableBytes)} livres, limite de ${mb(snapshot.memory.thresholdBytes)}. Apps em segundo plano estão sendo encerrados.",
                Severity.CRITICAL,
            )
        } else if (snapshot.memory.usedFraction > 0.85f) {
            findings += Finding(
                "Uso de RAM elevado",
                "${(snapshot.memory.usedFraction * 100).toInt()}% da RAM em uso.",
                Severity.WARNING,
            )
        }

        snapshot.memoryPressure?.let { p ->
            if (p.someAvg10 >= 10f) {
                findings += Finding(
                    "Pressão de memória",
                    "Tarefas ficaram travadas aguardando memória em ${"%.1f".format(p.someAvg10)}% dos últimos 10 s (PSI).",
                    if (p.someAvg10 >= 25f) Severity.CRITICAL else Severity.WARNING,
                )
            }
        }
        snapshot.cpuPressure?.let { p ->
            if (p.someAvg10 >= 30f) {
                findings += Finding(
                    "CPU saturada",
                    "Tarefas aguardaram CPU em ${"%.1f".format(p.someAvg10)}% dos últimos 10 s (PSI).",
                    Severity.WARNING,
                )
            }
        }

        if (snapshot.thermal.status >= PowerManager.THERMAL_STATUS_MODERATE) {
            findings += Finding(
                "Limitação térmica",
                "Estado térmico ${snapshot.thermal.statusLabel}: o sistema reduz o desempenho para controlar a temperatura.",
                if (snapshot.thermal.status >= PowerManager.THERMAL_STATUS_SEVERE) Severity.CRITICAL else Severity.WARNING,
            )
        }
        snapshot.battery.tempC?.let { t ->
            if (t >= 42f) findings += Finding("Bateria quente", "Temperatura da bateria: ${"%.1f".format(t)} °C.", Severity.WARNING)
        }

        val maxHz = device.display?.maxHz
        val current = snapshot.displayHz
        if (maxHz != null && current != null && maxHz > 61f && current < maxHz - 1f) {
            findings += Finding(
                "Tela abaixo da taxa máxima",
                "Taxa atual ${current.toInt()} Hz; a tela suporta ${maxHz.toInt()} Hz. Pode ser a economia adaptativa do sistema (normal com a tela parada) ou uma limitação configurada.",
                Severity.INFO,
            )
        }

        animationScales?.let { scales ->
            if (scales.any { it > 1f }) {
                findings += Finding(
                    "Animações lentas",
                    "Escala de animação acima de 1x (${scales.joinToString(" / ")}).",
                    Severity.WARNING,
                )
            }
        }
        return findings
    }

    private fun mb(bytes: Long) = "${bytes / (1024 * 1024)} MB"
}
