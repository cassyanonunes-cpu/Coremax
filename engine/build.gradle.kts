plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.coremax.engine"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:database"))
    api(project(":core:privileged"))
    api(project(":core:device"))
    testImplementation(libs.junit)
}
