package com.coremax.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreMaxColors
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.device.Vendor
import com.coremax.core.privileged.PrivilegedStatus
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.SetupAction
import com.coremax.engine.SetupStep
import com.coremax.engine.StepState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SetupState(
    val vendor: Vendor = Vendor.OTHER,
    val deviceName: String = "",
    val steps: List<SetupStep> = emptyList(),
    val completed: Boolean = false,
)

class SetupViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val signals = MutableStateFlow(engine.setup.signals())

    val state: StateFlow<SetupState> = combine(
        engine.device,
        engine.shell.status,
        engine.capabilities,
        signals,
    ) { device, status, caps, sig ->
        val vendor = device?.vendor ?: Vendor.OTHER
        val steps = engine.setup.steps(vendor, sig, status, caps)
        SetupState(
            vendor = vendor,
            deviceName = device?.displayName.orEmpty(),
            steps = steps,
            completed = steps.all { it.state == StepState.DONE },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SetupState())

    /** Chamado ao voltar para o app: o usuário pode ter mudado algo nas configurações. */
    fun refresh() {
        signals.value = engine.setup.signals()
        engine.shell.refresh()
        if (engine.shell.status.value is PrivilegedStatus.Ready) {
            viewModelScope.launch { engine.refreshCapabilities() }
        }
    }

    fun requestPermission() = engine.shell.requestPermission()

    fun recheck() {
        refresh()
        viewModelScope.launch { engine.refreshCapabilities() }
    }
}

@Composable
fun SetupScreen(viewModel: SetupViewModel, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showHelp by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    CoreScreen(
        title = "Modo avançado",
        subtitle = "Passo a passo para ${state.deviceName.ifBlank { "este aparelho" }}. Cada passo é marcado sozinho quando o COREMAX detecta que foi feito.",
        modifier = modifier,
    ) {
        if (state.completed) {
            MessageBanner("Modo avançado ativo. Perfis, otimizações automáticas e medições estão liberados.", StatusKind.OK)
            PrimaryButton("Concluir", onDone)
        } else {
            val done = state.steps.count { it.state == StepState.DONE }
            MetricRow("Progresso", "$done de ${state.steps.size}")
        }

        state.steps.forEach { step ->
            StepCard(step) { action ->
                when (action) {
                    is SetupAction.OpenSettings -> SystemIntents.openSettings(context, action.action)
                    SetupAction.InstallShizuku -> SystemIntents.installShizuku(context)
                    SetupAction.OpenShizuku -> SystemIntents.openShizuku(context)
                    SetupAction.RequestPermission -> viewModel.requestPermission()
                    SetupAction.Recheck -> viewModel.recheck()
                }
            }
        }

        TechPanel(title = "Problemas comuns") {
            if (!showHelp) {
                SecondaryButton("Mostrar soluções", { showHelp = true })
            } else {
                HelpItem(
                    "Erro de certificado (CERTIFICATE_UNKNOWN) ao iniciar",
                    "O pareamento foi perdido. Em Depuração sem fio › Dispositivos pareados, remova \"shizuku\" e pareie de novo.",
                )
                HelpItem(
                    "O código de pareamento não é aceito",
                    "Deixe a tela \"Parear dispositivo com código\" aberta enquanto digita o código na notificação do Shizuku. Se sair dela, o código expira.",
                )
                HelpItem(
                    "Fica parado em \"Waiting for service\"",
                    "O sistema está encerrando o Shizuku. Em Configurações › Apps › Shizuku, deixe a bateria \"Sem restrições\" e inicie de novo.",
                )
                if (state.vendor == Vendor.XIAOMI) {
                    HelpItem(
                        "Aviso \"o fabricante restringiu as permissões ADB\"",
                        "Ative \"Depuração USB (configurações de segurança)\" e toque em \"Começar\" no Shizuku de novo.",
                    )
                }
                HelpItem(
                    "Prefere usar um computador",
                    "Com o cabo USB e a Depuração USB ativa, rode no PC:\nadb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh",
                )
            }
        }
    }
}

@Composable
private fun StepCard(step: SetupStep, onAction: (SetupAction) -> Unit) {
    TechPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val color = when (step.state) {
                StepState.DONE -> CoreMaxColors.Success
                StepState.CURRENT -> CoreMaxColors.Cyan
                StepState.PENDING -> CoreMaxColors.Muted
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (step.state == StepState.DONE) "✓" else step.number.toString(),
                    color = color,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                step.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (step.state == StepState.PENDING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (step.state == StepState.CURRENT) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                step.instructions.forEach { BodyText("• $it", secondary = false) }
            }
            val label = step.actionLabel
            val action = step.action
            if (label != null && action != null) {
                PrimaryButton(label, { onAction(action) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun HelpItem(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    BodyText(text)
}
