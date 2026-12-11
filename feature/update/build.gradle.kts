plugins {
    alias(libs.plugins.drivemem.android.feature)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.geely.drivemem.feature.update"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    // Screenshot tests on the JVM (Robolectric + Roborazzi): no emulator needed.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
