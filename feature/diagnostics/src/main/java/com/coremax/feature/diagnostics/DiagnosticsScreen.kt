package com.coremax.feature.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StagePlaceholder

@Composable
fun DiagnosticsScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Diagnóstico",
        subtitle = "Central de monitoramento e identificação de gargalos.",
        modifier = modifier,
    ) {
        StagePlaceholder(
            stage = 3,
            planned = listOf(
                "Uso de CPU por núcleo (via Shizuku quando disponível)",
                "Consumo e pressão de memória (PSI, quando acessível)",
                "Estado térmico e margem térmica (PowerManager)",
                "Temperaturas por sensor, quando o SELinux permitir",
                "Taxa de atualização atual e modos suportados",
                "Atividade em segundo plano e apps com maior consumo",
                "Indicação de tempo real × amostragem periódica",
                "Limitações detectadas neste aparelho",
            ),
        )
    }
}
