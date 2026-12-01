package com.coremax.feature.apps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coremax.core.designsystem.StatusKind
import com.coremax.engine.AppRepository
import com.coremax.engine.AppRuntimeState
import com.coremax.engine.ApplyOutcome
import com.coremax.engine.Capabilities
import com.coremax.engine.CoreMaxEngine
import com.coremax.engine.InstalledApp
import com.coremax.engine.LaunchMeasurement
import com.coremax.engine.StandbyBucketLevel
import com.coremax.engine.SystemAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppFilter(val label: String) { USER("Instalados"), SYSTEM("Sistema"), ALL("Todos") }

data class AppsState(
    val loading: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val filter: AppFilter = AppFilter.USER,
    val query: String = "",
    val selected: InstalledApp? = null,
    val runtime: AppRuntimeState? = null,
    val busy: String? = null,
    val launchBefore: LaunchMeasurement? = null,
    val launchAfter: LaunchMeasurement? = null,
    val message: Pair<String, StatusKind>? = null,
    val capabilities: Capabilities = Capabilities.NONE,
) {
    val visible: List<InstalledApp>
        get() = apps.filter {
            when (filter) {
                AppFilter.USER -> !it.isSystem || it.isUpdatedSystem
                AppFilter.SYSTEM -> it.isSystem
                AppFilter.ALL -> true
            }
        }.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
}

class AppsViewModel(private val engine: CoreMaxEngine) : ViewModel() {

    private val _state = MutableStateFlow(AppsState())
    val state: StateFlow<AppsState> = _state.asStateFlow()

    init {
        reload()
        viewModelScope.launch {
            engine.capabilities.collect { caps -> _state.update { it.copy(capabilities = caps) } }
        }
    }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val apps = engine.apps.installedApps()
            _state.update { s ->
                s.copy(
                    loading = false,
                    apps = apps,
                    selected = s.selected?.let { sel -> apps.firstOrNull { it.packageName == sel.packageName } },
                )
            }
        }
    }

    fun setFilter(filter: AppFilter) = _state.update { it.copy(filter = filter) }
    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    fun select(app: InstalledApp?) {
        _state.update { it.copy(selected = app, runtime = null, launchBefore = null, launchAfter = null, message = null) }
        if (app != null && engine.shell.isReady) refreshRuntime(app)
    }

    private fun refreshRuntime(app: InstalledApp) {
        viewModelScope.launch {
            val runtime = engine.apps.runtimeState(app.packageName)
            _state.update { if (it.selected?.packageName == app.packageName) it.copy(runtime = runtime) else it }
        }
    }

    fun restrictBackground(app: InstalledApp) = runAction(
        app, "background", "Restringir segundo plano",
        SystemAction.SetAppOp(app.packageName, AppRepository.OP_RUN_ANY_IN_BACKGROUND, "ignore"),
    )

    fun restrictedBucket(app: InstalledApp) = runAction(
        app, "bucket", "Bucket restrito",
        SystemAction.SetStandbyBucket(app.packageName, StandbyBucketLevel.RESTRICTED),
    )

    fun compile(app: InstalledApp) = runAction(
        app, "compile", "Compilação AOT (speed-profile)",
        SystemAction.CompilePackage(app.packageName, "speed-profile"),
    )

    fun disable(app: InstalledApp) = runAction(
        app, "disable", "Desativar app",
        SystemAction.SetPackageEnabled(app.packageName, enabled = false),
    )

    private fun runAction(app: InstalledApp, optimizationSuffix: String, label: String, action: SystemAction) {
        if (_state.value.busy != null) return
        if (app.protectionReason != null) {
            _state.update { it.copy(message = "Bloqueado: ${app.protectionReason}" to StatusKind.UNAVAILABLE) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = optimizationSuffix, message = null) }
            val outcome = engine.executor.apply(engine.newSessionId(), "app.$optimizationSuffix", null, action)
            val message = when (outcome) {
                is ApplyOutcome.Verified -> "$label: aplicado e verificado. Pode ser desfeito no Histórico." to StatusKind.OK
                ApplyOutcome.AlreadyInState -> "$label: o app já estava nesse estado. Nada foi alterado." to StatusKind.PENDING
                is ApplyOutcome.NotExecuted -> "$label: não executado. ${outcome.reason}" to StatusKind.UNAVAILABLE
                is ApplyOutcome.Failed -> "$label: falhou. ${outcome.reason}" to StatusKind.UNAVAILABLE
            }
            _state.update { it.copy(busy = null, message = message) }
            refreshRuntime(app)
            if (action is SystemAction.SetPackageEnabled) reload()
        }
    }

    /** Mede o tempo de abertura a frio (3 execuções). A primeira medição vira a referência "antes". */
    fun measureLaunch(app: InstalledApp) {
        val component = app.launchComponent ?: return
        if (_state.value.busy != null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = "launch", message = null) }
            val m = engine.benchmarks.measureColdLaunch(component, engine.returnComponent)
            _state.update {
                if (it.launchBefore == null) it.copy(busy = null, launchBefore = m) else it.copy(busy = null, launchAfter = m)
            }
        }
    }
}
