package com.coremax.feature.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.ConfirmDialog
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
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
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var confirmAll by remember { mutableStateOf(false) }

    CoreScreen(
        title = "Histórico",
        subtitle = "Cada alteração guarda o estado original, o valor aplicado e o resultado da verificação.",
        modifier = modifier,
    ) {
        ui.message?.let { (text, kind) -> MessageBanner(text, kind) }

        val list = records
        if (list == null) {
            BodyText("Carregando…")
        } else if (list.isEmpty()) {
            TechPanel(title = "Sem registros") {
                BodyText("Nenhuma alteração foi feita pelo COREMAX neste aparelho.")
            }
        } else {
            val activeCount = list.count { viewModel.isActive(it) && it.reversibility != Reversibility.EPHEMERAL }
            TechPanel(title = "Restauração completa") {
                MetricRow("Alterações em vigor", activeCount.toString())
                BodyText("Desfaz todas as alterações ativas, da mais recente para a mais antiga, e verifica cada uma.")
                PrimaryButton(
                    text = "Restaurar tudo",
                    onClick = { confirmAll = true },
                    enabled = activeCount > 0 && ui.busyId == null,
                    busy = ui.restoringAll,
                )
            }
            list.forEach { record ->
                ChangeRecordPanel(
                    record = record,
                    canRestore = viewModel.isActive(record) &&
                        (record.reversibility == Reversibility.FULL || record.reversibility == Reversibility.PARTIAL),
                    busy = ui.busyId == record.id,
                    enabled = ui.busyId == null && !ui.restoringAll,
                    onRestore = { viewModel.restore(record) },
                )
            }
        }
    }

    if (confirmAll) {
        ConfirmDialog(
            title = "Restaurar tudo?",
            message = "Todas as alterações ativas do COREMAX serão desfeitas e verificadas.",
            confirmText = "Restaurar",
            onConfirm = {
                confirmAll = false
                viewModel.restoreAll()
            },
            onDismiss = { confirmAll = false },
        )
    }
}

@Composable
private fun ChangeRecordPanel(
    record: ChangeRecord,
    canRestore: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onRestore: () -> Unit,
) {
    TechPanel(title = record.optimizationId) {
        StatusChip(record.status.label(), record.status.kind())
        MetricRow("Alvo", record.target)
        MetricRow("Original", if (record.originalExisted) record.originalValue ?: "(vazio)" else "(não definido)")
        MetricRow("Desejado", record.desiredValue ?: "—")
        MetricRow("Observado", record.observedValue ?: "—")
        MetricRow("Reversão", record.reversibility.label())
        record.profile?.let { MetricRow("Perfil", it.displayName) }
        MetricRow("Data", dateFormatter.format(Instant.ofEpochMilli(record.createdAt)))
        record.errorMessage?.let { BodyText(it, secondary = false) }
        if (canRestore) {
            if (busy) {
                PrimaryButton("Restaurando", onRestore, busy = true)
            } else {
                SecondaryButton("Restaurar", onRestore, enabled = enabled)
            }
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
    Reversibility.PARTIAL -> "Parcial (volta ao estado de instalação)"
    Reversibility.EPHEMERAL -> "Efêmera (sem estado a restaurar)"
    Reversibility.NONE -> "Irreversível"
}
