package com.geely.drivemem.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint

/** Launcher activity. Name kept from the smali build (the car launcher and shortcuts point here). */
@AndroidEntryPoint
class ComfortActivity : ComponentActivity() {

    private val shell: ShellViewModel by viewModels()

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
        shell.onAction(ShellAction.Resumed)
    }
}
