plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.data"
}

dependencies {
    api(projects.core.model)
    api(projects.core.vehicle)
    implementation(projects.core.common)
    implementation(projects.core.network)
    implementation(projects.core.prefs)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.testing)
    testImplementation(libs.turbine)
}
