plugins {
    alias(libs.plugins.drivemem.android.library)
}

android {
    namespace = "com.geely.drivemem.core.testing"
}

dependencies {
    api(projects.core.model)
    api(projects.core.common)
    api(projects.core.vehicle)
    api(projects.core.data)
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
}
