package com.coremax.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import com.coremax.core.device.Vendor
import com.coremax.core.privileged.PrivilegedStatus

enum class StepState { DONE, CURRENT, PENDING }

sealed interface SetupAction {
    data class OpenSettings(val action: String) : SetupAction
    data object InstallShizuku : SetupAction
    data object OpenShizuku : SetupAction
    data object RequestPermission : SetupAction
    data object Recheck : SetupAction
}

data class SetupStep(
    val number: Int,
    val title: String,
    val instructions: List<String>,
    val state: StepState,
    val actionLabel: String?,
    val action: SetupAction?,
)

/** O que pode ser detectado sem permissões especiais sobre o estado da configuração. */
data class SetupSignals(
    val developerOptions: Boolean?,
    val wifiConnected: Boolean?,
    val wirelessDebugging: Boolean?,
)

/**
 * Assistente do modo avançado: monta o passo a passo para o fabricante do aparelho
 * e marca automaticamente o que já está feito.
 */
class SetupGuide(context: Context) {

    private val appContext = context.applicationContext

    fun signals(): SetupSignals {
        val cr = appContext.contentResolver
        return SetupSignals(
            developerOptions = runCatching {
                Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
            }.getOrNull(),
            wifiConnected = runCatching {
                val cm = appContext.getSystemService(ConnectivityManager::class.java)
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }.getOrNull(),
            // Chave oculta: em várias versões do Android apps não podem lê-la. null = não detectável.
            wirelessDebugging = runCatching { Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1 }.getOrNull(),
        )
    }

    fun steps(
        vendor: Vendor,
        signals: SetupSignals,
        status: PrivilegedStatus,
        capabilities: Capabilities,
    ): List<SetupStep> {
        val shizukuRunning = status is PrivilegedStatus.Ready || status is PrivilegedStatus.PermissionRequired
        val authorized = status is PrivilegedStatus.Ready
        val xiaomi = vendor == Vendor.XIAOMI

        data class Draft(
            val title: String,
            val instructions: List<String>,
            val done: Boolean,
            val actionLabel: String?,
            val action: SetupAction?,
        )

        val drafts = mutableListOf<Draft>()

        drafts += Draft(
            "Ativar as Opções do desenvolvedor",
            when (vendor) {
                Vendor.XIAOMI -> listOf("Toque em \"Abrir\" e depois toque 7 vezes em \"Versão do SO\".", "Se pedir, digite o PIN da tela de bloqueio.")
                Vendor.SAMSUNG -> listOf("Toque em \"Abrir\", entre em \"Informações do software\" e toque 7 vezes em \"Número de compilação\".")
                Vendor.ONEPLUS_OPPO -> listOf("Toque em \"Abrir\", entre em \"Versão\" e toque 7 vezes em \"Número da versão\".")
                else -> listOf("Toque em \"Abrir\" e toque 7 vezes em \"Número da versão\" (no fim da tela).")
            },
            done = signals.developerOptions == true || shizukuRunning,
            actionLabel = "Abrir \"Sobre o telefone\"",
            action = SetupAction.OpenSettings(Settings.ACTION_DEVICE_INFO_SETTINGS),
        )

        drafts += Draft(
            "Conectar a uma rede Wi-Fi",
            listOf("A depuração sem fio só funciona com Wi-Fi conectado. Não precisa de internet no computador."),
            done = signals.wifiConnected == true || shizukuRunning,
            actionLabel = "Abrir Wi-Fi",
            action = SetupAction.OpenSettings(Settings.ACTION_WIFI_SETTINGS),
        )

        drafts += Draft(
            if (xiaomi) "Ativar as depurações (3 opções)" else "Ativar a depuração sem fio",
            buildList {
                add("Toque em \"Abrir\" para ir às Opções do desenvolvedor.")
                if (xiaomi) {
                    add("Ative \"Depuração USB\".")
                    add("Ative \"Depuração USB (configurações de segurança)\". Exige conta Xiaomi conectada e chip no aparelho; aceite os avisos.")
                }
                add("Ative \"Depuração sem fio\" e toque em \"Permitir\".")
            },
            done = signals.wirelessDebugging == true || shizukuRunning,
            actionLabel = "Abrir Opções do desenvolvedor",
            action = SetupAction.OpenSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        )

        drafts += Draft(
            "Instalar o Shizuku",
            listOf("App gratuito e de código aberto que dá ao COREMAX a permissão de ADB, sem root."),
            done = status != PrivilegedStatus.NotInstalled,
            actionLabel = "Baixar Shizuku",
            action = SetupAction.InstallShizuku,
        )

        drafts += Draft(
            "Parear o Shizuku (só na primeira vez)",
            listOf(
                "No Shizuku, toque em \"Pareamento\" e permita as notificações.",
                "Em Opções do desenvolvedor › Depuração sem fio, toque em \"Parear dispositivo com código de pareamento\" e deixe essa tela aberta.",
                "Puxe a barra de notificações e digite o código de 6 dígitos na notificação do Shizuku.",
                "Se aparecer erro de certificado, remova \"shizuku\" de Dispositivos pareados e pareie de novo.",
            ),
            done = shizukuRunning,
            actionLabel = "Abrir Shizuku",
            action = SetupAction.OpenShizuku,
        )

        drafts += Draft(
            "Iniciar o Shizuku",
            listOf(
                "No Shizuku, toque em \"Começar\" (Iniciar) na seção de depuração sem fio.",
                "Depois de reiniciar o celular, só este passo precisa ser repetido.",
            ),
            done = shizukuRunning,
            actionLabel = "Abrir Shizuku",
            action = SetupAction.OpenShizuku,
        )

        drafts += Draft(
            "Autorizar o COREMAX",
            listOf("Toque no botão e escolha \"Permitir sempre\"."),
            done = authorized,
            actionLabel = if (status is PrivilegedStatus.PermissionRequired && status.permanentlyDenied) "Abrir Shizuku" else "Autorizar COREMAX",
            action = if (status is PrivilegedStatus.PermissionRequired && status.permanentlyDenied) {
                SetupAction.OpenShizuku
            } else {
                SetupAction.RequestPermission
            },
        )

        drafts += Draft(
            "Confirmar permissões",
            buildList {
                add("O COREMAX testa a gravação de configurações de verdade.")
                if (authorized && !capabilities.settingsWrite) {
                    if (xiaomi) {
                        add("Falhou: ative \"Depuração USB (configurações de segurança)\" e toque em \"Começar\" no Shizuku de novo.")
                    } else {
                        add("Falhou: reinicie o Shizuku e teste novamente.")
                    }
                }
            },
            done = authorized && capabilities.settingsWrite,
            actionLabel = "Testar agora",
            action = SetupAction.Recheck,
        )

        val firstPending = drafts.indexOfFirst { !it.done }
        return drafts.mapIndexed { i, d ->
            SetupStep(
                number = i + 1,
                title = d.title,
                instructions = d.instructions,
                state = when {
                    d.done -> StepState.DONE
                    i == firstPending -> StepState.CURRENT
                    else -> StepState.PENDING
                },
                actionLabel = d.actionLabel,
                action = d.action,
            )
        }
    }
}
