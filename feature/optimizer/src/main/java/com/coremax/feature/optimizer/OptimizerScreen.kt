package com.coremax.feature.optimizer

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreMaxColors
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.engine.AssistedItem
import com.coremax.engine.AssistedStatus
import com.coremax.engine.OptimizationPlan
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())

@Composable
fun OptimizerScreen(viewModel: OptimizerViewModel, onOpenSetup: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleResumeEffect(Unit) {
        viewModel.refreshAssisted()
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }

    CoreScreen(
        title = "Otimização",
        subtitle = "O status de cada opção é lido do sistema agora, não presumido.",
        modifier = modifier,
    ) {
        if (state.capabilities.shellReady) {
            SectionTitle("Modo avançado · aplicação automática")
            if (state.loading) BodyText("Lendo o estado atual do sistema…")
            state.groups.forEach { group ->
                GroupCard(
                    group = group,
                    runningId = state.runningId,
                    onActivate = { plan -> viewModel.activate(group.id, plan) },
                    onRestore = { viewModel.restoreGroup(group) },
                )
            }
        } else {
            SectionTitle("Modo avançado")
            TechPanel(title = "Aplicação automática") {
                StatusChip("Desativado", StatusKind.PENDING)
                BodyText("Aplica os ajustes com um toque, guarda o valor original, verifica e restaura sozinho.")
                PrimaryButton("Ativar modo avançado", onOpenSetup)
            }
        }

        SectionTitle("Modo assistido · você aplica, o COREMAX confere")
        state.assisted.forEach { item ->
            AssistedCard(item) { action -> openSettings(context, action) }
        }
    }
}

@Composable
private fun GroupCard(
    group: PlanGroup,
    runningId: String?,
    onActivate: (OptimizationPlan) -> Unit,
    onRestore: () -> Unit,
) {
    var showDetails by remember { mutableStateOf(false) }
    val idle = runningId == null
    val activeOption = group.activeOption

    TechPanel(title = group.title) {
        // Status do grupo: o que está valendo agora.
        if (group.exclusive) {
            if (activeOption != null) {
                StatusChip("Ativo: ${shortTitle(activeOption.plan.title)}", StatusKind.OK)
            } else {
                StatusChip("Padrão do sistema", StatusKind.PENDING)
            }
        }
        group.currentSummary?.let { BodyText(it, secondary = false) }
        BodyText(group.description)
        group.message?.let { (text, kind) -> MessageBanner(text, kind) }

        group.options.forEach { option ->
            val shownState = if (group.exclusive && activeOption != null && option.plan.id != activeOption.plan.id) {
                PlanState.INACTIVE
            } else {
                option.state
            }
            OptionRow(
                option = option,
                state = shownState,
                exclusive = group.exclusive,
                busy = runningId == option.plan.id,
                enabled = idle,
                onActivate = { onActivate(option.plan) },
            )
        }

        if (group.activeChangesByCoremax > 0) {
            SecondaryButton(
                "Restaurar valores originais (${group.activeChangesByCoremax})",
                onRestore,
                enabled = idle,
            )
        }

        if (group.options.any { it.actions.isNotEmpty() }) {
            TextButton(onClick = { showDetails = !showDetails }) {
                Text(if (showDetails) "Ocultar detalhes técnicos" else "Ver detalhes técnicos")
            }
            if (showDetails) {
                group.options.forEach { option ->
                    Text(
                        shortTitle(option.plan.title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    option.actions.forEach { a ->
                        MetricRow(
                            "${if (a.matches) "✓" else "✗"} ${a.label}",
                            "atual ${a.current ?: "não definido"} · alvo ${a.desired}",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(
    option: PlanView,
    state: PlanState,
    exclusive: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onActivate: () -> Unit,
) {
    val active = state == PlanState.ACTIVE
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (active) CoreMaxColors.Success.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (active) CoreMaxColors.Success else MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val marker = when {
                    !exclusive -> ""
                    active -> "◉  "
                    else -> "○  "
                }
                Text(
                    marker + shortTitle(option.plan.title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                when {
                    !option.plan.available -> StatusChip("Indisponível", StatusKind.UNAVAILABLE)
                    option.lastRunAt != null -> StatusChip("Executado", StatusKind.OK)
                    state == PlanState.ACTIVE -> StatusChip("Ativo", StatusKind.OK)
                    state == PlanState.PARTIAL -> StatusChip("Parcial", StatusKind.WARNING)
                    else -> StatusChip("Inativo", StatusKind.PENDING)
                }
            }
            BodyText(option.plan.expectedBenefit)
            option.lastRunAt?.let {
                BodyText("Última execução: ${dateFormatter.format(Instant.ofEpochMilli(it))}", secondary = false)
            }
            if (state == PlanState.PARTIAL) {
                BodyText("Parte dos valores está aplicada. Toque em Ativar para completar.")
            }
            val ephemeral = option.actions.isEmpty()
            when {
                !option.plan.available ->
                    BodyText(option.plan.unavailableReason ?: "Indisponível neste aparelho.")
                ephemeral ->
                    PrimaryButton(
                        if (option.lastRunAt != null) "Executar de novo" else "Executar agora",
                        onActivate,
                        enabled = enabled,
                        busy = busy,
                    )
                !active ->
                    PrimaryButton("Ativar", onActivate, enabled = enabled, busy = busy)
            }
        }
    }
}

/** Título curto para a linha da opção. */
private fun shortTitle(title: String): String =
    title.removePrefix("Taxa de atualização ").replaceFirstChar { it.uppercase() }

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
