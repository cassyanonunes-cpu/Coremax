package com.coremax.feature.cpumemory

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StagePlaceholder
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel

@Composable
fun CpuMemoryScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "CPU e memória",
        subtitle = "Comportamento dos núcleos, processos e pressão de memória.",
        modifier = modifier,
    ) {
        StagePlaceholder(
            stage = 3,
            planned = listOf(
                "Frequências observáveis por núcleo (somente leitura)",
                "Processos com maior consumo",
                "Análise de pressão de memória",
                "Apps desnecessários em segundo plano",
                "Configurações que prejudicam a fluidez",
            ),
        )
        TechPanel(title = "Limitação permanente") {
            StatusChip("Exige root", StatusKind.UNAVAILABLE)
            Text(
                "Governador, frequência e voltagem da CPU só podem ser alterados com root. O COREMAX não oferece esses controles e não simula esse tipo de ajuste.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
