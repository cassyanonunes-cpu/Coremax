package com.coremax.engine

import android.content.Context
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import com.coremax.core.device.DeviceInspector
import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.Vendor

enum class AssistedStatus { OK, RECOMMENDED, INFO }

/**
 * Recomendação do modo assistido: o usuário aplica na tela do sistema e o COREMAX
 * confere o resultado lendo o valor por API pública. Nenhuma permissão especial.
 */
data class AssistedItem(
    val id: String,
    val title: String,
    val status: AssistedStatus,
    val currentValue: String,
    val why: String,
    val howTo: List<String>,
    /** Ação de Intent de Settings para abrir a tela certa. */
    val settingsAction: String?,
    /** Como o resultado é conferido depois que o usuário volta ao app. */
    val verification: String,
)

class AssistedAdvisor(context: Context) {

    private val appContext = context.applicationContext

    fun evaluate(device: DeviceProfile?): List<AssistedItem> {
        val vendor = device?.vendor ?: Vendor.OTHER
        return listOfNotNull(
            animations(vendor),
            refreshRate(device, vendor),
            batterySaver(vendor),
            storage(),
        )
    }

    fun developerOptionsEnabled(): Boolean? = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    }.getOrNull()

    private fun animations(vendor: Vendor): AssistedItem {
        val cr = appContext.contentResolver
        val scales = listOf(
            Settings.Global.WINDOW_ANIMATION_SCALE,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            Settings.Global.ANIMATOR_DURATION_SCALE,
        ).map { Settings.Global.getFloat(cr, it, 1f) }
        val ok = scales.all { it <= 0.5f }
        val devEnabled = developerOptionsEnabled() == true
        val path = when (vendor) {
            Vendor.XIAOMI -> "Configurações › Configurações adicionais › Opções do desenvolvedor"
            Vendor.SAMSUNG -> "Configurações › Opções do desenvolvedor"
            else -> "Configurações › Sistema › Opções do desenvolvedor"
        }
        val steps = buildList {
            if (!devEnabled) add("Primeiro ative as Opções do desenvolvedor (veja o assistente do modo avançado, passo 1).")
            add("Abra $path e role até a seção \"Desenho\".")
            add("Mude \"Escala de animação da janela\", \"Escala de animação de transição\" e \"Escala de duração do Animator\" para 0,5x.")
            add("Volte ao COREMAX: a verificação é automática.")
        }
        return AssistedItem(
            id = "assisted.animations",
            title = "Animações mais curtas",
            status = if (ok) AssistedStatus.OK else AssistedStatus.RECOMMENDED,
            currentValue = scales.joinToString(" / ") { "${it}x" },
            why = "Animações em 0,5x deixam a abertura e a troca de apps mais rápidas na percepção, sem custo de bateria.",
            howTo = steps,
            settingsAction = if (devEnabled) Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS else Settings.ACTION_DEVICE_INFO_SETTINGS,
            verification = "Lido de Settings.Global (valor exato).",
        )
    }

    private fun refreshRate(device: DeviceProfile?, vendor: Vendor): AssistedItem? {
        val display = DeviceInspector.readDisplay(appContext) ?: return null
        val max = display.maxHz
        if (max <= 61f) return null
        val path = when (vendor) {
            Vendor.XIAOMI -> "Configurações › Tela e brilho › Taxa de atualização › Alta (${max.toInt()} Hz)"
            Vendor.SAMSUNG -> "Configurações › Visor › Suavidade de movimento › Adaptável"
            Vendor.GOOGLE -> "Configurações › Tela › Smooth Display (ativar)"
            Vendor.MOTOROLA -> "Configurações › Tela › Taxa de atualização › ${max.toInt()} Hz ou Automático"
            Vendor.ONEPLUS_OPPO -> "Configurações › Tela e brilho › Taxa de atualização da tela › Alta"
            Vendor.OTHER -> "Configurações › Tela › Taxa de atualização (escolha a mais alta)"
        }
        val atMax = display.currentHz >= max - 1f
        return AssistedItem(
            id = "assisted.refresh",
            title = "Taxa de atualização alta",
            status = if (atMax) AssistedStatus.OK else AssistedStatus.INFO,
            currentValue = "${display.currentHz.toInt()} Hz agora (máx. ${max.toInt()} Hz)",
            why = "A taxa alta deixa a rolagem e as animações mais fluidas. Com a tela parada, o modo adaptativo reduz a taxa para economizar, o que é normal.",
            howTo = listOf(
                "Abra $path.",
                "Volte ao COREMAX e role esta tela: a taxa medida deve subir para ${max.toInt()} Hz durante o movimento.",
            ),
            settingsAction = Settings.ACTION_DISPLAY_SETTINGS,
            verification = "Taxa medida em tempo real (Display.getRefreshRate). Com tela parada, valores menores são esperados no modo adaptativo.",
        )
    }

    private fun batterySaver(vendor: Vendor): AssistedItem {
        val pm = appContext.getSystemService(PowerManager::class.java)
        val on = pm.isPowerSaveMode
        val path = when (vendor) {
            Vendor.XIAOMI -> "Configurações › Bateria › Economia de bateria"
            Vendor.SAMSUNG -> "Configurações › Bateria › Economia de energia"
            else -> "Configurações › Bateria › Economia de bateria"
        }
        return AssistedItem(
            id = "assisted.battery_saver",
            title = "Economia de bateria",
            status = if (on) AssistedStatus.RECOMMENDED else AssistedStatus.OK,
            currentValue = if (on) "Ativada" else "Desativada",
            why = "Com a economia ativa, o sistema limita a CPU, a taxa da tela e as tarefas em segundo plano. Desative quando quiser desempenho máximo.",
            howTo = listOf("Abra $path e desative.", "Volte ao COREMAX: a verificação é automática."),
            settingsAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
            verification = "Lido de PowerManager.isPowerSaveMode (valor exato).",
        )
    }

    private fun storage(): AssistedItem {
        val stat = StatFs(Environment.getDataDirectory().path)
        val free = stat.availableBytes
        val total = stat.totalBytes
        val fraction = if (total > 0) free.toFloat() / total else 1f
        val low = fraction < 0.10f || free < 5L * 1024 * 1024 * 1024
        return AssistedItem(
            id = "assisted.storage",
            title = "Espaço livre no armazenamento",
            status = if (low) AssistedStatus.RECOMMENDED else AssistedStatus.OK,
            currentValue = "${free / (1024 * 1024 * 1024)} GB livres (${(fraction * 100).toInt()}%)",
            why = "Com o armazenamento quase cheio, a gravação de dados fica mais lenta e os apps demoram mais para abrir e salvar.",
            howTo = listOf("Abra o gerenciador de armazenamento e apague arquivos grandes, vídeos ou apps sem uso.", "Mantenha ao menos 10% livre."),
            settingsAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            verification = "Lido de StatFs (valor exato).",
        )
    }
}
