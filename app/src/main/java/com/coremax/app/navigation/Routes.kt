package com.coremax.app.navigation

import androidx.annotation.DrawableRes
import com.coremax.app.R
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

// Rotas type-safe (Navigation Compose + kotlinx.serialization).
@Serializable data object DashboardRoute
@Serializable data object DiagnosticsRoute
@Serializable data object OptimizerRoute
@Serializable data object AppsRoute
@Serializable data object MoreRoute
@Serializable data object CpuMemoryRoute
@Serializable data object GamingRoute
@Serializable data object ProfilesRoute
@Serializable data object HistoryRoute
@Serializable data object SettingsRoute
@Serializable data object SetupRoute

/** Itens da barra inferior. As demais telas ficam acessíveis pela aba "Mais". */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    val label: String,
    @param:DrawableRes val icon: Int,
) {
    DASHBOARD(DashboardRoute, DashboardRoute::class, "Início", R.drawable.ic_nav_home),
    DIAGNOSTICS(DiagnosticsRoute, DiagnosticsRoute::class, "Diagnóstico", R.drawable.ic_nav_diagnostics),
    OPTIMIZER(OptimizerRoute, OptimizerRoute::class, "Otimizar", R.drawable.ic_nav_optimizer),
    APPS(AppsRoute, AppsRoute::class, "Apps", R.drawable.ic_nav_apps),
    MORE(MoreRoute, MoreRoute::class, "Mais", R.drawable.ic_nav_more),
}

/** Telas secundárias listadas na aba "Mais". */
enum class SecondaryDestination(val route: Any, val label: String, val description: String) {
    CPU_MEMORY(CpuMemoryRoute, "CPU e memória", "Núcleos, processos e pressão de memória"),
    GAMING(GamingRoute, "Gaming", "Estabilidade de frames e comportamento térmico"),
    PROFILES(ProfilesRoute, "Perfis", "Extreme, Gaming, Balanced e Efficiency"),
    HISTORY(HistoryRoute, "Histórico", "Alterações registradas e restauração"),
    SETTINGS(SettingsRoute, "Configurações", "Sobre o COREMAX e princípios"),
}
