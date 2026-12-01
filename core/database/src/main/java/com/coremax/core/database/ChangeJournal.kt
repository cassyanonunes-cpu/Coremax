package com.coremax.core.database

import com.coremax.core.model.ChangeDraft
import com.coremax.core.model.ChangeRecord
import com.coremax.core.model.ChangeStatus
import com.coremax.core.model.PerformanceProfile
import com.coremax.core.model.Reversibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Journal transacional de alterações (write-ahead).
 *
 * Fluxo obrigatório para qualquer otimização (a partir da Etapa 5):
 * 1. [recordIntent]: grava o estado original com status PENDING, antes de executar.
 * 2. Executa a operação.
 * 3. [updateStatus]: APPLIED → VERIFIED, ou FAILED.
 *
 * Se o app morrer entre os passos 1 e 3, [pending] devolve as operações
 * inacabadas na próxima inicialização, para que sejam verificadas.
 */
class ChangeJournal(
    private val dao: ChangeRecordDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeAll(): Flow<List<ChangeRecord>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun recordIntent(draft: ChangeDraft): Long {
        val now = clock()
        return dao.insert(
            ChangeRecordEntity(
                sessionId = draft.sessionId,
                optimizationId = draft.optimizationId,
                profile = draft.profile?.name,
                target = draft.target,
                originalValue = draft.originalValue,
                originalExisted = draft.originalExisted,
                desiredValue = draft.desiredValue,
                observedValue = null,
                status = ChangeStatus.PENDING.name,
                reversibility = draft.reversibility.name,
                errorMessage = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateStatus(
        id: Long,
        status: ChangeStatus,
        observedValue: String? = null,
        errorMessage: String? = null,
    ) {
        dao.updateStatus(
            id = id,
            status = status.name,
            observedValue = observedValue,
            errorMessage = errorMessage,
            updatedAt = clock(),
        )
    }

    suspend fun all(): List<ChangeRecord> = dao.findAll().map { it.toModel() }

    /** Alterações em vigor (aplicadas e não restauradas), da mais recente para a mais antiga. */
    suspend fun active(): List<ChangeRecord> = dao.findActive().map { it.toModel() }

    suspend fun activeForTarget(target: String): List<ChangeRecord> =
        dao.findActiveForTarget(target).map { it.toModel() }

    suspend fun pending(): List<ChangeRecord> =
        dao.findByStatus(ChangeStatus.PENDING.name).map { it.toModel() }
}

internal fun ChangeRecordEntity.toModel(): ChangeRecord = ChangeRecord(
    id = id,
    sessionId = sessionId,
    optimizationId = optimizationId,
    profile = profile?.let { name -> PerformanceProfile.entries.firstOrNull { it.name == name } },
    target = target,
    originalValue = originalValue,
    originalExisted = originalExisted,
    desiredValue = desiredValue,
    observedValue = observedValue,
    status = ChangeStatus.entries.firstOrNull { it.name == status } ?: ChangeStatus.FAILED,
    reversibility = Reversibility.entries.firstOrNull { it.name == reversibility } ?: Reversibility.NONE,
    errorMessage = errorMessage,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
