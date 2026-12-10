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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val state by shell.uiState.collectAsStateWithLifecycle()
            DriveAssistApp(state = state, onAction = shell::onAction)
        }
    }

    override fun onResume() {
        super.onResume()
        // Like the smali build: opening the app re-arms the watchdog and (re)starts recording.
        BootReceiver.scheduleWatchdog(this)
        BootReceiver.ensureAll(this, beat)
        shell.onAction(ShellAction.Resumed)
    }
}
