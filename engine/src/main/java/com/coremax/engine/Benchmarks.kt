package com.coremax.engine

import com.coremax.core.privileged.PrivilegedShell

/** Tempo de abertura a frio, medido pelo próprio sistema (am start -W). */
data class LaunchMeasurement(
    val samplesMs: List<Int>,
    val failures: Int,
) {
    val medianMs: Int? get() = samplesMs.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    val minMs: Int? get() = samplesMs.minOrNull()
    val maxMs: Int? get() = samplesMs.maxOrNull()
}

/** Estatísticas de quadros renderizados pelo pipeline HWUI (dumpsys gfxinfo). */
data class FrameStats(
    val totalFrames: Int,
    val jankyFrames: Int,
    val jankyPercent: Float,
    val p50Ms: Int?,
    val p90Ms: Int?,
    val p95Ms: Int?,
    val p99Ms: Int?,
) {
    val hasData: Boolean get() = totalFrames > 0
}

/**
 * Benchmark e validação: medições reais feitas pelo Android.
 * Nada é estimado ou pontuado artificialmente.
 */
class Benchmarks(private val shell: PrivilegedShell) {

    /**
     * Abre o app [runs] vezes a frio (-S encerra o processo antes de cada abertura)
     * e devolve o tempo informado pelo ActivityManager. Ao final, volta para [returnComponent].
     */
    suspend fun measureColdLaunch(component: String, returnComponent: String?, runs: Int = 3): LaunchMeasurement {
        val samples = mutableListOf<Int>()
        var failures = 0
        repeat(runs) {
            val r = shell.exec("am", "start", "-W", "-S", "-n", component, timeoutMs = 30_000)
            val total = TOTAL_TIME.find(r.stdout)?.groupValues?.get(1)?.toIntOrNull()
            if (r.isSuccess && total != null) samples += total else failures++
        }
        if (returnComponent != null) shell.exec("am", "start", "-n", returnComponent)
        return LaunchMeasurement(samples, failures)
    }

    suspend fun resetFrameStats(pkg: String): Boolean =
        shell.exec("dumpsys", "gfxinfo", pkg, "reset").isSuccess

    suspend fun frameStats(pkg: String): FrameStats? {
        val r = shell.exec("dumpsys", "gfxinfo", pkg)
        if (!r.isSuccess) return null
        return parseGfxInfo(r.stdout)
    }

    suspend fun launch(component: String): Boolean = shell.exec("am", "start", "-n", component).isSuccess

    companion object {
        private val TOTAL_TIME = Regex("""TotalTime:\s*(\d+)""")

        fun parseGfxInfo(text: String): FrameStats {
            fun int(regex: String): Int? = Regex(regex).find(text)?.groupValues?.get(1)?.toIntOrNull()
            val total = int("""Total frames rendered:\s*(\d+)""") ?: 0
            val jankMatch = Regex("""Janky frames:\s*(\d+)\s*\(([\d.]+)%\)""").find(text)
            return FrameStats(
                totalFrames = total,
                jankyFrames = jankMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                jankyPercent = jankMatch?.groupValues?.get(2)?.toFloatOrNull() ?: 0f,
                p50Ms = int("""50th percentile:\s*(\d+)ms"""),
                p90Ms = int("""90th percentile:\s*(\d+)ms"""),
                p95Ms = int("""95th percentile:\s*(\d+)ms"""),
                p99Ms = int("""99th percentile:\s*(\d+)ms"""),
            )
        }
    }
}
