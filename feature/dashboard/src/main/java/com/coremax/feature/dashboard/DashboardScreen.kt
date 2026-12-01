package com.coremax.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.designsystem.UsageBar
import com.coremax.core.designsystem.formatBytes
import com.coremax.core.designsystem.formatMhz
import com.coremax.core.device.DeviceProfile
import com.coremax.core.privileged.PrivilegedStatus
import com.coremax.engine.Capabilities

@Composable
fun DashboardScreen(viewModel: DashboardViewModel, onOpenSetup: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    CoreScreen(
        title = "Dashboard",
        subtitle = "Estado real do aparelho e das otimizações aplicadas.",
        modifier = modifier,
    ) {
        AccessPanel(
            status = state.status,
            capabilities = state.capabilities,
            onOpenSetup = onOpenSetup,
            onRefresh = viewModel::refresh,
        )

        TechPanel(title = "Otimizações em vigor") {
            MetricRow("Alterações ativas", state.activeChanges.toString())
            BodyText(
                if (state.activeChanges == 0) {
                    "Nenhuma alteração do COREMAX está em vigor neste momento."
                } else {
                    "Cada uma pode ser restaurada no Histórico, individualmente ou todas de uma vez."
                },
            )
        }

        state.snapshot?.let { snap ->
            TechPanel(title = "Agora") {
                UsageBar(
                    "RAM em uso",
                    snap.memory.usedFraction,
                    "${formatBytes(snap.memory.totalBytes - snap.memory.availableBytes)} / ${formatBytes(snap.memory.totalBytes)}",
                )
                MetricRow("Estado térmico", snap.thermal.statusLabel)
                snap.battery.tempC?.let { MetricRow("Bateria", "%.1f °C · %s%%".format(it, snap.battery.levelPercent ?: "—")) }
                snap.displayHz?.let { MetricRow("Taxa da tela agora", "${it.toInt()} Hz") }
            }
        }

        state.device?.let { DevicePanel(it) } ?: BodyText("Identificando o aparelho…")
    }
}

@Composable
private fun AccessPanel(
    status: PrivilegedStatus,
    capabilities: Capabilities,
    onOpenSetup: () -> Unit,
    onRefresh: () -> Unit,
) {
    val advanced = status is PrivilegedStatus.Ready
    TechPanel(title = "Modo de operação") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (advanced) "Modo avançado" else "Modo assistido", style = MaterialTheme.typography.titleMedium)
            if (status is PrivilegedStatus.Ready) {
                StatusChip("Ativo · ${status.identity}", StatusKind.OK)
            } else {
                StatusChip("Sem configuração", StatusKind.PENDING)
            }
        }

        if (!advanced) {
            BodyText(
                "O COREMAX está funcionando sem nenhuma configuração: diagnóstico completo e ajustes guiados na tela Otimizar, " +
                    "com verificação automática do resultado.",
            )
            BodyText(
                "O modo avançado aplica tudo com um toque (perfis, restrições por app, compilação e medições) e restaura sozinho. " +
                    "Exige uma configuração de cerca de 5 minutos, feita uma única vez.",
            )
            val label = when (status) {
                PrivilegedStatus.NotRunning -> "Iniciar modo avançado"
                is PrivilegedStatus.PermissionRequired -> "Concluir modo avançado"
                else -> "Ativar modo avançado"
            }
            PrimaryButton(label, onOpenSetup)
            if (status == PrivilegedStatus.NotRunning) {
                MessageBanner("Já configurado antes? Depois de reiniciar o celular, basta tocar em \"Começar\" no Shizuku.", StatusKind.PENDING)
            }
        } else {
            MetricRow("Versão do Shizuku", status.version.toString())
            CapabilityRow("Escrita em configurações", capabilities.settingsWrite)
            CapabilityRow("Controle de taxa de atualização", capabilities.refreshRateControl)
            CapabilityRow("Restrição de segundo plano", capabilities.appOps && capabilities.standbyBuckets)
            CapabilityRow("Ativar/desativar pacotes", capabilities.packageToggle)
            CapabilityRow("Compilação AOT (ART)", capabilities.compilation)
            CapabilityRow("Pressão de memória (PSI)", capabilities.memoryPressure)
            capabilities.notes.forEach { MessageBanner(it, StatusKind.WARNING) }
            if (!capabilities.settingsWrite) PrimaryButton("Corrigir permissões", onOpenSetup)
            SecondaryButton("Testar compatibilidade novamente", onRefresh)
        }
    }
}

@Composable
private fun CapabilityRow(label: String, available: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BodyText(label)
        StatusChip(if (available) "Disponível" else "Indisponível", if (available) StatusKind.OK else StatusKind.UNAVAILABLE)
    }
}

@Composable
private fun DevicePanel(device: DeviceProfile) {
    TechPanel(title = "Dispositivo") {
        MetricRow("Aparelho", device.displayName)
        MetricRow("Fabricante", "${device.manufacturer} (${device.vendor.label})")
        MetricRow("Modelo / codinome", "${device.model} · ${device.device}")
        MetricRow("Interface", listOfNotNull(device.romName, device.romVersion).joinToString(" "))
        MetricRow("Android", "${device.androidRelease} (API ${device.sdkInt}) · patch ${device.securityPatch}")
        MetricRow("SoC", listOfNotNull(device.socManufacturer, device.socModel, device.boardPlatform).joinToString(" · ").ifBlank { "Não informado" })
        MetricRow("GPU", device.gpu ?: "Não informada")
        MetricRow("Arquitetura", device.abis.firstOrNull() ?: "—")
        MetricRow("Núcleos", device.cores.size.toString())
        device.clusters.forEach { cluster ->
            MetricRow(
                "  Cluster ${cluster.coreIndexes.first()}–${cluster.coreIndexes.last()}",
                "${cluster.coreIndexes.size}× até ${formatMhz(cluster.maxKhz)}",
            )
        }
        MetricRow("RAM", formatBytes(device.totalRamBytes))
        MetricRow("Armazenamento", "${formatBytes(device.storageFreeBytes)} livres de ${formatBytes(device.storageTotalBytes)}")
        device.display?.let { d ->
            MetricRow("Tela", "${d.widthPx}×${d.heightPx} · ${d.densityDpi} dpi")
            MetricRow("Taxas suportadas", d.supportedHz.joinToString(" / ") { "${it.toInt()} Hz" })
        }
    }
}
