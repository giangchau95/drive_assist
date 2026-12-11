plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.data"
    testOptions.unitTests.isIncludeAndroidResources = true
    // Runs the real engine (EngineHarness) over an in-memory car.db.
    sourceSets.getByName("test").kotlin.srcDir("../engine/src/testShared/kotlin")
}

dependencies {
    api(projects.core.model)
    api(projects.core.vehicle)
    api(projects.core.engine)
    implementation(projects.core.database)
    implementation(projects.core.common)
    implementation(projects.core.network)
    implementation(projects.core.prefs)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(projects.core.testing)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
}
