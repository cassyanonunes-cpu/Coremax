package com.coremax.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.device.LiveSnapshot
import com.coremax.core.device.ProcessUsage
import com.coremax.engine.BottleneckAnalyzer
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.Finding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DiagnosticsState(
    val snapshot: LiveSnapshot? = null,
    val findings: List<Finding> = emptyList(),
    val animationScales: List<Float> = emptyList(),
    val capabilities: Capabilities = Capabilities.NONE,
    val topProcesses: List<ProcessUsage>? = null,
    val loadingProcesses: Boolean = false,
)

class DiagnosticsViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(DiagnosticsState())
    val state: StateFlow<DiagnosticsState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                val snap = engine.sampler.sample()
                val scales = engine.animationScales()
                val device = engine.device.value
                _state.update {
                    it.copy(
                        snapshot = snap,
                        animationScales = scales,
                        capabilities = engine.capabilities.value,
                        findings = device?.let { d -> BottleneckAnalyzer.analyze(d, snap, scales) }.orEmpty(),
                    )
                }
                delay(2_000)
            }
        }
        loadProcesses()
    }

    fun loadProcesses() {
        viewModelScope.launch {
            _state.update { it.copy(loadingProcesses = true) }
            val list = engine.sampler.topProcesses()
            _state.update { it.copy(topProcesses = list, loadingProcesses = false) }
        }
    }
}
