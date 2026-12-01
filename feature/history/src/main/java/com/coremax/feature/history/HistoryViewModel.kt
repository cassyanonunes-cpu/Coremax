package com.coremax.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.database.ChangeJournal
import com.coremax.core.model.ChangeRecord
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HistoryViewModel(journal: ChangeJournal) : ViewModel() {

    /** null enquanto o banco ainda não respondeu; lista vazia quando não há registros. */
    val records: StateFlow<List<ChangeRecord>?> = journal.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )
}
