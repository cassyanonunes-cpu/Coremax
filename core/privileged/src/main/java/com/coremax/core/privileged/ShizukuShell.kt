package com.coremax.core.privileged

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * Integração com o Shizuku:
 * 1. Detecta se o app está instalado e se o serviço está ativo (binder).
 * 2. Verifica e solicita a autorização do COREMAX.
 * 3. Conecta o [ShellService] (UserService) e executa comandos por ele.
 */
class ShizukuShell(context: Context) : PrivilegedShell {

    private val appContext = context.applicationContext

    private val _status = MutableStateFlow<PrivilegedStatus>(PrivilegedStatus.NotRunning)
    override val status: StateFlow<PrivilegedStatus> = _status.asStateFlow()

    private val service = MutableStateFlow<IShellService?>(null)

    @Volatile
    private var bindRequested = false

    private val serviceArgs = Shizuku.UserServiceArgs(
        ComponentName(appContext.packageName, ShellService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix("shell")
        .debuggable(false)
        .version(SERVICE_VERSION)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service.value = IShellService.Stub.asInterface(binder)
            }
            refresh()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service.value = null
            bindRequested = false
            refresh()
        }
    }

    private val onBinderReceived = Shizuku.OnBinderReceivedListener {
        refresh()
        bindIfPossible()
    }

    private val onBinderDead = Shizuku.OnBinderDeadListener {
        service.value = null
        bindRequested = false
        refresh()
    }

    private val onPermissionResult = Shizuku.OnRequestPermissionResultListener { _, _ ->
        refresh()
        bindIfPossible()
    }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(onBinderReceived)
        Shizuku.addBinderDeadListener(onBinderDead)
        Shizuku.addRequestPermissionResultListener(onPermissionResult)
        refresh()
    }

    override fun refresh() {
        _status.value = computeStatus()
    }

    override fun requestPermission() {
        if (isBinderAlive()) {
            runCatching { Shizuku.requestPermission(REQUEST_CODE) }
        }
        refresh()
    }

    override suspend fun exec(vararg argv: String, timeoutMs: Long): ShellResult = withContext(Dispatchers.IO) {
        val svc = awaitService()
            ?: return@withContext ShellResult.unavailable("Shizuku não está ativo ou o COREMAX não foi autorizado.")
        try {
            val bundle = svc.exec(arrayOf(*argv), timeoutMs)
            ShellResult(
                exitCode = bundle.getInt(ShellService.KEY_EXIT, ShellService.CODE_ERROR),
                stdout = bundle.getString(ShellService.KEY_OUT).orEmpty(),
                stderr = bundle.getString(ShellService.KEY_ERR).orEmpty(),
            )
        } catch (e: RemoteException) {
            service.value = null
            bindRequested = false
            ShellResult(ShellService.CODE_ERROR, "", "Conexão com o Shizuku perdida: ${e.message}")
        }
    }

    private suspend fun awaitService(): IShellService? {
        service.value?.let { return it }
        withContext(Dispatchers.Main) { bindIfPossible() }
        return withTimeoutOrNull(8_000) { service.filterNotNull().first() }
    }

    private fun bindIfPossible() {
        if (computeStatus() !is PrivilegedStatus.Ready) return
        if (service.value != null || bindRequested) return
        bindRequested = true
        runCatching { Shizuku.bindUserService(serviceArgs, connection) }
            .onFailure { bindRequested = false }
    }

    private fun computeStatus(): PrivilegedStatus {
        if (!isBinderAlive()) {
            return if (isManagerInstalled()) PrivilegedStatus.NotRunning else PrivilegedStatus.NotInstalled
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return PrivilegedStatus.Unsupported
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) {
            val denied = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
            return PrivilegedStatus.PermissionRequired(permanentlyDenied = denied)
        }
        return PrivilegedStatus.Ready(
            uid = runCatching { Shizuku.getUid() }.getOrDefault(-1),
            version = runCatching { Shizuku.getVersion() }.getOrDefault(-1),
            serviceConnected = service.value != null,
        )
    }

    private fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    private fun isManagerInstalled(): Boolean = try {
        @Suppress("DEPRECATION")
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 7001
        private const val SERVICE_VERSION = 1
    }
}
