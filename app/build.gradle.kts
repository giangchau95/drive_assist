plugins {
    alias(libs.plugins.drivemem.android.application)
    alias(libs.plugins.drivemem.android.application.compose)
    alias(libs.plugins.drivemem.hilt)
}

/** Minutes since epoch, like the smali release.sh. Pin with -Pvc=<n> for reproducible releases. */
val drivememVersionCode: Int =
    (findProperty("vc") as String?)?.toInt() ?: (System.currentTimeMillis() / 60_000L).toInt()
val drivememVersionBase: String = findProperty("drivemem.versionBase") as String? ?: "1.8.0"

android {
    // Must stay com.geely.drivemem: the car installs this APK over the smali build.
    namespace = "com.geely.drivemem"

    defaultConfig {
        applicationId = "com.geely.drivemem"
        versionCode = drivememVersionCode
        versionName = "$drivememVersionBase-$drivememVersionCode"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    signingConfigs {
        // The only key the car accepts as an update. Never change it.
        create("drivemem") {
            storeFile = rootProject.file("keystore/debug.ks")
            storePassword = "android"
            keyAlias = "d"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("drivemem")
            buildConfigField("boolean", "DEMO", "false")
        }
        release {
            buildConfigField("boolean", "DEMO", "false")
            signingConfig = signingConfigs.getByName("drivemem")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // assemblePreview: optimised like release (smooth on an emulator), installs next to the
        // live app (own package and data), and simulates the car, history and weather (DEMO).
        create("preview") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            manifestPlaceholders["appLabel"] = "Drive Assist Preview"
            buildConfigField("boolean", "DEMO", "true")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        // Sideloaded onto the head unit, never published on Google Play; targetSdk 28 is deliberate.
        disable += "ExpiredTargetSdkVersion"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.data)
    implementation(projects.core.prefs)
    implementation(projects.core.vehicle)
    implementation(projects.core.engine)
    implementation(projects.core.database)
    // Lets R8 see android.car as a library (it is on the car's boot classpath, not in the APK).
    compileOnly(projects.core.carStubs)
    implementation(projects.core.designsystem)
    implementation(projects.feature.update)
    implementation(projects.feature.trends)
    implementation(projects.feature.charging)
    implementation(projects.feature.daily)
    implementation(projects.feature.apps)
    implementation(projects.feature.dashboard)
    implementation(projects.feature.inspector)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.testing)
    testImplementation(libs.turbine)
}
