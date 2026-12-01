package com.coremax.core.model

/** Os quatro perfis definidos no brief. Implementação real na Etapa 6. */
enum class PerformanceProfile(val displayName: String) {
    EXTREME_PERFORMANCE("Extreme Performance"),
    GAMING("Gaming"),
    BALANCED("Balanced"),
    EFFICIENCY("Efficiency"),
}

/** Nível de acesso exigido por uma operação. */
enum class AccessLevel {
    /** API pública, sem permissão especial. */
    NONE,

    /** Permissão especial concedida pelo usuário (ex.: acesso ao uso de apps). */
    SPECIAL_PERMISSION,

    /** Identidade shell (uid 2000) via Shizuku/ADB. */
    SHIZUKU_SHELL,

    /** Identidade root via Shizuku/Sui. Nunca obrigatória no COREMAX. */
    SHIZUKU_ROOT,
}

enum class RiskLevel { LOW, MEDIUM, HIGH }

/**
 * Quanto de uma alteração pode ser desfeito.
 * Nunca declarar FULL quando o estado original não foi coletado.
 */
enum class Reversibility {
    /** O estado original foi coletado e pode ser restaurado integralmente. */
    FULL,

    /** Parte do estado pode ser restaurada (ex.: cache de compilação recriado pelo sistema). */
    PARTIAL,

    /** Efeito temporário, sem estado a restaurar (ex.: force-stop). */
    EPHEMERAL,

    /** Não é possível restaurar. Exige confirmação explícita do usuário. */
    NONE,
}

/** Ciclo de vida de uma alteração no journal. */
enum class ChangeStatus {
    /** Estado original gravado; a operação ainda não terminou. */
    PENDING,

    /** Comando executado, ainda sem verificação. */
    APPLIED,

    /** Valor relido no sistema e confirmado. */
    VERIFIED,

    /** Execução ou verificação falhou. */
    FAILED,

    /** Estado original restaurado e confirmado. */
    RESTORED,

    /** Tentativa de restauração falhou. */
    RESTORE_FAILED,
}
