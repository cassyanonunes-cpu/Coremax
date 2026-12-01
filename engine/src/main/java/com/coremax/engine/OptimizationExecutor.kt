package com.coremax.engine

import com.coremax.core.database.ChangeJournal
import com.coremax.core.model.ChangeDraft
import com.coremax.core.model.ChangeRecord
import com.coremax.core.model.ChangeStatus
import com.coremax.core.model.PerformanceProfile
import com.coremax.core.model.Reversibility
import com.coremax.core.privileged.PrivilegedShell
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ApplyOutcome {
    /** Aplicada e confirmada por releitura. */
    data class Verified(val observed: String?) : ApplyOutcome

    /** O alvo já estava no valor desejado: nada foi alterado nem registrado. */
    data object AlreadyInState : ApplyOutcome

    /** Não foi possível ler o estado original: por segurança, nada foi executado. */
    data class NotExecuted(val reason: String) : ApplyOutcome

    /** Executada, mas o comando falhou ou a releitura não confirmou. */
    data class Failed(val reason: String) : ApplyOutcome
}

sealed interface RestoreOutcome {
    data object Restored : RestoreOutcome
    data class NotRestorable(val reason: String) : RestoreOutcome
    data class Failed(val reason: String) : RestoreOutcome
}

/**
 * Optimization Engine — execução.
 * Fluxo de cada alteração: ler estado original → gravar no journal (PENDING) →
 * executar → reler → VERIFIED ou FAILED.
 */
class OptimizationExecutor(
    private val shell: PrivilegedShell,
    private val access: SystemStateAccess,
    private val journal: ChangeJournal,
) {
    // Uma alteração por vez: evita duas capturas concorrentes do mesmo "estado original".
    private val mutex = Mutex()

    suspend fun apply(
        sessionId: String,
        optimizationId: String,
        profile: PerformanceProfile?,
        action: SystemAction,
    ): ApplyOutcome = mutex.withLock {
        if (!shell.isReady) return@withLock ApplyOutcome.NotExecuted("Shizuku não está pronto.")

        val ephemeral = action.reversibility == Reversibility.EPHEMERAL
        val original = access.read(action.ref).getOrElse {
            return@withLock ApplyOutcome.NotExecuted("Estado original não pôde ser lido: ${it.message}")
        }
        if (!ephemeral && original.existed &&
            SystemStateAccess.valuesMatch(action.ref, action.desiredValue, original.value)
        ) {
            return@withLock ApplyOutcome.AlreadyInState
        }

        val id = journal.recordIntent(
            ChangeDraft(
                sessionId = sessionId,
                optimizationId = optimizationId,
                profile = profile,
                target = action.ref.encoded,
                originalValue = original.value,
                originalExisted = original.existed,
                desiredValue = action.desiredValue,
                reversibility = action.reversibility,
            ),
        )

        val result = access.write(action)
        if (!result.isSuccess) {
            val reason = result.errorSummary
            journal.updateStatus(id, ChangeStatus.FAILED, errorMessage = reason)
            return@withLock ApplyOutcome.Failed(reason)
        }
        journal.updateStatus(id, ChangeStatus.APPLIED)

        if (ephemeral) {
            journal.updateStatus(id, ChangeStatus.VERIFIED, observedValue = "concluído (código 0)")
            return@withLock ApplyOutcome.Verified("concluído")
        }

        val observed = access.read(action.ref).getOrNull()
        return@withLock if (observed != null &&
            SystemStateAccess.valuesMatch(action.ref, action.desiredValue, observed.value)
        ) {
            journal.updateStatus(id, ChangeStatus.VERIFIED, observedValue = observed.value)
            ApplyOutcome.Verified(observed.value)
        } else {
            val reason = "O sistema não manteve o valor (lido: ${observed?.value ?: "indisponível"})."
            journal.updateStatus(id, ChangeStatus.FAILED, observedValue = observed?.value, errorMessage = reason)
            ApplyOutcome.Failed(reason)
        }
    }

    /** Uma alteração só pode ser restaurada se for a mais recente ativa do seu alvo. */
    suspend fun restorability(record: ChangeRecord): String? {
        if (record.status !in RESTORABLE_STATUSES) return "Status ${record.status} não pode ser restaurado."
        if (record.reversibility == Reversibility.EPHEMERAL) return "Operação efêmera: não há estado a restaurar."
        if (record.reversibility == Reversibility.NONE) return "Alteração irreversível."
        val latest = journal.activeForTarget(record.target).firstOrNull()
        if (latest != null && latest.id != record.id) {
            return "Existe uma alteração mais recente neste mesmo alvo. Restaure-a primeiro."
        }
        return null
    }

    suspend fun restore(record: ChangeRecord): RestoreOutcome = mutex.withLock {
        restorability(record)?.let { return@withLock RestoreOutcome.NotRestorable(it) }
        if (!shell.isReady) return@withLock RestoreOutcome.NotRestorable("Shizuku não está pronto.")
        val ref = TargetRef.decode(record.target)
            ?: return@withLock RestoreOutcome.NotRestorable("Alvo desconhecido: ${record.target}")

        val result = access.restore(ref, record.originalValue, record.originalExisted)
        if (!result.isSuccess) {
            journal.updateStatus(record.id, ChangeStatus.RESTORE_FAILED, errorMessage = result.errorSummary)
            return@withLock RestoreOutcome.Failed(result.errorSummary)
        }

        // Compilação: --reset volta ao estado de instalação (restauração parcial, sem valor exato a comparar).
        if (ref is TargetRef.Compilation) {
            val now = access.read(ref).getOrNull()?.value
            journal.updateStatus(record.id, ChangeStatus.RESTORED, observedValue = now)
            return@withLock RestoreOutcome.Restored
        }

        val now = access.read(ref).getOrNull()
        val ok = now != null && if (record.originalExisted) {
            SystemStateAccess.valuesMatch(ref, record.originalValue, now.value)
        } else {
            !now.existed || SystemStateAccess.valuesMatch(ref, record.originalValue, now.value)
        }
        if (ok) {
            journal.updateStatus(record.id, ChangeStatus.RESTORED, observedValue = now?.value)
            RestoreOutcome.Restored
        } else {
            val reason = "Valor após restaurar: ${now?.value ?: "indisponível"} (esperado: ${record.originalValue ?: "sem valor"})."
            journal.updateStatus(record.id, ChangeStatus.RESTORE_FAILED, observedValue = now?.value, errorMessage = reason)
            RestoreOutcome.Failed(reason)
        }
    }

    /** Restaura, da mais recente para a mais antiga, todas as alterações ativas que atendem ao filtro. */
    suspend fun restoreAll(filter: (ChangeRecord) -> Boolean = { true }): List<Pair<ChangeRecord, RestoreOutcome>> {
        val candidates = journal.active()
            .filter { it.reversibility == Reversibility.FULL || it.reversibility == Reversibility.PARTIAL }
            .filter(filter)
        return candidates.map { it to restore(it) }
    }

    /**
     * Operações que ficaram PENDING (app encerrado no meio da execução):
     * compara o estado atual com o desejado e o original para classificar o registro.
     */
    suspend fun reconcilePending(): Int {
        if (!shell.isReady) return 0
        val pending = journal.pending()
        pending.forEach { record ->
            val ref = TargetRef.decode(record.target)
            val now = ref?.let { access.read(it).getOrNull() }
            when {
                ref == null || now == null ->
                    journal.updateStatus(record.id, ChangeStatus.FAILED, errorMessage = "Operação interrompida; estado atual não pôde ser lido.")
                SystemStateAccess.valuesMatch(ref, record.desiredValue, now.value) ->
                    journal.updateStatus(record.id, ChangeStatus.APPLIED, observedValue = now.value, errorMessage = "Operação interrompida; o valor atual confere com o desejado.")
                else ->
                    journal.updateStatus(record.id, ChangeStatus.FAILED, observedValue = now.value, errorMessage = "Operação interrompida antes de ser aplicada.")
            }
        }
        return pending.size
    }

    companion object {
        val RESTORABLE_STATUSES = setOf(ChangeStatus.APPLIED, ChangeStatus.VERIFIED, ChangeStatus.RESTORE_FAILED)
    }
}
