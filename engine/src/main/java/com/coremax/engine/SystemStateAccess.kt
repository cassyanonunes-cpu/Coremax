package com.coremax.engine

import com.coremax.core.privileged.PrivilegedShell
import com.coremax.core.privileged.ShellResult

/** Estado lido de um alvo. existed=false significa "sem valor definido" (ex.: chave inexistente). */
data class CapturedState(val value: String?, val existed: Boolean)

/**
 * Leitura, escrita e restauração de cada tipo de alvo, sempre via comandos
 * documentados do Android executados com a identidade do Shizuku.
 */
class SystemStateAccess(private val shell: PrivilegedShell) {

    suspend fun read(ref: TargetRef): Result<CapturedState> {
        return when (ref) {
            is TargetRef.Setting -> {
                val r = shell.exec("settings", "get", ref.namespace.cli, ref.key)
                if (!r.isSuccess) return failure(r)
                val v = r.output
                Result.success(if (v == "null" || v.isEmpty()) CapturedState(null, false) else CapturedState(v, true))
            }
            is TargetRef.AppOp -> {
                val r = shell.exec("cmd", "appops", "get", ref.pkg, ref.op)
                if (!r.isSuccess) return failure(r)
                val mode = Regex("""${Regex.escape(ref.op)}: ([a-z_]+)""").find(r.stdout)?.groupValues?.get(1)
                Result.success(if (mode == null) CapturedState("default", false) else CapturedState(mode, true))
            }
            is TargetRef.StandbyBucket -> {
                val r = shell.exec("am", "get-standby-bucket", ref.pkg)
                if (!r.isSuccess) return failure(r)
                val value = r.output.lineSequence().lastOrNull()?.trim()?.toIntOrNull()
                    ?: return Result.failure(IllegalStateException("Resposta inesperada: ${r.output.take(80)}"))
                Result.success(CapturedState(value.toString(), true))
            }
            is TargetRef.PackageState -> {
                val r = shell.exec("pm", "list", "packages", "-d", ref.pkg)
                if (!r.isSuccess) return failure(r)
                val disabled = r.stdout.lineSequence().any { it.trim() == "package:${ref.pkg}" }
                Result.success(CapturedState(if (disabled) PackageStates.DISABLED else PackageStates.ENABLED, true))
            }
            is TargetRef.Compilation -> {
                val r = shell.exec("dumpsys", "package", ref.pkg, timeoutMs = 20_000)
                if (!r.isSuccess) return failure(r)
                Result.success(CapturedState(parseCompilerFilter(r.stdout), true))
            }
            TargetRef.BackgroundDexopt -> Result.success(CapturedState(null, false))
        }
    }

    suspend fun write(action: SystemAction): ShellResult = when (action) {
        is SystemAction.PutSetting ->
            shell.exec("settings", "put", action.namespace.cli, action.key, action.value)
        is SystemAction.SetAppOp ->
            shell.exec("cmd", "appops", "set", action.pkg, action.op, action.mode)
        is SystemAction.SetStandbyBucket ->
            shell.exec("am", "set-standby-bucket", action.pkg, action.bucket.cli)
        is SystemAction.SetPackageEnabled ->
            if (action.enabled) {
                shell.exec("pm", "enable", action.pkg)
            } else {
                shell.exec("pm", "disable-user", "--user", "0", action.pkg)
            }
        is SystemAction.CompilePackage ->
            shell.exec("cmd", "package", "compile", "-m", action.filter, "-f", action.pkg, timeoutMs = 5 * 60_000)
        SystemAction.RunBackgroundDexopt ->
            shell.exec("cmd", "package", "bg-dexopt-job", timeoutMs = 15 * 60_000)
    }

    /** Devolve o alvo ao estado original registrado. */
    suspend fun restore(ref: TargetRef, original: String?, existed: Boolean): ShellResult = when (ref) {
        is TargetRef.Setting ->
            if (existed && original != null) {
                shell.exec("settings", "put", ref.namespace.cli, ref.key, original)
            } else {
                shell.exec("settings", "delete", ref.namespace.cli, ref.key)
            }
        is TargetRef.AppOp ->
            shell.exec("cmd", "appops", "set", ref.pkg, ref.op, original ?: "default")
        is TargetRef.StandbyBucket -> {
            val level = StandbyBucketLevel.fromValue(original?.toIntOrNull())
            if (level == null) {
                ShellResult(-1, "", "Bucket original desconhecido: $original")
            } else {
                shell.exec("am", "set-standby-bucket", ref.pkg, level.cli)
            }
        }
        is TargetRef.PackageState ->
            if (original == PackageStates.DISABLED) {
                shell.exec("pm", "disable-user", "--user", "0", ref.pkg)
            } else {
                shell.exec("pm", "enable", ref.pkg)
            }
        is TargetRef.Compilation ->
            shell.exec("cmd", "package", "compile", "--reset", ref.pkg, timeoutMs = 5 * 60_000)
        TargetRef.BackgroundDexopt ->
            ShellResult(-1, "", "Operação efêmera: não há estado a restaurar.")
    }

    private fun failure(r: ShellResult): Result<CapturedState> =
        Result.failure(IllegalStateException(r.errorSummary))

    companion object {
        /** Compara valores tolerando representações numéricas diferentes ("0.5" e "0.50"). */
        fun valuesMatch(ref: TargetRef, expected: String?, actual: String?): Boolean {
            if (expected == actual) return true
            if (expected == null || actual == null) return false
            val e = expected.toFloatOrNull()
            val a = actual.toFloatOrNull()
            if (e != null && a != null) return kotlin.math.abs(e - a) < 0.001f
            return when (ref) {
                // "--reset" volta ao filtro de instalação, que varia por aparelho; qualquer filtro conta como restaurado.
                is TargetRef.Compilation -> false
                else -> expected.equals(actual, ignoreCase = true)
            }
        }

        /** Extrai o filtro do compilador ART da saída de "dumpsys package <pkg>" (ex.: [status=speed-profile]). */
        fun parseCompilerFilter(dump: String): String? {
            val section = dump.substringAfter("Dexopt state:", missingDelimiterValue = dump)
            return Regex("""status=([a-z\-]+)""").find(section)?.groupValues?.get(1)
        }
    }
}
