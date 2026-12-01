package com.coremax.engine

import com.coremax.core.model.Reversibility

enum class SettingsNamespace(val cli: String) {
    GLOBAL("global"),
    SYSTEM("system"),
    SECURE("secure"),
    ;

    companion object {
        fun fromCli(value: String): SettingsNamespace? = entries.firstOrNull { it.cli == value }
    }
}

/**
 * Alvo de uma alteração. Codificado em texto no journal para permitir a restauração
 * mesmo depois que o app é reiniciado.
 */
sealed interface TargetRef {
    val encoded: String

    data class Setting(val namespace: SettingsNamespace, val key: String) : TargetRef {
        override val encoded get() = "settings:${namespace.cli}:$key"
    }

    data class AppOp(val pkg: String, val op: String) : TargetRef {
        override val encoded get() = "appops:$pkg:$op"
    }

    data class StandbyBucket(val pkg: String) : TargetRef {
        override val encoded get() = "standby:$pkg"
    }

    data class PackageState(val pkg: String) : TargetRef {
        override val encoded get() = "package:$pkg"
    }

    data class Compilation(val pkg: String) : TargetRef {
        override val encoded get() = "compile:$pkg"
    }

    data object BackgroundDexopt : TargetRef {
        override val encoded get() = "job:bg-dexopt"
    }

    companion object {
        fun decode(value: String): TargetRef? {
            val parts = value.split(":")
            return when (parts.firstOrNull()) {
                "settings" -> if (parts.size == 3) {
                    SettingsNamespace.fromCli(parts[1])?.let { Setting(it, parts[2]) }
                } else {
                    null
                }
                "appops" -> if (parts.size == 3) AppOp(parts[1], parts[2]) else null
                "standby" -> parts.getOrNull(1)?.let { StandbyBucket(it) }
                "package" -> parts.getOrNull(1)?.let { PackageState(it) }
                "compile" -> parts.getOrNull(1)?.let { Compilation(it) }
                "job" -> if (parts.getOrNull(1) == "bg-dexopt") BackgroundDexopt else null
                else -> null
            }
        }
    }
}

/** Uma alteração concreta no sistema, com o valor desejado. */
sealed interface SystemAction {
    val ref: TargetRef
    val desiredValue: String
    val reversibility: Reversibility
    val description: String

    data class PutSetting(val namespace: SettingsNamespace, val key: String, val value: String) : SystemAction {
        override val ref get() = TargetRef.Setting(namespace, key)
        override val desiredValue get() = value
        override val reversibility get() = Reversibility.FULL
        override val description get() = "settings ${namespace.cli} $key = $value"
    }

    data class SetAppOp(val pkg: String, val op: String, val mode: String) : SystemAction {
        override val ref get() = TargetRef.AppOp(pkg, op)
        override val desiredValue get() = mode
        override val reversibility get() = Reversibility.FULL
        override val description get() = "appops $pkg $op = $mode"
    }

    data class SetStandbyBucket(val pkg: String, val bucket: StandbyBucketLevel) : SystemAction {
        override val ref get() = TargetRef.StandbyBucket(pkg)
        override val desiredValue get() = bucket.value.toString()
        override val reversibility get() = Reversibility.FULL
        override val description get() = "standby bucket $pkg = ${bucket.cli}"
    }

    data class SetPackageEnabled(val pkg: String, val enabled: Boolean) : SystemAction {
        override val ref get() = TargetRef.PackageState(pkg)
        override val desiredValue get() = if (enabled) PackageStates.ENABLED else PackageStates.DISABLED
        override val reversibility get() = Reversibility.FULL
        override val description get() = if (enabled) "ativar $pkg" else "desativar $pkg"
    }

    /** Compilação AOT pelo ART. A restauração (--reset) volta ao estado de instalação: PARCIAL. */
    data class CompilePackage(val pkg: String, val filter: String = "speed-profile") : SystemAction {
        override val ref get() = TargetRef.Compilation(pkg)
        override val desiredValue get() = filter
        override val reversibility get() = Reversibility.PARTIAL
        override val description get() = "compilar $pkg ($filter)"
    }

    /** Executa agora o job de otimização de apps do próprio sistema. Sem estado a restaurar. */
    data object RunBackgroundDexopt : SystemAction {
        override val ref get() = TargetRef.BackgroundDexopt
        override val desiredValue get() = "executado"
        override val reversibility get() = Reversibility.EPHEMERAL
        override val description get() = "cmd package bg-dexopt-job"
    }
}

object PackageStates {
    const val ENABLED = "enabled"
    const val DISABLED = "disabled"
}

enum class StandbyBucketLevel(val value: Int, val cli: String, val label: String) {
    ACTIVE(10, "active", "Ativo"),
    WORKING_SET(20, "working_set", "Uso frequente"),
    FREQUENT(30, "frequent", "Frequente"),
    RARE(40, "rare", "Raro"),
    RESTRICTED(45, "restricted", "Restrito"),
    ;

    companion object {
        fun fromValue(value: Int?): StandbyBucketLevel? = entries.firstOrNull { it.value == value }
    }
}
