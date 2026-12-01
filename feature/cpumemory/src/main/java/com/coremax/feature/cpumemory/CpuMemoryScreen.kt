package com.coremax.feature.cpumemory

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.designsystem.UsageBar
import com.coremax.core.designsystem.formatBytes
import com.coremax.core.designsystem.formatMhz
import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.LiveSnapshot
import com.coremax.core.device.ProcessUsage
import com.coremax.engine.CoreMaxEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CpuMemoryState(
    val device: DeviceProfile? = null,
    val snapshot: LiveSnapshot? = null,
    val processes: List<ProcessUsage>? = null,
    val shellReady: Boolean = false,
)

class CpuMemoryViewModel(private val engine: CoreMaxEngine) : ViewModel() {
    private val _state = MutableStateFlow(CpuMemoryState())
    val state: StateFlow<CpuMemoryState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                val snap = engine.sampler.sample()
                _state.update { it.copy(device = engine.device.value, snapshot = snap, shellReady = engine.shell.isReady) }
                delay(1_500)
            }
        }
        refreshProcesses()
    }

    fun refreshProcesses() {
        viewModelScope.launch {
            _state.update { it.copy(processes = engine.sampler.topProcesses(limit = 12)) }
        }
    }
}

@Composable
fun CpuMemoryScreen(viewModel: CpuMemoryViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CoreScreen(
        title = "CPU e memória",
        subtitle = "Frequências observáveis por núcleo, processos e pressão de memória.",
        modifier = modifier,
    ) {
        val snap = state.snapshot
        TechPanel(title = "Núcleos · ${snap?.coresSource?.label ?: "indisponível"}") {
            if (snap == null) {
                BodyText("Coletando…")
            } else if (snap.cores.all { it.currentKhz == null }) {
                BodyText("O sistema bloqueia a leitura das frequências neste aparelho.")
            } else {
                snap.cores.forEach { core ->
                    val cur = core.currentKhz
                    val max = core.maxKhz
                    if (cur != null && max != null && max > 0) {
                        UsageBar("CPU ${core.index}", cur.toFloat() / max, "${formatMhz(cur)} / ${formatMhz(max)}")
                    } else {
                        MetricRow("CPU ${core.index}", formatMhz(cur))
                    }
                }
            }
        }

        snap?.let { s ->
            TechPanel(title = "Memória") {
                UsageBar(
                    "RAM em uso",
                    s.memory.usedFraction,
                    "${formatBytes(s.memory.totalBytes - s.memory.availableBytes)} / ${formatBytes(s.memory.totalBytes)}",
                )
                s.memoryPressure?.let { p ->
                    MetricRow("PSI some 10 s / 60 s", "%.2f%% / %.2f%%".format(p.someAvg10, p.someAvg60))
                    p.fullAvg10?.let { MetricRow("PSI full 10 s", "%.2f%%".format(it)) }
                    BodyText("PSI mede o tempo em que tarefas ficaram travadas esperando memória. Acima de 10% indica falta de RAM perceptível.")
                } ?: BodyText("Pressão de memória (PSI) indisponível neste aparelho.")
            }
        }

        TechPanel(title = "Processos (dumpsys cpuinfo)") {
            val list = state.processes
            when {
                !state.shellReady && list == null -> BodyText("Requer Shizuku.")
                list.isNullOrEmpty() -> BodyText("Sem dados.")
                else -> list.forEach { MetricRow("${it.name} (${it.pid})", "%.1f%%".format(it.cpuPercent)) }
            }
            SecondaryButton("Atualizar", viewModel::refreshProcesses)
        }

        TechPanel(title = "Limitação permanente") {
            MessageBanner(
                "Governador, frequência e voltagem da CPU só podem ser alterados com root. O COREMAX mostra as frequências, mas não as altera nem simula esse controle.",
                StatusKind.WARNING,
            )
        }
    }
}
