plugins {
    alias(libs.plugins.drivemem.android.library)
    alias(libs.plugins.drivemem.hilt)
}

android {
    namespace = "com.geely.drivemem.core.engine"
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    // EngineHarness + fakes, shared with the core:data tests.
    sourceSets.getByName("test").kotlin.srcDir("src/testShared/kotlin")
}

dependencies {
    api(projects.core.model)
    api(projects.core.database)
    api(projects.core.vehicle)
    implementation(projects.core.common)
    implementation(projects.core.prefs)
    // android.car comes from the head unit's boot classpath at run time.
    compileOnly(projects.core.carStubs)

    testImplementation(libs.robolectric)
    testImplementation(libs.turbine)
}
