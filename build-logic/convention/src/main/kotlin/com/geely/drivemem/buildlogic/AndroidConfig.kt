package com.geely.drivemem.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

/** SDK levels and Java target shared by every Android module. Values live in libs.versions.toml. */
internal fun Project.configureAndroidApplication(ext: ApplicationExtension) = ext.apply {
    compileSdk = libs.int("compileSdk")
    compileSdkMinor = libs.int("compileSdkMinor")
    defaultConfig {
        minSdk = libs.int("minSdk")
        targetSdk = libs.int("targetSdk")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isReturnDefaultValues = true
    configureTests()
}

internal fun Project.configureAndroidLibrary(ext: LibraryExtension) = ext.apply {
    compileSdk = libs.int("compileSdk")
    compileSdkMinor = libs.int("compileSdkMinor")
    defaultConfig {
        minSdk = libs.int("minSdk")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isReturnDefaultValues = true
    configureTests()
}

/** Kotlin bytecode target must match compileOptions (Java 17) in every module. */
fun Project.configureKotlinJvmTarget() {
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
}

private fun Project.configureTests() {
    configureKotlinJvmTarget()
    tasks.withType<Test>().configureEach {
        testLogging { events("failed") }
    }
}
