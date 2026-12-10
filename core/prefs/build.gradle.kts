plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.prefs"
}

dependencies {
    api(projects.core.model)
    implementation(libs.kotlinx.coroutines.android)
}
