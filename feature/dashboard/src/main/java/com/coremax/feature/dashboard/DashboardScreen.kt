package com.coremax.feature.dashboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.ButtonRow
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
import com.coremax.core.device.Vendor
import com.coremax.core.privileged.PrivilegedStatus
import com.coremax.core.privileged.ShizukuShell
import com.coremax.engine.Capabilities

@Composable
fun DashboardScreen(viewModel: DashboardViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    CoreScreen(
        title = "Dashboard",
        subtitle = "Estado real do aparelho e das otimizações aplicadas.",
        modifier = modifier,
    ) {
        AccessPanel(
            status = state.status,
            capabilities = state.capabilities,
            vendor = state.device?.vendor,
            onRequestPermission = viewModel::requestPermission,
            onRefresh = viewModel::refresh,
            onOpenShizuku = { openShizuku(context) },
            onDownloadShizuku = { openUrl(context, "https://shizuku.rikka.app/download/") },
            onOpenDeveloperOptions = { openDeveloperOptions(context) },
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
    vendor: Vendor?,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenShizuku: () -> Unit,
    onDownloadShizuku: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
) {
    TechPanel(title = "Acesso avançado (Shizuku)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Shizuku", style = MaterialTheme.typography.titleMedium)
            when (status) {
                is PrivilegedStatus.Ready -> StatusChip("Ativo · ${status.identity}", StatusKind.OK)
                is PrivilegedStatus.PermissionRequired -> StatusChip("Aguardando autorização", StatusKind.WARNING)
                PrivilegedStatus.NotRunning -> StatusChip("Parado", StatusKind.WARNING)
                PrivilegedStatus.NotInstalled -> StatusChip("Não instalado", StatusKind.UNAVAILABLE)
                PrivilegedStatus.Unsupported -> StatusChip("Versão antiga", StatusKind.UNAVAILABLE)
            }
        }

        when (status) {
            PrivilegedStatus.NotInstalled -> {
                BodyText("O COREMAX usa o Shizuku para executar ajustes com permissão de ADB, sem root. Instale o app Shizuku para continuar.")
                ButtonRow { PrimaryButton("Baixar Shizuku", onDownloadShizuku) }
            }
            PrivilegedStatus.NotRunning -> {
                SetupSteps(vendor)
                ButtonRow {
                    PrimaryButton("Abrir Shizuku", onOpenShizuku)
                    SecondaryButton("Opções do desenv.", onOpenDeveloperOptions)
                }
                SecondaryButton("Verificar novamente", onRefresh)
            }
            PrivilegedStatus.Unsupported -> BodyText("Atualize o Shizuku para a versão 11 ou mais recente.")
            is PrivilegedStatus.PermissionRequired -> {
                if (status.permanentlyDenied) {
                    BodyText("A autorização foi negada permanentemente. Abra o Shizuku, vá em \"Apps autorizados\" e permita o COREMAX.")
                    ButtonRow { PrimaryButton("Abrir Shizuku", onOpenShizuku) }
                } else {
                    BodyText("O Shizuku está ativo. Autorize o COREMAX para liberar diagnósticos completos e otimizações.")
                    ButtonRow { PrimaryButton("Autorizar COREMAX", onRequestPermission) }
                }
            }
            is PrivilegedStatus.Ready -> {
                MetricRow("Identidade", status.identity)
                MetricRow("Versão do Shizuku", status.version.toString())
                CapabilityRow("Escrita em configurações", capabilities.settingsWrite)
                CapabilityRow("Controle de taxa de atualização", capabilities.refreshRateControl)
                CapabilityRow("Restrição de segundo plano", capabilities.appOps && capabilities.standbyBuckets)
                CapabilityRow("Ativar/desativar pacotes", capabilities.packageToggle)
                CapabilityRow("Compilação AOT (ART)", capabilities.compilation)
                CapabilityRow("Pressão de memória (PSI)", capabilities.memoryPressure)
                capabilities.notes.forEach { MessageBanner(it, StatusKind.WARNING) }
                SecondaryButton("Testar compatibilidade novamente", onRefresh)
            }
        }
    }
}

@Composable
private fun SetupSteps(vendor: Vendor?) {
    val steps = buildList {
        add("Conecte-se a uma rede Wi-Fi.")
        add("Em Opções do desenvolvedor, ative \"Depuração sem fio\".")
        if (vendor == Vendor.XIAOMI) {
            add("No HyperOS, ative também \"Depuração USB (configurações de segurança)\". Sem ela, o sistema bloqueia a gravação de configurações.")
        }
        add("No Shizuku, toque em \"Parear\" (Depuração sem fio) e digite o código mostrado em \"Parear dispositivo com código\".")
        add("Ainda no Shizuku, toque em \"Iniciar\".")
        add("Volte ao COREMAX e toque em \"Autorizar COREMAX\".")
        add("Após reiniciar o celular, repita apenas o passo \"Iniciar\". As otimizações já aplicadas continuam valendo.")
    }
    steps.forEachIndexed { i, step -> BodyText("${i + 1}. $step", secondary = false) }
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

private fun openShizuku(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)
    if (intent != null) context.startActivity(intent) else openUrl(context, "https://shizuku.rikka.app/download/")
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // Sem navegador: nada a fazer.
    }
}

private fun openDeveloperOptions(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
