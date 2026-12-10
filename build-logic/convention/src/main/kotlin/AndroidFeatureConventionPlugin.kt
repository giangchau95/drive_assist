import com.geely.drivemem.buildlogic.lib
import com.geely.drivemem.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.project

/** A feature = Compose screen + ViewModel + UiState (MVVM), wired with Hilt. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("drivemem.android.library")
        pluginManager.apply("drivemem.android.library.compose")
        pluginManager.apply("drivemem.hilt")
        dependencies {
            add("implementation", project(":core:designsystem"))
            add("implementation", project(":core:model"))
            add("implementation", project(":core:data"))
            add("implementation", libs.lib("androidx-lifecycle-runtime-compose"))
            add("implementation", libs.lib("androidx-lifecycle-viewmodel-compose"))
            add("implementation", libs.lib("androidx-hilt-lifecycle-viewmodel-compose"))
            add("testImplementation", project(":core:testing"))
            add("testImplementation", libs.lib("turbine"))
        }
    }
}
