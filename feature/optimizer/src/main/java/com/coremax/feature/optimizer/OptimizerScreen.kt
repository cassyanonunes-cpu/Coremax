package com.coremax.feature.optimizer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.StagePlaceholder

@Composable
fun OptimizerScreen(modifier: Modifier = Modifier) {
    CoreScreen(
        title = "Otimização",
        subtitle = "Plano de otimização personalizado, com verificação e restauração.",
        modifier = modifier,
    ) {
        StagePlaceholder(
            stage = 5,
            planned = listOf(
                "Escalas de animação (settings global)",
                "Taxa de atualização (chaves AOSP e adaptador Xiaomi/HyperOS)",
                "Restrição de segundo plano por app (appops / standby bucket)",
                "Compilação AOT de apps (cmd package compile)",
                "Desativação seletiva de pré-instalados, com lista de proteção",
                "Registro do estado original antes de cada alteração",
                "Verificação após aplicar e restauração individual",
            ),
        )
    }
}
