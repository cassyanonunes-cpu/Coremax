package com.coremax.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.StatusKind
import com.coremax.core.model.ChangeRecord
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.OptimizationExecutor
import com.coremax.engine.RestoreOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    val busyId: Long? = null,
    val restoringAll: Boolean = false,
    val message: Pair<String, StatusKind>? = null,
)

class HistoryViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    /** null enquanto o banco ainda não respondeu; lista vazia quando não há registros. */
    val records: StateFlow<List<ChangeRecord>?> = engine.journal.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _ui = MutableStateFlow(HistoryUiState())
    val ui: StateFlow<HistoryUiState> = _ui.asStateFlow()

    fun isActive(record: ChangeRecord): Boolean =
        record.status in OptimizationExecutor.RESTORABLE_STATUSES

    fun restore(record: ChangeRecord) {
        if (_ui.value.busyId != null || _ui.value.restoringAll) return
        viewModelScope.launch {
            _ui.update { it.copy(busyId = record.id, message = null) }
            val message = when (val outcome = engine.executor.restore(record)) {
                RestoreOutcome.Restored -> "Restaurado e verificado: ${record.target}." to StatusKind.OK
                is RestoreOutcome.NotRestorable -> outcome.reason to StatusKind.WARNING
                is RestoreOutcome.Failed -> "Falha ao restaurar: ${outcome.reason}" to StatusKind.UNAVAILABLE
            }
            _ui.update { it.copy(busyId = null, message = message) }
        }
    }

    fun restoreAll() {
        if (_ui.value.busyId != null || _ui.value.restoringAll) return
        viewModelScope.launch {
            _ui.update { it.copy(restoringAll = true, message = null) }
            val results = engine.executor.restoreAll()
            val ok = results.count { it.second is RestoreOutcome.Restored }
            val failures = results.filter { it.second !is RestoreOutcome.Restored }
            val text = if (results.isEmpty()) {
                "Nenhuma alteração ativa para restaurar."
            } else {
                buildString {
                    append("$ok de ${results.size} alteração(ões) restaurada(s).")
                    failures.forEach { (rec, outcome) ->
                        val reason = when (outcome) {
                            is RestoreOutcome.Failed -> outcome.reason
                            is RestoreOutcome.NotRestorable -> outcome.reason
                            RestoreOutcome.Restored -> ""
                        }
                        append("\n• ${rec.target}: $reason")
                    }
                }
            }
            _ui.update {
                it.copy(restoringAll = false, message = text to if (failures.isEmpty()) StatusKind.OK else StatusKind.WARNING)
            }
        }
    }
}
