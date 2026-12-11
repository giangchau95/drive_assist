plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.android.library.compose)
}

android {
    namespace = "com.geely.drivemem.core.designsystem"
}

dependencies {
    api(projects.core.model)
}
