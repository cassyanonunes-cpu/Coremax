package com.coremax.feature.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coremax.core.designsystem.BodyText
import com.coremax.core.designsystem.ButtonRow
import com.coremax.core.designsystem.ConfirmDialog
import com.coremax.core.designsystem.CoreScreen
import com.coremax.core.designsystem.MessageBanner
import com.coremax.core.designsystem.MetricRow
import com.coremax.core.designsystem.PrimaryButton
import com.coremax.core.designsystem.SecondaryButton
import com.coremax.core.designsystem.StatusChip
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.designsystem.TechPanel
import com.coremax.engine.InstalledApp
import com.coremax.engine.LaunchMeasurement

private const val MAX_LISTED = 150

@Composable
fun AppsScreen(viewModel: AppsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDisable by remember { mutableStateOf<InstalledApp?>(null) }

    CoreScreen(
        title = "Aplicativos",
        subtitle = "Restrições, compilação e medição por app. Componentes essenciais são protegidos.",
        modifier = modifier,
    ) {
        if (!state.capabilities.shellReady) {
            MessageBanner("Sem Shizuku, apenas a lista de apps está disponível.", StatusKind.WARNING)
        }

        state.selected?.let { app ->
            AppDetail(
                app = app,
                state = state,
                onClose = { viewModel.select(null) },
                onRestrictBackground = { viewModel.restrictBackground(app) },
                onRestrictedBucket = { viewModel.restrictedBucket(app) },
                onCompile = { viewModel.compile(app) },
                onDisable = { confirmDisable = app },
                onMeasure = { viewModel.measureLaunch(app) },
            )
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Buscar por nome ou pacote") },
        )
        ButtonRow {
            AppFilter.entries.forEach { f ->
                FilterChip(selected = state.filter == f, onClick = { viewModel.setFilter(f) }, label = { Text(f.label) })
            }
        }

        TechPanel(title = "Lista") {
            if (state.loading) {
                BodyText("Carregando apps…")
            } else {
                val visible = state.visible
                BodyText("${visible.size} app(s)" + if (visible.size > MAX_LISTED) " · mostrando os primeiros $MAX_LISTED, use a busca" else "")
                visible.take(MAX_LISTED).forEachIndexed { i, app ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.select(app) }
                            .padding(vertical = 8.dp),
                    ) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            buildString {
                                append(app.packageName)
                                if (!app.enabled) append(" · desativado")
                                if (app.protectionReason != null) append(" · protegido")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (i < visible.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }

    confirmDisable?.let { app ->
        ConfirmDialog(
            title = "Desativar ${app.label}?",
            message = buildString {
                append("O app deixa de abrir e de rodar em segundo plano até ser reativado. ")
                if (app.isSystem) append("É um app do sistema: desativar pode afetar funções do fabricante. ")
                append("A alteração fica registrada e pode ser desfeita no Histórico.")
            },
            confirmText = "Desativar",
            onConfirm = {
                confirmDisable = null
                viewModel.disable(app)
            },
            onDismiss = { confirmDisable = null },
        )
    }
}

@Composable
private fun AppDetail(
    app: InstalledApp,
    state: AppsState,
    onClose: () -> Unit,
    onRestrictBackground: () -> Unit,
    onRestrictedBucket: () -> Unit,
    onCompile: () -> Unit,
    onDisable: () -> Unit,
    onMeasure: () -> Unit,
) {
    val shell = state.capabilities.shellReady
    val idle = state.busy == null
    TechPanel(title = app.label) {
        MetricRow("Pacote", app.packageName)
        val type = when {
            app.isSystem && app.isUpdatedSystem -> "Sistema (atualizado)"
            app.isSystem -> "Sistema"
            else -> "Instalado pelo usuário"
        }
        MetricRow("Tipo", type)
        MetricRow("Estado", if (app.enabled) "Ativo" else "Desativado")
        state.runtime?.let { rt ->
            MetricRow("Segundo plano (appops)", rt.backgroundMode ?: "—")
            MetricRow("Standby bucket", rt.standbyBucket?.label ?: "—")
            MetricRow("Compilação ART", rt.compilerFilter ?: "—")
        } ?: if (shell) BodyText("Lendo estado…") else Unit

        app.protectionReason?.let { StatusChip("Protegido: $it", StatusKind.UNAVAILABLE) }
        state.message?.let { (text, kind) -> MessageBanner(text, kind) }

        if (shell && app.protectionReason == null) {
            ButtonRow {
                SecondaryButton("Restringir 2º plano", onRestrictBackground, enabled = idle)
                SecondaryButton("Bucket restrito", onRestrictedBucket, enabled = idle)
            }
            ButtonRow {
                SecondaryButton("Compilar (AOT)", onCompile, enabled = idle)
                if (app.enabled) SecondaryButton("Desativar", onDisable, enabled = idle)
            }
        }

        if (shell && app.launchComponent != null) {
            BodyText("Medição: abre o app 3 vezes a frio e usa o tempo informado pelo Android. Meça, aplique um ajuste (ex.: compilar) e meça de novo.")
            PrimaryButton(
                text = if (state.launchBefore == null) "Medir abertura (antes)" else "Medir abertura (depois)",
                onClick = onMeasure,
                enabled = idle,
                busy = state.busy == "launch",
            )
            state.launchBefore?.let { LaunchResult("Antes", it) }
            state.launchAfter?.let { LaunchResult("Depois", it) }
            val before = state.launchBefore?.medianMs
            val after = state.launchAfter?.medianMs
            if (before != null && after != null && before > 0) {
                val delta = (after - before) * 100f / before
                BodyText(
                    "Diferença da mediana: ${"%+.1f".format(delta)}%. Variações de até ~10% podem ser ruído (temperatura, cache, carga). " +
                        "Uma melhora após um ajuste indica correlação, não prova de causa.",
                    secondary = false,
                )
            }
        }

        if (state.busy == "compile") BodyText("Compilando… pode levar até alguns minutos em apps grandes.")
        SecondaryButton("Fechar", onClose)
    }
}

@Composable
private fun LaunchResult(label: String, m: LaunchMeasurement) {
    if (m.samplesMs.isEmpty()) {
        MetricRow(label, "sem medição válida (${m.failures} falha(s))")
    } else {
        MetricRow(label, "mediana ${m.medianMs} ms · min ${m.minMs} · máx ${m.maxMs} (${m.samplesMs.size} execuções)")
    }
}
