pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "COREMAX"

include(":app")

// Core
include(":core:model")
include(":core:designsystem")
include(":core:database")

// Features (uma por tela principal)
include(":feature:dashboard")
include(":feature:diagnostics")
include(":feature:optimizer")
include(":feature:cpumemory")
include(":feature:gaming")
include(":feature:apps")
include(":feature:profiles")
include(":feature:history")
include(":feature:settings")

// Módulos previstos para as próximas etapas (ainda não criados):
// :core:device       (Etapa 2 — Device Intelligence Engine)
// :core:privileged   (Etapa 4 — Shizuku / UserService)
// :engine:catalog, :engine:executor (Etapa 5)
// :engine:benchmark  (Etapa 7)
// :vendor:aosp, :vendor:xiaomi, :vendor:samsung, :vendor:motorola, :vendor:oneplus
