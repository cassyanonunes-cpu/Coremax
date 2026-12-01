package com.coremax.feature.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.designsystem.UsageBar
import com.coremax.core.designsystem.formatBytes
import com.coremax.core.device.DataSource
import com.coremax.engine.Severity

@Composable
fun DiagnosticsScreen(viewModel: DiagnosticsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CoreScreen(
        title = "Diagnóstico",
        subtitle = "Atualizado a cada 2 s. Cada valor indica a origem do dado.",
        modifier = modifier,
    ) {
        TechPanel(title = "Gargalos detectados") {
            if (state.snapshot == null) {
                BodyText("Coletando…")
            } else if (state.findings.isEmpty()) {
                MessageBanner("Nenhum gargalo detectado com os dados disponíveis agora.", StatusKind.OK)
            } else {
                state.findings.forEach { f ->
                    val kind = when (f.severity) {
                        Severity.CRITICAL -> StatusKind.UNAVAILABLE
                        Severity.WARNING -> StatusKind.WARNING
                        Severity.INFO -> StatusKind.PENDING
                    }
                    MessageBanner("${f.title}: ${f.detail}", kind)
                }
            }
        }

        state.snapshot?.let { snap ->
            TechPanel(title = "Memória · ${DataSource.REALTIME.label}") {
                UsageBar(
                    "RAM em uso",
                    snap.memory.usedFraction,
                    "${formatBytes(snap.memory.totalBytes - snap.memory.availableBytes)} / ${formatBytes(snap.memory.totalBytes)}",
                )
                MetricRow("Disponível", formatBytes(snap.memory.availableBytes))
                MetricRow("Limite de memória baixa", formatBytes(snap.memory.thresholdBytes))
                MetricRow("Memória baixa (sistema)", if (snap.memory.lowMemory) "Sim" else "Não")
                snap.memoryPressure?.let {
                    MetricRow("Pressão (PSI) 10 s / 60 s", "%.2f%% / %.2f%%".format(it.someAvg10, it.someAvg60))
                } ?: MetricRow("Pressão (PSI)", "Indisponível")
            }

            TechPanel(title = "Térmico · ${DataSource.REALTIME.label}") {
                MetricRow("Estado térmico", snap.thermal.statusLabel)
                MetricRow(
                    "Margem térmica (headroom)",
                    snap.thermal.headroom?.let { "%.2f (1,0 = limite de throttling)".format(it) } ?: "Não informada",
                )
                MetricRow("Temperatura da bateria", snap.battery.tempC?.let { "%.1f °C".format(it) } ?: "—")
                BodyText("Temperaturas individuais de CPU/GPU não são expostas a apps sem root na maioria dos aparelhos.")
            }

            TechPanel(title = "Tela e CPU") {
                MetricRow("Taxa de atualização atual", snap.displayHz?.let { "${it.toInt()} Hz" } ?: "—")
                snap.cpuPressure?.let {
                    MetricRow("Pressão de CPU (PSI) 10 s", "%.2f%%".format(it.someAvg10))
                }
                val active = snap.cores.mapNotNull { it.currentKhz }
                if (active.isNotEmpty()) {
                    MetricRow("Frequência média dos núcleos", "${active.average().toLong() / 1000} MHz")
                } else {
                    MetricRow("Frequência dos núcleos", "Bloqueada pelo sistema")
                }
                MetricRow(
                    "Animações (janela / transição / duração)",
                    state.animationScales.joinToString(" / ") { "${it}x" },
                )
            }
        }

        TechPanel(title = "Processos com maior uso de CPU · ${DataSource.SAMPLED.label}") {
            val list = state.topProcesses
            when {
                !state.capabilities.shellReady && list == null -> BodyText("Requer Shizuku: o Android não permite que apps comuns vejam outros processos.")
                list == null -> BodyText(if (state.loadingProcesses) "Coletando…" else "Indisponível.")
                list.isEmpty() -> BodyText("Nenhum processo com uso relevante na janela medida.")
                else -> list.forEach { p -> MetricRow(p.name, "%.1f%%".format(p.cpuPercent)) }
            }
            SecondaryButton("Atualizar processos", viewModel::loadProcesses)
        }

        if (state.capabilities.notes.isNotEmpty()) {
            TechPanel(title = "Limitações detectadas") {
                state.capabilities.notes.forEach { BodyText("• $it", secondary = false) }
            }
        }
    }
}
