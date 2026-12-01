package com.coremax.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.LiveSnapshot
import com.coremax.core.model.Reversibility
import com.coremax.core.privileged.PrivilegedStatus
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.OptimizationExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DashboardState(
    val device: DeviceProfile? = null,
    val status: PrivilegedStatus = PrivilegedStatus.NotRunning,
    val capabilities: Capabilities = Capabilities.NONE,
    val activeChanges: Int = 0,
    val snapshot: LiveSnapshot? = null,
)

class DashboardViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val snapshot = MutableStateFlow<LiveSnapshot?>(null)

    val state: StateFlow<DashboardState> = combine(
        engine.device,
        engine.shell.status,
        engine.capabilities,
        engine.journal.observeAll(),
        snapshot,
    ) { device, status, caps, records, snap ->
        DashboardState(
            device = device,
            status = status,
            capabilities = caps,
            activeChanges = records.count {
                it.status in OptimizationExecutor.RESTORABLE_STATUSES && it.reversibility != Reversibility.EPHEMERAL
            },
            snapshot = snap,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    init {
        viewModelScope.launch {
            while (isActive) {
                snapshot.value = engine.sampler.sample()
                delay(3_000)
            }
        }
    }

    fun requestPermission() = engine.shell.requestPermission()

    fun refresh() {
        engine.shell.refresh()
        viewModelScope.launch { engine.refreshCapabilities() }
    }
}
