plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.coremax.core.device"
}

dependencies {
    api(project(":core:privileged"))
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
