package com.coremax.core.model

/**
 * Intenção de alteração, registrada ANTES da execução (write-ahead).
 *
 * @param target identificador do alvo, ex.: "settings:global:window_animation_scale" ou "package:com.exemplo".
 * @param originalValue valor lido antes da alteração; null quando a chave não existia.
 * @param originalExisted distingue "chave inexistente" de "valor vazio": na restauração,
 *        uma chave que não existia deve ser removida, e não preenchida com um valor padrão.
 */
data class ChangeDraft(
    val sessionId: String,
    val optimizationId: String,
    val profile: PerformanceProfile?,
    val target: String,
    val originalValue: String?,
    val originalExisted: Boolean,
    val desiredValue: String?,
    val reversibility: Reversibility,
)

/** Registro persistido de uma alteração e do seu resultado. */
data class ChangeRecord(
    val id: Long,
    val sessionId: String,
    val optimizationId: String,
    val profile: PerformanceProfile?,
    val target: String,
    val originalValue: String?,
    val originalExisted: Boolean,
    val desiredValue: String?,
    val observedValue: String?,
    val status: ChangeStatus,
    val reversibility: Reversibility,
    val errorMessage: String?,
    val createdAt: Long,
    val updatedAt: Long,
)
