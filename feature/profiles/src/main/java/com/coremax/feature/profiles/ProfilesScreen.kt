package com.coremax.feature.profiles

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.model.PerformanceProfile

private fun PerformanceProfile.goal(): String = when (this) {
    PerformanceProfile.EXTREME_PERFORMANCE ->
        "Prioriza fluidez e resposta do sistema, com todas as otimizações seguras e compatíveis."
    PerformanceProfile.GAMING ->
        "Prioriza estabilidade gráfica e redução de interferências durante jogos."
    PerformanceProfile.BALANCED ->
        "Equilibra desempenho, temperatura e autonomia."
    PerformanceProfile.EFFICIENCY ->
        "Prioriza autonomia, reduzindo atividades desnecessárias."
}

@Composable
fun ProfilesScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Perfis",
        subtitle = "Cada perfil será montado com otimizações compatíveis com este aparelho.",
        modifier = modifier,
    ) {
        PerformanceProfile.entries.forEach { profile ->
            TechPanel(title = profile.displayName) {
                Text(
                    profile.goal(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StatusChip("Indisponível até a Etapa 6", StatusKind.PENDING)
            }
        }
    }
}
