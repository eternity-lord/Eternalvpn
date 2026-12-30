package com.eternalvpn.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eternalvpn.ui.EternalVPNTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: AppViewModel = hiltViewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            EternalVPNTheme(
                themeMode = state.settings.themeMode,
                language = state.settings.language,
            ) {
                EternalVPNApp(state = state, viewModel = viewModel)
            }
        }
    }
}
