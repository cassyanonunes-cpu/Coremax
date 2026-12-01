package com.coremax.core.privileged

import kotlinx.coroutines.flow.StateFlow

data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String) {
    val isSuccess: Boolean get() = exitCode == 0
    val output: String get() = stdout.trim()

    /** Mensagem curta para exibir ao usuário quando o comando falha. */
    val errorSummary: String
        get() = stderr.trim().ifBlank { stdout.trim() }.lineSequence().firstOrNull()?.take(200)
            ?: "Código de saída $exitCode"

    companion object {
        const val CODE_UNAVAILABLE = -100
        fun unavailable(reason: String) = ShellResult(CODE_UNAVAILABLE, "", reason)
    }
}

sealed interface PrivilegedStatus {
    /** O app Shizuku não está instalado (e não há Sui ativo). */
    data object NotInstalled : PrivilegedStatus

    /** Shizuku instalado, mas o serviço não está em execução (precisa ser iniciado após cada reinício). */
    data object NotRunning : PrivilegedStatus

    /** Versão do Shizuku anterior à 11, sem suporte à API atual. */
    data object Unsupported : PrivilegedStatus

    /** Serviço ativo, mas o COREMAX ainda não foi autorizado. */
    data class PermissionRequired(val permanentlyDenied: Boolean) : PrivilegedStatus

    /** Autorizado. uid 2000 = shell/ADB; uid 0 = root (via Sui ou Shizuku com root). */
    data class Ready(val uid: Int, val version: Int, val serviceConnected: Boolean) : PrivilegedStatus {
        val identity: String
            get() = when (uid) {
                0 -> "root"
                2000 -> "shell (ADB)"
                else -> "uid $uid"
            }
    }
}

/** Acesso privilegiado ao sistema. A única implementação atual usa o Shizuku. */
interface PrivilegedShell {
    val status: StateFlow<PrivilegedStatus>

    val isReady: Boolean get() = status.value is PrivilegedStatus.Ready

    fun refresh()

    fun requestPermission()

    suspend fun exec(vararg argv: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult

    companion object {
        const val DEFAULT_TIMEOUT_MS = 15_000L
    }
}
