package com.coremax.feature.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.ButtonRow
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.model.PerformanceProfile
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.OptimizationCatalog
import com.coremax.engine.OptimizationExecutor
import com.coremax.engine.OptimizationPlan
import com.coremax.engine.RestoreOutcome
import com.coremax.engine.runPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileCard(
    val profile: PerformanceProfile,
    val rationale: String,
    val plans: List<OptimizationPlan>,
    val activeChanges: Int,
)

data class ProfilesState(
    val cards: List<ProfileCard> = emptyList(),
    val capabilities: Capabilities = Capabilities.NONE,
    val running: PerformanceProfile? = null,
    val message: Pair<String, StatusKind>? = null,
)

class ProfilesViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(ProfilesState())
    val state: StateFlow<ProfilesState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(engine.device, engine.capabilities, engine.journal.observeAll()) { d, c, r -> Triple(d, c, r) }
                .collect { (device, caps, records) ->
                    if (device == null) return@collect
                    val cards = PerformanceProfile.entries.map { profile ->
                        ProfileCard(
                            profile = profile,
                            rationale = OptimizationCatalog.profileRationale(profile),
                            plans = OptimizationCatalog.forProfile(profile, device, caps),
                            activeChanges = records.count {
                                it.profile == profile && it.status in OptimizationExecutor.RESTORABLE_STATUSES &&
                                    it.reversibility != com.coremax.core.model.Reversibility.EPHEMERAL
                            },
                        )
                    }
                    _state.update { it.copy(cards = cards, capabilities = caps) }
                }
        }
    }

    fun apply(card: ProfileCard) {
        if (_state.value.running != null) return
        viewModelScope.launch {
            _state.update { it.copy(running = card.profile, message = null) }
            val session = engine.newSessionId()
            val available = card.plans.filter { it.available }
            val reports = available.map { engine.runPlan(it, session, card.profile) }
            val skipped = card.plans.filterNot { it.available }
            val text = buildString {
                append("Perfil ${card.profile.displayName}:\n")
                reports.forEach { append("• ").append(it.summary()).append('\n') }
                skipped.forEach { append("• ${it.title}: não aplicado (${it.unavailableReason ?: "indisponível"}).\n") }
            }.trim()
            val kind = if (reports.any { it.failed > 0 }) StatusKind.WARNING else StatusKind.OK
            _state.update { it.copy(running = null, message = text to kind) }
        }
    }

    fun restore(card: ProfileCard) {
        if (_state.value.running != null) return
        viewModelScope.launch {
            _state.update { it.copy(running = card.profile, message = null) }
            val results = engine.executor.restoreAll { it.profile == card.profile }
            val ok = results.count { it.second is RestoreOutcome.Restored }
            val text = if (results.isEmpty()) {
                "Nenhuma alteração ativa do perfil ${card.profile.displayName}."
            } else {
                "Perfil ${card.profile.displayName}: $ok de ${results.size} alteração(ões) restaurada(s)."
            }
            _state.update {
                it.copy(running = null, message = text to if (ok == results.size) StatusKind.OK else StatusKind.WARNING)
            }
        }
    }
}

@Composable
fun ProfilesScreen(viewModel: ProfilesViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CoreScreen(
        title = "Perfis",
        subtitle = "Cada perfil aplica apenas os ajustes compatíveis com este aparelho e pode ser desfeito.",
        modifier = modifier,
    ) {
        if (!state.capabilities.shellReady) {
            MessageBanner("Shizuku não está pronto. Os perfis precisam dele para aplicar ajustes.", StatusKind.WARNING)
        }
        state.message?.let { (text, kind) -> MessageBanner(text, kind) }

        state.cards.forEach { card ->
            TechPanel(title = card.profile.displayName) {
                if (card.activeChanges > 0) StatusChip("Em vigor · ${card.activeChanges} alteração(ões)", StatusKind.OK)
                BodyText(card.rationale, secondary = false)
                if (card.activeChanges == 0) StatusChip("Inativo", StatusKind.PENDING)
                BodyText("Inclui:", secondary = false)
                card.plans.forEach { plan ->
                    BodyText(
                        if (plan.available) "• ${plan.title}" else "• ${plan.title} (não disponível neste aparelho: ${plan.unavailableReason ?: "indisponível"})",
                    )
                }
                ButtonRow {
                    PrimaryButton(
                        text = "Aplicar",
                        onClick = { viewModel.apply(card) },
                        enabled = state.running == null && card.plans.any { it.available },
                        busy = state.running == card.profile,
                    )
                    SecondaryButton(
                        text = "Restaurar",
                        onClick = { viewModel.restore(card) },
                        enabled = state.running == null && card.activeChanges > 0,
                    )
                }
            }
        }
    }
}
