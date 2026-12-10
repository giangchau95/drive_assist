plugins {
    alias(libs.plugins.drivemem.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.geely.drivemem.feature.daily"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    // Charge cost dialog and session colours are shared with the Charging tab.
    implementation(projects.feature.charging)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
