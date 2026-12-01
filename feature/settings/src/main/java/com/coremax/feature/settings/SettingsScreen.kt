package com.coremax.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.TechPanel

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) { appVersion(context) }

    CoreScreen(title = "Configurações", modifier = modifier) {
        TechPanel(title = "Sobre") {
            MetricRow("Aplicativo", "COREMAX")
            MetricRow("Versão", version)
            MetricRow("Pacote", context.packageName)
        }
        TechPanel(title = "Princípios") {
            listOf(
                "Não exige root.",
                "Não simula otimizações nem pontuações.",
                "Toda alteração registra o estado original antes de ser executada.",
                "Só declara uma alteração restaurável quando o estado original foi coletado.",
                "Serviços essenciais nunca são desativados automaticamente.",
            ).forEach { line ->
                Text(
                    "•  $line",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

// A sobrecarga com PackageInfoFlags só existe a partir da API 33; o minSdk é 31.
@Suppress("DEPRECATION")
private fun appVersion(context: Context): String = try {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    "${info.versionName ?: "?"} (${info.longVersionCode})"
} catch (e: PackageManager.NameNotFoundException) {
    "Indisponível"
}
