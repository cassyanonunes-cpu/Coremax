package com.coremax.engine

import com.coremax.core.device.DeviceProfile
import com.coremax.core.device.Vendor
import com.coremax.core.model.PerformanceProfile
import com.coremax.core.model.RiskLevel

/** Uma otimização do catálogo, já resolvida para este aparelho. */
data class OptimizationPlan(
    val id: String,
    val title: String,
    val description: String,
    val expectedBenefit: String,
    val risk: RiskLevel,
    val actions: List<SystemAction>,
    val available: Boolean,
    val unavailableReason: String? = null,
)

enum class RefreshMode { MAX_FIXED, ADAPTIVE, SIXTY }

/**
 * Catálogo modular de otimizações globais. Cada item declara benefício esperado, risco,
 * ações concretas e disponibilidade calculada a partir das [Capabilities].
 */
object OptimizationCatalog {

    const val ANIM_FAST = "animations.fast"
    const val ANIM_OFF = "animations.off"
    const val ANIM_DEFAULT = "animations.default"
    const val REFRESH_MAX = "refresh.max"
    const val REFRESH_ADAPTIVE = "refresh.adaptive"
    const val REFRESH_60 = "refresh.60"
    const val DEXOPT_NOW = "art.bg-dexopt"

    private val ANIMATION_KEYS = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")

    fun animations(id: String, scale: String, caps: Capabilities): OptimizationPlan {
        val (title, description, benefit) = when (id) {
            ANIM_FAST -> Triple(
                "Animações 0,5x",
                "Reduz pela metade a duração das animações de janelas, transições e componentes.",
                "Resposta percebida mais rápida ao abrir e alternar apps. Não altera o desempenho real da CPU/GPU.",
            )
            ANIM_OFF -> Triple(
                "Animações desativadas",
                "Remove as animações do sistema.",
                "Transições instantâneas. Algumas interfaces podem parecer abruptas.",
            )
            else -> Triple("Animações padrão (1x)", "Volta as três escalas ao padrão do Android.", "Experiência visual original.")
        }
        return OptimizationPlan(
            id = id,
            title = title,
            description = description,
            expectedBenefit = benefit,
            risk = RiskLevel.LOW,
            actions = ANIMATION_KEYS.map { SystemAction.PutSetting(SettingsNamespace.GLOBAL, it, scale) },
            available = caps.shellReady && caps.settingsWrite,
            unavailableReason = if (!caps.shellReady) "Requer Shizuku." else if (!caps.settingsWrite) "Escrita em settings bloqueada." else null,
        )
    }

    fun refreshRate(mode: RefreshMode, device: DeviceProfile, caps: Capabilities): OptimizationPlan {
        val maxHz = device.display?.maxHz ?: 60f
        val maxStr = formatHz(maxHz)
        val maxInt = maxHz.toInt().toString()
        val actions = mutableListOf<SystemAction>()

        // Chaves AOSP (DisplayModeDirector). Criadas se não existirem; a restauração as remove.
        when (mode) {
            RefreshMode.MAX_FIXED -> {
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "peak_refresh_rate", maxStr)
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "min_refresh_rate", maxStr)
            }
            RefreshMode.ADAPTIVE -> {
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "peak_refresh_rate", maxStr)
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "min_refresh_rate", "0.0")
            }
            RefreshMode.SIXTY -> {
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "peak_refresh_rate", "60.0")
                actions += SystemAction.PutSetting(SettingsNamespace.SYSTEM, "min_refresh_rate", "0.0")
            }
        }

        // Adaptador Xiaomi/HyperOS: só usa chaves que existem neste aparelho.
        if (device.vendor == Vendor.XIAOMI && mode != RefreshMode.ADAPTIVE) {
            val target = if (mode == RefreshMode.MAX_FIXED) maxInt else "60"
            listOf("user_refresh_rate", "miui_refresh_rate").forEach { key ->
                SettingsNamespace.entries.firstOrNull { "${it.cli}:$key" in caps.refreshRateKeys }?.let { ns ->
                    actions += SystemAction.PutSetting(ns, key, target)
                }
            }
        }

        val (id, title, description, benefit, risk) = when (mode) {
            RefreshMode.MAX_FIXED -> Quint(
                REFRESH_MAX, "Taxa de atualização máxima fixa ($maxInt Hz)",
                "Pede ao sistema para manter a tela sempre na taxa máxima suportada.",
                "Rolagem e animações mais fluidas, sem quedas para taxas menores. Aumenta o consumo de bateria.",
                RiskLevel.LOW,
            )
            RefreshMode.ADAPTIVE -> Quint(
                REFRESH_ADAPTIVE, "Taxa de atualização adaptativa (até $maxInt Hz)",
                "Permite a taxa máxima e deixa o sistema reduzir quando a tela está parada.",
                "Equilíbrio entre fluidez e autonomia.",
                RiskLevel.LOW,
            )
            RefreshMode.SIXTY -> Quint(
                REFRESH_60, "Taxa de atualização limitada a 60 Hz",
                "Limita a tela a 60 Hz.",
                "Menor consumo da tela e da GPU. Menor fluidez visual.",
                RiskLevel.LOW,
            )
        }
        val available = caps.refreshRateControl
        return OptimizationPlan(
            id, title, description, benefit, risk, actions, available,
            unavailableReason = when {
                !caps.shellReady -> "Requer Shizuku."
                !caps.supportsHighRefresh -> "A tela deste aparelho não informa taxas acima de 60 Hz."
                !caps.settingsWrite -> "Escrita em settings bloqueada."
                else -> null
            },
        )
    }

    fun backgroundDexopt(caps: Capabilities) = OptimizationPlan(
        id = DEXOPT_NOW,
        title = "Otimizar compilação dos apps agora",
        description = "Executa imediatamente o job de compilação (ART) que o Android normalmente roda em segundo plano com o aparelho ocioso e carregando.",
        expectedBenefit = "Apps com perfil de uso passam a abrir com código pré-compilado. Pode levar vários minutos e aquecer o aparelho durante a execução.",
        risk = RiskLevel.LOW,
        actions = listOf(SystemAction.RunBackgroundDexopt),
        available = caps.shellReady && caps.compilation,
        unavailableReason = if (!caps.shellReady) "Requer Shizuku." else if (!caps.compilation) "Comando indisponível." else null,
    )

    fun all(device: DeviceProfile, caps: Capabilities): List<OptimizationPlan> = listOf(
        animations(ANIM_FAST, "0.5", caps),
        animations(ANIM_OFF, "0", caps),
        animations(ANIM_DEFAULT, "1", caps),
        refreshRate(RefreshMode.MAX_FIXED, device, caps),
        refreshRate(RefreshMode.ADAPTIVE, device, caps),
        refreshRate(RefreshMode.SIXTY, device, caps),
        backgroundDexopt(caps),
    )

    /** Composição de cada perfil, a partir do catálogo. */
    fun forProfile(profile: PerformanceProfile, device: DeviceProfile, caps: Capabilities): List<OptimizationPlan> = when (profile) {
        PerformanceProfile.EXTREME_PERFORMANCE -> listOf(
            animations(ANIM_FAST, "0.5", caps),
            refreshRate(RefreshMode.MAX_FIXED, device, caps),
            backgroundDexopt(caps),
        )
        PerformanceProfile.GAMING -> listOf(
            animations(ANIM_FAST, "0.5", caps),
            refreshRate(RefreshMode.MAX_FIXED, device, caps),
        )
        PerformanceProfile.BALANCED -> listOf(
            animations(ANIM_DEFAULT, "1", caps),
            refreshRate(RefreshMode.ADAPTIVE, device, caps),
        )
        PerformanceProfile.EFFICIENCY -> listOf(
            animations(ANIM_FAST, "0.5", caps),
            refreshRate(RefreshMode.SIXTY, device, caps),
        )
    }

    fun profileRationale(profile: PerformanceProfile): String = when (profile) {
        PerformanceProfile.EXTREME_PERFORMANCE ->
            "Animações curtas, tela fixa na taxa máxima e compilação AOT imediata dos apps. Maior consumo de bateria."
        PerformanceProfile.GAMING ->
            "Tela fixa na taxa máxima e animações curtas. Na tela Gaming você complementa com ajustes por jogo e medição de jank."
        PerformanceProfile.BALANCED ->
            "Animações padrão e taxa adaptativa: fluidez quando há movimento, economia com a tela parada."
        PerformanceProfile.EFFICIENCY ->
            "Tela limitada a 60 Hz e animações curtas. Restrinja apps em segundo plano na tela Aplicativos para economizar mais."
    }

    private fun formatHz(hz: Float): String = String.format(java.util.Locale.US, "%.1f", hz)

    private data class Quint(
        val id: String,
        val title: String,
        val description: String,
        val benefit: String,
        val risk: RiskLevel,
    )
}
