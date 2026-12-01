package com.coremax.core.privileged

import android.os.Bundle
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * UserService executado pelo Shizuku em um processo próprio, com a identidade
 * concedida ao Shizuku (shell/ADB, uid 2000, ou root se o usuário usar Sui/root).
 *
 * Segurança:
 * - argv é executado diretamente via ProcessBuilder, sem "sh -c": não há injeção por metacaracteres.
 * - Apenas binários de uma lista fechada podem ser executados.
 * - "pm" aceita somente subcomandos de leitura e de ativar/desativar (sem uninstall/clear).
 * - "cat" só lê de /proc e /sys.
 */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exit() {
        destroy()
    }

    override fun exec(argv: Array<out String>?, timeoutMs: Long): Bundle {
        val args = argv?.toList().orEmpty()
        val rejection = validate(args)
        if (rejection != null) return result(CODE_NOT_ALLOWED, "", rejection)

        return try {
            val process = ProcessBuilder(args).start()
            val out = StringBuilder()
            val err = StringBuilder()
            val outReader = thread(name = "coremax-out") {
                process.inputStream.bufferedReader().use { out.append(it.readText()) }
            }
            val errReader = thread(name = "coremax-err") {
                process.errorStream.bufferedReader().use { err.append(it.readText()) }
            }
            val finished = process.waitFor(timeoutMs.coerceIn(1_000L, 15 * 60_000L), TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                outReader.join(500)
                errReader.join(500)
                return result(CODE_TIMEOUT, out.toString(), "Tempo limite excedido (${timeoutMs} ms)")
            }
            outReader.join(2_000)
            errReader.join(2_000)
            result(process.exitValue(), out.toString(), err.toString())
        } catch (e: Exception) {
            result(CODE_ERROR, "", e.message ?: e.javaClass.simpleName)
        }
    }

    private fun validate(args: List<String>): String? {
        if (args.isEmpty()) return "Comando vazio."
        val binary = args[0]
        if (binary !in ALLOWED_BINARIES) return "Comando não permitido: $binary"
        if (binary == "pm" && args.getOrNull(1) !in ALLOWED_PM_SUBCOMMANDS) {
            return "Subcomando de pm não permitido: ${args.getOrNull(1)}"
        }
        if (binary == "cat") {
            val paths = args.drop(1)
            if (paths.isEmpty()) return "cat sem arquivo."
            if (paths.any { !(it.startsWith("/proc/") || it.startsWith("/sys/")) || it.contains("..") }) {
                return "Leitura permitida apenas em /proc e /sys."
            }
        }
        return null
    }

    private fun result(code: Int, out: String, err: String) = Bundle().apply {
        putInt(KEY_EXIT, code)
        putString(KEY_OUT, out)
        putString(KEY_ERR, err)
    }

    companion object {
        const val KEY_EXIT = "exit"
        const val KEY_OUT = "out"
        const val KEY_ERR = "err"

        const val CODE_ERROR = -1
        const val CODE_NOT_ALLOWED = -2
        const val CODE_TIMEOUT = -3

        val ALLOWED_BINARIES = setOf("settings", "pm", "cmd", "dumpsys", "am", "getprop", "cat")
        val ALLOWED_PM_SUBCOMMANDS = setOf("list", "enable", "disable-user", "path")
    }
}
