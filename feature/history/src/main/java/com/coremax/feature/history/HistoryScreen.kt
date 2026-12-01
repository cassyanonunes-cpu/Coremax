package com.coremax.feature.history

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.core.model.ChangeRecord
import com.coremax.core.model.ChangeStatus
import com.coremax.core.model.Reversibility
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
fun HistoryScreen(viewModel: HistoryViewModel, modifier: Modifier = Modifier) {
    val records by viewModel.records.collectAsStateWithLifecycle()

    CoreScreen(
        title = "Histórico",
        subtitle = "Cada alteração guarda o estado original, o valor aplicado e o resultado da verificação.",
        modifier = modifier,
    ) {
        val list = records
        if (list == null) {
            Text(
                "Carregando…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (list.isEmpty()) {
            TechPanel(title = "Sem registros") {
                Text(
                    "Nenhuma alteração foi feita pelo COREMAX neste aparelho.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            list.forEach { record -> ChangeRecordPanel(record) }
        }
    }
}

@Composable
private fun ChangeRecordPanel(record: ChangeRecord) {
    TechPanel(title = record.optimizationId) {
        StatusChip(record.status.label(), record.status.kind())
        MetricRow("Alvo", record.target)
        MetricRow("Original", if (record.originalExisted) record.originalValue ?: "(vazio)" else "(não existia)")
        MetricRow("Desejado", record.desiredValue ?: "—")
        MetricRow("Observado", record.observedValue ?: "—")
        MetricRow("Reversão", record.reversibility.label())
        record.profile?.let { MetricRow("Perfil", it.displayName) }
        MetricRow("Data", dateFormatter.format(Instant.ofEpochMilli(record.createdAt)))
        record.errorMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun ChangeStatus.label(): String = when (this) {
    ChangeStatus.PENDING -> "Pendente"
    ChangeStatus.APPLIED -> "Aplicada (não verificada)"
    ChangeStatus.VERIFIED -> "Aplicada e verificada"
    ChangeStatus.FAILED -> "Falhou"
    ChangeStatus.RESTORED -> "Restaurada"
    ChangeStatus.RESTORE_FAILED -> "Falha na restauração"
}

private fun ChangeStatus.kind(): StatusKind = when (this) {
    ChangeStatus.VERIFIED, ChangeStatus.RESTORED -> StatusKind.OK
    ChangeStatus.PENDING, ChangeStatus.APPLIED -> StatusKind.WARNING
    ChangeStatus.FAILED, ChangeStatus.RESTORE_FAILED -> StatusKind.UNAVAILABLE
}

private fun Reversibility.label(): String = when (this) {
    Reversibility.FULL -> "Total"
    Reversibility.PARTIAL -> "Parcial"
    Reversibility.EPHEMERAL -> "Efêmera"
    Reversibility.NONE -> "Irreversível"
}
