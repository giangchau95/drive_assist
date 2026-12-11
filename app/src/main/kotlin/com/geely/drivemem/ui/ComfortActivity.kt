package com.geely.drivemem.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geely.drivemem.core.engine.Beat
import com.geely.drivemem.util.BootReceiver
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Launcher activity. Name kept from the smali build (the car launcher and shortcuts point here). */
@AndroidEntryPoint
class ComfortActivity : ComponentActivity() {

    private val shell: ShellViewModel by viewModels()

    @Inject lateinit var beat: Beat

    @Inject lateinit var homeMode: com.geely.drivemem.core.data.home.HomeModeRepository

    /** As the Home screen, Back at the root stays here (a launcher has nothing behind it). */
    private val homeBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = shell.onAction(ShellAction.Select(com.geely.drivemem.navigation.TopLevelDestination.Home))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, homeBack)
        setContent {
            val state by shell.uiState.collectAsStateWithLifecycle()
            DriveAssistApp(state = state, onAction = shell::onAction)
        }
    }

    /** The Home button while Drive Assist is the launcher: back to the Home tab. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(android.content.Intent.CATEGORY_HOME)) {
            shell.onAction(ShellAction.Select(com.geely.drivemem.navigation.TopLevelDestination.Home))
        }
    }

    override fun onResume() {
        super.onResume()
        homeMode.refresh()
        homeBack.isEnabled = homeMode.enabled.value
        // Like the smali build: opening the app re-arms the watchdog and (re)starts recording.
        BootReceiver.scheduleWatchdog(this)
        BootReceiver.ensureAll(this, beat)
        shell.onAction(ShellAction.Resumed)
    }
}
