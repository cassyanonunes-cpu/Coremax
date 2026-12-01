package com.coremax.feature.gaming

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.ButtonRow
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.device.ThermalSnapshot
import com.coremax.core.model.PerformanceProfile
import com.coremax.engine.ApplyOutcome
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.FrameStats
import com.coremax.engine.InstalledApp
import com.coremax.engine.OptimizationCatalog
import com.coremax.engine.SystemAction
import com.coremax.engine.runPlan
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class GamingState(
    val games: List<InstalledApp> = emptyList(),
    val showAllApps: Boolean = false,
    val selected: InstalledApp? = null,
    val thermal: ThermalSnapshot? = null,
    val displayHz: Float? = null,
    val busy: String? = null,
    val sessionStarted: Boolean = false,
    val sessionThermalStart: ThermalSnapshot? = null,
    val frameStats: FrameStats? = null,
    val sessionThermalEnd: ThermalSnapshot? = null,
    val message: Pair<String, StatusKind>? = null,
    val capabilities: Capabilities = Capabilities.NONE,
)

class GamingViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(GamingState())
    val state: StateFlow<GamingState> = _state.asStateFlow()
    private var allApps: List<InstalledApp> = emptyList()

    init {
        viewModelScope.launch {
            allApps = engine.apps.installedApps().filter { it.launchComponent != null && it.enabled }
            updateList()
        }
        viewModelScope.launch {
            while (isActive) {
                val snap = engine.sampler.sample()
                _state.update { it.copy(thermal = snap.thermal, displayHz = snap.displayHz, capabilities = engine.capabilities.value) }
                delay(2_000)
            }
        }
    }

    private fun updateList() {
        val show = _state.value.showAllApps
        val list = allApps.filter { if (show) !it.isSystem || it.isUpdatedSystem else it.isGame }
        _state.update { it.copy(games = list) }
    }

    fun toggleShowAll() {
        _state.update { it.copy(showAllApps = !it.showAllApps) }
        updateList()
    }

    fun select(app: InstalledApp?) = _state.update {
        it.copy(selected = app, frameStats = null, sessionStarted = false, message = null)
    }

    /** Aplica o perfil Gaming (ajustes globais) e compila o jogo com o perfil de uso. */
    fun prepare(app: InstalledApp) {
        if (_state.value.busy != null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = "prepare", message = null) }
            val device = engine.device.value
            val caps = engine.capabilities.value
            val session = engine.newSessionId()
            val lines = mutableListOf<String>()
            if (device != null) {
                OptimizationCatalog.forProfile(PerformanceProfile.GAMING, device, caps).filter { it.available }.forEach {
                    lines += engine.runPlan(it, session, PerformanceProfile.GAMING).summary()
                }
            }
            if (caps.compilation && app.protectionReason == null) {
                val outcome = engine.executor.apply(
                    session, "gaming.compile", PerformanceProfile.GAMING,
                    SystemAction.CompilePackage(app.packageName, "speed-profile"),
                )
                lines += "Compilação do jogo: " + when (outcome) {
                    is ApplyOutcome.Verified -> "concluída (${outcome.observed})."
                    ApplyOutcome.AlreadyInState -> "já estava compilado com speed-profile."
                    is ApplyOutcome.Failed -> "falhou: ${outcome.reason}"
                    is ApplyOutcome.NotExecuted -> "não executada: ${outcome.reason}"
                }
            }
            _state.update {
                it.copy(busy = null, message = lines.joinToString("\n").ifBlank { "Nada a aplicar." } to StatusKind.OK)
            }
        }
    }

    /** Zera as estatísticas de quadros do jogo e o abre. */
    fun startSession(app: InstalledApp) {
        val component = app.launchComponent ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = "session", frameStats = null, sessionThermalEnd = null) }
            val reset = engine.benchmarks.resetFrameStats(app.packageName)
            val thermalStart = engine.sampler.sample().thermal
            val launched = engine.benchmarks.launch(component)
            _state.update {
                it.copy(
                    busy = null,
                    sessionStarted = launched,
                    sessionThermalStart = thermalStart,
                    message = if (launched) {
                        (if (reset) "" else "Aviso: não foi possível zerar as estatísticas antes. ") +
                            "Jogue normalmente e depois volte ao COREMAX para coletar o resultado." to StatusKind.PENDING
                    } else {
                        "Não foi possível abrir o jogo." to StatusKind.UNAVAILABLE
                    },
                )
            }
        }
    }

    fun collect(app: InstalledApp) {
        viewModelScope.launch {
            _state.update { it.copy(busy = "collect") }
            val stats = engine.benchmarks.frameStats(app.packageName)
            val thermalEnd = engine.sampler.sample().thermal
            _state.update { it.copy(busy = null, frameStats = stats, sessionThermalEnd = thermalEnd) }
        }
    }
}

@Composable
fun GamingScreen(viewModel: GamingViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CoreScreen(
        title = "Gaming",
        subtitle = "Preparação por jogo e medição real de quadros. Ganho de FPS só é informado quando medido.",
        modifier = modifier,
    ) {
        if (!state.capabilities.shellReady) {
            MessageBanner("Shizuku não está pronto. Preparação e medição dependem dele.", StatusKind.WARNING)
        }

        TechPanel(title = "Agora") {
            MetricRow("Estado térmico", state.thermal?.statusLabel ?: "—")
            MetricRow("Margem térmica", state.thermal?.headroom?.let { "%.2f".format(it) } ?: "—")
            MetricRow("Bateria", state.thermal?.batteryTempC?.let { "%.1f °C".format(it) } ?: "—")
            MetricRow("Taxa da tela", state.displayHz?.let { "${it.toInt()} Hz" } ?: "—")
            BodyText("Os mecanismos de proteção térmica do sistema nunca são alterados pelo COREMAX.")
        }

        state.selected?.let { app ->
            TechPanel(title = app.label) {
                state.message?.let { (text, kind) -> MessageBanner(text, kind) }
                BodyText("1. Preparar: aplica o perfil Gaming (taxa máxima, animações curtas) e compila o jogo (AOT).")
                PrimaryButton("Preparar jogo", { viewModel.prepare(app) }, enabled = state.busy == null, busy = state.busy == "prepare")
                BodyText("2. Sessão medida: zera as estatísticas de quadros e abre o jogo.")
                ButtonRow {
                    SecondaryButton("Iniciar sessão", { viewModel.startSession(app) }, enabled = state.busy == null)
                    SecondaryButton("Coletar resultado", { viewModel.collect(app) }, enabled = state.busy == null && state.sessionStarted)
                }
                state.frameStats?.let { fs -> FrameStatsPanel(fs, state.sessionThermalStart, state.sessionThermalEnd) }
                SecondaryButton("Trocar jogo", { viewModel.select(null) })
            }
        }

        TechPanel(title = if (state.showAllApps) "Todos os apps instalados" else "Jogos detectados") {
            if (state.games.isEmpty()) {
                BodyText(if (state.showAllApps) "Nenhum app." else "Nenhum app declarado como jogo. Mostre todos os apps para escolher manualmente.")
            }
            state.games.take(100).forEach { app ->
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.select(app) }
                        .padding(vertical = 8.dp),
                )
            }
            SecondaryButton(if (state.showAllApps) "Mostrar só jogos" else "Mostrar todos os apps", viewModel::toggleShowAll)
        }
    }
}

@Composable
private fun FrameStatsPanel(fs: FrameStats, start: ThermalSnapshot?, end: ThermalSnapshot?) {
    if (!fs.hasData) {
        MessageBanner(
            "O jogo não reportou quadros pelo pipeline do Android (comum em Unity/Unreal, que desenham direto na superfície). Não há dados confiáveis de jank para este jogo.",
            StatusKind.WARNING,
        )
        return
    }
    MetricRow("Quadros renderizados", fs.totalFrames.toString())
    MetricRow("Quadros com jank", "${fs.jankyFrames} (${"%.1f".format(fs.jankyPercent)}%)")
    MetricRow("Tempo de quadro p50 / p90", "${fs.p50Ms ?: "—"} ms / ${fs.p90Ms ?: "—"} ms")
    MetricRow("Tempo de quadro p95 / p99", "${fs.p95Ms ?: "—"} ms / ${fs.p99Ms ?: "—"} ms")
    if (start != null && end != null) {
        MetricRow("Térmico início → fim", "${start.statusLabel} → ${end.statusLabel}")
        val t0 = start.batteryTempC
        val t1 = end.batteryTempC
        if (t0 != null && t1 != null) MetricRow("Bateria início → fim", "%.1f → %.1f °C".format(t0, t1))
    }
    BodyText("Compare sessões com e sem a preparação, em condições parecidas (mesma fase do jogo, temperatura e carga).")
}
