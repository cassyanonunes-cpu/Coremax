plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.coremax.core.privileged"
    buildFeatures {
        aidl = true
    }
}

dependencies {
    api(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    api(libs.kotlinx.coroutines.core)
}
