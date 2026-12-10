plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.network"
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(libs.kotlinx.serialization.json)
}
