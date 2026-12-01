package com.coremax.feature.apps

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StagePlaceholder

@Composable
fun AppsScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Aplicativos",
        subtitle = "Gerenciador avançado de apps e pacotes do sistema.",
        modifier = modifier,
    ) {
        StagePlaceholder(
            stage = 5,
            planned = listOf(
                "Lista de apps instalados (sistema × terceiros)",
                "Consumo e atividade, quando disponíveis",
                "Identificação de apps potencialmente dispensáveis",
                "Restrições seletivas de segundo plano",
                "Desativação de pacotes, sempre reversível",
                "Proteção de telefonia, autenticação, notificações, SystemUI e componentes do fabricante",
            ),
        )
    }
}
