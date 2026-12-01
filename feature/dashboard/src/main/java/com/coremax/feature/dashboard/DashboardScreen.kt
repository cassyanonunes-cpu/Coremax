package com.coremax.feature.dashboard

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel

/**
 * Dashboard da Etapa 1. Mostra apenas dados reais:
 * identificação básica lida de android.os.Build e o total de registros no journal.
 * A coleta completa de hardware (Device Intelligence Engine) chega na Etapa 2.
 */
@Composable
fun DashboardScreen(registeredChanges: Int, modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Dashboard",
        subtitle = "Estado real do aparelho, lido diretamente das APIs do Android.",
        modifier = modifier,
    ) {
        TechPanel(title = "Dispositivo") {
            MetricRow("Fabricante", Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
            MetricRow("Marca", Build.BRAND)
            MetricRow("Modelo", Build.MODEL)
            MetricRow("Codinome", Build.DEVICE)
            MetricRow("SoC", socDescription())
            MetricRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            MetricRow("Patch de segurança", Build.VERSION.SECURITY_PATCH)
            MetricRow("Build", Build.DISPLAY)
        }

        TechPanel(title = "Acesso avançado") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Shizuku", style = MaterialTheme.typography.titleMedium)
                StatusChip("Não verificado", StatusKind.PENDING)
            }
            Text(
                "A detecção e a autorização do Shizuku chegam na Etapa 4. Até lá, o COREMAX não altera nenhuma configuração do sistema.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        TechPanel(title = "Alterações registradas") {
            MetricRow("Registros no histórico", registeredChanges.toString())
            Text(
                if (registeredChanges == 0) {
                    "Nenhuma otimização foi aplicada neste aparelho."
                } else {
                    "Consulte o Histórico para ver o estado original e o resultado de cada alteração."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun socDescription(): String {
    val manufacturer = Build.SOC_MANUFACTURER
    val model = Build.SOC_MODEL
    val known = listOf(manufacturer, model).filter { it.isNotBlank() && it != Build.UNKNOWN }
    return if (known.isEmpty()) "Não informado pelo sistema" else known.joinToString(" ")
}
