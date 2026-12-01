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
include(":core:privileged")
include(":core:device")

// Engine
include(":engine")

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

// Módulos previstos: :engine:benchmark (Etapa 7) e :vendor:* quando os adaptadores crescerem.
