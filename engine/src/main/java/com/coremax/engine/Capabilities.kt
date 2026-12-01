package com.coremax.engine

import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.Vendor
import com.coremax.core.privileged.PrivilegedShell

/**
 * Sistema de compatibilidade: o que pode ser feito NESTE aparelho, testado em tempo de execução.
 * Nada é assumido apenas pelo nome do fabricante.
 */
data class Capabilities(
    val shellReady: Boolean,
    val settingsWrite: Boolean,
    val appOps: Boolean,
    val standbyBuckets: Boolean,
    val packageToggle: Boolean,
    val compilation: Boolean,
    val memoryPressure: Boolean,
    /** Chaves de taxa de atualização encontradas no aparelho, ex.: "system:peak_refresh_rate". */
    val refreshRateKeys: Set<String>,
    val supportsHighRefresh: Boolean,
    val notes: List<String>,
) {
    val refreshRateControl: Boolean get() = shellReady && settingsWrite && supportsHighRefresh

    companion object {
        val NONE = Capabilities(
            shellReady = false, settingsWrite = false, appOps = false, standbyBuckets = false,
            packageToggle = false, compilation = false, memoryPressure = false,
            refreshRateKeys = emptySet(), supportsHighRefresh = false,
            notes = listOf("Shizuku não está pronto: somente diagnóstico com APIs públicas."),
        )
    }
}

class CapabilityProbe(private val shell: PrivilegedShell) {

    suspend fun probe(device: DeviceProfile): Capabilities {
        val highRefresh = (device.display?.maxHz ?: 60f) > 61f
        if (!shell.isReady) return Capabilities.NONE.copy(supportsHighRefresh = highRefresh)

        val notes = mutableListOf<String>()
        // Teste de escrita real e inofensivo: regrava o valor atual da mesma chave.
        // No HyperOS/MIUI isso falha se "Depuração USB (configurações de segurança)" estiver desligada.
        val currentScale = shell.exec("settings", "get", "global", "window_animation_scale")
        val settingsRead = currentScale.isSuccess
        val scaleValue = currentScale.output.takeIf { it.isNotEmpty() && it != "null" }
        val settings = settingsRead && (
            scaleValue == null ||
                shell.exec("settings", "put", "global", "window_animation_scale", scaleValue).isSuccess
            )
        val appOps = shell.exec("cmd", "appops", "help").isSuccess
        val standby = shell.exec("am", "get-standby-bucket", "com.android.settings").isSuccess
        val packages = shell.exec("pm", "list", "packages", "-d").isSuccess
        val compile = shell.exec("cmd", "package", "help", timeoutMs = 20_000).isSuccess
        val psi = shell.exec("cat", "/proc/pressure/memory").isSuccess

        val refreshKeys = mutableSetOf<String>()
        for (ns in listOf("system", "secure", "global")) {
            val list = shell.exec("settings", "list", ns)
            if (!list.isSuccess) continue
            list.stdout.lineSequence()
                .map { it.substringBefore('=').trim() }
                .filter { it in KNOWN_REFRESH_KEYS || (it.contains("refresh_rate") && it.length < 48) }
                .forEach { refreshKeys += "$ns:$it" }
        }

        if (!highRefresh) notes += "A tela informa apenas ~60 Hz: ajustes de taxa de atualização não se aplicam."
        if (!psi) notes += "Pressão de memória (PSI) indisponível neste kernel ou bloqueada pelo SELinux."
        if (settingsRead && !settings) {
            notes += if (device.vendor == Vendor.XIAOMI) {
                "Escrita em configurações bloqueada. No HyperOS, ative \"Depuração USB (configurações de segurança)\" nas Opções do desenvolvedor."
            } else {
                "Escrita em configurações bloqueada pelo sistema."
            }
        }
        if (device.vendor == Vendor.XIAOMI) {
            notes += "HyperOS/MIUI pode sobrepor a taxa de atualização com o próprio gerenciador; a verificação mostra se o valor se manteve."
        }

        return Capabilities(
            shellReady = true,
            settingsWrite = settings,
            appOps = appOps,
            standbyBuckets = standby,
            packageToggle = packages,
            compilation = compile,
            memoryPressure = psi,
            refreshRateKeys = refreshKeys,
            supportsHighRefresh = highRefresh,
            notes = notes,
        )
    }

    companion object {
        val KNOWN_REFRESH_KEYS = setOf(
            "peak_refresh_rate", "min_refresh_rate", "user_refresh_rate", "miui_refresh_rate",
        )
    }
}
