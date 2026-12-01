package com.coremax.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Cabeçalho fixo com a marca COREMAX. */
@Composable
fun CoreMaxHeader(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text("COREMAX", style = CoreMaxTextStyles.brand, color = MaterialTheme.colorScheme.primary)
        Text(
            "ANDROID PERFORMANCE ENGINE",
            style = CoreMaxTextStyles.brandSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Estrutura padrão de uma tela: título, subtítulo e conteúdo rolável. */
@Composable
fun CoreScreen(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

/** Painel técnico: superfície com borda fina e rótulo em ciano. */
@Composable
fun TechPanel(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (title != null) {
                Text(
                    title.uppercase(),
                    style = CoreMaxTextStyles.panelLabel,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            content()
        }
    }
}

/** Linha rótulo/valor. O valor usa fonte monoespaçada para leitura técnica. */
@Composable
fun MetricRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            value,
            style = CoreMaxTextStyles.metricValue,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

enum class StatusKind { OK, WARNING, UNAVAILABLE, PENDING }

@Composable
fun StatusChip(text: String, kind: StatusKind, modifier: Modifier = Modifier) {
    val color = when (kind) {
        StatusKind.OK -> CoreMaxColors.Success
        StatusKind.WARNING -> CoreMaxColors.Warning
        StatusKind.UNAVAILABLE -> CoreMaxColors.Danger
        StatusKind.PENDING -> CoreMaxColors.Muted
    }
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text.uppercase(), color = color, style = CoreMaxTextStyles.chip)
    }
}

/**
 * Painel para módulos ainda não implementados.
 * Deixa claro que nenhuma operação é executada, conforme a regra
 * "não criar funcionalidades fictícias" do brief.
 */
@Composable
fun StagePlaceholder(stage: Int, planned: List<String>, modifier: Modifier = Modifier) {
    TechPanel(title = "Status do módulo", modifier = modifier) {
        StatusChip("Etapa $stage · em desenvolvimento", StatusKind.PENDING)
        Text(
            "Esta tela ainda não executa nenhuma operação. Estas funções serão implementadas e validadas na Etapa $stage:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        planned.forEach { item ->
            Text(
                "•  $item",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0D11)
@Composable
private fun ComponentsPreview() {
    CoreMaxTheme {
        CoreScreen(title = "Preview", subtitle = "Componentes do design system") {
            TechPanel(title = "Dispositivo") {
                MetricRow("Modelo", "POCO F7")
                MetricRow("Android", "15 (API 35)")
                StatusChip("Disponível", StatusKind.OK)
            }
            StagePlaceholder(stage = 3, planned = listOf("Uso de CPU", "Pressão de memória"))
        }
    }
}
