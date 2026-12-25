package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RionBotRoot
import com.example.ui.RionViewModel
import com.example.ui.theme.RionBotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as RionBotApplication).container

        setContent {
            val viewModel: RionViewModel = viewModel(factory = RionViewModel.Factory(container))
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            RionBotTheme(themeMode = settings.themeMode) {
                RionBotRoot(viewModel = viewModel)
            }
        }
    }
}
