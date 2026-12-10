plugins {
    alias(libs.plugins.drivemem.android.library)
}

android {
    namespace = "com.geely.drivemem.core.vehicle"
}

dependencies {
    api(projects.core.model)
    api(libs.kotlinx.coroutines.core)
}
