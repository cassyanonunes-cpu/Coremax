package com.coremax.feature.optimizer

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.coremax.engine.AssistedItem
import com.coremax.engine.AssistedStatus
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.model.RiskLevel
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.OptimizationCatalog
import com.coremax.engine.OptimizationPlan
import com.coremax.engine.SettingsNamespace
import com.coremax.engine.runPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OptimizerState(
    val plans: List<OptimizationPlan> = emptyList(),
    val capabilities: Capabilities = Capabilities.NONE,
    val currentValues: List<Pair<String, String>> = emptyList(),
    val runningId: String? = null,
    val message: Pair<String, StatusKind>? = null,
    val assisted: List<AssistedItem> = emptyList(),
)

class OptimizerViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(OptimizerState())
    val state: StateFlow<OptimizerState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(engine.device, engine.capabilities) { d, c -> d to c }.collect { (device, caps) ->
                if (device != null) {
                    _state.update { it.copy(plans = OptimizationCatalog.all(device, caps), capabilities = caps) }
                    readCurrentValues()
                    refreshAssisted()
                }
            }
        }
    }

    fun refreshAssisted() {
        _state.update { it.copy(assisted = engine.assisted.evaluate(engine.device.value)) }
    }

    fun readCurrentValues() {
        viewModelScope.launch {
            val values = mutableListOf<Pair<String, String>>()
            val scales = engine.animationScales()
            values += "Animações (janela / transição / duração)" to scales.joinToString(" / ") { "${it}x" }
            engine.currentRefreshHz()?.let { values += "Taxa real da tela agora" to "${it.toInt()} Hz" }
            if (engine.shell.isReady) {
                val keys = engine.capabilities.value.refreshRateKeys +
                    setOf("system:peak_refresh_rate", "system:min_refresh_rate")
                keys.sorted().forEach { encoded ->
                    val ns = SettingsNamespace.fromCli(encoded.substringBefore(':')) ?: return@forEach
                    val key = encoded.substringAfter(':')
                    values += "$encoded" to (engine.readSetting(ns, key) ?: "não definido")
                }
            }
            _state.update { it.copy(currentValues = values) }
        }
    }

    fun apply(plan: OptimizationPlan) {
        if (_state.value.runningId != null) return
        viewModelScope.launch {
            _state.update { it.copy(runningId = plan.id, message = null) }
            val report = engine.runPlan(plan, engine.newSessionId(), profile = null)
            val kind = when {
                report.failed > 0 -> StatusKind.UNAVAILABLE
                report.verified > 0 -> StatusKind.OK
                else -> StatusKind.PENDING
            }
            _state.update { it.copy(runningId = null, message = report.summary() to kind) }
            readCurrentValues()
        }
    }
}

@Composable
fun OptimizerScreen(viewModel: OptimizerViewModel, onOpenSetup: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refreshAssisted()
        onPauseOrDispose { }
    }

    CoreScreen(
        title = "Otimização",
        subtitle = "Cada ajuste registra o valor original, é verificado após aplicar e pode ser desfeito no Histórico.",
        modifier = modifier,
    ) {
        SectionTitle("Modo assistido")
        BodyText("Você aplica na tela do sistema; o COREMAX confere o resultado quando você volta. Não exige configuração.")
        state.assisted.forEach { item ->
            AssistedCard(item) { action -> openSettings(context, action) }
        }

        SectionTitle("Modo avançado")
        if (!state.capabilities.shellReady) {
            TechPanel(title = "Aplicação automática") {
                BodyText("Aplica os ajustes abaixo com um toque, guarda o valor original, verifica e restaura sozinho.")
                PrimaryButton("Ativar modo avançado", onOpenSetup)
            }
            return@CoreScreen
        }
        state.message?.let { (text, kind) -> MessageBanner(text, kind) }

        TechPanel(title = "Valores atuais no sistema") {
            state.currentValues.forEach { (label, value) -> MetricRow(label, value) }
        }

        state.plans.forEach { plan ->
            TechPanel(title = plan.title) {
                BodyText(plan.description, secondary = false)
                BodyText("Efeito esperado: ${plan.expectedBenefit}")
                StatusChip(
                    "Risco ${when (plan.risk) { RiskLevel.LOW -> "baixo"; RiskLevel.MEDIUM -> "médio"; RiskLevel.HIGH -> "alto" }}",
                    if (plan.risk == RiskLevel.LOW) StatusKind.OK else StatusKind.WARNING,
                )
                plan.actions.forEach { BodyText("› ${it.description}") }
                if (plan.available) {
                    PrimaryButton(
                        text = "Aplicar",
                        onClick = { viewModel.apply(plan) },
                        enabled = state.runningId == null,
                        busy = state.runningId == plan.id,
                    )
                } else {
                    StatusChip(plan.unavailableReason ?: "Indisponível", StatusKind.UNAVAILABLE)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun AssistedCard(item: AssistedItem, onOpen: (String) -> Unit) {
    TechPanel(title = item.title) {
        when (item.status) {
            AssistedStatus.OK -> StatusChip("Em ordem", StatusKind.OK)
            AssistedStatus.RECOMMENDED -> StatusChip("Recomendado ajustar", StatusKind.WARNING)
            AssistedStatus.INFO -> StatusChip("Verifique", StatusKind.PENDING)
        }
        MetricRow("Agora", item.currentValue)
        BodyText(item.why)
        if (item.status != AssistedStatus.OK) {
            item.howTo.forEachIndexed { i, step -> BodyText("${i + 1}. $step", secondary = false) }
            item.settingsAction?.let { action -> PrimaryButton("Abrir configuração", { onOpen(action) }) }
        }
        BodyText("Verificação: ${item.verification}")
    }
}

private fun openSettings(context: Context, action: String) {
    val ok = runCatching { context.startActivity(Intent(action)) }.isSuccess
    if (!ok) runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
}
