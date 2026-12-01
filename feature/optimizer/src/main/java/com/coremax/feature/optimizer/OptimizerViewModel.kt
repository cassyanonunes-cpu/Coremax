package com.coremax.feature.optimizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.model.ChangeStatus
import com.coremax.core.model.Reversibility
import com.coremax.engine.RefreshMode
import com.coremax.engine.AssistedItem
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.OptimizationCatalog
import com.coremax.engine.OptimizationPlan
import com.coremax.engine.RestoreOutcome
import com.coremax.engine.SystemAction
import com.coremax.engine.SystemStateAccess
import com.coremax.engine.runPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado real de uma opção, lido do sistema (não presumido). */
enum class PlanState { ACTIVE, PARTIAL, INACTIVE, UNKNOWN }

data class ActionState(
    val label: String,
    val current: String?,
    val desired: String,
    val matches: Boolean,
)

data class PlanView(
    val plan: OptimizationPlan,
    val state: PlanState,
    val actions: List<ActionState>,
    /** Para operações efêmeras: data da última execução bem-sucedida. */
    val lastRunAt: Long? = null,
)

data class PlanGroup(
    val id: String,
    val title: String,
    val description: String,
    /** Apenas uma opção pode estar ativa por vez (ex.: escala de animação). */
    val exclusive: Boolean,
    val options: List<PlanView>,
    val currentSummary: String?,
    val activeChangesByCoremax: Int,
    val message: Pair<String, StatusKind>? = null,
) {
    val activeOption: PlanView? get() = options.firstOrNull { it.state == PlanState.ACTIVE }
}

data class OptimizerState(
    val capabilities: Capabilities = Capabilities.NONE,
    val groups: List<PlanGroup> = emptyList(),
    val loading: Boolean = true,
    val runningId: String? = null,
    val assisted: List<AssistedItem> = emptyList(),
)

class OptimizerViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(OptimizerState())
    val state: StateFlow<OptimizerState> = _state.asStateFlow()

    private val messages = mutableMapOf<String, Pair<String, StatusKind>>()

    init {
        viewModelScope.launch {
            combine(engine.device, engine.capabilities) { d, c -> d to c }.collect { (_, caps) ->
                _state.update { it.copy(capabilities = caps) }
                refreshAssisted()
                refreshStatus()
            }
        }
    }

    fun refreshAssisted() {
        _state.update { it.copy(assisted = engine.assisted.evaluate(engine.device.value)) }
    }

    /** Relê do sistema o estado de cada opção. */
    fun refreshStatus() {
        val device = engine.device.value ?: return
        val caps = engine.capabilities.value
        if (!caps.shellReady) {
            _state.update { it.copy(groups = emptyList(), loading = false) }
            return
        }
        viewModelScope.launch {
            val activeRecords = engine.journal.active()
            val history = engine.journal.all()

            suspend fun view(plan: OptimizationPlan): PlanView {
                if (plan.actions.all { it.reversibility == Reversibility.EPHEMERAL }) {
                    val last = history
                        .filter { it.optimizationId == plan.id && it.status == ChangeStatus.VERIFIED }
                        .maxOfOrNull { it.createdAt }
                    return PlanView(plan, if (last != null) PlanState.ACTIVE else PlanState.INACTIVE, emptyList(), last)
                }
                val states = plan.actions.map { action -> readAction(action) }
                val matched = states.count { it.matches }
                val state = when {
                    states.isEmpty() -> PlanState.UNKNOWN
                    states.any { it.current == null && !it.matches } && matched == 0 -> PlanState.INACTIVE
                    matched == states.size -> PlanState.ACTIVE
                    matched == 0 -> PlanState.INACTIVE
                    else -> PlanState.PARTIAL
                }
                return PlanView(plan, state, states)
            }

            fun countFor(ids: Set<String>) = activeRecords.count {
                it.optimizationId in ids && it.reversibility != Reversibility.EPHEMERAL
            }

            val anim = listOf(
                OptimizationCatalog.animations(OptimizationCatalog.ANIM_FAST, "0.5", caps),
                OptimizationCatalog.animations(OptimizationCatalog.ANIM_OFF, "0", caps),
                OptimizationCatalog.animations(OptimizationCatalog.ANIM_DEFAULT, "1", caps),
            )
            val refresh = listOf(
                OptimizationCatalog.refreshRate(RefreshMode.MAX_FIXED, device, caps),
                OptimizationCatalog.refreshRate(RefreshMode.ADAPTIVE, device, caps),
                OptimizationCatalog.refreshRate(RefreshMode.SIXTY, device, caps),
            )
            val dexopt = listOf(OptimizationCatalog.backgroundDexopt(caps))

            val groups = listOf(
                PlanGroup(
                    id = "animations",
                    title = "Animações do sistema",
                    description = "Duração das animações de janelas, transições e componentes. Escolha uma opção.",
                    exclusive = true,
                    options = anim.map { view(it) },
                    currentSummary = "Escalas atuais: " + engine.animationScales().joinToString(" / ") { "${it}x" },
                    activeChangesByCoremax = countFor(anim.map { it.id }.toSet()),
                    message = messages["animations"],
                ),
                PlanGroup(
                    id = "refresh",
                    title = "Taxa de atualização da tela",
                    description = "Escolha uma opção. Sem nenhuma ativa, vale a configuração do próprio sistema.",
                    exclusive = true,
                    options = refresh.map { view(it) },
                    currentSummary = engine.currentRefreshHz()?.let { "Taxa real medida agora: ${it.toInt()} Hz" },
                    activeChangesByCoremax = countFor(refresh.map { it.id }.toSet()),
                    message = messages["refresh"],
                ),
                PlanGroup(
                    id = "dexopt",
                    title = "Compilação dos apps (ART)",
                    description = "Operação pontual: executa agora o que o Android faria com o aparelho ocioso e carregando.",
                    exclusive = false,
                    options = dexopt.map { view(it) },
                    currentSummary = null,
                    activeChangesByCoremax = 0,
                    message = messages["dexopt"],
                ),
            )
            _state.update { it.copy(groups = groups, loading = false) }
        }
    }

    private suspend fun readAction(action: SystemAction): ActionState {
        val label = when (action) {
            is SystemAction.PutSetting -> "${action.namespace.cli}/${action.key}"
            else -> action.description
        }
        val captured = engine.access.read(action.ref).getOrNull()
        // Chave ausente = padrão do Android. Para as escalas de animação o padrão documentado é 1.
        val current = captured?.takeIf { it.existed }?.value
            ?: if (captured != null && action is SystemAction.PutSetting && action.key in ANIMATION_KEYS) "1" else null
        val matches = current != null && SystemStateAccess.valuesMatch(action.ref, action.desiredValue, current)
        return ActionState(label, current, action.desiredValue, matches)
    }

    fun activate(groupId: String, plan: OptimizationPlan) {
        if (_state.value.runningId != null) return
        viewModelScope.launch {
            _state.update { it.copy(runningId = plan.id) }
            val report = engine.runPlan(plan, engine.newSessionId(), profile = null)
            messages[groupId] = when {
                report.failed > 0 -> report.summary() to StatusKind.UNAVAILABLE
                report.verified > 0 -> "Ativado e verificado: ${plan.title}." +
                    (report.observedRefreshHz?.let { " Taxa real medida: ${it.toInt()} Hz." } ?: "") to StatusKind.OK
                else -> "${plan.title} já estava ativo. Nada foi alterado." to StatusKind.PENDING
            }
            _state.update { it.copy(runningId = null) }
            refreshStatus()
        }
    }

    /** Desfaz todas as alterações do COREMAX neste grupo, voltando aos valores originais. */
    fun restoreGroup(group: PlanGroup) {
        if (_state.value.runningId != null) return
        val ids = group.options.map { it.plan.id }.toSet()
        viewModelScope.launch {
            _state.update { it.copy(runningId = group.id) }
            val results = engine.executor.restoreAll { it.optimizationId in ids }
            val ok = results.count { it.second is RestoreOutcome.Restored }
            messages[group.id] = if (ok == results.size) {
                "Valores originais restaurados e verificados ($ok alteração(ões))." to StatusKind.OK
            } else {
                "$ok de ${results.size} alteração(ões) restaurada(s). Veja os detalhes no Histórico." to StatusKind.WARNING
            }
            _state.update { it.copy(runningId = null) }
            refreshStatus()
        }
    }

    companion object {
        private val ANIMATION_KEYS = setOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
    }
}
