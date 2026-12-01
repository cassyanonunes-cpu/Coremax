package com.coremax.feature.gaming

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StagePlaceholder
import com.coremax.core.designsystem.TechPanel

@Composable
fun GamingScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Gaming",
        subtitle = "Estabilidade de frames, interferências e comportamento térmico.",
        modifier = modifier,
    ) {
        StagePlaceholder(
            stage = 6,
            planned = listOf(
                "Medição de jank e tempos de frame (gfxinfo framestats)",
                "Game Mode do Android, quando o fabricante suportar",
                "Redução de interferências em segundo plano antes da sessão",
                "Monitoramento térmico durante a sessão",
                "Avaliação da taxa de atualização usada pelo jogo",
            ),
        )
        TechPanel(title = "Compromissos") {
            Text(
                "O COREMAX só informa ganho de FPS quando houver medição antes/depois que o comprove. Mecanismos de proteção térmica nunca são desativados.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
