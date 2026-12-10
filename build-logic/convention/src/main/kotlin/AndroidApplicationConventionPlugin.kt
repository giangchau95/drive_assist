import com.android.build.api.dsl.ApplicationExtension
import com.geely.drivemem.buildlogic.configureAndroidApplication
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** AGP 9 compiles Kotlin itself (built-in Kotlin), so no kotlin-android plugin is applied. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        extensions.configure<ApplicationExtension> { configureAndroidApplication(this) }
    }
}
