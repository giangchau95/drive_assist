plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.database"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    api(projects.core.model)
    testImplementation(libs.robolectric)
}
