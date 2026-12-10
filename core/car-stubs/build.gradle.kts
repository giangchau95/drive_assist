// Compile-time stand-ins for the head unit's android.car classes. On the car they come from the
// boot classpath (the smali build linked against them the same way), so modules use this as
// compileOnly and it is never packaged into the APK.
plugins {
    alias(libs.plugins.drivemem.android.library)
}

android {
    namespace = "com.geely.drivemem.core.carstubs"
}
