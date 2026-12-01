package com.coremax.engine

import android.content.Context
import android.provider.Settings
import com.coremax.core.database.ChangeJournal
import com.coremax.core.device.DeviceInspector
import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.LiveSampler
import com.coremax.core.privileged.PrivilegedShell
import com.coremax.core.privileged.PrivilegedStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ponto único de acesso aos serviços do COREMAX para as telas. */
class CoreMaxEngine(
    context: Context,
    val shell: PrivilegedShell,
    val journal: ChangeJournal,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val inspector = DeviceInspector(appContext)
    val sampler = LiveSampler(appContext, shell)
    val access = SystemStateAccess(shell)
    val executor = OptimizationExecutor(shell, access, journal)
    val apps = AppRepository(appContext, access)
    val benchmarks = Benchmarks(shell)
    val assisted = AssistedAdvisor(appContext)
    val setup = SetupGuide(appContext)
    private val probe = CapabilityProbe(shell)

    private val _device = MutableStateFlow<DeviceProfile?>(null)
    val device: StateFlow<DeviceProfile?> = _device.asStateFlow()

    private val _capabilities = MutableStateFlow(Capabilities.NONE)
    val capabilities: StateFlow<Capabilities> = _capabilities.asStateFlow()

    /** Componente para voltar ao COREMAX depois de uma medição que abre outro app. */
    val returnComponent: String? = appContext.packageManager
        .getLaunchIntentForPackage(appContext.packageName)?.component?.flattenToShortString()

    fun start() {
        scope.launch {
            val profile = withContext(Dispatchers.IO) { inspector.inspect() }
            _device.value = profile
            shell.status
                .map { it is PrivilegedStatus.Ready }
                .distinctUntilChanged()
                .collect { ready ->
                    if (ready) {
                        _capabilities.value = probe.probe(profile)
                        executor.reconcilePending()
                    } else {
                        _capabilities.value = Capabilities.NONE.copy(
                            supportsHighRefresh = (profile.display?.maxHz ?: 60f) > 61f,
                        )
                    }
                }
        }
    }

    suspend fun refreshCapabilities() {
        val profile = _device.value ?: withContext(Dispatchers.IO) { inspector.inspect() }.also { _device.value = it }
        _capabilities.value = probe.probe(profile)
    }

    /** Escalas de animação atuais (leitura pública, não exige Shizuku). */
    fun animationScales(): List<Float> {
        val cr = appContext.contentResolver
        return listOf(
            Settings.Global.WINDOW_ANIMATION_SCALE,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            Settings.Global.ANIMATOR_DURATION_SCALE,
        ).map { Settings.Global.getFloat(cr, it, 1f) }
    }

    /** Taxa de atualização real da tela neste instante (Display.getRefreshRate). */
    fun currentRefreshHz(): Float? = DeviceInspector.readDisplay(appContext)?.currentHz

    /** Lê o valor atual de uma chave de configuração via Shizuku (para exibição). */
    suspend fun readSetting(namespace: SettingsNamespace, key: String): String? =
        access.read(TargetRef.Setting(namespace, key)).getOrNull()?.value

    fun newSessionId(): String = java.util.UUID.randomUUID().toString()
}
