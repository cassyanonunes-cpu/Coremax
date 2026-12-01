package com.coremax.engine

import com.coremax.core.model.PerformanceProfile
import kotlinx.coroutines.delay

/** Resultado de uma ação individual, para exibir ao usuário. */
data class ActionReport(val description: String, val outcome: ApplyOutcome)

data class PlanReport(
    val planTitle: String,
    val actions: List<ActionReport>,
    val observedRefreshHz: Float?,
) {
    val verified: Int get() = actions.count { it.outcome is ApplyOutcome.Verified }
    val unchanged: Int get() = actions.count { it.outcome is ApplyOutcome.AlreadyInState }
    val failed: Int get() = actions.count { it.outcome is ApplyOutcome.Failed || it.outcome is ApplyOutcome.NotExecuted }

    fun summary(): String = buildString {
        append(planTitle)
        append(": ")
        val parts = mutableListOf<String>()
        if (verified > 0) parts += "$verified aplicada(s) e verificada(s)"
        if (unchanged > 0) parts += "$unchanged já estava(m) no valor desejado"
        if (failed > 0) parts += "$failed falha(s)"
        append(parts.joinToString(", ").ifEmpty { "nenhuma ação" })
        append(".")
        observedRefreshHz?.let { append(" Taxa real da tela após o ajuste: ${it.toInt()} Hz.") }
        actions.forEach { report ->
            val reason = when (val o = report.outcome) {
                is ApplyOutcome.Failed -> o.reason
                is ApplyOutcome.NotExecuted -> o.reason
                else -> null
            }
            if (reason != null) append("\n• ${report.description}: $reason")
        }
    }
}

/** Executa todas as ações de um plano pelo executor (journal + verificação). */
suspend fun CoreMaxEngine.runPlan(
    plan: OptimizationPlan,
    sessionId: String,
    profile: PerformanceProfile?,
): PlanReport {
    val reports = plan.actions.map { action ->
        ActionReport(action.description, executor.apply(sessionId, plan.id, profile, action))
    }
    val observed = if (plan.id.startsWith("refresh.")) {
        delay(800)
        currentRefreshHz()
    } else {
        null
    }
    return PlanReport(plan.title, reports, observed)
}
